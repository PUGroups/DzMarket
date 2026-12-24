package com.dz.market.feature.calculator

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dz.market.R
import com.dz.market.core.database.ProductDao
import com.dz.market.core.database.ProfitCalculationDao
import com.dz.market.core.database.entity.ExchangeRateEntity
import com.dz.market.core.database.entity.ProductEntity
import com.dz.market.core.database.entity.ProfitCalculationEntity
import com.dz.market.data.repository.ExchangeRateRepository
import com.dz.market.domain.calculator.*
import com.dz.market.domain.model.AppCurrency
import com.dz.market.domain.model.ProductKind
import com.dz.market.domain.model.RateType
import com.dz.market.domain.util.MoneyFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject

enum class CalcTab { PHYSICAL, DIGITAL, RATES, SAVED }

@HiltViewModel
class CalculatorViewModel @Inject constructor(
    products: ProductDao,
    private val saved: ProfitCalculationDao,
    private val rates: ExchangeRateRepository,
    private val json: Json,
    @ApplicationContext private val ctx: Context
) : ViewModel() {
    val tab = MutableStateFlow(CalcTab.PHYSICAL)
    val message = MutableStateFlow<String?>(null)

    private val forms = MutableStateFlow(ProductKind.entries.associateWith { CalcForm(it) })
    fun form(kind: ProductKind): Flow<CalcForm> = forms.map { it.getValue(kind) }.distinctUntilChanged()
    fun currentForm(kind: ProductKind): CalcForm = forms.value.getValue(kind)

    val outcomes: StateFlow<Map<ProductKind, CalcOutcome>> =
        combine(forms, rates.tables) { f, t -> f.mapValues { (_, form) -> CalcEvaluator.evaluate(form, t.getValue(form.rateType)) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val productList: StateFlow<List<ProductEntity>> =
        products.observeAllActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val currentRates: StateFlow<List<ExchangeRateEntity>> =
        rates.current.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val rateHistory: StateFlow<List<ExchangeRateEntity>> =
        rates.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val savedList: StateFlow<List<ProfitCalculationEntity>> =
        saved.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectTab(t: CalcTab) { tab.value = t }
    fun clearMessage() { message.value = null }
    fun update(form: CalcForm) { forms.update { it + (form.kind to form) } }
    fun reset(kind: ProductKind) {
        val f = currentForm(kind)
        update(CalcForm(kind, output = f.output, rateType = f.rateType))
    }

    /** يملأ حقول الأسعار من المنتج بعملته، ويترك بقية ما كتبه المستخدم. */
    fun fillFrom(p: ProductEntity) {
        val currency = AppCurrency.fromCode(p.currency)
        if (currency == null) { message.value = ctx.getString(R.string.calc_product_currency, p.currency); return }
        fun input(minor: Long?) = MoneyInput(minor?.let(MoneyFormat::toInput).orEmpty(), currency)
        val f = currentForm(p.kind)
        val values = when (p.kind) {
            ProductKind.PHYSICAL -> mapOf(
                MoneyField.P_PURCHASE to input(p.supplierPriceMinor),
                MoneyField.P_SELLING to input(p.sellingPriceMinor),
                MoneyField.P_SHIPPING to input(p.shippingMinor)
            )
            ProductKind.DIGITAL -> mapOf(MoneyField.D_PRICE to input(p.sellingPriceMinor))
        }
        update(f.copy(money = f.money + values))
    }

    fun save(kind: ProductKind, name: String) {
        val form = currentForm(kind)
        val (net, margin) = when (val o = outcomes.value[kind]) {
            is CalcOutcome.Physical -> o.result.totalNetProfitMinor to o.result.marginPercent
            is CalcOutcome.Digital -> o.result.netProfitMinor to o.result.marginPercent
            else -> return
        }
        viewModelScope.launch {
            saved.insert(
                ProfitCalculationEntity(
                    name = name.trim(), kind = kind, currency = form.output,
                    inputsJson = json.encodeToString(form), netProfitMinor = net, marginPercent = margin
                )
            )
            message.value = ctx.getString(R.string.calc_saved_ok)
        }
    }

    fun open(c: ProfitCalculationEntity) {
        val form = runCatching { json.decodeFromString<CalcForm>(c.inputsJson) }.getOrNull()
        if (form == null) { message.value = ctx.getString(R.string.calc_open_failed); return }
        update(form)
        tab.value = if (form.kind == ProductKind.PHYSICAL) CalcTab.PHYSICAL else CalcTab.DIGITAL
    }

    fun delete(id: Long) = viewModelScope.launch { saved.delete(id) }

    /** يعيد true إذا كان السعر صالحاً. */
    fun addRate(currency: AppCurrency, type: RateType, text: String): Boolean {
        val e4 = DecimalInput.rateE4(text)
        if (e4 == null) { message.value = ctx.getString(R.string.rate_invalid); return false }
        viewModelScope.launch {
            rates.add(currency, type, e4)
            message.value = ctx.getString(R.string.rate_added)
        }
        return true
    }
}
