package com.dz.market.domain.calculator

import androidx.annotation.StringRes
import com.dz.market.R
import com.dz.market.domain.model.AppCurrency
import com.dz.market.domain.model.ProductKind
import com.dz.market.domain.model.RateType
import com.dz.market.domain.util.MoneyParser
import kotlinx.serialization.Serializable

enum class MoneyField(val kind: ProductKind, @StringRes val labelRes: Int) {
    P_PURCHASE(ProductKind.PHYSICAL, R.string.calc_purchase),
    P_SELLING(ProductKind.PHYSICAL, R.string.calc_selling),
    P_ADS(ProductKind.PHYSICAL, R.string.calc_ads),
    P_SHIPPING(ProductKind.PHYSICAL, R.string.calc_shipping),
    P_RETURN_SHIPPING(ProductKind.PHYSICAL, R.string.calc_return_shipping),
    P_PACKAGING(ProductKind.PHYSICAL, R.string.calc_packaging),
    P_FIXED_FEE(ProductKind.PHYSICAL, R.string.calc_fixed_fee),
    P_OTHER(ProductKind.PHYSICAL, R.string.calc_other),

    D_PRICE(ProductKind.DIGITAL, R.string.calc_d_price),
    D_SUB_PRICE(ProductKind.DIGITAL, R.string.calc_d_sub_price),
    D_ACQUISITION(ProductKind.DIGITAL, R.string.calc_d_acquisition),
    D_LICENSES(ProductKind.DIGITAL, R.string.calc_d_licenses),
    D_TOOLS(ProductKind.DIGITAL, R.string.calc_d_tools),
    D_HOSTING(ProductKind.DIGITAL, R.string.calc_d_hosting),
    D_MARKETING(ProductKind.DIGITAL, R.string.calc_d_marketing),
    D_FIXED_FEE(ProductKind.DIGITAL, R.string.calc_fixed_fee),
    D_OTHER(ProductKind.DIGITAL, R.string.calc_d_other)
}

enum class PercentField(val kind: ProductKind, @StringRes val labelRes: Int) {
    P_PAYMENT(ProductKind.PHYSICAL, R.string.calc_payment_fee),
    P_REFUSED(ProductKind.PHYSICAL, R.string.calc_refused),
    P_RETURNS(ProductKind.PHYSICAL, R.string.calc_returns),
    P_UNSELLABLE(ProductKind.PHYSICAL, R.string.calc_unsellable),
    D_COMMISSION(ProductKind.DIGITAL, R.string.calc_d_commission),
    D_PAYMENT(ProductKind.DIGITAL, R.string.calc_payment_fee),
    D_REFUND(ProductKind.DIGITAL, R.string.calc_d_refund)
}

enum class CountField(val kind: ProductKind, @StringRes val labelRes: Int, val default: Int, val min: Int = 0) {
    P_ORDERS(ProductKind.PHYSICAL, R.string.calc_orders, 1, 1),
    D_SALES(ProductKind.DIGITAL, R.string.calc_d_sales, 0),
    D_SUBSCRIBERS(ProductKind.DIGITAL, R.string.calc_d_subscribers, 0),
    D_MONTHS(ProductKind.DIGITAL, R.string.calc_d_months, 12, 1)
}

@Serializable
data class MoneyInput(val text: String = "", val currency: AppCurrency = AppCurrency.DZD)

/** ما كتبه المستخدم كما هو؛ يُحفظ JSON مع الحساب ليُعاد فتحه. */
@Serializable
data class CalcForm(
    val kind: ProductKind,
    val money: Map<MoneyField, MoneyInput> = emptyMap(),
    val percents: Map<PercentField, String> = emptyMap(),
    val counts: Map<CountField, String> = emptyMap(),
    val output: AppCurrency = AppCurrency.DZD,
    val rateType: RateType = RateType.OFFICIAL
) {
    fun money(f: MoneyField) = money[f] ?: MoneyInput(currency = output)
    fun percent(f: PercentField) = percents[f].orEmpty()
    fun count(f: CountField) = counts[f].orEmpty()
}

sealed interface CalcOutcome {
    /** لم يُدخل المستخدم الحد الأدنى بعد. */
    data object Incomplete : CalcOutcome
    data class Invalid(val fields: Set<Enum<*>>) : CalcOutcome
    data class MissingRates(val currencies: Set<AppCurrency>) : CalcOutcome
    data class Physical(val result: PhysicalResult) : CalcOutcome
    data class Digital(val result: DigitalResult) : CalcOutcome
}

object CalcEvaluator {
    fun evaluate(form: CalcForm, rates: RateTable): CalcOutcome {
        val invalid = mutableSetOf<Enum<*>>()
        val missing = mutableSetOf<AppCurrency>()
        val amounts = mutableMapOf<MoneyField, Long>()
        for (f in MoneyField.entries.filter { it.kind == form.kind }) {
            val m = form.money(f)
            if (m.text.isBlank()) continue
            val minor = MoneyParser.toMinor(m.text)
            if (minor == null || minor > MAX_MINOR) { invalid += f; continue }
            if (minor == 0L) { amounts[f] = 0; continue }
            missing += rates.missing(m.currency, form.output)
            rates.convert(minor, m.currency, form.output)?.let { if (it > MAX_MINOR) invalid += f else amounts[f] = it }
        }
        val percents = PercentField.entries.filter { it.kind == form.kind }.associateWith { f ->
            val t = form.percent(f)
            if (t.isBlank()) 0 else DecimalInput.percentBp(t) ?: run { invalid += f; 0 }
        }
        val counts = CountField.entries.filter { it.kind == form.kind }.associateWith { f ->
            val t = form.count(f)
            if (t.isBlank()) f.default else DecimalInput.count(t)?.takeIf { it >= f.min } ?: run { invalid += f; f.default }
        }
        if (invalid.isNotEmpty()) return CalcOutcome.Invalid(invalid)

        fun entered(f: MoneyField) = form.money(f).text.isNotBlank()
        val ready = when (form.kind) {
            ProductKind.PHYSICAL -> entered(MoneyField.P_PURCHASE) && entered(MoneyField.P_SELLING)
            ProductKind.DIGITAL -> (entered(MoneyField.D_PRICE) && counts.getValue(CountField.D_SALES) > 0) ||
                (entered(MoneyField.D_SUB_PRICE) && counts.getValue(CountField.D_SUBSCRIBERS) > 0)
        }
        if (!ready) return CalcOutcome.Incomplete
        if (missing.isNotEmpty()) return CalcOutcome.MissingRates(missing)

        fun a(f: MoneyField) = amounts[f] ?: 0L
        return when (form.kind) {
            ProductKind.PHYSICAL -> CalcOutcome.Physical(ProfitCalculator.physical(PhysicalInput(
                purchaseMinor = a(MoneyField.P_PURCHASE), sellingMinor = a(MoneyField.P_SELLING),
                advertisingMinor = a(MoneyField.P_ADS), shippingMinor = a(MoneyField.P_SHIPPING),
                packagingMinor = a(MoneyField.P_PACKAGING), fixedFeeMinor = a(MoneyField.P_FIXED_FEE),
                returnShippingMinor = a(MoneyField.P_RETURN_SHIPPING), otherMinor = a(MoneyField.P_OTHER),
                paymentFeeBp = percents.getValue(PercentField.P_PAYMENT), refusedBp = percents.getValue(PercentField.P_REFUSED),
                returnsBp = percents.getValue(PercentField.P_RETURNS), unsellableBp = percents.getValue(PercentField.P_UNSELLABLE),
                orders = counts.getValue(CountField.P_ORDERS)
            )))
            ProductKind.DIGITAL -> CalcOutcome.Digital(ProfitCalculator.digital(DigitalInput(
                priceMinor = a(MoneyField.D_PRICE), salesPerMonth = counts.getValue(CountField.D_SALES),
                subscriptionPriceMinor = a(MoneyField.D_SUB_PRICE), subscribers = counts.getValue(CountField.D_SUBSCRIBERS),
                acquisitionMinor = a(MoneyField.D_ACQUISITION), licensesMinor = a(MoneyField.D_LICENSES),
                amortizeMonths = counts.getValue(CountField.D_MONTHS), toolSubscriptionsMinor = a(MoneyField.D_TOOLS),
                hostingMinor = a(MoneyField.D_HOSTING), marketingMinor = a(MoneyField.D_MARKETING),
                otherMinor = a(MoneyField.D_OTHER), fixedFeeMinor = a(MoneyField.D_FIXED_FEE),
                commissionBp = percents.getValue(PercentField.D_COMMISSION), paymentFeeBp = percents.getValue(PercentField.D_PAYMENT),
                refundBp = percents.getValue(PercentField.D_REFUND)
            )))
        }
    }

    /** سقف لكل مبلغ (مليار وحدة) يمنع تجاوز سعة Long مع أكبر عدد طلبات. */
    private const val MAX_MINOR = 100_000_000_000L
}
