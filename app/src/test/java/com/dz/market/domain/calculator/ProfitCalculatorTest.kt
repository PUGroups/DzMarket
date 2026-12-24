package com.dz.market.domain.calculator

import org.junit.Assert.*
import org.junit.Test

/** الأرقام المتوقعة محسوبة يدوياً في التعليقات (بالدينار؛ المبالغ في الكود بالسنتيم). */
class ProfitCalculatorTest {
    private fun da(v: Int) = v * 100L

    @Test fun physicalSimple() {
        // 5000 − 3000 = 2000 ؛ −500 إعلان −400 شحن −100 تغليف = 1000
        val r = ProfitCalculator.physical(PhysicalInput(da(3000), da(5000), da(500), da(400), da(100), orders = 10))
        assertEquals(da(5000), r.revenueMinor); assertEquals(da(2000), r.grossProfitMinor)
        assertEquals(da(1000), r.netProfitMinor); assertEquals(20.0, r.marginPercent!!, 1e-9)
        assertEquals(da(4000), r.breakEvenPriceMinor); assertEquals(da(1500), r.maxAdvertisingMinor)
        assertEquals(da(50_000), r.totalRevenueMinor); assertEquals(da(10_000), r.totalNetProfitMinor)
        assertEquals(100.0, r.successPercent, 1e-9)
    }

    @Test fun physicalRefusedReturnsAndFees() {
        // d=0.8 ، k=0.8×0.9=0.72 ، الراجع 0.28
        // إيراد 7200 ؛ بضاعة 4000×(0.72+0.28×0.5)=3440 ؛ إجمالي 3760
        // شحن 600 + رجوع 300×0.28=84 + تغليف 100 + ثابت 50×0.8=40 ؛ عمولة 10000×0.8×2%=160 ؛ إعلان 800 ؛ أخرى 16
        // صافي = 3760−600−84−100−40−160−800−16 = 1960
        val r = ProfitCalculator.physical(PhysicalInput(
            purchaseMinor = da(4000), sellingMinor = da(10_000), advertisingMinor = da(800), shippingMinor = da(600),
            packagingMinor = da(100), fixedFeeMinor = da(50), returnShippingMinor = da(300), otherMinor = da(16),
            paymentFeeBp = 200, refusedBp = 2000, returnsBp = 1000, unsellableBp = 5000))
        assertEquals(72.0, r.successPercent, 1e-9)
        assertEquals(da(7200), r.revenueMinor); assertEquals(da(3760), r.grossProfitMinor); assertEquals(da(1960), r.netProfitMinor)
        assertEquals(1960 / 7200.0 * 100, r.marginPercent!!, 1e-5)
        assertEquals(da(2760), r.maxAdvertisingMinor)
    }

    @Test fun physicalBreakEvenIsSmallestPriceWithoutLoss() {
        val i = PhysicalInput(da(4000), da(10_000), da(800), da(600), da(100), da(50), da(300), da(17), 275, 1730, 640, 3300)
        val be = ProfitCalculator.physical(i).breakEvenPriceMinor!!
        assertTrue(ProfitCalculator.physical(i.copy(sellingMinor = be)).netProfitMinor >= 0)
        assertTrue(ProfitCalculator.physical(i.copy(sellingMinor = be - 2)).netProfitMinor < 0)
    }

    @Test fun physicalMaxAdvertisingGivesZeroProfit() {
        val i = PhysicalInput(da(4000), da(10_000), da(800), da(600), refusedBp = 2500)
        val max = ProfitCalculator.physical(i).maxAdvertisingMinor
        assertEquals(0L, ProfitCalculator.physical(i.copy(advertisingMinor = max)).netProfitMinor)
    }

    @Test fun physicalLoss() {
        val r = ProfitCalculator.physical(PhysicalInput(da(3000), da(2000), da(100)))
        assertEquals(da(-1100), r.netProfitMinor); assertEquals(-55.0, r.marginPercent!!, 1e-9)
        assertEquals(0L, r.maxAdvertisingMinor); assertEquals(da(3100), r.breakEvenPriceMinor)
    }

    @Test fun physicalEverythingRefused() {
        val r = ProfitCalculator.physical(PhysicalInput(da(3000), da(5000), shippingMinor = da(400), returnShippingMinor = da(200), refusedBp = 10_000))
        assertEquals(0L, r.revenueMinor); assertEquals(da(-600), r.netProfitMinor)
        assertNull(r.marginPercent); assertNull(r.breakEvenPriceMinor)
    }

    @Test fun digitalFull() {
        // مبيعات 2000×100=200000 + اشتراك 500×40=20000 → 220000 ؛ بعد استرداد 5% = 209000
        // اقتناء+رخص (60000+12000)/12=6000 → إجمالي 203000
        // عمولة 10% من 209000 = 20900 ؛ دفع 3% من 220000 = 6600 ؛ ثابت 10×140=1400
        // أدوات 3000 + استضافة 1500 + أخرى 600 + تسويق 30000 → صافي = 203000−20900−6600−1400−3000−1500−600−30000 = 139000
        val i = DigitalInput(da(2000), 100, da(500), 40, da(60_000), da(12_000), 12, da(3000), da(1500), da(30_000), da(600), da(10), 1000, 300, 500)
        val r = ProfitCalculator.digital(i)
        assertEquals(da(220_000), r.grossSalesMinor); assertEquals(da(209_000), r.netSalesMinor)
        assertEquals(da(203_000), r.grossProfitMinor); assertEquals(da(139_000), r.netProfitMinor)
        assertEquals(139.0 / 209 * 100, r.marginPercent!!, 1e-5)
        assertEquals(da(169_000), r.maxMarketingMinor)
        assertEquals(da(20_000), r.mrrMinor); assertEquals(da(240_000), r.arrMinor)
        val be = r.breakEvenPriceMinor!!
        assertTrue(ProfitCalculator.digital(i.copy(priceMinor = be)).netProfitMinor >= 0)
        assertTrue(ProfitCalculator.digital(i.copy(priceMinor = be - 1)).netProfitMinor < 0)
    }

    @Test fun digitalSubscriptionOnlyHasNoUnitBreakEven() {
        val r = ProfitCalculator.digital(DigitalInput(0, 0, da(1000), 10, hostingMinor = da(2000)))
        assertEquals(da(8000), r.netProfitMinor); assertNull(r.breakEvenPriceMinor)
    }

    @Test fun digitalBreakEvenZeroWhenSubscriptionsCoverCosts() =
        assertEquals(0L, ProfitCalculator.digital(DigitalInput(da(100), 5, da(1000), 10, hostingMinor = da(2000))).breakEvenPriceMinor)

    @Test(expected = IllegalArgumentException::class) fun rejectsPercentAbove100() {
        ProfitCalculator.physical(PhysicalInput(1, 1, refusedBp = 10_001))
    }
}
