package com.dz.market.core.network

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * متصفح خفي (WebView غير ظاهر) يُستعمل فقط لجمع صفحات تعتمد على JavaScript من مصادر مسموحة.
 * لا يظهر في أي شاشة، ولا يحلّ captcha ولا يتجاوز أي حماية: إن ظهر تحدٍّ يلتقطه كاشف الحجب ويُبلَّغ عنه.
 */
@Singleton
class WebViewRenderer @Inject constructor(@ApplicationContext private val ctx: Context) {

    data class Result(val status: Int, val finalUrl: String, val html: String)

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun render(url: String, waitForSelector: String? = null, timeoutMs: Long = 25_000): Result {
        require(url.startsWith("https://") || url.startsWith("http://")) { "only http(s) URLs are allowed" }
        return withContext(Dispatchers.Main) {
            val wv = WebView(ctx)
            val loaded = CompletableDeferred<Unit>()
            var status = 200
            try {
                wv.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    blockNetworkImage = true          // لا نحتاج الصور: توفير بيانات وبطارية
                    setSupportMultipleWindows(false)
                    userAgentString = userAgentString + " DZMarketIntelligence/1.0"
                }
                wv.webViewClient = object : WebViewClient() {
                    override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                        if (request?.isForMainFrame == true && errorResponse != null) status = errorResponse.statusCode
                    }
                    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                        if (request?.isForMainFrame == true && !loaded.isCompleted)
                            loaded.completeExceptionally(IOException(error?.description?.toString() ?: "load error"))
                    }
                    override fun onPageFinished(view: WebView?, url: String?) { loaded.complete(Unit) }
                }
                wv.loadUrl(url)
                withTimeout(timeoutMs) {
                    loaded.await()
                    if (waitForSelector.isNullOrBlank()) {
                        delay(1_500)                  // مهلة قصيرة ليكتمل تنفيذ JavaScript المتأخر
                    } else {
                        val check = "document.querySelector(${JSONObject.quote(waitForSelector)}) !== null"
                        while (eval(wv, check) != "true") delay(500)
                    }
                    val html = decode(eval(wv, "document.documentElement.outerHTML")).take(2_000_000)
                    Result(status, wv.url ?: url, html)
                }
            } finally {
                wv.stopLoading()
                wv.destroy()
            }
        }
    }

    private suspend fun eval(wv: WebView, js: String): String? =
        suspendCancellableCoroutine { c -> wv.evaluateJavascript(js) { c.resume(it) } }

    private fun decode(raw: String?): String =
        if (raw == null || raw == "null") ""
        else runCatching { Json.parseToJsonElement(raw).jsonPrimitive.content }.getOrDefault("")
}
