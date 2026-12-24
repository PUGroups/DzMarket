package com.dz.market.feature.settings

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.dz.market.domain.util.Bidi
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dz.market.R
import com.dz.market.core.backup.BackupManager
import com.dz.market.core.datastore.*
import com.dz.market.core.designsystem.*
import com.dz.market.domain.ai.AiProvider
import com.dz.market.feature.sourcemonitor.data.SourceMonitorDao
import com.dz.market.feature.sourcemonitor.worker.SourceMonitorWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: SettingsStore, private val secrets: SecretStore, private val backup: BackupManager, private val monitor: SourceMonitorDao, @ApplicationContext private val ctx: Context
) : ViewModel() {
    val settings = stateOf(store.flow, null); val secretsPresent = stateOf(secrets.present, emptySet()); val message = MutableStateFlow<Int?>(null)

    fun save(new: AppSettings) = viewModelScope.launch {
        val old = store.current(); store.save(new)
        if (old.wifiOnly != new.wifiOnly || old.checkHours != new.checkHours) {
            monitor.setIntervalForAll(new.checkHours); SourceMonitorWorker.schedule(ctx, new, replace = true)
        }
    }
    fun secret(n: SecretName, value: String) = attempt(R.string.set_key_saved, R.string.set_key_failed) { secrets.put(n, value) }
    fun export(to: Uri) = attempt(R.string.bk_done, R.string.bk_failed) { backup.export(to) }
    fun restore(from: Uri) = viewModelScope.launch {
        val ok = try { backup.restore(from) } catch (e: CancellationException) { throw e } catch (e: Exception) { false }
        if (ok) backup.restart() else message.value = R.string.bk_invalid
    }
    private fun attempt(ok: Int, fail: Int, block: suspend () -> Unit) = viewModelScope.launch {
        message.value = try { block(); ok } catch (e: CancellationException) { throw e } catch (e: Exception) { fail }
    }
}

@Composable
fun SettingsScreen(vm: SettingsViewModel = hiltViewModel()) {
    val loaded by vm.settings.collectAsStateWithLifecycle(); val s = loaded ?: return
    val present by vm.secretsPresent.collectAsStateWithLifecycle(); val message by vm.message.collectAsStateWithLifecycle()
    val ctx = LocalContext.current; val snackbar = remember { SnackbarHostState() }
    message?.let { m -> val t = stringResource(m); LaunchedEffect(m) { snackbar.showSnackbar(t); vm.message.value = null } }
    var restoreFrom by remember { mutableStateOf<Uri?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { if (it != null) vm.export(it) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreFrom = it }
    val full = Modifier.fillMaxWidth()

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Header(R.string.set_look)
            val names = mapOf(ThemeMode.SYSTEM to R.string.set_theme_system, ThemeMode.LIGHT to R.string.set_theme_light, ThemeMode.DARK to R.string.set_theme_dark)
            DropdownField(stringResource(R.string.set_theme), stringResource(names.getValue(s.theme)), ThemeMode.entries, { stringResource(names.getValue(it)) }, { vm.save(s.copy(theme = it)) }, full)
            if (Build.VERSION.SDK_INT >= 33) OutlinedButton({ runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", ctx.packageName, null))) } }) { Text(stringResource(R.string.set_language)) }

            Header(R.string.set_collection)
            Row(full.toggleable(s.wifiOnly, role = Role.Switch) { vm.save(s.copy(wifiOnly = it)) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.set_wifi), Modifier.weight(1f)); Switch(s.wifiOnly, null) }
            DropdownField(stringResource(R.string.set_hours), s.checkHours.toString(), listOf(6, 12, 24, 48), { it.toString() }, { vm.save(s.copy(checkHours = it)) }, full)
            DropdownField(stringResource(R.string.set_alert), Bidi.ltr("${s.alertPercent}%"), listOf(2, 5, 10, 20), { "$it%" }, { vm.save(s.copy(alertPercent = it)) }, full)

            Header(R.string.nav_ai)
            val prov = mapOf(AiProvider.ANTHROPIC to "Claude (Anthropic)", AiProvider.OPENAI_COMPATIBLE to stringResource(R.string.set_ai_compatible))
            DropdownField(stringResource(R.string.set_ai_provider), prov.getValue(s.aiProvider), AiProvider.entries, { prov.getValue(it) }, { p -> if (p != s.aiProvider) { vm.secret(SecretName.AI_KEY, ""); vm.save(s.copy(aiProvider = p, aiUrl = p.defaultUrl, aiModel = p.defaultModel)) } }, full)
            var url by remember(s.aiProvider) { mutableStateOf(s.aiUrl) }; var model by remember(s.aiProvider) { mutableStateOf(s.aiModel) }
            val urlOk = url.trim().startsWith("https://")
            if (s.aiProvider == AiProvider.OPENAI_COMPATIBLE) TextInput(url, { url = it }, R.string.set_ai_url, keyboard = KeyboardType.Uri, error = !urlOk)
            TextInput(model, { model = it }, R.string.set_ai_model)
            Button({ vm.save(s.copy(aiUrl = url, aiModel = model)) }, enabled = urlOk && model.isNotBlank() && (url.trim() != s.aiUrl || model.trim() != s.aiModel)) { Text(stringResource(R.string.save)) }
            SecretField(R.string.set_ai_key, SecretName.AI_KEY in present) { vm.secret(SecretName.AI_KEY, it) }

            Header(R.string.set_apis)
            SecretField(R.string.set_envato, SecretName.ENVATO_TOKEN in present) { vm.secret(SecretName.ENVATO_TOKEN, it) }
            Text(stringResource(R.string.set_keys_note), style = MaterialTheme.typography.bodySmall)

            Header(R.string.bk_title)
            Text(stringResource(R.string.bk_note), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ export.launch("dz-market-${LocalDate.now()}.db") }) { Text(stringResource(R.string.bk_export)) }
                OutlinedButton({ pick.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.bk_restore)) }
            }
        }
    }
    restoreFrom?.let { u -> ConfirmDialog(stringResource(R.string.bk_confirm), R.string.bk_restore, { restoreFrom = null }) { vm.restore(u); restoreFrom = null } }
}

@Composable
private fun Header(t: Int) = Text(stringResource(t), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))

/** لا يعرض المفتاح المحفوظ أبداً: فقط أنه موجود. */
@Composable
private fun SecretField(label: Int, present: Boolean, onSave: (String) -> Unit) {
    var v by remember { mutableStateOf("") }
    OutlinedTextField(v, { v = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(label)) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), supportingText = { Text(stringResource(if (present) R.string.set_key_present else R.string.set_key_absent)) })
    Row {
        TextButton({ onSave(v); v = "" }, enabled = v.isNotBlank()) { Text(stringResource(R.string.save)) }
        if (present) TextButton({ onSave("") }) { Text(stringResource(R.string.calc_delete), color = MaterialTheme.colorScheme.error) }
    }
}
