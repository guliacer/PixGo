package com.pixgo.app.core.file

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri

/** Open a containing folder through the system file manager, without new storage grants. */
object AssetFileLocation {
    // Match historical storage aliases, rather than choosing a new storage destination.
    @SuppressLint("SdCardPath")
    fun directoryUri(filePath: String): Uri? {
        val uri = filePath.toUri()
        if (uri.scheme == "content") {
            if (uri.authority != "com.android.externalstorage.documents") return null
            val id = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
            val parent = id.substringBeforeLast('/', id.substringBefore(':') + ":")
            return if (DocumentsContract.isTreeUri(uri)) DocumentsContract.buildDocumentUriUsingTree(uri, parent)
                else DocumentsContract.buildDocumentUri(uri.authority!!, parent)
        }
        val path = (if (uri.scheme == "file") uri.path else filePath)?.trimEnd('/') ?: return null
        val parent = path.substringBeforeLast('/', "")
        val primary = listOf("/storage/emulated/0", "/storage/self/primary", "/sdcard")
            .firstOrNull { parent == it || parent.startsWith("$it/") }
        val documentId = if (primary != null) "primary:" + parent.removePrefix(primary).trimStart('/')
            else {
                if (!parent.startsWith("/storage/")) return null
                val relative = parent.removePrefix("/storage/")
                val volume = relative.substringBefore('/')
                if (!volume.matches(Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}"))) return null
                "$volume:" + relative.substringAfter('/', "")
            }
        return DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", documentId)
    }

    fun open(context: Context, filePath: String): Boolean {
        val directory = directoryUri(filePath) ?: return false
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(directory, DocumentsContract.Document.MIME_TYPE_DIR)
            })
            true
        } catch (_: ActivityNotFoundException) { false }
        catch (_: SecurityException) { false }
        catch (_: IllegalArgumentException) { false }
    }
}
