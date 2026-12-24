package com.dz.market.domain.calculator

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * حاسبات الأرباح: دوال Kotlin خالصة. كل المبالغ بالوحدة الصغرى وبعملة واحدة، والنسب بنقاط الأساس (250 = 2.5%).
 * الحساب الداخلي بـ BigDecimal والتقريب مرة واحدة عند النتيجة.
 */
private val MC = MathContext.DECIMAL128
private fun Long.bd() = BigDecimal(this)
private fun Int.rate() = BigDecimal(this).movePointLeft(4)
private operator fun BigDecimal.times(o: BigDecimal): BigDecimal = multiply(o, MC)
private fun BigDecimal.minor(): Long = setScale(0, RoundingMode.HALF_UP).longValueExact()
private fun ratioPercent(part: BigDecimal, whole: BigDecimal): Double? =
    if (whole.signum() <= 0) null else part.multiply(BigDecimal(100)).divide(whole, 6, RoundingMode.HALF_UP).toDouble()

/** كل المبالغ لكل طلب مُرسَل، ما عدا [orders] فهو عدد الطلبات المرسلة. */
data class PhysicalInput(
    val purchaseMinor: Long,
    val sellingMinor: Long,
    val advertisingMinor: Long = 0,
    val shippingMinor: Long = 0,
    val packagingMinor: Long = 0,
    val fixedFeeMinor: Long = 0,
    /** تكلفة رجوع الطرد المرفوض أو المُرجَع. */
    val returnShippingMinor: Long = 0,
    val otherMinor: Long = 0,
    val paymentFeeBp: Int = 0,
    /** نسبة الطلبات المرسلة التي يرفضها الزبون عند التسليم. */
    val refusedBp: Int = 0,
    /** نسبة الطلبات المُسلَّمة التي تُرجَع ويُردّ ثمنها. */
    val returnsBp: Int = 0,
    /** نسبة السلع الراجعة التي لا يمكن بيعها من جديد. */
    val unsellableBp: Int = 0,
    val orders: Int = 1
)

data class PhysicalResult(
    /** نسبة الطلبات التي تنتهي ببيع فعلي. */
    val successPercent: Double,
    val revenueMinor: Long,
    val grossProfitMinor: Long,
    val netProfitMinor: Long,
    val marginPercent: Double?,
    /** null = لا يوجد سعر يحقق التعادل بهذه النسب. */
    val breakEvenPriceMinor: Long?,
    /** أقصى إنفاق إعلاني لكل طلب مُرسَل قبل الخسارة. */
    val maxAdvertisingMinor: Long,
    val totalRevenueMinor: Long,
    val totalNetProfitMinor: Long
)

/** المبالغ شهرية، ما عدا [acquisitionMinor] و[licensesMinor]: تُدفع مرة وتُوزَّع على [amortizeMonths]. */
data class DigitalInput(
    val priceMinor: Long,
    val salesPerMonth: Int,
    val subscriptionPriceMinor: Long = 0,
    val subscribers: Int = 0,
    val acquisitionMinor: Long = 0,
    val licensesMinor: Long = 0,
    val amortizeMonths: Int = 12,
    val toolSubscriptionsMinor: Long = 0,
    val hostingMinor: Long = 0,
    val marketingMinor: Long = 0,
    val otherMinor: Long = 0,
    val fixedFeeMinor: Long = 0,
    val commissionBp: Int = 0,
    val paymentFeeBp: Int = 0,
    val refundBp: Int = 0
)

data class DigitalResult(
    val grossSalesMinor: Long,
    val netSalesMinor: Long,
    val grossProfitMinor: Long,
    val netProfitMinor: Long,
    val marginPercent: Double?,
    /** سعر البيع لمرة واحدة الذي يجعل الصافي صفراً. null إن لا مبيعات أو لا حلّ. */
    val breakEvenPriceMinor: Long?,
    /** أقصى ميزانية تسويق شهرية قبل الخسارة. */
    val maxMarketingMinor: Long,
    val mrrMinor: Long,
    val arrMinor: Long
)

object ProfitCalculator {

    /**
     * لكل طلب مُرسَل: d = 1−مرفوض، k = d×(1−مُرجَع).
     * الإيراد = سعر×k. تكلفة البضاعة = شراء×(k + (1−k)×تالف): الراجع الصالح يعود للمخزون.
     * رسوم الدفع على كل طلب مُسلَّم ولا تُسترد عند الإرجاع.
     */
    fun physical(i: PhysicalInput): PhysicalResult {
        requireBp(i.paymentFeeBp, i.refusedBp, i.returnsBp, i.unsellableBp)
        require(i.orders >= 0)
        val one = BigDecimal.ONE
        val delivered = one - i.refusedBp.rate()
        val kept = delivered * (one - i.returnsBp.rate())
        val back = one - kept

        val revenue = i.sellingMinor.bd() * kept
        val cogs = i.purchaseMinor.bd() * (kept + back * i.unsellableBp.rate())
        val gross = revenue - cogs
        val nonPriceCosts = i.shippingMinor.bd() + i.returnShippingMinor.bd() * back + i.packagingMinor.bd() +
            i.fixedFeeMinor.bd() * delivered + i.otherMinor.bd()
        val fee = i.sellingMinor.bd() * delivered * i.paymentFeeBp.rate()
        val beforeAds = gross - nonPriceCosts - fee
        val net = beforeAds - i.advertisingMinor.bd()

        val perPrice = kept - delivered * i.paymentFeeBp.rate()
        val orders = BigDecimal(i.orders)
        return PhysicalResult(
            successPercent = kept.movePointRight(2).toDouble(),
            revenueMinor = revenue.minor(),
            grossProfitMinor = gross.minor(),
            netProfitMinor = net.minor(),
            marginPercent = ratioPercent(net, revenue),
            breakEvenPriceMinor = solvePrice(cogs + nonPriceCosts + i.advertisingMinor.bd(), perPrice),
            maxAdvertisingMinor = floor(beforeAds),
            totalRevenueMinor = (revenue * orders).minor(),
            totalNetProfitMinor = (net * orders).minor()
        )
    }

    /**
     * العمولة على المبيعات بعد المبالغ المستردة؛ رسوم الدفع على كل المبيعات (لا تُسترد عادةً).
     * الربح الإجمالي = صافي المبيعات − (الاقتناء + الرخص) الموزَّعة شهرياً.
     */
    fun digital(i: DigitalInput): DigitalResult {
        requireBp(i.commissionBp, i.paymentFeeBp, i.refundBp)
        require(i.amortizeMonths >= 1 && i.salesPerMonth >= 0 && i.subscribers >= 0)
        val mrr = i.subscriptionPriceMinor.bd() * BigDecimal(i.subscribers)
        val gross = i.priceMinor.bd() * BigDecimal(i.salesPerMonth) + mrr
        val keep = BigDecimal.ONE - i.refundBp.rate()
        val netSales = gross * keep
        val upfront = (i.acquisitionMinor.bd() + i.licensesMinor.bd()).divide(BigDecimal(i.amortizeMonths), MC)
        val grossProfit = netSales - upfront
        val variable = netSales * i.commissionBp.rate() + gross * i.paymentFeeBp.rate()
        val transactions = BigDecimal(i.salesPerMonth) + BigDecimal(i.subscribers)
        val fixed = i.fixedFeeMinor.bd() * transactions + i.toolSubscriptionsMinor.bd() + i.hostingMinor.bd() + i.otherMinor.bd()
        val beforeMarketing = grossProfit - variable - fixed
        val net = beforeMarketing - i.marketingMinor.bd()

        // ما يبقى من كل دينار مبيعات بعد الاسترداد والعمولة ورسوم الدفع
        val factor = keep * (BigDecimal.ONE - i.commissionBp.rate()) - i.paymentFeeBp.rate()
        val costs = upfront + fixed + i.marketingMinor.bd() - mrr * factor
        return DigitalResult(
            grossSalesMinor = gross.minor(),
            netSalesMinor = netSales.minor(),
            grossProfitMinor = grossProfit.minor(),
            netProfitMinor = net.minor(),
            marginPercent = ratioPercent(net, netSales),
            breakEvenPriceMinor = solvePrice(costs, factor * BigDecimal(i.salesPerMonth)),
            maxMarketingMinor = floor(beforeMarketing),
            mrrMinor = mrr.minor(),
            arrMinor = (mrr * BigDecimal(12)).minor()
        )
    }

    /** أصغر سعر بالوحدة الصغرى يغطي التكاليف (تقريب للأعلى حتى لا يكون الناتج خسارة). */
    private fun solvePrice(costs: BigDecimal, perPrice: BigDecimal): Long? = when {
        perPrice.signum() <= 0 -> null
        costs.signum() <= 0 -> 0L
        // هامش يقترب من الصفر قد يعطي سعراً فلكياً خارج سعة Long: نعتبره غير ممكن
        else -> runCatching {
            costs.divide(perPrice, MC).setScale(6, RoundingMode.HALF_UP).setScale(0, RoundingMode.CEILING).longValueExact()
        }.getOrNull()
    }

    private fun floor(v: BigDecimal): Long = v.max(BigDecimal.ZERO).setScale(0, RoundingMode.FLOOR).longValueExact()

    private fun requireBp(vararg v: Int) = require(v.all { it in 0..10_000 }) { "percentages must be between 0 and 100" }
}
