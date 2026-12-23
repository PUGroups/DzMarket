package com.dz.market.domain.util

object PriceMath {
    /** نسبة التغيّر المئوية بين سعرين (بالوحدة الصغرى). null إذا لا يوجد سعر سابق صالح. */
    fun percentChange(previousMinor: Long?, newMinor: Long): Double? =
        if (previousMinor == null || previousMinor <= 0L) null
        else (newMinor - previousMinor) * 100.0 / previousMinor
}
