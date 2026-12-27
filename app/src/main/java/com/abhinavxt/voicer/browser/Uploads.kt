package com.abhinavxt.voicer.browser

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Files the user has picked for a page. The page's process cannot open them where they are, so it gets copies, in a
 * folder no other app can see. They go with the private session, or when the app next starts.
 */
object Uploads {
    private fun folder(context: Context) = File(context.cacheDir, "uploads")

    fun copy(context: Context, picked: Uri): Uri {
        val folder = File(folder(context), UUID.randomUUID().toString()).apply { mkdirs() }
        val copy = File(folder, safe(nameOf(context, picked)))
        val input = context.contentResolver.openInputStream(picked) ?: throw IOException("It cannot be opened")
        input.use { from -> copy.outputStream().use(from::copyTo) }
        return Uri.fromFile(copy)
    }

    fun delete(context: Context) {
        folder(context).deleteRecursively()
    }

    fun nameOf(context: Context, file: Uri): String = runCatching {
        context.contentResolver.query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: file.lastPathSegment.orEmpty().ifBlank { "file" }

    /** The name comes from another app, and must not lead out of the folder. */
    internal fun safe(name: String) =
        name.replace(Regex("""[/\\\u0000-\u001f]"""), "_").trim().trimStart('.').takeLast(120).ifBlank { "file" }
}
