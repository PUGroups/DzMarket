package com.dz.market.core.database

import androidx.room.*
import com.dz.market.core.database.entity.*
import com.dz.market.domain.model.ProductKind
import com.dz.market.domain.model.SiteReview
import com.dz.market.domain.quality.ListingQuality
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query("SELECT * FROM products WHERE kind = :kind AND archived = 0 ORDER BY createdAt DESC")
    fun observeActive(kind: ProductKind): Flow<List<ProductEntity>>
    @Query("SELECT * FROM products WHERE archived = 0 ORDER BY name COLLATE NOCASE")
    fun observeAllActive(): Flow<List<ProductEntity>>
    @Query("SELECT * FROM products WHERE archived = 0")
    suspend fun allActive(): List<ProductEntity>
    @Query("SELECT COUNT(*) FROM products WHERE kind = :kind AND archived = 0")
    fun observeCount(kind: ProductKind): Flow<Int>
    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun getById(id: String): ProductEntity?
    @Upsert suspend fun upsert(product: ProductEntity)
    @Query("UPDATE products SET archived = 1 WHERE id = :id")
    suspend fun archive(id: String)
}

/** إضافة وقراءة فقط: لا تعديل ولا حذف للأسعار التاريخية. */
@Dao
interface PriceHistoryDao {
    @Insert suspend fun insert(row: PriceHistoryEntity): Long

    @Query("""SELECT * FROM price_history
              WHERE productId = :productId AND currency = :currency AND recordedAt <= :at
                AND ((:src IS NULL AND sourceId IS NULL) OR sourceId = :src)
              ORDER BY recordedAt DESC, id DESC LIMIT 1""")
    suspend fun latestAtOrBefore(productId: String, currency: String, src: String?, at: Long): PriceHistoryEntity?

    @Query("SELECT * FROM price_history WHERE productId = :productId AND currency = :currency AND recordedAt BETWEEN :from AND :to ORDER BY recordedAt ASC, id ASC")
    fun observeBetween(productId: String, currency: String, from: Long, to: Long): Flow<List<PriceHistoryEntity>>

    @Query("SELECT * FROM price_history ORDER BY productId, recordedAt DESC LIMIT 20000") suspend fun allForReport(): List<PriceHistoryEntity>
    @Query("SELECT * FROM price_history WHERE recordedAt > :since ORDER BY recordedAt ASC, id ASC") fun observeSince(since: Long): Flow<List<PriceHistoryEntity>>

    @Query("SELECT COUNT(*) FROM price_history WHERE productId = :productId AND currency <> :currency AND recordedAt BETWEEN :from AND :to")
    fun observeOtherCurrencyCount(productId: String, currency: String, from: Long, to: Long): Flow<Int>
}

@Dao
interface WatchlistDao {
    @Query("SELECT COUNT(*) FROM watchlists") fun observeCount(): Flow<Int>
    @Query("SELECT * FROM watchlists ORDER BY createdAt DESC") fun observeAll(): Flow<List<WatchlistEntity>>
    @Insert suspend fun insert(w: WatchlistEntity): Long
    @Query("DELETE FROM watchlists WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM watchlist_items ORDER BY addedAt") fun observeItems(): Flow<List<WatchlistItemEntity>>
    @Upsert suspend fun upsertItem(i: WatchlistItemEntity)
    @Query("DELETE FROM watchlist_items WHERE watchlistId = :listId AND productId = :productId") suspend fun removeItem(listId: Long, productId: String)
    @Query("SELECT * FROM watchlist_items WHERE productId = :productId") suspend fun itemsFor(productId: String): List<WatchlistItemEntity>
}

@Dao
interface NotificationDao {
    @Query("SELECT COUNT(*) FROM notifications WHERE read = 0") fun observeUnreadCount(): Flow<Int>
    @Query("SELECT * FROM notifications ORDER BY createdAt DESC LIMIT 200") fun observeAll(): Flow<List<NotificationEntity>>
    @Insert suspend fun insert(n: NotificationEntity): Long
    @Query("UPDATE notifications SET read = 1 WHERE id = :id") suspend fun markRead(id: Long)
    @Query("UPDATE notifications SET read = 1") suspend fun markAllRead()
    @Query("DELETE FROM notifications WHERE read = 1") suspend fun deleteRead()
}

@Dao
interface LicenseDao {
    @Upsert suspend fun upsert(l: LicenseEntity)
    @Query("SELECT * FROM licenses") fun observeAll(): Flow<List<LicenseEntity>>
    @Query("SELECT * FROM licenses WHERE productId = :productId") suspend fun get(productId: String): LicenseEntity?
}

@Dao
interface OfferDao {
    @Upsert suspend fun upsert(o: OfferEntity)
    @Query("SELECT * FROM offers WHERE id = :productId || ':primary'") suspend fun getPrimary(productId: String): OfferEntity?
}

@Dao
interface SupplierDao {
    @Query("SELECT * FROM suppliers ORDER BY name COLLATE NOCASE") fun observeAll(): Flow<List<SupplierEntity>>
    @Upsert suspend fun upsert(s: SupplierEntity)
    @Query("DELETE FROM suppliers WHERE id = :id") suspend fun delete(id: String)
    @Insert suspend fun insertOffer(o: SupplierOfferEntity)
    @Query("DELETE FROM supplier_offers WHERE id = :id") suspend fun deleteOffer(id: Long)
    /** آخر عرض لكل (منتج، مورّد). */
    @Query("SELECT * FROM supplier_offers WHERE id IN (SELECT MAX(id) FROM supplier_offers GROUP BY productId, supplierId)")
    fun observeCurrentOffers(): Flow<List<SupplierOfferEntity>>
}

@Dao
interface DigitalVendorDao {
    @Query("SELECT * FROM digital_vendors ORDER BY name COLLATE NOCASE") fun observeAll(): Flow<List<DigitalVendorEntity>>
    @Upsert suspend fun upsert(v: DigitalVendorEntity)
}

@Dao
interface MarketplaceDao {
    @Query("SELECT * FROM marketplaces ORDER BY name COLLATE NOCASE") fun observeAll(): Flow<List<MarketplaceEntity>>
    @Upsert suspend fun upsert(m: MarketplaceEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIgnore(m: MarketplaceEntity): Long
    @Query("SELECT * FROM marketplaces") suspend fun all(): List<MarketplaceEntity>
    /** يطبّق نتيجة مراجعة أحدث فقط؛ يعيد 1 إن تغيّر شيء. */
    @Query("UPDATE marketplaces SET policy = :policy, review = :review, reviewedAt = :at WHERE id = :id AND (reviewedAt IS NULL OR reviewedAt < :at)")
    suspend fun applyReview(id: String, policy: String, review: SiteReview, at: Long): Int
    @Query("UPDATE marketplaces SET status = :status WHERE id = :id") suspend fun setStatus(id: String, status: String)
}

@Dao
interface ListingDao {
    @Query("SELECT * FROM listings WHERE productId = :productId ORDER BY observedAt DESC") fun observeForProduct(productId: String): Flow<List<ListingEntity>>
    @Insert suspend fun insert(l: ListingEntity): Long
    @Query("DELETE FROM listings WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface DiscoveryDao {
    @Query("SELECT COUNT(*) FROM discovered_listings WHERE priceMinor IS NOT NULL") fun observePricedCount(): Flow<Int>
    @Query("SELECT COUNT(DISTINCT marketplaceId) FROM discovered_listings WHERE priceMinor IS NOT NULL") fun observeShopCount(): Flow<Int>
    @Query("SELECT * FROM discovered_listings WHERE dedupKey = :dedupKey LIMIT 1")
    suspend fun findByKey(dedupKey: String): DiscoveredListingEntity?
    @Insert suspend fun insert(l: DiscoveredListingEntity): Long
    @Update suspend fun update(l: DiscoveredListingEntity)
    @Insert suspend fun insertPrice(p: DiscoveredPriceEntity)
    @Query("SELECT * FROM discovered_listings ORDER BY lastSeenAt DESC, id DESC LIMIT 500")
    fun observeRecent(): Flow<List<DiscoveredListingEntity>>
    @Query("SELECT * FROM discovered_listings ORDER BY lastSeenAt DESC LIMIT 5000") fun observeAll(): Flow<List<DiscoveredListingEntity>>
    @Query("UPDATE discovered_listings SET quality = :quality WHERE dedupKey = :dedupKey")
    suspend fun setQuality(dedupKey: String, quality: ListingQuality)
    @Query("UPDATE discovered_listings SET productId = :productId WHERE id = :id")
    suspend fun linkProduct(id: Long, productId: String)
}

/** إضافة وقراءة فقط، مثل سجل الأسعار. */
@Dao
interface ExchangeRateDao {
    @Insert suspend fun insert(r: ExchangeRateEntity): Long
    @Query("SELECT * FROM exchange_rates WHERE id IN (SELECT MAX(id) FROM exchange_rates GROUP BY currency, type)")
    fun observeCurrent(): Flow<List<ExchangeRateEntity>>
    @Query("SELECT * FROM exchange_rates ORDER BY id DESC LIMIT 100")
    fun observeHistory(): Flow<List<ExchangeRateEntity>>
}

@Dao
interface ProfitCalculationDao {
    @Insert suspend fun insert(c: ProfitCalculationEntity): Long
    @Query("SELECT * FROM profit_calculations ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<ProfitCalculationEntity>>
    @Query("DELETE FROM profit_calculations WHERE id = :id") suspend fun delete(id: Long)
}
