package com.dz.market

import android.app.LocaleManager
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.LocaleList
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.dz.market.core.datastore.SecretName
import com.dz.market.core.datastore.SecretStore
import com.dz.market.core.navigation.Dest
import com.dz.market.domain.util.MoneyFormat
import com.dz.market.domain.report.*
import com.dz.market.feature.reports.PdfWriter
import com.dz.market.feature.sourcemonitor.domain.Finding
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runners.MethodSorters
import java.io.File

/**
 * يعمل على جهاز أو محاكي حقيقي (‏.github/workflows/device-test.yml): كل الشاشات بالعربية، Keystore، PDF، والمواقع الحية.
 * البيانات المضافة هنا للتجربة وتبقى على المحاكي فقط. النتائج في سجل النظام بالوسم DZTEST والصور في files/shots.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DeviceTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val shots = File(ctx.filesDir, "shots").apply { mkdirs() }

    private fun save(name: String, b: Bitmap) = File(shots, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    // NO_LOCALIZED_COLLATORS: دونه يكتب هذا الاتصال لغته في القاعدة فيقفلها على التطبيق (SQLITE_BUSY)
    private fun <T> db(block: (SQLiteDatabase) -> T): T =
        SQLiteDatabase.openDatabase(ctx.getDatabasePath("dz_market.db").path, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING).use(block)
    private fun SQLiteDatabase.rows(sql: String): List<List<String?>> = rawQuery(sql, null).use { c -> buildList { while (c.moveToNext()) add((0 until c.columnCount).map { c.getString(it) }) } }

    @Test fun t1_keystoreRoundTrip() = runBlocking {
        val s = SecretStore(ctx)
        s.put(SecretName.ENVATO_TOKEN, "سر-123"); assertEquals("سر-123", s.get(SecretName.ENVATO_TOKEN))
        assertTrue(SecretName.ENVATO_TOKEN in s.present.first())
        s.put(SecretName.ENVATO_TOKEN, ""); assertNull(s.get(SecretName.ENVATO_TOKEN))
    }

    @Test fun t2_arabicPdf() {
        val f = File(ctx.filesDir, "t.pdf")
        val t = ReportTable("المنتجات", listOf("الاسم", "الفئة", "سعر البيع", "العملة", "الهامش %", "مصدر البيانات", "رابط المصدر"),
            (1..45).map { listOf(text(if (it % 2 == 0) "هاتف Samsung Galaxy A15 ذاكرة 128" else "Brosse chauffante LIZZE"), text("الهواتف الذكية"), money(4_500_000L + it), text("DZD"), num(12.5), text("إدخال يدوي"), text("https://example.dz/p/$it")) })
        f.outputStream().use { PdfWriter.write("DZ Market Intelligence — 2026-12-24", listOf(t, t.copy(title = "سجل الأسعار", rows = t.rows.take(3))), it, rtl = true) }
        PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)).use { r ->
            assertTrue(r.pageCount >= 2)
            r.openPage(0).use { p ->
                val b = Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
                p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); save("00_pdf", b)
            }
        }
    }

    /** المواقع المفعّلة تُفحص عند أول تشغيل. نسجّل ما استُخرج فعلاً ولا نفشل إن كان موقع خارجي معطلاً. */
    @Test fun t3_liveSources() {
        val end = System.currentTimeMillis() + 14 * 60_000
        while (System.currentTimeMillis() < end && runCatching { db { it.rows("SELECT 1 FROM monitored_sources WHERE enabled=1 AND lastCheckedAt IS NULL").isEmpty() && it.rows("SELECT 1 FROM monitored_sources").isNotEmpty() } }.getOrDefault(false).not()) Thread.sleep(3_000)
        db { d ->
            fun dump(tag: String, sql: String) = d.rows(sql).forEach { Log.i("DZTEST", "$tag | " + it.joinToString(" | ")) }
            dump("SOURCE", "SELECT sourceId, healthScore, lastCheckedAt IS NOT NULL FROM monitored_sources WHERE enabled=1")
            dump("OBS", "SELECT sourceId, total, trusted, sampled, confirmed, verdict, heading, distribution FROM source_observations")
            dump("EVENT", "SELECT sourceId, type, severity, message FROM source_change_events")
            dump("LISTING", "SELECT sourceId, priceMinor, currency, quality, title, url FROM (SELECT *, row_number() OVER (PARTITION BY sourceId ORDER BY id) n FROM discovered_listings) WHERE n<=3 OR length(title)<14")
            dump("RATES", "SELECT currency, type, dzdPerUnitE4 FROM exchange_rates ORDER BY id")
            dump("IMAGES", "SELECT sourceId, count(*), count(imageUrl) FROM discovered_listings GROUP BY sourceId")
            // هل تُفتح الصور فعلاً؟ صورتان من كل مصدر
            d.rows("SELECT sourceId, imageUrl FROM (SELECT *, row_number() OVER (PARTITION BY sourceId ORDER BY id) n FROM discovered_listings WHERE imageUrl IS NOT NULL) WHERE n<=2").forEach { (s, u) ->
                val r = runCatching { (java.net.URL(u).openConnection() as java.net.HttpURLConnection).run { connectTimeout = 15_000; readTimeout = 15_000; setRequestProperty("User-Agent", com.dz.market.feature.sourcemonitor.data.SourceFetcher.USER_AGENT); val b = inputStream.use { android.graphics.BitmapFactory.decodeStream(it) }; "$responseCode $contentType ${b?.width}x${b?.height}" } }.getOrElse { it.toString() }
                Log.i("DZTEST", "IMAGE | $s | $r | $u")
            }
            dump("SNAP", "SELECT sourceId, length(json), substr(json,1,220) FROM source_snapshots")
        }
        assertTrue("no source was checked", db { it.rows("SELECT 1 FROM monitored_sources WHERE lastCheckedAt IS NOT NULL").isNotEmpty() })
    }

    @Test fun t4_everyScreenInArabic() { seed(); tour(0, "ar-DZ", dark = false) }
    @Test fun t5_everyScreenDark() = tour(40, "ar-DZ", dark = true)
    @Test fun t6_everyScreenInFrench() = tour(70, "fr-DZ", dark = false)

    private fun tour(base: Int, tag: String, dark: Boolean) {
        ctx.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
        inst.uiAutomation.executeShellCommand("cmd uimode night " + if (dark) "yes" else "no").close()
        Thread.sleep(2_000)
        val ar = ctx.createConfigurationContext(android.content.res.Configuration(ctx.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(tag)) })
        ActivityScenario.launch<MainActivity>(Intent(ctx, MainActivity::class.java)).use {
            Dest.entries.forEachIndexed { i, d ->
                rule.onNodeWithContentDescription(ar.getString(R.string.nav_menu)).performClick(); rule.waitForIdle()
                rule.onAllNodesWithText(ar.getString(d.title)).onLast().performScrollTo()
                if (i == 0) shot(base + 1, "drawer")
                rule.onAllNodesWithText(ar.getString(d.title)).onLast().performClick(); rule.waitForIdle()
                when (d) { // نفتح ما لا يظهر إلا بعد اختيار منتج
                    Dest.Competition -> pick(ar.getString(R.string.ph_product) + ": …", "Samsung Galaxy A15 128")
                    Dest.Comparison -> { rule.onAllNodesWithText("Samsung Galaxy A15 128").onFirst().performClick(); rule.onAllNodesWithText("Redmi 13C").onFirst().performClick() }
                    Dest.Calculator -> pick(ar.getString(R.string.calc_from_product) + ": …", "Samsung Galaxy A15 128")
                    Dest.Watchlists -> rule.waitUntil(15_000) { rule.onAllNodesWithText("هواتف").fetchSemanticsNodes().isNotEmpty() }
                    Dest.Notifications -> rule.waitUntil(15_000) { rule.onAllNodesWithText("UnknownHostException", substring = true).fetchSemanticsNodes().isNotEmpty() || rule.onAllNodesWithText("Samsung", substring = true).fetchSemanticsNodes().isNotEmpty() }
                    else -> {}
                }
                if (d == Dest.Discovery) Thread.sleep(5_000)
                shot(base + i + 2, d.route); unlabeled(d.route)
                if (d == Dest.Dashboard && base == 0) {
                    rule.onNodeWithText(ar.getString(R.string.rates_update)).performClick()
                    rule.waitUntil(60_000) { rule.onAllNodesWithText(ar.getString(R.string.rates_update)).fetchSemanticsNodes().isNotEmpty() }; Thread.sleep(500); shot(base + 29, "rates_auto")
                    // أسعار السكوار والبنك: تُكتب من الواجهة وتصل إلى القاعدة
                    rule.onNodeWithText(ar.getString(R.string.rates_edit)).performClick(); rule.waitForIdle()
                    listOf("278", "150", "254", "140,2").forEachIndexed { n, v -> rule.onAllNodes(hasSetTextAction())[n].performScrollTo().performTextReplacement(v) }
                    shot(base + 27, "edit_rates"); unlabeled("edit_rates")
                    rule.onNodeWithText(ar.getString(R.string.save)).performClick(); rule.waitForIdle(); shot(base + 28, "rates")
                    assertEquals(listOf("EUR:OFFICIAL:1500000", "EUR:PARALLEL:2780000", "USD:OFFICIAL:1402000", "USD:PARALLEL:2540000"), db { it.rows("SELECT currency||':'||type||':'||dzdPerUnitE4 FROM exchange_rates WHERE id IN (SELECT max(id) FROM exchange_rates GROUP BY currency, type) ORDER BY 1").map { r -> r[0] } })
                }
                if (d == Dest.Calculator) { rule.onNodeWithText(ar.getString(R.string.calc_save)).performScrollTo(); shot(base + 20, "calculator_result") }
                if (d == Dest.Suppliers) { rule.onAllNodesWithText(ar.getString(R.string.sup_compare)).onFirst().performClick(); shot(base + 21, "offers") }
                if (d == Dest.Discovery) {
                    rule.onNode(hasSetTextAction()).performTextReplacement("Smartphone Infinix"); rule.waitForIdle(); Thread.sleep(1_500); shot(base + 24, "reference"); rule.onNode(hasSetTextAction()).performTextReplacement("")
                    rule.onNodeWithText(ar.getString(R.string.disc_tab_sources)).performClick(); shot(base + 22, "sites") }
                if (d == Dest.SourceMonitor) {
                    rule.onAllNodesWithText(ar.getString(R.string.edit)).onFirst().performClick()
                    rule.waitUntil(10_000) { rule.onAllNodesWithText(ar.getString(R.string.src_advanced), substring = true).fetchSemanticsNodes().isNotEmpty() }
                    rule.onNodeWithText(ar.getString(R.string.src_advanced), substring = true).performClick(); shot(base + 25, "edit_source"); unlabeled("edit_source")
                    if (base == 0) {
                        rule.onNodeWithText(ar.getString(R.string.src_try)).performScrollTo().performClick()
                        rule.waitUntil(90_000) { rule.onAllNodesWithText(ar.getString(R.string.src_try)).fetchSemanticsNodes().isNotEmpty() }
                        Thread.sleep(4_000); rule.onAllNodes(hasScrollAction()).onLast().performTouchInput { swipeUp(); swipeUp() }; shot(base + 26, "try_source")
                    }
                    rule.onNodeWithText(ar.getString(R.string.cancel)).performClick(); rule.waitForIdle()
                }
                if (d == Dest.SourceMonitor && db { it.rows("SELECT 1 FROM source_change_events").isNotEmpty() }) { rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText(ar.getString(R.string.sm_ack))); shot(base + 23, "log") }
            }
        }
    }

    /** زر بلا اسم لا يستطيع قارئ الشاشة نطقه. */
    private fun unlabeled(screen: String) {
        val bad = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { n ->
            val c = n.config
            c.getOrNull(SemanticsProperties.Text).isNullOrEmpty() && c.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty() && c.getOrNull(SemanticsProperties.EditableText) == null
        }
        bad.forEach { Log.i("DZTEST", "A11Y | $screen | no label | ${it.boundsInRoot}") }
        assertTrue("$screen: ${bad.size} controls without a label", bad.isEmpty())
    }

    private fun pick(button: String, option: String) {
        rule.onNodeWithText(button).performClick(); rule.waitForIdle(); rule.onAllNodesWithText(option).onLast().performClick(); rule.waitForIdle()
    }
    private fun shot(n: Int, name: String) { rule.waitForIdle(); Thread.sleep(900); save(String.format(java.util.Locale.US, "%02d_%s", n, name), inst.uiAutomation.takeScreenshot()) }

    private fun seed() = db { d ->
        val now = System.currentTimeMillis(); val day = 86_400_000L
        fun product(id: String, name: String, price: Long, cost: Long) = d.execSQL("INSERT OR REPLACE INTO products (id,kind,name,categoryKey,currency,sellingPriceMinor,supplierPriceMinor,shippingMinor,availability,dataOrigin,createdAt,archived) VALUES (?,'PHYSICAL',?,'smartphones','DZD',?,?,60000,'IN_STOCK','MANUAL',?,0)", arrayOf<Any>(id, name, price, cost, now))
        product("p1", "Samsung Galaxy A15 128", 4_500_000, 3_800_000); product("p2", "Redmi 13C", 2_900_000, 2_500_000)
        listOf(4_800_000L, 4_700_000, 4_750_000, 4_600_000, 4_500_000).forEachIndexed { i, p -> d.execSQL("INSERT INTO price_history (productId,priceMinor,currency,recordedAt,availability,verification) VALUES ('p1',?,'DZD',?,'UNKNOWN','MANUAL')", arrayOf<Any>(p, now - (25 - i * 5) * day)) }
        d.execSQL("INSERT OR REPLACE INTO suppliers (id,name,phone,createdAt) VALUES ('s1','مورد العلمة','0550000000',1),('s2','Grossiste Alger',NULL,2)")
        d.execSQL("INSERT INTO supplier_offers (productId,supplierId,priceMinor,currency,shippingMinor,minQuantity,recordedAt) VALUES ('p1','s1',3800000,'DZD',50000,5,1),('p1','s2',3790000,'DZD',90000,1,1)")
        d.execSQL("INSERT INTO listings (productId,title,priceMinor,currency,seller,observedAt) VALUES ('p1','Samsung Galaxy A15 128 neuf',4400000,'DZD','Ali',$now),('p1','A15 128 Go',4700000,'DZD','Omar',$now)")
        d.execSQL("INSERT INTO watchlists (id,name,createdAt) VALUES (1,'هواتف',1)"); d.execSQL("INSERT INTO watchlist_items VALUES (1,'p1',4300000,1)")
        d.execSQL("INSERT INTO notifications (type,title,body,createdAt,read) VALUES ('PRICE_DOWN',?,?,$now,0)", arrayOf<Any>(Finding.ALERT_DOWN.text(), Finding.ALERT_PRICE_BODY.text("Samsung Galaxy A15 128", MoneyFormat.format(4_600_000), MoneyFormat.format(4_500_000))))
    }
}
