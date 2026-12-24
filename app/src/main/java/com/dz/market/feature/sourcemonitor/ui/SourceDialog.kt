package com.dz.market.feature.sourcemonitor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dz.market.R

data class SourceInput(
    val name: String, val url: String, val renderJs: Boolean, val waitSelector: String,
    val itemCss: String, val titleCss: String, val priceCss: String
)

/** نافذة إضافة صفحة منتجات. fixedName يثبّت اسم الموقع عند الإضافة من قائمة المواقع. */
@Composable
fun SourceDialog(fixedName: String?, onDismiss: () -> Unit, onAdd: (SourceInput) -> Unit) {
    var name by remember { mutableStateOf(fixedName.orEmpty()) }
    var url by remember { mutableStateOf("") }
    var item by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var render by remember { mutableStateOf(false) }
    var wait by remember { mutableStateOf("") }
    val urlOk = url.startsWith("https://") || url.startsWith("http://")

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { onAdd(SourceInput(name.trim(), url.trim(), render, wait, item, title, price)) },
                enabled = name.isNotBlank() && urlOk
            ) { Text(stringResource(R.string.src_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.src_add_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (fixedName == null)
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.src_name)) }, singleLine = true)
                OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.src_url)) }, singleLine = true)
                Text(stringResource(R.string.src_json_ld_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(item, { item = it }, label = { Text(stringResource(R.string.src_item_selector)) }, singleLine = true)
                OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.src_title_selector)) }, singleLine = true)
                OutlinedTextField(price, { price = it }, label = { Text(stringResource(R.string.src_price_selector)) }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(render, { render = it }); Text(stringResource(R.string.src_render_js))
                }
                if (render) {
                    OutlinedTextField(wait, { wait = it }, label = { Text(stringResource(R.string.src_wait_selector)) }, singleLine = true)
                    Text(stringResource(R.string.src_render_note), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    )
}
