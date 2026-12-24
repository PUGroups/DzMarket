package com.dz.market.core.designsystem

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dz.market.R
import com.dz.market.core.database.entity.ProductEntity
import kotlinx.coroutines.flow.*

fun <T> ViewModel.stateOf(flow: Flow<T>, initial: T): StateFlow<T> = flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initial)

/** null = لم تُقرأ القاعدة بعد، حتى لا نعرض «لا توجد بيانات» أثناء التحميل. */
fun <T> ViewModel.loadingStateOf(flow: Flow<T>): StateFlow<T?> = flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

@Composable
fun EmptyState(text: Int, modifier: Modifier = Modifier) =
    Box(modifier.fillMaxSize().padding(24.dp), Alignment.Center) { Text(stringResource(text), textAlign = TextAlign.Center) }

/** القيمة من اليسار لليمين دائماً حتى تظهر الإشارة في مكانها داخل الواجهة العربية. */
@Composable
fun InfoRow(label: String, value: String, error: Boolean = false) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Ltr), color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }

@Composable
fun TextInput(value: String, onChange: (String) -> Unit, label: Int, modifier: Modifier = Modifier.fillMaxWidth(), keyboard: KeyboardType = KeyboardType.Text, error: Boolean = false) =
    OutlinedTextField(value, onChange, modifier, label = { Text(stringResource(label)) }, singleLine = true, isError = error, keyboardOptions = KeyboardOptions(keyboardType = keyboard))

@Composable
fun ProductPicker(products: List<ProductEntity>, selected: ProductEntity?, modifier: Modifier = Modifier.fillMaxWidth(), onSelect: (ProductEntity) -> Unit) =
    DropdownField(stringResource(R.string.ph_product), selected?.name ?: "…", products, { it.name }, onSelect, modifier)

@Composable
fun FormDialog(title: Int, canSave: Boolean, onDismiss: () -> Unit, onSave: () -> Unit, content: @Composable ColumnScope.() -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, title = { Text(stringResource(title)) },
    text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content) },
    confirmButton = { TextButton(onClick = onSave, enabled = canSave) { Text(stringResource(R.string.save)) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
)

@Composable
fun ConfirmDialog(text: String, action: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, text = { Text(text) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(action), color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
)

/** يفتح رابطاً أو هاتفاً أو بريداً، ولا ينهار إن لم يوجد تطبيق مناسب. */
@Composable
fun rememberOpener(): (String) -> Unit {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    return remember(uri) { { s -> runCatching { uri.openUri(s) } } }
}
