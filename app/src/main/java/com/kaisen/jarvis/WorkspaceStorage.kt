package com.kaisen.jarvis

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

data class WorkspaceDocument(
    val uri: Uri,
    val name: String,
    val isDirectory: Boolean,
    val mimeType: String?
)

/**
 * Uses Android's Storage Access Framework. JARVIS can only access the folder
 * explicitly selected by the user; it does not request broad storage access.
 */
object WorkspaceStorage {
    fun list(context: Context, treeUri: Uri): List<WorkspaceDocument> {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        return root.listFiles()
            .sortedWith(compareBy<DocumentFile> { !it.isDirectory }.thenBy { it.name?.lowercase().orEmpty() })
            .mapNotNull { file ->
                val uri = file.uri
                WorkspaceDocument(uri, file.name ?: return@mapNotNull null, file.isDirectory, file.type)
            }
    }

    fun read(context: Context, uri: Uri): String =
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: error("Unable to read this file")

    fun write(context: Context, treeUri: Uri, fileName: String, content: String) {
        require(fileName.isNotBlank() && fileName.length <= 120) { "Enter a valid file name (max 120 characters)" }
        require(!fileName.contains('/') && !fileName.contains('\\')) { "File name cannot contain path separators" }
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: error("Selected folder is unavailable")
        val existing = root.findFile(fileName)
        val target = existing ?: root.createFile("text/plain", fileName)
            ?: error("Could not create the file in the selected folder")
        context.contentResolver.openOutputStream(target.uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use {
            it.write(content)
        } ?: error("Could not save the file")
    }
}
