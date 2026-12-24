package com.dz.market.data.repository

import com.dz.market.core.database.ExchangeRateDao
import com.dz.market.core.database.entity.ExchangeRateEntity
import com.dz.market.domain.calculator.RateTable
import com.dz.market.domain.model.AppCurrency
import com.dz.market.domain.model.RateType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class ExchangeRateRepository @Inject constructor(private val dao: ExchangeRateDao) {
    val current: Flow<List<ExchangeRateEntity>> = dao.observeCurrent()
    val history: Flow<List<ExchangeRateEntity>> = dao.observeHistory()

    val tables: Flow<Map<RateType, RateTable>> = current.map { rows ->
        RateType.entries.associateWith { t ->
            RateTable(rows.filter { it.type == t }.associate { it.currency to it.dzdPerUnitE4 })
        }
    }

    suspend fun add(currency: AppCurrency, type: RateType, dzdPerUnitE4: Long) {
        require(currency != AppCurrency.DZD && dzdPerUnitE4 > 0)
        dao.insert(ExchangeRateEntity(currency = currency, type = type, dzdPerUnitE4 = dzdPerUnitE4))
    }
}
