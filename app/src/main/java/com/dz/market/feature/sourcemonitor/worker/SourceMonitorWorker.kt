package com.dz.market.feature.sourcemonitor.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.dz.market.feature.sourcemonitor.data.*
import com.dz.market.feature.sourcemonitor.domain.*
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

@HiltWorker
class SourceMonitorWorker @AssistedInject constructor(
    @Assisted ctx: Context, @Assisted params: WorkerParameters,
    private val dao: SourceMonitorDao, private val client: OkHttpClient,
    private val renderer: com.dz.market.core.network.WebViewRenderer
) : CoroutineWorker(ctx, params) {

    private val json = Json { ignoreUnknownKeys = true }
    // User-Agent صريح يعرّف التطبيق (بدون انتحال متصفح)
    private val ua = "DZMarketIntelligence-Monitor/1.0 (contact: you@example.com)"

    override suspend fun doWork(): Result {
        val only = inputData.getString("sourceId")
        val sources = dao.enabledSources().filter { only == null || it.sourceId == only }
        for (s in sources) runCatching { check(s) }
        return Result.success()
    }

    private suspend fun check(s: MonitoredSourceEntity) {
        val now = System.currentTimeMillis()
        val origin = URI(s.url).let { "${it.scheme}://${it.host}" }
        val robots = runCatching { get("$origin/robots.txt") }.getOrNull()?.takeIf { it.first == 200 }?.second

        if (robots != null && !robotsAllows(robots, URI(s.url).path.ifBlank { "/" })) {
            save(s, now, listOf(ChangeFinding(ChangeType.ROBOTS_DISALLOWED, Severity.CRITICAL,
                "robots.txt يمنع الوصول الآلي لهذا المسار. لن يتم السحب — استخدم API رسمي أو الإدخال اليدوي.")), null)
            return
        }
        val fetched = try {
            if (s.renderJs) renderer.render(s.url, s.waitSelector).let { Triple(it.status, it.finalUrl, it.html) }
            else get(s.url).let { Triple(it.first, s.url, it.second) }
        } catch (e: Exception) {
            // الإلغاء الحقيقي للعمل يُعاد رميه؛ أما انتهاء المهلة وأخطاء الشبكة فتُسجَّل كتغيير في المصدر
            if (e is kotlin.coroutines.cancellation.CancellationException && e !is kotlinx.coroutines.TimeoutCancellationException) throw e
            save(s, now, listOf(ChangeFinding(ChangeType.HTTP_ERROR, Severity.MAJOR, "تعذّر تحميل الصفحة: ${e.javaClass.simpleName}")), null)
            return
        }
        val (status, finalUrl, body) = fetched
        val rules = dao.rules(s.sourceId).map { SelectorRule(it.name, it.css, it.attr, it.type) }
        val snap = StructureFingerprinter.build(s.sourceId, s.url, status, finalUrl, body, rules, robots, now)
        val prev = dao.lastSnapshot(s.sourceId)?.let { runCatching { json.decodeFromString<PageSnapshot>(it.json) }.getOrNull() }
        save(s, now, ChangeDetector.compare(prev, snap), snap)
    }

    private suspend fun save(s: MonitoredSourceEntity, now: Long, findings: List<ChangeFinding>, snap: PageSnapshot?) {
        snap?.let {
            dao.insertSnapshot(SnapshotEntity(sourceId = s.sourceId, takenAt = now, json = json.encodeToString(it)))
            dao.pruneSnapshots(s.sourceId)
        }
        if (findings.isNotEmpty())
            dao.insertEvents(findings.map { ChangeEventEntity(sourceId = s.sourceId, detectedAt = now, type = it.type.name, severity = it.severity.name, message = it.message) })
        val penalty = findings.sumOf { when (it.severity) { Severity.CRITICAL -> 60; Severity.MAJOR -> 30; Severity.MINOR -> 8; else -> 0 }.toInt() }
        dao.upsertSource(s.copy(lastCheckedAt = now, healthScore = (100 - penalty).coerceIn(0, 100)))
        findings.filter { it.severity >= Severity.MAJOR }.maxByOrNull { it.severity }?.let { notify(s, it) }
    }

    private fun get(url: String): Pair<Int, String> {
        val req = Request.Builder().url(url).header("User-Agent", ua).header("Accept-Language", "ar,fr;q=0.8,en;q=0.6").build()
        client.newBuilder().callTimeout(30, TimeUnit.SECONDS).build().newCall(req).execute().use { r ->
            return r.code to (r.body?.string().orEmpty().take(2_000_000))
        }
    }

    /** تحليل مبسّط لـ robots.txt للـ User-agent: * */
    private fun robotsAllows(robots: String, path: String): Boolean {
        var applies = false
        var best = "" to true // (pattern, allow) الأطول يفوز
        for (line in robots.lines().map { it.substringBefore('#').trim() }) {
            val k = line.substringBefore(':').trim().lowercase(); val v = line.substringAfter(':', "").trim()
            when (k) {
                "user-agent" -> applies = v == "*"
                "disallow" -> if (applies && v.isNotEmpty() && path.startsWith(v) && v.length >= best.first.length) best = v to false
                "allow" -> if (applies && v.isNotEmpty() && path.startsWith(v) && v.length >= best.first.length) best = v to true
            }
        }
        return best.second
    }

    private fun notify(s: MonitoredSourceEntity, f: ChangeFinding) {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O)
            nm.createNotificationChannel(NotificationChannel("source_monitor", "Source monitor", NotificationManager.IMPORTANCE_DEFAULT))
        nm.notify(s.sourceId.hashCode(), NotificationCompat.Builder(applicationContext, "source_monitor")
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("تغيّر في مصدر: ${s.name}")
            .setContentText(f.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(f.message))
            .setAutoCancel(true).build())
    }

    companion object {
        fun schedule(ctx: Context) = WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            "source_monitor", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SourceMonitorWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).build())
        fun runNow(ctx: Context, sourceId: String? = null) = WorkManager.getInstance(ctx).enqueue(
            OneTimeWorkRequestBuilder<SourceMonitorWorker>().setInputData(workDataOf("sourceId" to sourceId)).build())
    }
}
