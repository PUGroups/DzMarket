package com.dz.market.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * النسخة 1 صدرت بمخطّطين مختلفين (قبل شاشة الاكتشاف وبعدها) بنفس الرقم، لذلك تفحص الترقية ما هو ناقص فعلاً
 * وتضيفه، ثم تنشئ جدولي أسعار الصرف والحسابات المحفوظة. لا تُحذف أي بيانات.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        if (!db.hasColumn("marketplaces", "policy"))
            db.execSQL("ALTER TABLE `marketplaces` ADD COLUMN `policy` TEXT NOT NULL DEFAULT 'MANUAL_ONLY'")
        if (!db.hasColumn("monitored_sources", "marketplaceId"))
            db.execSQL("ALTER TABLE `monitored_sources` ADD COLUMN `marketplaceId` TEXT")

        db.execSQL("""CREATE TABLE IF NOT EXISTS `discovered_listings` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `dedupKey` TEXT NOT NULL, `sourceId` TEXT NOT NULL, `marketplaceId` TEXT, `title` TEXT NOT NULL, `url` TEXT NOT NULL,
            `priceMinor` INTEGER, `currency` TEXT NOT NULL, `imageUrl` TEXT, `brand` TEXT, `seller` TEXT,
            `availability` TEXT NOT NULL, `firstSeenAt` INTEGER NOT NULL, `lastSeenAt` INTEGER NOT NULL,
            `previousPriceMinor` INTEGER, `changePercent` REAL, `productId` TEXT)""")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_discovered_listings_dedupKey` ON `discovered_listings` (`dedupKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_discovered_listings_sourceId` ON `discovered_listings` (`sourceId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_discovered_listings_lastSeenAt` ON `discovered_listings` (`lastSeenAt`)")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `discovered_prices` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `listingId` INTEGER NOT NULL, `priceMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `observedAt` INTEGER NOT NULL,
            FOREIGN KEY(`listingId`) REFERENCES `discovered_listings`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_discovered_prices_listingId_observedAt` ON `discovered_prices` (`listingId`, `observedAt`)")

        db.execSQL("""CREATE TABLE IF NOT EXISTS `exchange_rates` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `currency` TEXT NOT NULL, `type` TEXT NOT NULL, `dzdPerUnitE4` INTEGER NOT NULL, `recordedAt` INTEGER NOT NULL)""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_exchange_rates_currency_type` ON `exchange_rates` (`currency`, `type`)")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `profit_calculations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `name` TEXT NOT NULL, `kind` TEXT NOT NULL, `currency` TEXT NOT NULL, `inputsJson` TEXT NOT NULL,
            `netProfitMinor` INTEGER NOT NULL, `marginPercent` REAL, `createdAt` INTEGER NOT NULL)""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_profit_calculations_createdAt` ON `profit_calculations` (`createdAt`)")
    }

    private fun SupportSQLiteDatabase.hasColumn(table: String, column: String): Boolean =
        query("PRAGMA table_info(`$table`)").use { c ->
            val name = c.getColumnIndexOrThrow("name")
            while (c.moveToNext()) if (c.getString(name) == column) return true
            false
        }
}

/** مراجعة المواقع، جودة كل إعلان، قواعد نوع السلع، ونتيجة كل فحص. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `marketplaces` ADD COLUMN `review` TEXT NOT NULL DEFAULT 'NOT_REVIEWED'")
        db.execSQL("ALTER TABLE `marketplaces` ADD COLUMN `reviewedAt` INTEGER")
        db.execSQL("ALTER TABLE `discovered_listings` ADD COLUMN `quality` TEXT NOT NULL DEFAULT 'UNCHECKED'")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `source_category_rules` (`sourceId` TEXT NOT NULL, `categoryKey` TEXT,
            `includeWords` TEXT NOT NULL, `excludeWords` TEXT NOT NULL, PRIMARY KEY(`sourceId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `source_observations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `sourceId` TEXT NOT NULL, `checkedAt` INTEGER NOT NULL, `total` INTEGER NOT NULL, `trusted` INTEGER NOT NULL,
            `sampled` INTEGER NOT NULL, `confirmed` INTEGER NOT NULL, `contentHash` TEXT NOT NULL, `verdict` TEXT NOT NULL,
            `matchPercent` INTEGER, `distribution` TEXT NOT NULL, `heading` TEXT)""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_source_observations_sourceId_checkedAt` ON `source_observations` (`sourceId`, `checkedAt`)")
    }
}

/** عروض الموردين وعناصر قوائم المراقبة. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS `supplier_offers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `productId` TEXT NOT NULL, `supplierId` TEXT NOT NULL, `priceMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL,
            `shippingMinor` INTEGER, `minQuantity` INTEGER NOT NULL, `recordedAt` INTEGER NOT NULL,
            FOREIGN KEY(`productId`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,
            FOREIGN KEY(`supplierId`) REFERENCES `suppliers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_supplier_offers_productId` ON `supplier_offers` (`productId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_supplier_offers_supplierId` ON `supplier_offers` (`supplierId`)")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `watchlist_items` (`watchlistId` INTEGER NOT NULL, `productId` TEXT NOT NULL,
            `targetMinor` INTEGER, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`watchlistId`, `productId`),
            FOREIGN KEY(`watchlistId`) REFERENCES `watchlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,
            FOREIGN KEY(`productId`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_watchlist_items_productId` ON `watchlist_items` (`productId`)")
    }
}
