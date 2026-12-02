package com.pocket.app.reader

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import com.pocket.local.db.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object ArticleDownloader {
    fun downloadArticleToDownloads(context: Context, urlOrTitle: String?) {
        val appCtx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.getInstance(appCtx).articleDao()
                val all = dao.getAllSync()
                val entity = all.firstOrNull {
                    it.url == urlOrTitle || it.displayTitle == urlOrTitle
                } ?: all.firstOrNull()

                if (entity == null) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(appCtx, "Article not found in local library", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val safeName = entity.displayTitle
                    .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                    .trim()
                    .ifEmpty { "zubon-poke-article" }
                    .take(60) + ".html"

                val bodyHtml = if (entity.cleanHtml.isNotBlank()) {
                    entity.cleanHtml
                } else {
                    "<p>" + entity.plainText.replace("\n", "</p><p>") + "</p>"
                }

                val fullHtml = """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <title>${entity.displayTitle}</title>
                    <style>
                    body { font-family: Georgia, serif; max-width: 720px; margin: 40px auto; padding: 0 20px; line-height: 1.65; color: #1a1a1a; }
                    h1 { font-family: system-ui, sans-serif; line-height: 1.25; }
                    .meta { color: #666; font-size: 0.9em; margin-bottom: 24px; }
                    img { max-width: 100%; height: auto; }
                    </style>
                    </head>
                    <body>
                    <h1>${entity.displayTitle}</h1>
                    <div class="meta">Source: ${entity.url}</a></div>
                    $bodyHtml
                    </body>
                    </html>
                """.trimIndent()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                        put(MediaStore.Downloads.MIME_TYPE, "text/html")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                    val uri = appCtx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        appCtx.contentResolver.openOutputStream(uri)?.use { it.write(fullHtml.toByteArray()) }
                    }
                } else {
                    val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    dir.mkdirs()
                    File(dir, safeName).writeText(fullHtml)
                }

                withContext(Dispatchers.Main) {
                    Toast.makeText(appCtx, "Saved to Downloads/$safeName", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(appCtx, "Download failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
