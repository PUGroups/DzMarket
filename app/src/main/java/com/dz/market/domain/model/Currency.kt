package com.dz.market.domain.model

import androidx.annotation.StringRes
import com.dz.market.R

/** العملات المدعومة في الحسابات. كلها بخانتين عشريتين (سنتيم/سنت). */
enum class AppCurrency {
    DZD, EUR, USD;

    companion object {
        fun fromCode(code: String?): AppCurrency? = entries.firstOrNull { it.name.equals(code?.trim(), ignoreCase = true) }
    }
}

/** في الجزائر سعران مختلفان جداً: البنكي الرسمي والسوق الموازية. لا نخلط بينهما. */
enum class RateType(@StringRes val labelRes: Int) {
    OFFICIAL(R.string.rate_official), PARALLEL(R.string.rate_parallel)
}
