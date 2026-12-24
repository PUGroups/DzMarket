package com.dz.market.core.database

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    // لا fallbackToDestructiveMigration: البيانات التاريخية لا تُحذف. أضف Migration عند رفع النسخة.
    @Provides @Singleton
    fun db(@ApplicationContext ctx: Context): DzDatabase =
        Room.databaseBuilder(ctx, DzDatabase::class.java, DzDatabase.NAME).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build()

    @Provides fun productDao(db: DzDatabase) = db.productDao()
    @Provides fun priceHistoryDao(db: DzDatabase) = db.priceHistoryDao()
    @Provides fun watchlistDao(db: DzDatabase) = db.watchlistDao()
    @Provides fun notificationDao(db: DzDatabase) = db.notificationDao()
    @Provides fun licenseDao(db: DzDatabase) = db.licenseDao()
    @Provides fun offerDao(db: DzDatabase) = db.offerDao()
    @Provides fun supplierDao(db: DzDatabase) = db.supplierDao()
    @Provides fun digitalVendorDao(db: DzDatabase) = db.digitalVendorDao()
    @Provides fun marketplaceDao(db: DzDatabase) = db.marketplaceDao()
    @Provides fun listingDao(db: DzDatabase) = db.listingDao()
    @Provides fun discoveryDao(db: DzDatabase) = db.discoveryDao()
    @Provides fun sourceMonitorDao(db: DzDatabase) = db.sourceMonitorDao()
    @Provides fun exchangeRateDao(db: DzDatabase) = db.exchangeRateDao()
    @Provides fun profitCalculationDao(db: DzDatabase) = db.profitCalculationDao()
}
