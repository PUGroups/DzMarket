package com.dz.market.core.database.entity

import androidx.room.*
import com.dz.market.domain.model.*
import java.util.UUID

/** المبالغ تُخزَّن بالوحدة الصغرى (سنتيم) لتفادي أخطاء الفاصلة العائمة. */
@Entity(tableName = "products", indices = [Index("kind", "archived"), Index("categoryKey")])
data class ProductEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val kind: ProductKind,
    val name: String,
    val categoryKey: String,
    val brand: String? = null,
    val model: String? = null,
    val imageUrl: String? = null,
    val sellingPriceMinor: Long? = null,
    val supplierPriceMinor: Long? = null,
    val shippingMinor: Long? = null,
    val currency: String = "DZD",
    val competition: CompetitionLevel? = null,
    val sourceUrl: String? = null,
    val availability: Availability = Availability.UNKNOWN,
    val dataOrigin: DataOrigin = DataOrigin.MANUAL,
    val supplierId: String? = null,
    val notes: String? = null,
    val lastVerifiedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** الأرشفة بدل الحذف: يبقى سجل الأسعار محفوظاً. */
    val archived: Boolean = false
)

/** سجل أسعار إضافة-فقط: لا يوجد @Update ولا @Delete في الـ DAO. */
@Entity(
    tableName = "price_history",
    foreignKeys = [ForeignKey(ProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("productId", "recordedAt")]
)
data class PriceHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: String,
    val sourceId: String? = null,
    val priceMinor: Long,
    val currency: String = "DZD",
    val recordedAt: Long,
    val seller: String? = null,
    val availability: Availability = Availability.UNKNOWN,
    val originalUrl: String? = null,
    val previousPriceMinor: Long? = null,
    val changePercent: Double? = null,
    val verification: DataOrigin = DataOrigin.MANUAL
)

@Entity(tableName = "watchlists")
data class WatchlistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notifications", indices = [Index("read", "createdAt")])
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val title: String,
    val body: String,
    val createdAt: Long = System.currentTimeMillis(),
    val read: Boolean = false
)

@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String? = null,
    val email: String? = null,
    val url: String? = null,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "digital_vendors")
data class DigitalVendorEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val url: String? = null,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "marketplaces")
data class MarketplaceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val baseUrl: String,
    val kind: ProductKind? = null,
    /** ACTIVE / DEGRADED / BLOCKED / DISALLOWED_BY_ROBOTS / MANUAL_ONLY */
    val status: String = "MANUAL_ONLY"
)

@Entity(
    tableName = "listings",
    foreignKeys = [ForeignKey(ProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("productId"), Index("marketplaceId")]
)
data class ListingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: String,
    val marketplaceId: String? = null,
    val url: String? = null,
    val title: String,
    val priceMinor: Long? = null,
    val currency: String = "DZD",
    val seller: String? = null,
    val observedAt: Long = System.currentTimeMillis()
)

/** عرض رئيسي واحد لكل منتج رقمي: id = "<productId>:primary". */
@Entity(
    tableName = "offers",
    foreignKeys = [ForeignKey(ProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("productId")]
)
data class OfferEntity(
    @PrimaryKey val id: String,
    val productId: String,
    val vendorName: String? = null,
    val subscriptionMinor: Long? = null,
    val renewalMinor: Long? = null,
    val billing: BillingPeriod = BillingPeriod.UNKNOWN,
    val url: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "licenses",
    foreignKeys = [ForeignKey(ProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.CASCADE)]
)
data class LicenseEntity(
    @PrimaryKey val productId: String,
    val type: LicenseType = LicenseType.UNKNOWN,
    val commercialUse: Permission = Permission.UNKNOWN,
    val resale: Permission = Permission.UNKNOWN,
    val notes: String? = null
)
