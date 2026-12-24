package com.dz.market.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.dz.market.core.database.entity.*
import com.dz.market.feature.sourcemonitor.data.*

@Database(
    entities = [
        ProductEntity::class, PriceHistoryEntity::class, WatchlistEntity::class, NotificationEntity::class,
        SupplierEntity::class, DigitalVendorEntity::class, MarketplaceEntity::class, ListingEntity::class,
        OfferEntity::class, LicenseEntity::class, DiscoveredListingEntity::class, DiscoveredPriceEntity::class,
        MonitoredSourceEntity::class, SelectorRuleEntity::class, SnapshotEntity::class, ChangeEventEntity::class,
        ExchangeRateEntity::class, ProfitCalculationEntity::class,
        SourceCategoryRuleEntity::class, SourceObservationEntity::class,
        SupplierOfferEntity::class, WatchlistItemEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class DzDatabase : RoomDatabase() {
    companion object { const val NAME = "dz_market.db"; const val VERSION = 4 }

    abstract fun productDao(): ProductDao
    abstract fun priceHistoryDao(): PriceHistoryDao
    abstract fun watchlistDao(): WatchlistDao
    abstract fun notificationDao(): NotificationDao
    abstract fun licenseDao(): LicenseDao
    abstract fun offerDao(): OfferDao
    abstract fun supplierDao(): SupplierDao
    abstract fun digitalVendorDao(): DigitalVendorDao
    abstract fun marketplaceDao(): MarketplaceDao
    abstract fun listingDao(): ListingDao
    abstract fun discoveryDao(): DiscoveryDao
    abstract fun sourceMonitorDao(): SourceMonitorDao
    abstract fun exchangeRateDao(): ExchangeRateDao
    abstract fun profitCalculationDao(): ProfitCalculationDao
}
