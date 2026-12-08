package com.jiitsphere.app.materials

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.jiitsphere.app.core.ApiError
import com.jiitsphere.app.core.ApiClient
import com.jiitsphere.app.core.Material
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException

sealed interface Opened {
    data class Pdf(val file: File, val title: String) : Opened
    data object External : Opened
}

object MaterialOpener {
    private fun extensionOf(item: Material): String {
        val fromUrl = item.fileUrl?.substringBefore('?')?.substringAfterLast('.', "").orEmpty().lowercase()
        return fromUrl.takeIf { it.length in 2..5 } ?: item.fileType.ifEmpty { "bin" }
    }

    suspend fun fetch(context: Context, item: Material): File {
        val url = item.fileUrl ?: throw ApiError.Server("This material has no file.")
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val dest = File(dir, "${item.id}.${extensionOf(item)}")
        if (dest.exists() && dest.length() > 0) return dest
        return withContext(Dispatchers.IO) {
            try {
                ApiClient.defaultHttp.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                    if (!resp.isSuccessful) throw ApiError.Server("The file could not be downloaded.")
                    val tmp = File(dir, "${dest.name}.part")
                    resp.body!!.byteStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
                    tmp.renameTo(dest)
                }
                dest
            } catch (e: IOException) {
                throw ApiError.Offline
            }
        }
    }

    fun open(context: Context, item: Material, file: File): Opened {
        if (file.extension.equals("pdf", true)) return Opened.Pdf(file, item.title)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(view)
        } catch (e: ActivityNotFoundException) {
            val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(send, null))
        }
        return Opened.External
    }
}
