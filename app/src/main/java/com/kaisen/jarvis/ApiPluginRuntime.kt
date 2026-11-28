package com.kaisen.jarvis

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ApiPluginAction(
    val name: String,
    val description: String,
    val method: String,
    val path: String
)

data class ApiPluginDefinition(
    val descriptor: PluginDescriptor,
    val baseUrl: String,
    val actions: List<ApiPluginAction>
)

object ApiPluginManifestParser {
    const val MAX_MANIFEST_CHARS = 128_000
    private val idPattern = Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{1,79}")
    private val actionNamePattern = Regex("[a-zA-Z][a-zA-Z0-9_.-]{0,63}")

    fun parse(raw: String): ApiPluginDefinition {
        require(raw.length <= MAX_MANIFEST_CHARS) { "Plugin manifest exceeds 128 KB." }
        val json = JSONObject(raw)
        val id = json.optString("id").trim()
        val name = json.optString("name").trim()
        val version = json.optString("version").trim()
        val apiVersion = json.optInt("apiVersion", -1)
        require(idPattern.matches(id)) { "Invalid plugin ID." }
        require(name.isNotBlank() && name.length <= 80) { "Invalid plugin name." }
        require(version.isNotBlank() && version.length <= 40) { "Invalid plugin version." }
        require(apiVersion == PluginAdapterRegistry.CURRENT_API_VERSION) { "Unsupported JARVIS plugin API version." }

        val baseUrl = json.optString("baseUrl").trim()
        validateBaseUrl(baseUrl)

        val permissionsJson = json.optJSONArray("permissions") ?: JSONArray()
        require(permissionsJson.length() <= 10) { "Too many requested permissions." }
        val permissions = (0 until permissionsJson.length()).map { permissionsJson.getString(it) }.toSet()
        require(permissions.all { it in setOf("network.request") }) { "API plugins may request only network.request." }

        val actionsJson = json.optJSONArray("actions") ?: JSONArray()
        require(actionsJson.length() in 1..20) { "A plugin must define between 1 and 20 actions." }
        val actions = (0 until actionsJson.length()).map { index ->
            val item = actionsJson.getJSONObject(index)
            val actionName = item.optString("name").trim()
            val description = item.optString("description").trim()
            val method = item.optString("method", "POST").uppercase()
            val path = item.optString("path").trim()
            require(actionNamePattern.matches(actionName)) { "Invalid action name." }
            require(description.isNotBlank() && description.length <= 500) { "Invalid action description." }
            require(method == "GET" || method == "POST") { "Only GET and POST actions are supported." }
            validatePath(path)
            ApiPluginAction(actionName, description, method, path)
        }
        require(actions.map { it.name }.toSet().size == actions.size) { "Action names must be unique." }
        return ApiPluginDefinition(
            PluginDescriptor(id, name, version, apiVersion, setOf(PluginCapability.NETWORK), "jarvis-http"),
            baseUrl.trimEnd('/'),
            actions
        )
    }

    fun validateBaseUrl(value: String) {
        val uri = runCatching { URI(value) }.getOrNull() ?: error("Invalid plugin base URL.")
        require(uri.scheme.equals("https", true)) { "Plugin endpoints must use HTTPS." }
        require(!uri.host.isNullOrBlank() && uri.userInfo == null && uri.query == null && uri.fragment == null) {
            "Base URL must contain only an HTTPS host and optional base path."
        }
        require(uri.port == -1 || uri.port == 443) { "Only the standard HTTPS port is supported." }
        val host = uri.host.lowercase()
        require(host != "localhost" && !host.endsWith(".localhost") && !host.endsWith(".local")) {
            "Local network and localhost endpoints are not supported."
        }
        require(!host.matches(Regex("[0-9.]+")) && !host.contains(":")) { "IP-address endpoints are not supported." }
        validatePath(uri.rawPath?.takeIf { it.isNotBlank() } ?: "/")
    }

    private fun validatePath(path: String) {
        require(path.startsWith("/") && !path.startsWith("//")) { "Action paths must be absolute paths on the configured host." }
        require(path.length <= 512) { "Action path is too long." }
        require(path.matches(Regex("/[A-Za-z0-9._~/-]*"))) { "Action path contains unsupported or encoded characters." }
        require(path.split("/").none { it == "." || it == ".." }) { "Action path contains traversal segments." }
    }
}

/** Encrypted-at-rest credential storage backed by an Android Keystore AES key. */
class PluginCredentialVault(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_plugin_secrets", Context.MODE_PRIVATE)
    private val alias = "jarvis.plugin.credentials.v1"

    fun save(pluginId: String, secret: String) {
        require(pluginId.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{1,79}")))
        require(secret.length <= 8_192)
        if (secret.isEmpty()) {
            delete(pluginId)
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(secret.toByteArray(StandardCharsets.UTF_8))
        val packed = cipher.iv + encrypted
        prefs.edit().putString(pluginId, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }

    fun read(pluginId: String): String? {
        val encoded = prefs.getString(pluginId, null) ?: return null
        return runCatching {
            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            require(packed.size > 12)
            val iv = packed.copyOfRange(0, 12)
            val payload = packed.copyOfRange(12, packed.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(payload), StandardCharsets.UTF_8)
        }.getOrNull()
    }

    fun delete(pluginId: String) {
        prefs.edit().remove(pluginId).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance("AES", "AndroidKeyStore")
        val spec = android.security.keystore.KeyGenParameterSpec.Builder(
            alias,
            android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}

class ApiPluginExecutor(
    private val vault: PluginCredentialVault,
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 15_000
) {
    suspend fun invoke(
        definition: ApiPluginDefinition,
        actionName: String,
        argumentsJson: String,
        grantedPermissions: Set<String>,
        approvedInvocationIds: Set<String>,
        invocationId: String,
        credentialMode: String = "bearer"
    ): PluginInvocationResult = withContext(Dispatchers.IO) {
        val action = definition.actions.firstOrNull { it.name == actionName }
            ?: return@withContext PluginInvocationResult(false, "Unknown plugin action.", "unknown_action")
        if ("network.request" !in grantedPermissions) {
            return@withContext PluginInvocationResult(false, "Network permission has not been granted.", "permission_denied")
        }
        if (invocationId !in approvedInvocationIds) {
            return@withContext PluginInvocationResult(false, "This network request needs approval.", "approval_required")
        }
        if (argumentsJson.length > 32_000 || !runCatching { JSONObject(argumentsJson) }.isSuccess) {
            return@withContext PluginInvocationResult(false, "Arguments must be a JSON object under 32 KB.", "invalid_arguments")
        }
        val secret = vault.read(definition.descriptor.id)
        if (credentialMode != "none" && secret.isNullOrBlank()) {
            return@withContext PluginInvocationResult(false, "Configure this plugin's API credential first.", "credential_missing")
        }
        val url = definition.baseUrl + action.path
        var connection: HttpURLConnection? = null
        try {
            val parsed = URI(url)
            require(parsed.scheme.equals("https", true) && parsed.host == URI(definition.baseUrl).host)
            connection = parsed.toURL().openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.requestMethod = action.method
            connection.setRequestProperty("Accept", "application/json")
            if (credentialMode == "bearer" && !secret.isNullOrBlank()) {
                connection.setRequestProperty("Authorization", "Bearer $secret")
            } else if (credentialMode == "x-api-key" && !secret.isNullOrBlank()) {
                connection.setRequestProperty("X-API-Key", secret)
            } else if (credentialMode !in setOf("none", "bearer", "x-api-key")) {
                return@withContext PluginInvocationResult(false, "Unsupported credential mode.", "invalid_auth_mode")
            }
            if (action.method == "POST") {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(argumentsJson.toByteArray(StandardCharsets.UTF_8)) }
            } else {
                val args = JSONObject(argumentsJson)
                val query = args.keys().asSequence().map { key ->
                    val value = args.opt(key)
                    require(value == null || value is String || value is Number || value is Boolean) {
                        "GET query arguments must be scalar values."
                    }
                    URLEncoder.encode(key, "UTF-8") + "=" + URLEncoder.encode(value?.toString().orEmpty(), "UTF-8")
                }.joinToString("&")
                connection.disconnect()
                val getUrl = url + if (query.isEmpty()) "" else (if (url.contains("?")) "&" else "?") + query
                require(URI(getUrl).host == URI(definition.baseUrl).host)\n                PublicHttpsEndpoint.requirePublicHost(URI(getUrl).host)
                connection = URI(getUrl).toURL().openConnection() as HttpURLConnection
                connection.instanceFollowRedirects = false
                connection.connectTimeout = connectTimeoutMs
                connection.readTimeout = readTimeoutMs
                connection.requestMethod = "GET"
                connection.setRequestProperty("Accept", "application/json")
                if (credentialMode == "bearer" && !secret.isNullOrBlank()) connection.setRequestProperty("Authorization", "Bearer $secret")
                if (credentialMode == "x-api-key" && !secret.isNullOrBlank()) connection.setRequestProperty("X-API-Key", secret)
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { reader ->
                val output = StringBuilder()
                val buffer = CharArray(4_096)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (output.length + count > 64_000) throw IllegalStateException("Plugin response exceeds 64 KB.")
                    output.append(buffer, 0, count)
                }
                output.toString()
            }.orEmpty()
            if (status !in 200..299) {
                PluginInvocationResult(false, "Plugin endpoint returned HTTP $status.", "http_$status")
            } else {
                PluginInvocationResult(true, response)
            }
        } catch (error: Exception) {
            PluginInvocationResult(false, error.message?.take(300) ?: "Plugin request failed.", "request_failed")
        } finally {
            connection?.disconnect()
        }
    }
}
