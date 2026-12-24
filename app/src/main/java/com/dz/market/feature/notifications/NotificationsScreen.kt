package com.dz.market.feature.notifications

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dz.market.R
import com.dz.market.core.database.NotificationDao
import com.dz.market.core.designsystem.EmptyState
import com.dz.market.core.designsystem.stateOf
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

@HiltViewModel
class NotificationsViewModel @Inject constructor(private val dao: NotificationDao) : ViewModel() {
    val items = stateOf(dao.observeAll(), emptyList())
    fun read(id: Long) = viewModelScope.launch { dao.markRead(id) }
    fun readAll() = viewModelScope.launch { dao.markAllRead() }
    fun clearRead() = viewModelScope.launch { dao.deleteRead() }
}

@Composable
fun NotificationsScreen(vm: NotificationsViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    if (items.isEmpty()) { EmptyState(R.string.ntf_empty); return }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row {
                TextButton({ vm.readAll() }, enabled = items.any { !it.read }) { Text(stringResource(R.string.ntf_read_all)) }
                TextButton({ vm.clearRead() }, enabled = items.any { it.read }) { Text(stringResource(R.string.ntf_clear)) }
            }
        }
        items(items, key = { it.id }) { n ->
            Card({ vm.read(n.id) }, Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = if (n.read) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(12.dp)) {
                    Text(n.title, style = MaterialTheme.typography.titleSmall); Text(n.body); Text(fmt.format(Date(n.createdAt)), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
