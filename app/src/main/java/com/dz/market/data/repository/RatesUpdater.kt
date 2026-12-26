package com.dz.market.data.repository

import com.dz.market.core.database.ExchangeRateDao
import com.dz.market.core.database.entity.ExchangeRateEntity
import com.dz.market.core.datastore.RatesState
import com.dz.market.core.datastore.SettingsStore
import com.dz.market.domain.calculator.AwrasRates
import com.dz.market.feature.sourcemonitor.data.SourceFetcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** يقرأ أسعار السكوار والبنك من أوراس ويضيف المتغيّر منها إلى السجل. لا يعمل إن أوقفه المستخدم. */
class RatesUpdater @Inject constructor(private val fetcher: SourceFetcher, private val dao: ExchangeRateDao, private val settings: SettingsStore) {
    /** سعر أدخله المستخدم قبل وجود هذه الميزة لا يُستبدل دون أن يفعّلها. */
    suspend fun enabled(): Boolean = settings.rates.first().auto ?: dao.observeCurrent().first().isEmpty()

    /** يعيد true إن قُرئت أسعار صالحة، تغيّرت أم لا. */
    suspend fun update(now: Long = System.currentTimeMillis()): Boolean = withContext(Dispatchers.IO) {
        val page = try {
            if (!fetcher.robotsAllow(fetcher.robotsOf(AwrasRates.URL), AwrasRates.URL)) return@withContext false
            fetcher.get(AwrasRates.URL)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { return@withContext false }
        val found = (if (page.status == 200) AwrasRates.parse(page.body, now) else null) ?: return@withContext false
        if (settings.rates.first().auto == false) return@withContext false // أوقفه المستخدم أثناء القراءة
        val old = dao.observeCurrent().first().associate { (it.currency to it.type) to it.dzdPerUnitE4 }
        val good = found.rates.filter { (k, v) -> AwrasRates.plausible(old[k], v) }
        if (good.isEmpty()) return@withContext false
        good.forEach { (k, v) -> if (v != old[k]) dao.insert(ExchangeRateEntity(currency = k.first, type = k.second, dzdPerUnitE4 = v, recordedAt = now)) }
        settings.saveRates(RatesState(auto = true, publishedAt = found.at))
        true
    }
}
