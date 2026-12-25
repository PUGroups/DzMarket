package com.dz.market.feature.calculator

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dz.market.core.database.DzDatabase
import com.dz.market.core.database.entity.ProductEntity
import com.dz.market.data.repository.ExchangeRateRepository
import com.dz.market.domain.calculator.*
import com.dz.market.domain.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.Json
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class CalculatorViewModelTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private lateinit var db: DzDatabase
    private lateinit var vm: CalculatorViewModel

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ctx, DzDatabase::class.java).allowMainThreadQueries().build()
        vm = CalculatorViewModel(db.productDao(), db.profitCalculationDao(), ExchangeRateRepository(db.exchangeRateDao()), Json, ctx)
    }
    @After fun tearDown() { db.close(); Dispatchers.resetMain() }

    private suspend fun <T> until(block: suspend () -> T): T = withContext(Dispatchers.Default) { withTimeout(10_000) { block() } }

    @Test fun rateThenFillThenSaveOpenDelete() = runBlocking {
        vm.fillFrom(ProductEntity(kind = ProductKind.PHYSICAL, name = "A", categoryKey = "tools", currency = "EUR",
            supplierPriceMinor = 1_000, sellingPriceMinor = 3_000))
        until { vm.outcomes.first { it[ProductKind.PHYSICAL] == CalcOutcome.MissingRates(setOf(AppCurrency.EUR)) } }

        assertNull(DecimalInput.rateE4("0"))
        // نافذة الأسعار: السكوار لا يختلط بالبنك
        RatesViewModel(ExchangeRateRepository(db.exchangeRateDao())).save(mapOf((AppCurrency.EUR to RateType.PARALLEL) to DecimalInput.rateE4("278")!!, (AppCurrency.EUR to RateType.OFFICIAL) to DecimalInput.rateE4("150,5")!!))
        // نُبقي المراقبة نشطة كما تفعل الشاشة، لأن الحفظ يقرأ آخر نتيجة معروضة
        val screen = CoroutineScope(Dispatchers.Default).launch { vm.outcomes.collect {} }
        until { vm.outcomes.first { it[ProductKind.PHYSICAL] is CalcOutcome.Physical } }

        vm.save(ProductKind.PHYSICAL, " صفقة ")
        val row = until { db.profitCalculationDao().observeAll().first { it.isNotEmpty() } }.single()
        assertEquals("صفقة", row.name); assertEquals(301_000L, row.netProfitMinor) // (30−10)×150.5

        vm.reset(ProductKind.PHYSICAL); vm.selectTab(CalcTab.SAVED)
        vm.open(row)
        assertEquals(CalcTab.PHYSICAL, vm.tab.value)
        assertEquals(MoneyInput("30", AppCurrency.EUR), vm.currentForm(ProductKind.PHYSICAL).money(MoneyField.P_SELLING))

        vm.delete(row.id)
        until { db.profitCalculationDao().observeAll().first { it.isEmpty() } }
        screen.cancel()
    }

    @Test fun unsupportedProductCurrencyIsReported() {
        vm.fillFrom(ProductEntity(kind = ProductKind.PHYSICAL, name = "A", categoryKey = "tools", currency = "GBP", sellingPriceMinor = 5))
        assertNotNull(vm.message.value)
        assertEquals("", vm.currentForm(ProductKind.PHYSICAL).money(MoneyField.P_SELLING).text)
    }
}
