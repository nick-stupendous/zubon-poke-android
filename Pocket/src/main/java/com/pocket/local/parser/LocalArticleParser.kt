package com.pocket.local.parser

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import com.pocket.app.App
import com.pocket.local.db.ArticleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import net.dankito.readability4j.Readability4J
import org.jsoup.Jsoup
import java.io.File
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.resume

class LocalArticleParser {

    private val webOnlyDomains = listOf(
        "youtube.com", "youtu.be", "x.com", "twitter.com",
        "facebook.com", "instagram.com", "tiktok.com", "vimeo.com"
    )

    private val directMediaExtensions = listOf(
        ".pdf", ".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg", ".mp4", ".mp3"
    )

    suspend fun fetchAndParse(url: String, folder: String = "Uncategorized"): Result<ArticleEntity> =
        withContext(Dispatchers.IO) {
            try {
                val cleanUrl = url.trim()
                val uri = URI(cleanUrl)
                val host = uri.host?.lowercase() ?: return@withContext Result.failure(IllegalArgumentException("Invalid URL"))
                val pathLower = uri.path?.lowercase() ?: ""

                // 1. Direct PDFs & Media files
                if (directMediaExtensions.any { pathLower.endsWith(it) }) {
                    val fileName = uri.path?.substringAfterLast('/')?.ifBlank { cleanUrl } ?: cleanUrl
                    val embedHtml = when {
                        pathLower.endsWith(".pdf") ->
                            "<p><strong>PDF Document:</strong> $fileName</p><p><a href=\"$cleanUrl\">Open PDF in Web View</a></p>"
                        listOf(".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg").any { pathLower.endsWith(it) } -> {
                            val localImg = downloadImageToLocal(cleanUrl) ?: cleanUrl
                            "<img src=\"$localImg\" style=\"max-width:100%;height:auto;\" /><p><a href=\"$cleanUrl\">Open original image</a></p>"
                        }
                        else ->
                            "<p><strong>Media Link:</strong> $fileName</p><p><a href=\"$cleanUrl\">Open media in Web View</a></p>"
                    }
                    return@withContext Result.success(
                        ArticleEntity(
                            url = cleanUrl,
                            originalTitle = fileName,
                            cleanHtml = embedHtml,
                            plainText = fileName,
                            excerpt = "Saved media ($host)",
                            folderPath = folder
                        )
                    )
                }

                // 2. Social Media & Video platforms
                if (webOnlyDomains.any { host == it || host.endsWith(".$it") }) {
                    val pageTitle = try {
                        Jsoup.connect(cleanUrl)
                            .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                            .timeout(8_000)
                            .get()
                            .title()
                            .takeIf { it.isNotBlank() } ?: "$host link"
                    } catch (_: Exception) {
                        "$host link"
                    }

                    val webNoticeHtml = """
                        <p><strong>Saved from $host</strong></p>
                        <p>Social posts and videos open best in Web View.</p>
                        <p><a href="$cleanUrl">Switch to Web View</a></p>
                    """.trimIndent()

                    return@withContext Result.success(
                        ArticleEntity(
                            url = cleanUrl,
                            originalTitle = pageTitle,
                            cleanHtml = webNoticeHtml,
                            plainText = pageTitle,
                            excerpt = cleanUrl,
                            folderPath = folder
                        )
                    )
                }

                // 3. Open Web Articles, Blogs & Dynamic /reader/*/* Pages
                var rawHtml = ""
                var fallbackDocTitle = ""
                try {
                    val doc = Jsoup.connect(cleanUrl)
                        .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                        .timeout(15_000)
                        .ignoreHttpErrors(true)
                        .followRedirects(true)
                        .get()
                    rawHtml = doc.html()
                    fallbackDocTitle = doc.title()
                } catch (_: Exception) {
                }

                var readability = if (rawHtml.isNotBlank()) Readability4J(cleanUrl, rawHtml).parse() else null
                var extractedText = readability?.textContent?.trim().orEmpty()

                // If JS-rendered SPA or /reader/ route returned sparse content, render live DOM via headless WebView
                if (extractedText.length < 250 || pathLower.contains("/reader/")) {
                    val renderedHtml = renderDomWithWebView(cleanUrl)
                    if (!renderedHtml.isNullOrBlank()) {
                        val jsReadability = Readability4J(cleanUrl, renderedHtml).parse()
                        val jsText = jsReadability.textContent?.trim().orEmpty()
                        if (jsText.length > extractedText.length) {
                            readability = jsReadability
                            extractedText = jsText
                            rawHtml = renderedHtml
                        }
                    }
                }

                val parsedDoc = if (rawHtml.isNotBlank()) Jsoup.parse(rawHtml, cleanUrl) else null
                val title = readability?.title?.takeIf { it.isNotBlank() }
                    ?: fallbackDocTitle.takeIf { it.isNotBlank() }
                    ?: parsedDoc?.title()?.takeIf { it.isNotBlank() }
                    ?: cleanUrl

                val rawCleanHtml = readability?.content?.takeIf { it.isNotBlank() } ?: """
                    <p>Full article text could not be extracted (the site may require a login or subscription).</p>
                    <p><a href="$cleanUrl">Switch to Web View to read on site</a></p>
                """.trimIndent()

                // Cache embedded images locally so offline reading works with zero network
                val offlineHtml = cacheImagesInHtml(rawCleanHtml, cleanUrl)
                val plainText = extractedText.ifBlank {
                    parsedDoc?.body()?.text().orEmpty().ifBlank { title }
                }

                Result.success(
                    ArticleEntity(
                        url = cleanUrl,
                        originalTitle = title,
                        cleanHtml = offlineHtml,
                        plainText = plainText,
                        excerpt = readability?.excerpt ?: plainText.take(180),
                        folderPath = folder
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun renderDomWithWebView(targetUrl: String): String? =
        withTimeoutOrNull(14_000L) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    val ctx = App.getApp() ?: run {
                        if (cont.isActive) cont.resume(null)
                        return@suspendCancellableCoroutine
                    }
                    val webView = WebView(ctx)
                    val handler = Handler(Looper.getMainLooper())
                    var finished = false

                    fun complete(html: String?) {
                        if (finished) return
                        finished = true
                        try {
                            webView.stopLoading()
                            webView.destroy()
                        } catch (_: Throwable) {}
                        if (cont.isActive) cont.resume(html)
                    }

                    webView.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadsImagesAutomatically = false
                        blockNetworkImage = true
                        userAgentString = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"
                    }

                    webView.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            // Give SPA / reader JS 1.4s to hydrate chapter DOM after page load
                            handler.postDelayed({
                                if (finished) return@postDelayed
                                webView.evaluateJavascript(
                                    "(function(){return document.documentElement.outerHTML;})();"
                                ) { result ->
                                    val unescaped = result
                                        ?.removeSurrounding("\"")
                                        ?.replace("\\u003C", "<")
                                        ?.replace("\\u003E", ">")
                                        ?.replace("\\\"", "\"")
                                        ?.replace("\\n", "\n")
                                        ?.replace("\\\\", "\\")
complete(unescaped)
}
}, 1_400L)
}
}
cont.invokeOnCancellation {
handler.post { complete(null) }
}
webView.loadUrl(targetUrl)
}
}
}
private fun cacheImagesInHtml(html: String, baseUrl: String): String {
return try {
val doc = Jsoup.parseBodyFragment(html, baseUrl)
for (img in doc.select("img[src]")) {
val absSrc = img.absUrl("src").ifBlank { img.attr("src") }
if (absSrc.startsWith("http://") || absSrc.startsWith("https://")) {
val localUri = downloadImageToLocal(absSrc)
if (localUri != null) {
img.attr("src", localUri)
}
}
}
doc.body().html()
} catch (_: Throwable) {
html
}
}
private fun downloadImageToLocal(imageUrl: String): String? {
return try {
val ctx = App.getApp() ?: return null
val dir = File(ctx.filesDir, "offline_images").apply { mkdirs() }
val hash = MessageDigest.getInstance("SHA-256")
.digest(imageUrl.toByteArray())
.joinToString("") { "%02x".format(it) }
.take(24)
val ext = imageUrl.substringBefore('?').substringAfterLast('.', "img").take(5)
val outFile = File(dir, "$hash.$ext")
if (!outFile.exists() || outFile.length() == 0L) {
val conn = URL(imageUrl).openConnection().apply {
connectTimeout = 6_000
readTimeout = 6_000
setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
}
conn.getInputStream().use { input ->
outFile.outputStream().use { output -> input.copyTo(output) }
}
}
if (outFile.exists() && outFile.length() > 0L) outFile.toURI().toString() else null
} catch (_: Throwable) {
null
}
}
fun parsePocketExportHtml(htmlFile: File): List<ArticleEntity> {
val doc = Jsoup.parse(htmlFile, "UTF-8")
return doc.select("a").mapNotNull { link ->
val href = link.attr("href").takeIf { it.isNotBlank() } ?: return@mapNotNull null
val title = link.text().ifBlank { href }
val tags = link.attr("tags")
val timeAdded = link.attr("time_added").toLongOrNull()?.times(1000L) ?: System.currentTimeMillis()
ArticleEntity(
url = href,
originalTitle = title,
cleanHtml = "",
plainText = title,
tags = tags,
savedAt = timeAdded
)
}
}
}
