package com.kaisen.jarvis

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

data class WorkspaceDocument(
    val uri: Uri,
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val mimeType: String?
)

/** Safe relative paths shared by the editor and future agent tools. */
object WorkspacePath {
    fun isSafeRelativePath(value: String): Boolean {
        if (value.isBlank() || value.length > 240) return false
        if (value.startsWith("/") || value.startsWith("\\")) return false
        if (value.contains(":") || value.contains("\\")) return false
        if (value.any { it.isISOControl() }) return false
        val parts = value.split("/")
        return parts.all { it.isNotBlank() && it != "." && it != ".." }
    }
}

/**
 * Uses Android's Storage Access Framework. JARVIS can only access the folder
 * explicitly selected by the user; it does not request broad storage access.
 */
object WorkspaceStorage {
    private const val MAX_DEPTH = 8
    private const val MAX_ITEMS = 500

    /** Returns a bounded, recursive file listing with safe workspace-relative paths. */
    fun list(context: Context, treeUri: Uri): List<WorkspaceDocument> {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        val result = mutableListOf<WorkspaceDocument>()

        fun visit(directory: DocumentFile, prefix: String, depth: Int) {
            if (depth > MAX_DEPTH || result.size >= MAX_ITEMS) return
            val children = runCatching { directory.listFiles().toList() }.getOrDefault(emptyList())
            children.sortedWith(compareBy<DocumentFile> { !it.isDirectory }.thenBy { it.name?.lowercase().orEmpty() })
                .forEach { file ->
                    if (result.size >= MAX_ITEMS) return
                    val name = file.name ?: return@forEach
                    val relative = if (prefix.isEmpty()) name else "$prefix/$name"
                    if (!WorkspacePath.isSafeRelativePath(relative)) return@forEach
                    result += WorkspaceDocument(file.uri, name, relative, file.isDirectory, file.type)
                    if (file.isDirectory) visit(file, relative, depth + 1)
                }
        }

        visit(root, "", 0)
        return result
    }

    fun read(context: Context, uri: Uri): String =
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: error("Unable to read this file")

    fun write(context: Context, treeUri: Uri, relativePath: String, content: String) {
        require(WorkspacePath.isSafeRelativePath(relativePath)) { "Enter a safe relative file path" }
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: error("Selected folder is unavailable")
        val parts = relativePath.split("/")
        var parent = root
        parts.dropLast(1).forEach { segment ->
            val existing = parent.findFile(segment)
            parent = existing ?: parent.createDirectory(segment)
                ?: error("Could not create folder $segment")
            require(parent.isDirectory) { "$segment is not a folder" }
        }
        val fileName = parts.last()
        val existing = parent.findFile(fileName)
        val target = existing ?: parent.createFile("text/plain", fileName)
            ?: error("Could not create the file in the selected folder")
        require(target.isFile) { "Target is not a file" }
        context.contentResolver.openOutputStream(target.uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use {
            it.write(content)
        } ?: error("Could not save the file")
    }

    fun findFile(context: Context, treeUri: Uri, relativePath: String): DocumentFile? {
        if (!WorkspacePath.isSafeRelativePath(relativePath)) return null
        var current = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        val parts = relativePath.split("/")
        parts.forEachIndexed { index, segment ->
            current = current.findFile(segment) ?: return null
            if (index < parts.lastIndex && !current.isDirectory) return null
        }
        return current
    }
}
