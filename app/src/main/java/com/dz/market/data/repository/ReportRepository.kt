package com.dz.market.data.repository

import android.content.Context
import com.dz.market.R
import com.dz.market.core.database.*
import com.dz.market.domain.market.CompetitionAnalyzer
import com.dz.market.domain.model.Categories
import com.dz.market.domain.model.RateType
import com.dz.market.domain.report.*
import com.dz.market.domain.util.ProfitEstimate
import com.dz.market.feature.competition.competitors
import com.dz.market.feature.sourcemonitor.data.SourceMonitorDao
import com.dz.market.feature.suppliers.rankOffers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

enum class ReportSection(val titleRes: Int) {
    PRODUCTS(R.string.rep_products), PRICES(R.string.nav_price_history), SUPPLIERS(R.string.sup_compare),
    COMPETITION(R.string.nav_competition), CALCULATIONS(R.string.nav_calculator), SOURCES(R.string.sm_title_health)
}

class ReportRepository @Inject constructor(
    @ApplicationContext private val ctx: Context, private val products: ProductDao, private val history: PriceHistoryDao, private val suppliers: SupplierDao,
    private val calculations: ProfitCalculationDao, private val discovery: DiscoveryDao, private val listings: ListingDao, private val markets: MarketplaceDao,
    private val sources: SourceMonitorDao, private val rates: ExchangeRateRepository
) {
    private val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)
    private fun date(ms: Long?) = text(ms?.let { fmt.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) })
    private fun pct(v: Double?) = if (v == null) text("") else Cell.Num(String.format(Locale.US, "%.2f", v))
    private fun s(id: Int) = ctx.getString(id)

    suspend fun build(sections: Set<ReportSection>): List<ReportTable> = ReportSection.entries.filter { it in sections }.map { table(it) }

    private suspend fun table(sec: ReportSection): ReportTable {
        val all = products.allActive(); val name = all.associate { it.id to it.name }
        return when (sec) {
            ReportSection.PRODUCTS -> ReportTable(s(sec.titleRes),
                listOf(R.string.field_name, R.string.field_category, R.string.cmp_price, R.string.cmp_supplier, R.string.field_shipping, R.string.field_currency, R.string.cmp_margin, R.string.field_competition, R.string.field_availability, R.string.field_origin, R.string.field_source_url).map(::s),
                all.map { p -> listOf(text(p.name), text(Categories.labelRes(p.kind, p.categoryKey)?.let(::s)), money(p.sellingPriceMinor), money(p.supplierPriceMinor), money(p.shippingMinor), text(p.currency),
                    pct(ProfitEstimate.marginPercent(p.sellingPriceMinor, p.supplierPriceMinor, p.shippingMinor)), text(p.competition?.let { s(it.labelRes) }), text(s(p.availability.labelRes)), text(s(p.dataOrigin.labelRes)), text(p.sourceUrl)) })
            ReportSection.PRICES -> ReportTable(s(sec.titleRes), listOf(R.string.ph_product, R.string.rep_date, R.string.ph_price_field, R.string.field_currency, R.string.rep_change, R.string.rep_source, R.string.rep_seller, R.string.field_origin).map(::s),
                history.allForReport().filter { it.productId in name }.map { h -> listOf(text(name[h.productId]), date(h.recordedAt), money(h.priceMinor), text(h.currency), pct(h.changePercent), text(h.sourceId), text(h.seller), text(s(h.verification.labelRes))) })
            ReportSection.SUPPLIERS -> ReportTable(s(sec.titleRes), listOf(R.string.ph_product, R.string.nav_suppliers, R.string.calc_purchase, R.string.sup_ship_unit, R.string.field_currency, R.string.rep_total_dzd, R.string.sup_min_qty, R.string.rep_date).map(::s),
                rankOffers(all, suppliers.observeAll().first(), suppliers.observeCurrentOffers().first(), tables()).flatMap { po -> po.offers.map { r ->
                    listOf(text(po.product.name), text(r.supplier.name), money(r.offer.priceMinor), money(r.offer.shippingMinor), text(r.offer.currency), money(r.totalDzd), num(r.offer.minQuantity), date(r.offer.recordedAt)) } })
            ReportSection.COMPETITION -> {
                val found = discovery.observeAll().first(); val sites = markets.all().associate { it.id to it.name }; val t = tables()
                ReportTable(s(sec.titleRes), listOf(R.string.ph_product, R.string.comp_listings, R.string.comp_sellers, R.string.ph_stat_min, R.string.comp_median, R.string.ph_stat_avg, R.string.ph_stat_max, R.string.field_currency, R.string.field_competition).map(::s),
                    all.map { p ->
                        val r = CompetitionAnalyzer.analyze(competitors(p, p.name, found, listings.observeForProduct(p.id).first(), t, sites), p.sellingPriceMinor, System.currentTimeMillis())
                        listOf(text(p.name), num(r.listings), num(r.sellers), money(r.minMinor), money(r.medianMinor), money(r.avgMinor), money(r.maxMinor), text(p.currency), text(r.level?.let { s(it.labelRes) } ?: s(R.string.comp_no_data)))
                    })
            }
            ReportSection.CALCULATIONS -> ReportTable(s(sec.titleRes), listOf(R.string.field_name, R.string.rep_date, R.string.calc_r_net, R.string.field_currency, R.string.cmp_margin).map(::s),
                calculations.observeAll().first().map { c -> listOf(text(c.name), date(c.createdAt), money(c.netProfitMinor), text(c.currency.name), pct(c.marginPercent)) })
            ReportSection.SOURCES -> ReportTable(s(sec.titleRes), listOf(R.string.field_name, R.string.src_url, R.string.rep_health, R.string.rep_verdict, R.string.rep_date).map(::s),
                sources.sources().first().map { x -> listOf(text(x.name), text(x.url), num(x.healthScore), text(sources.observations(x.sourceId).firstOrNull()?.let { s(it.verdict.labelRes) }), date(x.lastCheckedAt)) })
        }
    }

    private suspend fun tables() = rates.tables.first().let { t -> RateType.entries.mapNotNull { t[it] } }
}
