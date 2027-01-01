package com.tripbook.app.ui.plan

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tripbook.app.data.TripRepo
import com.tripbook.app.i18n.Lang
import kotlinx.coroutines.launch

/** R8：计划列表。点开进详情；长按或点删除图标进入批量选择；右上角 ＋ 新建。 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlanListScreen(repo: TripRepo, onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val list by repo.observeSummaries().collectAsState(initial = emptyList())
    var showNew by remember { mutableStateOf(false) }
    var batch by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var confirmDelete by remember { mutableStateOf(false) }

    if (showNew) {
        NewTripDialog(
            onDismiss = { showNew = false },
            onSave = { title, start, end ->
                scope.launch { repo.createTrip(title, start, end) }
                showNew = false
            })
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(Lang.t("plan.batchDelete")) },
            text = { Text(Lang.t("plan.deleteConfirm")) },
            confirmButton = { TextButton(onClick = {
                val ids = selected.toList()
                scope.launch { repo.deleteTrips(ids) }
                selected.clear(); batch = false; confirmDelete = false
            }) { Text(Lang.t("common.delete")) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(Lang.t("common.cancel")) } },
        )
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(Lang.t("tab.plans")) },
            actions = {
                if (batch) {
                    if (selected.isNotEmpty()) {
                        TextButton(onClick = { confirmDelete = true }) {
                            Text(Lang.t("plan.batchDelete") + " (${selected.size})")
                        }
                    }
                    TextButton(onClick = { batch = false; selected.clear() }) { Text(Lang.t("common.cancel")) }
                } else {
                    IconButton(onClick = { batch = true }) { Icon(Icons.Filled.Delete, Lang.t("plan.batchDelete")) }
                    IconButton(onClick = { showNew = true }) { Icon(Icons.Filled.Add, Lang.t("plan.new")) }
                }
            })
    }) { pad ->
        if (list.isEmpty()) {
            Column(
                Modifier.padding(pad).fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.Luggage, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(12.dp))
                Text(Lang.t("plan.empty"), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                Modifier.padding(pad).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list, key = { it.entity.id }) { s ->
                    val id = s.entity.id
                    Card(
                        modifier = Modifier.fillMaxWidth().combinedClickable(
                            onClick = {
                                if (batch) {
                                    if (id in selected) selected.remove(id) else selected.add(id)
                                } else onOpen(id)
                            },
                            onLongClick = {
                                batch = true
                                if (id !in selected) selected.add(id)
                            },
                        ),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (batch) {
                                Checkbox(
                                    checked = id in selected,
                                    onCheckedChange = { c -> if (c) selected.add(id) else selected.remove(id) },
                                    modifier = Modifier.padding(end = 6.dp),
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(s.entity.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${s.entity.dateStart} – ${s.entity.dateEnd ?: ""} · ${s.dayCount} ${Lang.t("plan.days")} · ${s.itemCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text("¥${s.totalCost}", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewTripDialog(onDismiss: () -> Unit, onSave: (String, String, String?) -> Unit) {
    var title by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("") }
    var end by remember { mutableStateOf("") }
    val dateRe = remember { Regex("^\\d{4}-\\d{2}-\\d{2}$") }
    val ok = title.isNotBlank() && dateRe.matches(start.trim()) && (end.isBlank() || dateRe.matches(end.trim()))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("plan.new")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text(Lang.t("plan.title")) }, singleLine = true)
                OutlinedTextField(start, { start = it }, label = { Text(Lang.t("plan.dateStart")) }, singleLine = true)
                OutlinedTextField(end, { end = it }, label = { Text(Lang.t("plan.dateEnd")) }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = { onSave(title.trim(), start.trim(), end.trim().ifBlank { null }) }) {
                Text(Lang.t("common.save"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Lang.t("common.cancel")) } },
    )
}
