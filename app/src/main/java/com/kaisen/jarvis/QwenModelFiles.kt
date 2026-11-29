package com.kaisen.jarvis

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Downloads and checksum-verifies the Qwen3 model and tokenizer once. */
class QwenModelFiles(context: Context) {
    private val directory = File(context.filesDir, "qwen3_0_6b").apply { mkdirs() }
    val modelFile = File(directory, "model_q4f16.onnx")
    val tokenizerFile = File(directory, "tokenizer.json")
    private val verifiedMarker = File(directory, ".verified")

    fun isReady() = verifiedMarker.isFile &&
        verifiedMarker.readText().trim() == "qwen3-0.6b-q4f16-v1" &&
        modelFile.isFile && modelFile.length() > 500_000_000L &&
        tokenizerFile.isFile && tokenizerFile.length() > 5_000_000L

    suspend fun download(onProgress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val required =
            (if (modelFile.isFile && modelFile.length() > 500_000_000L) 0L else 620L * 1024L * 1024L) +
            (if (tokenizerFile.isFile && tokenizerFile.length() > 5_000_000L) 0L else 15L * 1024L * 1024L) +
            40L * 1024L * 1024L
        require(StatFs(directory.absolutePath).availableBytes >= required) {
            "Not enough free storage. Please free about ${required / (1024L * 1024L)} MB and try again."
        }
        downloadVerified(
            "https://huggingface.co/onnx-community/Qwen3-0.6B-ONNX/resolve/main/onnx/model_q4f16.onnx",
            modelFile,
            "9e33a5911974174761d0dfdcc0bec975d9c45af0eae5e9eb647b8ba9442a8f91"
        ) { onProgress(it * 90 / 100) }
        downloadVerified(
            "https://huggingface.co/onnx-community/Qwen3-0.6B-ONNX/resolve/main/tokenizer.json",
            tokenizerFile,
            "e7a95fce95bf5b0946d0ddb3f9d7caa030b7e850bbe92b0edb26bcf563e9f3d5"
        ) { onProgress(90 + it / 10) }
        val markerTemp = File(directory, ".verified.part")
        markerTemp.writeText("qwen3-0.6b-q4f16-v1")
        if (!markerTemp.renameTo(verifiedMarker)) {
            markerTemp.delete()
            verifiedMarker.writeText("qwen3-0.6b-q4f16-v1")
        }
        require(verifiedMarker.isFile) { "Could not save model verification status." }
        onProgress(100)
    }

    private fun downloadVerified(url: String, target: File, expectedHash: String, progress: (Int) -> Unit) {
        if (target.isFile && target.length() > 5_000_000L) {
            if (sha256(target).equals(expectedHash, true)) { progress(100); return }
            target.delete()
        }
        val partial = File(target.parentFile, target.name + ".part")
        partial.delete()
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 300_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "JARVIS-Android")
        }
        try {
            require(connection.responseCode in 200..299) { "Model download failed (HTTP ${connection.responseCode})." }
            val total = connection.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            var copied = 0L
            connection.inputStream.use { input ->
                FileOutputStream(partial).use { output ->
                    val buffer = ByteArray(1024 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        copied += count
                        if (total > 0L) progress((copied * 100L / total).toInt().coerceIn(0, 100))
                    }
                    output.fd.sync()
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            require(actual.equals(expectedHash, true)) { "Downloaded file checksum did not match. Please retry." }
            require(partial.renameTo(target)) { "Could not save the downloaded model file." }
        } finally {
            connection.disconnect()
            if (partial.exists()) partial.delete()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
