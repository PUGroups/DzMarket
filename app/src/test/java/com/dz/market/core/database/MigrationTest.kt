package com.dz.market.core.database

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dz.market.core.database.entity.*
import com.dz.market.domain.model.*
import com.dz.market.feature.sourcemonitor.data.ChangeEventEntity
import com.dz.market.data.repository.DiscoveryRepository
import com.dz.market.data.seed.MarketplaceSeeder
import com.dz.market.domain.extraction.ExtractedListing
import com.dz.market.domain.quality.ListingQuality
import com.dz.market.feature.sourcemonitor.data.MonitoredSourceEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** قاعدة بيانات SQLite حقيقية: Room يتحقق من المخطط كاملاً بعد الترقية ويرمي خطأ إن اختلف. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class MigrationTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val name = "migration-test.db"
    private fun open() = Room.databaseBuilder(ctx, DzDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()

    @After fun clean() { ctx.deleteDatabase(name) }

    /** ينشئ قاعدة قديمة من المخطط المُصدَّر للنسخة 2 نفسه، ثم يزيل ما لم يكن موجوداً في النسخة 1 عند الحاجة. */
    private fun createOld(version: Int, beforeDiscovery: Boolean = false) {
        val schema = JSONObject(File("schemas/com.dz.market.core.database.DzDatabase/2.json").readText()).getJSONObject("database")
        val file = ctx.getDatabasePath(name).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { s ->
            val entities = schema.getJSONArray("entities")
            for (n in 0 until entities.length()) {
                val e = entities.getJSONObject(n); val table = e.getString("tableName")
                if (version == 1 && (table in setOf("exchange_rates", "profit_calculations") || (beforeDiscovery && table.startsWith("discovered_")))) continue
                var sql = e.getString("createSql").replace("\${TABLE_NAME}", table)
                if (beforeDiscovery) sql = sql.replace("`policy` TEXT NOT NULL, ", "").replace(", `marketplaceId` TEXT, PRIMARY KEY(`sourceId`)", ", PRIMARY KEY(`sourceId`)")
                s.execSQL(sql)
                val idx = e.optJSONArray("indices") ?: continue
                for (k in 0 until idx.length()) s.execSQL(idx.getJSONObject(k).getString("createSql").replace("\${TABLE_NAME}", table))
            }
            s.execSQL("INSERT INTO products (id, kind, name, categoryKey, currency, availability, dataOrigin, createdAt, archived) VALUES ('p1','PHYSICAL','A15','smartphones','DZD','UNKNOWN','MANUAL',1,0)")
            s.execSQL("INSERT INTO price_history (productId, priceMinor, currency, recordedAt, availability, verification) VALUES ('p1',4500000,'DZD',1,'UNKNOWN','MANUAL')")
            s.execSQL("INSERT INTO monitored_sources (sourceId, name, url, intervalHours, enabled, healthScore, renderJs) VALUES ('s1','S','https://x.dz/',12,1,100,0)")
            s.version = version
        }
    }

    private suspend fun checkDataKept() {
        val db = open()
        assertEquals("A15", db.productDao().getById("p1")?.name)
        assertEquals(1, db.priceHistoryDao().observeBetween("p1", "DZD", 0, 10).first().size)
        db.exchangeRateDao().insert(ExchangeRateEntity(currency = AppCurrency.EUR, type = RateType.OFFICIAL, dzdPerUnitE4 = 1_500_000))
        assertEquals(1, db.exchangeRateDao().observeCurrent().first().size)
        db.close()
    }

    @Test fun fromLatestV1() = runTest { createOld(1); checkDataKept() }

    @Test fun fromPublishedV1() = runTest {
        createOld(1, beforeDiscovery = true); checkDataKept()
        val db = open()
        assertEquals(listOf("s1"), db.sourceMonitorDao().enabledSources().map { it.sourceId })
        db.close()
    }

    @Test fun fromV2() = runTest { createOld(2); checkDataKept() }

    private fun item(price: Long?, title: String = "A") = ExtractedListing(title, "https://x.dz/1", price, "DZD", null, null, null, Availability.UNKNOWN)

    @Test fun fakePricesNeverReachPriceHistory() = runTest {
        val db = open(); val repo = DiscoveryRepository(db.discoveryDao())
        suspend fun row() = db.discoveryDao().observeRecent().first().single()
        repo.record("s", null, listOf(item(1_800)), 1)
        assertNull(row().priceMinor); assertEquals(ListingQuality.PLACEHOLDER, row().quality)
        repo.record("s", null, listOf(item(1_800_000)), 2)
        assertEquals(1_800_000L, row().priceMinor); assertEquals(ListingQuality.PLAUSIBLE, row().quality)
        repo.setQuality("s", item(1_800_000), ListingQuality.CONFIRMED)
        repo.record("s", null, listOf(item(1_800_000)), 3)
        assertEquals(ListingQuality.CONFIRMED, row().quality)
        repo.record("s", null, listOf(item(18_000_000)), 4)          // قفزة ×10: تُعلَّق
        assertEquals(1_800_000L, row().priceMinor); assertEquals(ListingQuality.SUSPICIOUS_CHANGE, row().quality)
        repo.record("s", null, listOf(item(18_000_000)), 5)          // تكررت: تُقبل
        assertEquals(18_000_000L, row().priceMinor)
        db.close()
    }

    @Test fun seederAppliesReviewsOnceAndOverOldRows() = runTest {
        val db = open(); val m = db.marketplaceDao(); val d = db.sourceMonitorDao()
        m.insertIgnore(MarketplaceEntity("ouedkniss", "Ouedkniss", "https://www.ouedkniss.com/", ProductKind.PHYSICAL, "AUTO_PROBE"))
        d.insertSourceIfAbsent(MonitoredSourceEntity("ouedkniss_home", "Ouedkniss", "https://www.ouedkniss.com/", marketplaceId = "ouedkniss"))
        val seeder = MarketplaceSeeder(m, d)
        assertTrue(seeder.seed()); assertFalse(seeder.seed())
        val all = m.all().associateBy { it.id }
        assertEquals(28, all.size)
        assertEquals("MANUAL_ONLY" to SiteReview.TERMS_FORBID, all.getValue("ouedkniss").let { it.policy to it.review })
        val on = d.enabledSources().map { it.sourceId }
        assertTrue("dlaladz_browse" in on && "websoog_offers" in on && "homecenter_home" in on)
        assertTrue(on.none { it.startsWith("ouedkniss") || it.startsWith("kloufi") || it.startsWith("jumia") || it.startsWith("batolis") })
        db.close()
    }

    @Test fun latestRatePerCurrencyAndTypeWins() = runTest {
        val db = open(); val dao = db.exchangeRateDao()
        dao.insert(ExchangeRateEntity(currency = AppCurrency.EUR, type = RateType.OFFICIAL, dzdPerUnitE4 = 1))
        dao.insert(ExchangeRateEntity(currency = AppCurrency.EUR, type = RateType.PARALLEL, dzdPerUnitE4 = 2))
        dao.insert(ExchangeRateEntity(currency = AppCurrency.EUR, type = RateType.OFFICIAL, dzdPerUnitE4 = 3))
        assertEquals(mapOf(RateType.OFFICIAL to 3L, RateType.PARALLEL to 2L), dao.observeCurrent().first().associate { it.type to it.dzdPerUnitE4 })
        assertEquals(3, dao.observeHistory().first().size)
        db.close()
    }

    @Test fun pricesInOtherCurrencyAreCountedNotMixed() = runTest {
        val db = open(); val dao = db.priceHistoryDao()
        db.productDao().upsert(ProductEntity(id = "p", kind = ProductKind.DIGITAL, name = "T", categoryKey = "saas", currency = "USD"))
        dao.insert(PriceHistoryEntity(productId = "p", priceMinor = 2_000, currency = "USD", recordedAt = 5))
        dao.insert(PriceHistoryEntity(productId = "p", priceMinor = 500_000, currency = "DZD", recordedAt = 6))
        assertEquals(listOf(2_000L), dao.observeBetween("p", "USD", 0, 10).first().map { it.priceMinor })
        assertEquals(1, dao.observeOtherCurrencyCount("p", "USD", 0, 10).first())
        assertEquals(2_000L, dao.latestAtOrBefore("p", "USD", null, 10)?.priceMinor)
        db.close()
    }

    @Test fun acknowledgingResumesPausedSource() = runTest {
        val db = open(); val dao = db.sourceMonitorDao()
        fun e(t: String, sev: String) = ChangeEventEntity(sourceId = "s", detectedAt = 1, type = t, severity = sev, message = "")
        dao.insertEvents(listOf(e("BLOCKED", "CRITICAL"), e("BLOCKED", "CRITICAL"), e("LAYOUT_CHANGED", "MINOR")))
        assertEquals(listOf("s"), dao.pausedSourceIds().first())
        val last = dao.events().first().filter { it.type == "BLOCKED" }.maxOf { it.id }
        dao.acknowledge("s", "BLOCKED", last)
        assertEquals(0, dao.openCriticalCount("s")); assertTrue(dao.pausedSourceIds().first().isEmpty())
        db.close()
    }
}
