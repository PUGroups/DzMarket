package com.dz.market.feature.pricehistory

import androidx.annotation.StringRes
import com.dz.market.R

private const val DAY = 24L * 60 * 60 * 1000

enum class RangeOption(@StringRes val labelRes: Int, val durationMs: Long?) {
    H24(R.string.range_24h, DAY),
    D7(R.string.range_7d, 7 * DAY),
    D30(R.string.range_30d, 30 * DAY),
    D90(R.string.range_90d, 90 * DAY),
    M6(R.string.range_6m, 182 * DAY),
    M12(R.string.range_12m, 365 * DAY),
    CUSTOM(R.string.range_custom, null)
}
