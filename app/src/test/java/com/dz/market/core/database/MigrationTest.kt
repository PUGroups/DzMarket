package com.dz.market.core.database

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dz.market.core.database.entity.*
import com.dz.market.domain.model.*
import com.dz.market.feature.sourcemonitor.data.ChangeEventEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** قاعدة بيانات SQLite حقيقية: Room يتحقق من المخطط كاملاً بعد الترقية ويرمي خطأ إن اختلف. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class MigrationTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val name = "migration-test.db"
    private fun open() = Room.databaseBuilder(ctx, DzDatabase::class.java, name).addMigrations(MIGRATION_1_2).build()

    @After fun clean() { ctx.deleteDatabase(name) }

    /** ينشئ ملفاً فيه منتج وسعر، ثم يعيده إلى شكل النسخة 1. */
    private suspend fun createV1(beforeDiscovery: Boolean) {
        val db = open()
        db.productDao().upsert(ProductEntity(id = "p1", kind = ProductKind.PHYSICAL, name = "A15", categoryKey = "smartphones"))
        db.priceHistoryDao().insert(PriceHistoryEntity(productId = "p1", priceMinor = 4_500_000, recordedAt = 1))
        db.close()
        SQLiteDatabase.openDatabase(ctx.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { s ->
            s.execSQL("DROP TABLE exchange_rates"); s.execSQL("DROP TABLE profit_calculations")
            if (beforeDiscovery) {
                s.execSQL("DROP TABLE discovered_prices"); s.execSQL("DROP TABLE discovered_listings")
                s.execSQL("DROP TABLE marketplaces"); s.execSQL("DROP TABLE monitored_sources")
                s.execSQL("CREATE TABLE marketplaces (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `baseUrl` TEXT NOT NULL, `kind` TEXT, `status` TEXT NOT NULL, PRIMARY KEY(`id`))")
                s.execSQL("CREATE TABLE monitored_sources (`sourceId` TEXT NOT NULL, `name` TEXT NOT NULL, `url` TEXT NOT NULL, `intervalHours` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `lastCheckedAt` INTEGER, `healthScore` INTEGER NOT NULL, `renderJs` INTEGER NOT NULL, `waitSelector` TEXT, PRIMARY KEY(`sourceId`))")
                s.execSQL("INSERT INTO monitored_sources VALUES('s1','S','https://x.dz/',12,1,NULL,100,0,NULL)")
            }
            s.execSQL("UPDATE room_master_table SET identity_hash = 'v1'")
            s.version = 1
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

    @Test fun fromLatestV1() = runTest { createV1(false); checkDataKept() }

    @Test fun fromPublishedV1() = runTest {
        createV1(true); checkDataKept()
        val db = open()
        assertEquals(listOf("s1"), db.sourceMonitorDao().enabledSources().map { it.sourceId })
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
