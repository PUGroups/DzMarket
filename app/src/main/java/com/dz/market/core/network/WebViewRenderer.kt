package com.dz.market.core.network

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.webkit.*
import androidx.annotation.RequiresApi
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
        val (status, finalUrl, raw) = withContext(Dispatchers.Main) {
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
                    /** أندرويد أغلق عملية المتصفح (نقص ذاكرة مثلاً). دون true هنا يُغلق التطبيق كله معها؛ وبعد التحميل تنهي المهلة الانتظار. */
                    @RequiresApi(26)
                    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                        loaded.completeExceptionally(IOException("web view process ended"))
                        return true
                    }
                    override fun onPageFinished(view: WebView?, url: String?) { loaded.complete(Unit) }
                }
                // مقاس شاشة هاتف: بعض المواقع لا ترسم القوائم في نافذة مساحتها صفر
                wv.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY))
                wv.layout(0, 0, 1080, 2400)
                wv.loadUrl(url)
                withTimeout(timeoutMs) {
                    loaded.await()
                    if (waitForSelector.isNullOrBlank()) {
                        settle(wv)
                    } else {
                        val check = "document.querySelector(${JSONObject.quote(waitForSelector)}) !== null"
                        while (eval(wv, check) != "true") delay(500)
                    }
                    // الصور المؤجلة يظهر رابطها عند بلوغها: نمرّ على الصفحة كما يفعل القارئ
                    for (step in 1..12) {
                        if (eval(wv, "(window.scrollTo(0, ${step * 700}), window.innerHeight + window.scrollY >= document.documentElement.scrollHeight - 5)") == "true") break
                        delay(200)
                    }
                    val page = eval(wv, "document.documentElement.outerHTML")
                    Triple(status, wv.url ?: url, page)
                }
            } finally {
                runCatching { wv.stopLoading() }
                wv.destroy()
            }
        }
        // فك صفحة كبيرة خارج خيط الواجهة حتى لا يتقطع التطبيق
        return withContext(Dispatchers.Default) { Result(status, finalUrl, decode(raw).take(2_000_000)) }
    }

    /** ينتظر حتى يثبت طول النص مرتين متتاليتين (12 ثانية كحد أقصى): الكتالوج قد يصل بعد تحميل الصفحة بثوانٍ. */
    private suspend fun settle(wv: WebView) {
        var last = -1; var same = 0
        repeat(12) {
            delay(1_000)
            val n = eval(wv, "document.body ? document.body.innerText.length : 0")?.toIntOrNull() ?: 0
            same = if (n == last && n > 0) same + 1 else 0
            last = n
            if (same >= 2 && it >= 3) return
        }
    }

    private suspend fun eval(wv: WebView, js: String): String? =
        suspendCancellableCoroutine { c -> wv.evaluateJavascript(js) { c.resume(it) } }

    private fun decode(raw: String?): String =
        if (raw == null || raw == "null") ""
        else runCatching { Json.parseToJsonElement(raw).jsonPrimitive.content }.getOrDefault("")
}
