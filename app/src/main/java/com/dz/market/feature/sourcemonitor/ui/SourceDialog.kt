package com.dz.market.feature.sourcemonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.dz.market.R
import com.dz.market.domain.extraction.ExtractionMethod
import com.dz.market.domain.util.Bidi
import com.dz.market.domain.util.MoneyFormat
import com.dz.market.feature.sourcemonitor.data.PreviewProblem
import com.dz.market.feature.sourcemonitor.data.SourcePreview
import com.dz.market.feature.sourcemonitor.domain.FetchMethod
import com.dz.market.feature.sourcemonitor.domain.SourceInput
import kotlinx.coroutines.launch

/** إضافة مصدر أو تعديله. «متقدم» يحدد طريقة الجلب ومكان الاسم والسعر والصورة، و«جرّب» يعرض ما سيُستخرج فعلاً قبل الحفظ. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourceDialog(
    initial: SourceInput, isNew: Boolean = true, fixedName: Boolean = false,
    onTry: suspend (SourceInput) -> SourcePreview, onDismiss: () -> Unit, onSave: (SourceInput) -> Unit
) {
    var i by remember { mutableStateOf(initial) }
    var advanced by remember { mutableStateOf(initial.method != FetchMethod.AUTO || initial.item.isNotBlank()) }
    var trying by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<SourcePreview?>(null) }
    val scope = rememberCoroutineScope()
    fun set(n: SourceInput) { i = n; result = null }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onSave(i) }, enabled = i.valid && !trying) { Text(stringResource(if (isNew) R.string.src_add else R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(if (isNew) R.string.src_add_title else R.string.src_edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!fixedName) OutlinedTextField(i.name, { i = i.copy(name = it) }, label = { Text(stringResource(R.string.src_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                CodeField(i.url, R.string.src_url, error = i.url.isNotBlank() && !i.urlOk) { set(i.copy(url = it)) }

                TextButton(onClick = { advanced = !advanced }, contentPadding = PaddingValues(0.dp)) { Text((if (advanced) "− " else "+ ") + stringResource(R.string.src_advanced)) }
                if (advanced) Advanced(i, ::set)

                if (!isNew) {
                    Text(stringResource(R.string.src_interval), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (listOf(12, 24, 72, 168) + initial.intervalHours).distinct().sorted().forEach { h ->
                            FilterChip(i.intervalHours == h, { i = i.copy(intervalHours = h) }, { Text(stringResource(R.string.src_hours, h)) })
                        }
                    }
                    Row(Modifier.fillMaxWidth().toggleable(i.enabled, role = Role.Switch) { i = i.copy(enabled = it) }, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.src_enabled), Modifier.weight(1f)); Switch(i.enabled, null)
                    }
                }

                OutlinedButton(
                    onClick = {
                        trying = true; result = null
                        scope.launch { try { val r = onTry(i); if (r.needsJs) i = i.copy(method = FetchMethod.JS); result = r } finally { trying = false } }
                    },
                    enabled = !trying && i.copy(name = "x").valid, modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(if (trying) R.string.src_trying else R.string.src_try)) }
                if (trying) LinearProgressIndicator(Modifier.fillMaxWidth())
                result?.let { Preview(it) }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Advanced(i: SourceInput, set: (SourceInput) -> Unit) {
    // حقول JSON لا تصلح selectors والعكس
    fun method(m: FetchMethod) = if (m == i.method) i else if ((m == FetchMethod.JSON) != (i.method == FetchMethod.JSON)) i.copy(method = m, item = "", title = "", price = "", image = "", link = "") else i.copy(method = m)
    Column(Modifier.selectableGroup()) {
        listOf(
            Triple(FetchMethod.AUTO, R.string.src_auto, R.string.src_auto_note), Triple(FetchMethod.JSON, R.string.src_json, R.string.src_json_note),
            Triple(FetchMethod.JS, R.string.src_js, R.string.src_render_note)
        ).forEach { (m, name, note) ->
            Row(Modifier.fillMaxWidth().selectable(i.method == m, role = Role.RadioButton) { set(method(m)) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(i.method == m, null, Modifier.padding(end = 12.dp))
                Column { Text(stringResource(name)); Text(stringResource(note), style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
    val json = i.method == FetchMethod.JSON
    if (json) {
        Text(stringResource(R.string.src_preset), style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip({ set(i.shopify()) }, { Text("Shopify") }, enabled = i.urlOk)
            AssistChip({ set(i.wooCommerce()) }, { Text("WooCommerce") }, enabled = i.urlOk)
        }
    } else Text(stringResource(R.string.src_fields_note), style = MaterialTheme.typography.bodySmall)
    if (i.method == FetchMethod.JS) CodeField(i.wait, R.string.src_wait_selector, i.badSelector(i.wait)) { set(i.copy(wait = it)) }
    CodeField(i.item, if (json) R.string.src_json_list else R.string.src_item_selector, i.missingItem || i.badSelector(i.item)) { set(i.copy(item = it)) }
    CodeField(i.title, if (json) R.string.src_json_title else R.string.src_title_selector, i.badSelector(i.title)) { set(i.copy(title = it)) }
    CodeField(i.image, if (json) R.string.src_json_image else R.string.src_image_selector, i.badSelector(i.image)) { set(i.copy(image = it)) }
    CodeField(i.price, if (json) R.string.src_json_price else R.string.src_price_selector, i.badSelector(i.price)) { set(i.copy(price = it)) }
    CodeField(i.link, if (json) R.string.src_json_link else R.string.src_link_selector, i.badSelector(i.link)) { set(i.copy(link = it)) }
    if (i.missingItem || i.missingJson) Text(stringResource(if (json) R.string.src_need_json else R.string.src_need_item), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}

/** الروابط والـ selectors تُكتب من اليسار دائماً. */
@Composable
private fun CodeField(value: String, label: Int, error: Boolean = false, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, label = { Text(stringResource(label)) }, singleLine = true, isError = error,
        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr), modifier = Modifier.fillMaxWidth())

@Composable
private fun Preview(r: SourcePreview) {
    val problem = when (r.problem) {
        PreviewProblem.TERMS -> stringResource(R.string.src_try_terms, Bidi.auto(r.detail))
        PreviewProblem.ROBOTS -> stringResource(R.string.src_try_robots)
        PreviewProblem.BLOCKED -> stringResource(R.string.src_try_blocked, Bidi.auto(r.detail))
        PreviewProblem.HTTP, PreviewProblem.LOAD -> stringResource(R.string.src_try_load, Bidi.auto(r.detail))
        null -> if (r.items.isEmpty()) stringResource(R.string.src_try_none) else null
    }
    if (problem != null) { Text(problem, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium); return }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.src_try_ok, r.items.size, r.items.count { it.imageUrl != null }, r.items.count { it.priceMinor != null }), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.src_try_via, when (r.method) {
            ExtractionMethod.JSON_API -> "JSON API"; ExtractionMethod.JSON_LD -> "JSON-LD"; ExtractionMethod.MICRODATA -> "Microdata"; ExtractionMethod.SELECTORS -> "CSS"; else -> "HTML"
        }), style = MaterialTheme.typography.bodySmall)
        if (r.needsJs) Text(stringResource(R.string.src_try_js), style = MaterialTheme.typography.bodySmall)
        if (r.imagesProtected) Text(stringResource(R.string.src_try_protected), style = MaterialTheme.typography.bodySmall)
        r.items.take(3).forEach { l ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    if (l.imageUrl == null) Icon(Icons.Default.Image, null)
                    else AsyncImage(l.imageUrl, null, Modifier.fillMaxSize(), error = rememberVectorPainter(Icons.Default.Image), contentScale = ContentScale.Crop)
                }
                Column {
                    Text(Bidi.auto(l.title), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(l.priceMinor?.let { MoneyFormat.format(it, l.currency) } ?: stringResource(R.string.disc_price_unknown), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
