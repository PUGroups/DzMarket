package com.dz.market.core.database

import androidx.room.*
import com.dz.market.core.database.entity.*
import com.dz.market.domain.model.ProductKind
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
              WHERE productId = :productId AND recordedAt <= :at
                AND ((:src IS NULL AND sourceId IS NULL) OR sourceId = :src)
              ORDER BY recordedAt DESC, id DESC LIMIT 1""")
    suspend fun latestAtOrBefore(productId: String, src: String?, at: Long): PriceHistoryEntity?

    @Query("SELECT * FROM price_history WHERE productId = :productId AND recordedAt BETWEEN :from AND :to ORDER BY recordedAt ASC, id ASC")
    fun observeBetween(productId: String, from: Long, to: Long): Flow<List<PriceHistoryEntity>>
}

@Dao
interface WatchlistDao {
    @Query("SELECT COUNT(*) FROM watchlists") fun observeCount(): Flow<Int>
    @Query("SELECT * FROM watchlists ORDER BY createdAt DESC") fun observeAll(): Flow<List<WatchlistEntity>>
    @Insert suspend fun insert(w: WatchlistEntity): Long
}

@Dao
interface NotificationDao {
    @Query("SELECT COUNT(*) FROM notifications WHERE read = 0") fun observeUnreadCount(): Flow<Int>
    @Query("SELECT * FROM notifications ORDER BY createdAt DESC LIMIT 200") fun observeAll(): Flow<List<NotificationEntity>>
    @Insert suspend fun insert(n: NotificationEntity): Long
    @Query("UPDATE notifications SET read = 1 WHERE id = :id") suspend fun markRead(id: Long)
}

@Dao
interface LicenseDao {
    @Upsert suspend fun upsert(l: LicenseEntity)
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
}

@Dao
interface ListingDao {
    @Query("SELECT * FROM listings WHERE productId = :productId ORDER BY observedAt DESC") fun observeForProduct(productId: String): Flow<List<ListingEntity>>
    @Insert suspend fun insert(l: ListingEntity): Long
}
