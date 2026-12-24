package com.dz.market.feature.reports

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dz.market.R
import com.dz.market.data.repository.ReportRepository
import com.dz.market.data.repository.ReportSection
import com.dz.market.domain.report.CsvWriter
import com.dz.market.domain.report.XlsxWriter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject

enum class ReportFormat(val mime: String, val ext: String, val label: String) {
    PDF("application/pdf", "pdf", "PDF"), XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx", "Excel"), CSV("text/csv", "csv", "CSV")
}

@HiltViewModel
class ReportsViewModel @Inject constructor(private val repo: ReportRepository, @ApplicationContext private val ctx: Context) : ViewModel() {
    val message = MutableStateFlow<Int?>(null); val busy = MutableStateFlow(false)

    fun export(sections: Set<ReportSection>, format: ReportFormat, to: Uri, title: String, rtl: Boolean) = viewModelScope.launch {
        busy.value = true
        message.value = try {
            withContext(Dispatchers.IO) {
                val tables = repo.build(sections)
                (ctx.contentResolver.openOutputStream(to, "wt") ?: throw IOException()).use { o ->
                    when (format) {
                        ReportFormat.PDF -> PdfWriter.write(title, tables, o, rtl)
                        ReportFormat.XLSX -> XlsxWriter.write(tables, o, rtl)
                        ReportFormat.CSV -> o.write(CsvWriter.write(tables).toByteArray())
                    }
                }
            }
            R.string.rep_done
        } catch (e: CancellationException) { throw e } catch (e: Exception) { R.string.rep_failed }
        busy.value = false
    }
}

@Composable
fun ReportsScreen(vm: ReportsViewModel = hiltViewModel()) {
    val message by vm.message.collectAsStateWithLifecycle(); val busy by vm.busy.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf(ReportSection.entries.toSet()) }
    val title = stringResource(R.string.app_name) + " — " + LocalDate.now(); val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val launchers = ReportFormat.entries.associateWith { f ->
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(f.mime)) { uri -> if (uri != null) vm.export(chosen, f, uri, title, rtl) }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.rep_choose), style = MaterialTheme.typography.titleMedium)
        ReportSection.entries.forEach { s ->
            Row(Modifier.fillMaxWidth().toggleable(s in chosen, role = Role.Checkbox) { on -> chosen = if (on) chosen + s else chosen - s }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(s in chosen, null); Spacer(Modifier.width(8.dp)); Text(stringResource(s.titleRes))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportFormat.entries.forEach { f -> Button({ launchers.getValue(f).launch("dz-market-${LocalDate.now()}.${f.ext}") }, enabled = chosen.isNotEmpty() && !busy) { Text(f.label) } }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { Text(stringResource(it)) }
        Text(stringResource(R.string.rep_note), style = MaterialTheme.typography.bodySmall)
    }
}
