package com.dz.market.core.database.entity

import androidx.room.*
import com.dz.market.domain.model.*
import com.dz.market.domain.quality.ListingQuality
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
    /** AUTO_PROBE / API_KEY_REQUIRED / MANUAL_ONLY */
    val policy: String = "MANUAL_ONLY",
    /** UNVERIFIED / ACTIVE / REACHABLE / BLOCKED / DISALLOWED_BY_ROBOTS / ERROR (نتيجة آخر فحص حقيقي) */
    val status: String = "UNVERIFIED",
    val review: SiteReview = SiteReview.NOT_REVIEWED,
    val reviewedAt: Long? = null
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

/** منتج مكتشف من موقع: ليس ضمن منتجات المستخدم حتى يضيفه. المفتاح الطبيعي: dedupKey. */
@Entity(
    tableName = "discovered_listings",
    indices = [Index(value = ["dedupKey"], unique = true), Index("sourceId"), Index("lastSeenAt")]
)
data class DiscoveredListingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dedupKey: String,
    val sourceId: String,
    val marketplaceId: String? = null,
    val title: String,
    val url: String,
    val priceMinor: Long? = null,
    val currency: String = "DZD",
    val imageUrl: String? = null,
    val brand: String? = null,
    val seller: String? = null,
    val availability: Availability = Availability.UNKNOWN,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val previousPriceMinor: Long? = null,
    val changePercent: Double? = null,
    val productId: String? = null,
    val quality: ListingQuality = ListingQuality.UNCHECKED
)

/** أسعار صرف أدخلها المستخدم. إضافة فقط: آخر سجل لكل (عملة، نوع) هو الساري. */
@Entity(tableName = "exchange_rates", indices = [Index("currency", "type")])
data class ExchangeRateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val currency: AppCurrency,
    val type: RateType,
    /** عدد الدنانير مقابل وحدة واحدة × 10000 */
    val dzdPerUnitE4: Long,
    val recordedAt: Long = System.currentTimeMillis()
)

/** حساب محفوظ: المدخلات كما كُتبت (JSON) مع النتيجة وقت الحفظ. */
@Entity(tableName = "profit_calculations", indices = [Index("createdAt")])
data class ProfitCalculationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: ProductKind,
    val currency: AppCurrency,
    val inputsJson: String,
    val netProfitMinor: Long,
    val marginPercent: Double? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/** أسعار المنتجات المكتشفة: إضافة فقط. */
@Entity(
    tableName = "discovered_prices",
    foreignKeys = [ForeignKey(DiscoveredListingEntity::class, ["id"], ["listingId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("listingId", "observedAt")]
)
data class DiscoveredPriceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val listingId: Long,
    val priceMinor: Long,
    val currency: String,
    val observedAt: Long
)

/** عرض مورّد لمنتج. كل عرض جديد سجل جديد: الأحدث لكل مورّد هو الساري. */
@Entity(
    tableName = "supplier_offers",
    foreignKeys = [
        ForeignKey(ProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(SupplierEntity::class, ["id"], ["supplierId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("productId"), Index("supplierId")]
)
data class SupplierOfferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: String,
    val supplierId: String,
    val priceMinor: Long,
    val currency: String = "DZD",
    val shippingMinor: Long? = null,
    val minQuantity: Int = 1,
    val recordedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "watchlist_items", primaryKeys = ["watchlistId", "productId"],
    foreignKeys = [
        ForeignKey(WatchlistEntity::class, ["id"], ["watchlistId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("productId")]
)
data class WatchlistItemEntity(
    val watchlistId: Long,
    val productId: String,
    /** نبّهني عندما ينزل السعر إلى هذا المبلغ أو أقل (بعملة المنتج). */
    val targetMinor: Long? = null,
    val addedAt: Long = System.currentTimeMillis()
)
