package com.dz.market.feature.discovery

import com.dz.market.domain.util.Bidi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import coil.compose.AsyncImage
import com.dz.market.R
import com.dz.market.core.designsystem.*
import com.dz.market.core.database.entity.DiscoveredListingEntity
import com.dz.market.core.database.entity.MarketplaceEntity
import com.dz.market.core.designsystem.DropdownField
import com.dz.market.core.designsystem.FormDialog
import com.dz.market.core.designsystem.TextInput
import com.dz.market.domain.market.ReferencePrice
import com.dz.market.domain.model.SiteReview
import com.dz.market.domain.quality.ListingQuality
import com.dz.market.domain.util.MoneyFormat
import com.dz.market.feature.sourcemonitor.domain.SourceInput
import com.dz.market.feature.sourcemonitor.ui.SourceDialog
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiscoveryScreen(vm: DiscoveryViewModel = hiltViewModel()) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.disc_tab_listings)) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.disc_tab_sources)) })
        }
        if (tab == 0) ListingsTab(vm) else SourcesTab(vm)
    }
}

@Composable
private fun ListingsTab(vm: DiscoveryViewModel) {
    val listings by vm.listings.collectAsStateWithLifecycle()
    val markets by vm.marketplaces.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle(); val reference by vm.reference.collectAsStateWithLifecycle()
    val filter by vm.sourceFilter.collectAsStateWithLifecycle()
    val names = remember(markets) { markets.associate { it.id to it.name } }
    val uri = LocalUriHandler.current
    val allLabel = stringResource(R.string.disc_all_sources)

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query, onValueChange = vm::setQuery, singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text(stringResource(R.string.disc_search)) },
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)
        )
        DropdownField(
            label = stringResource(R.string.disc_site_label),
            valueText = markets.firstOrNull { it.id == filter }?.name ?: allLabel,
            options = listOf<MarketplaceEntity?>(null) + markets,
            optionLabel = { it?.name ?: allLabel },
            onSelect = { vm.setSource(it?.id) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
        )
        reference?.let { ReferenceCard(it) { u -> runCatching { uri.openUri(u) } } }
        if (listings.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
                Text(stringResource(R.string.disc_empty), textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listings, key = { it.id }) { l ->
                    ListingCard(
                        l, names[l.marketplaceId],
                        onOpen = { runCatching { uri.openUri(l.url) } },
                        onAdd = { vm.addToProducts(l) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReferenceCard(r: ReferencePrice, onOpen: (String) -> Unit) {
    val fmt = remember { DateFormat.getDateInstance(DateFormat.SHORT) }
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(if (r.solid) R.string.ref_title else R.string.ref_title_weak), style = MaterialTheme.typography.titleSmall)
            Text(MoneyFormat.format(r.medianMinor, r.currency), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.ref_range, MoneyFormat.format(r.minMinor, r.currency), MoneyFormat.format(r.maxMinor, r.currency)), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.ref_basis, r.offers, r.sites, fmt.format(Date(r.newestAt))), style = MaterialTheme.typography.bodySmall)
            TextButton({ onOpen(r.cheapest.url) }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.ref_cheapest, Bidi.auto(r.cheapest.site))) }
        }
    }
}

@Composable
private fun ListingCard(l: DiscoveredListingEntity, siteName: String?, onOpen: () -> Unit, onAdd: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (!l.imageUrl.isNullOrBlank())
                    AsyncImage(model = l.imageUrl, contentDescription = null, contentScale = ContentScale.Crop, error = rememberVectorPainter(Icons.Default.Image), modifier = Modifier.fillMaxSize())
                else Icon(Icons.Default.Image, null)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(Bidi.auto(l.title), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    l.priceMinor?.let { MoneyFormat.format(it, l.currency) } ?: stringResource(R.string.disc_price_unknown),
                    style = MaterialTheme.typography.titleSmall
                )
                l.changePercent?.let {
                    Text(
                        stringResource(R.string.disc_change, String.format(Locale.US, "%+.1f", it)),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (it < 0) okColor else MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    stringResource(l.quality.labelRes), style = MaterialTheme.typography.bodySmall,
                    color = when {
                        l.quality == ListingQuality.CONFIRMED -> okColor
                        l.quality.trusted || l.quality == ListingQuality.NO_PRICE -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.error
                    }
                )
                siteName?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Row {
                    TextButton(onClick = onOpen) { Text(stringResource(R.string.disc_open)) }
                    TextButton(onClick = onAdd, enabled = l.productId == null) {
                        Text(stringResource(if (l.productId == null) R.string.disc_add_to_products else R.string.disc_added))
                    }
                }
            }
        }
    }
}

@Composable
private fun SourcesTab(vm: DiscoveryViewModel) {
    val markets by vm.marketplaces.collectAsStateWithLifecycle()
    val uri = LocalUriHandler.current
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    var apiFor by remember { mutableStateOf<MarketplaceEntity?>(null) }
    val apiMessage by vm.apiMessage.collectAsStateWithLifecycle()
    var dialogFor by remember { mutableStateOf<MarketplaceEntity?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(markets, key = { it.id }) { m ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(m.name, style = MaterialTheme.typography.titleMedium)
                    Text(Bidi.ltr(m.baseUrl), style = MaterialTheme.typography.bodySmall)
                    Text(
                        stringResource(m.review.labelRes), style = MaterialTheme.typography.bodyMedium,
                        color = when (m.review) {
                            SiteReview.REAL_DATA, SiteReview.REAL_UNMATCHED -> okColor
                            SiteReview.NOT_REVIEWED, SiteReview.TERMS_FORBID, SiteReview.API_ONLY -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.error
                        }
                    )
                    m.reviewedAt?.let {
                        Text(stringResource(R.string.review_date, dateFmt.format(Date(it))), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(stringResource(policyRes(m.policy)), style = MaterialTheme.typography.bodySmall)
                    if (m.review == SiteReview.API_ONLY) TextButton(onClick = { apiFor = m }) { Text(stringResource(R.string.env_search)) }
                    if (m.policy != "AUTO_PROBE" && m.review != SiteReview.CLOSED)
                        TextButton(onClick = { runCatching { uri.openUri(m.baseUrl) } }) { Text(stringResource(R.string.disc_open)) }
                    if (m.policy == "AUTO_PROBE") {
                        Text(stringResource(statusRes(m.status)), style = MaterialTheme.typography.bodyMedium, color = statusColor(m.status))
                        Row {
                            TextButton(onClick = { vm.check(m) }) { Text(stringResource(R.string.disc_check_now)) }
                            TextButton(onClick = { dialogFor = m }) { Text(stringResource(R.string.disc_add_page)) }
                        }
                    }
                }
            }
        }
    }
    apiFor?.let { m ->
        var term by remember { mutableStateOf("") }
        FormDialog(R.string.env_search, term.isNotBlank(), { apiFor = null }, { vm.searchEnvato(m, term); apiFor = null }) { TextInput(term, { term = it }, R.string.tr_term) }
    }
    apiMessage?.let { msg -> AlertDialog({ vm.apiMessage.value = null }, { TextButton({ vm.apiMessage.value = null }) { Text(stringResource(R.string.ok)) } }, text = { Text(msg) }) }
    dialogFor?.let { m -> SourceDialog(SourceInput(name = m.name), fixedName = true, onTry = vm::preview, onDismiss = { dialogFor = null }) { vm.addPage(m, it); dialogFor = null } }
}

private fun policyRes(p: String) = when (p) {
    "AUTO_PROBE" -> R.string.policy_auto
    "API_KEY_REQUIRED" -> R.string.policy_api
    else -> R.string.policy_manual
}

private fun statusRes(s: String) = when (s) {
    "ACTIVE" -> R.string.status_active
    "REACHABLE" -> R.string.status_reachable
    "BLOCKED" -> R.string.status_blocked
    "DISALLOWED_BY_ROBOTS" -> R.string.status_robots
    "ERROR" -> R.string.status_error
    else -> R.string.status_unverified
}

@Composable
private fun statusColor(s: String) = when (s) {
    "ACTIVE" -> okColor
    "REACHABLE" -> warnColor
    "BLOCKED", "DISALLOWED_BY_ROBOTS", "ERROR" -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}
