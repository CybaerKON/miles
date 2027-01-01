package com.tripbook.app.ui.plan

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tripbook.app.data.TripRepo
import com.tripbook.app.i18n.Lang
import com.tripbook.app.ui.pickers.DateField
import com.tripbook.app.util.Val
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** R8：计划列表。点开进详情；长按或「批量管理」多选 → 导出所选 / 删除所选；单卡 ⋮ 可直接导出此计划。 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlanListScreen(repo: TripRepo, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val list by repo.observeSummaries().collectAsState(initial = emptyList())
    var showNew by remember { mutableStateOf(false) }
    var batch by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var confirmDelete by remember { mutableStateOf(false) }
    var exportIds by remember { mutableStateOf<List<String>>(emptyList()) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val ids = exportIds
        exportIds = emptyList()
        if (uri != null && ids.isNotEmpty()) {
            scope.launch {
                val bytes = repo.exportTripsBundle(ids)
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
                Toast.makeText(ctx, Lang.t("data.exportDone"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun exportTrips(ids: List<String>, name: String) {
        if (ids.isEmpty()) return
        exportIds = ids
        exportLauncher.launch(name)
    }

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
            confirmButton = {
                TextButton(onClick = {
                    val ids = selected.toList()
                    scope.launch { repo.deleteTrips(ids) }
                    selected.clear(); batch = false; confirmDelete = false
                }) { Text(Lang.t("common.delete"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(Lang.t("common.cancel")) } },
        )
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(Lang.t("tab.plans")) },
            actions = {
                if (batch) {
                    if (selected.isNotEmpty()) {
                        TextButton(onClick = {
                            exportTrips(selected.toList(), "Miles-计划-${selected.size}.tripbook")
                        }) { Text(Lang.t("plan.exportSelected").replace("{n}", selected.size.toString())) }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, Lang.t("plan.batchDelete"))
                        }
                    }
                    TextButton(onClick = { batch = false; selected.clear() }) { Text(Lang.t("common.cancel")) }
                } else {
                    IconButton(onClick = { batch = true }) { Icon(Icons.Filled.Checklist, Lang.t("plan.batchManage")) }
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
                    var menu by remember { mutableStateOf(false) }
                    Card(
                        modifier = Modifier.fillMaxWidth().combinedClickable(
                            onClick = {
                                if (batch) {
                                    if (id in selected) selected.remove(id) else selected.add(id)
                                } else onOpen(id)
                            },
                            onLongClick = {
                                if (!batch) batch = true
                                if (id !in selected) selected.add(id)
                            },
                        ),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    ) {
                        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (batch) {
                                Checkbox(
                                    checked = id in selected,
                                    onCheckedChange = { c -> if (c) selected.add(id) else selected.remove(id) },
                                    modifier = Modifier.padding(end = 6.dp),
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(s.entity.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${s.entity.dateStart} – ${s.entity.dateEnd ?: ""} · ${s.dayCount} ${Lang.t("plan.days")} · ${s.itemCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text("¥${Val.fmtMoney(s.totalCost)}", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.titleSmall)
                            if (!batch) {
                                Box {
                                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, Lang.t("common.more")) }
                                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                        DropdownMenuItem(
                                            text = { Text(Lang.t("plan.exportOne")) },
                                            leadingIcon = { Icon(Icons.Filled.IosShare, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                menu = false
                                                val safe = s.entity.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "trip" }
                                                exportTrips(listOf(id), "$safe.tripbook")
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(Lang.t("common.delete")) },
                                            leadingIcon = { Icon(Icons.Filled.Delete, null, Modifier.size(18.dp)) },
                                            onClick = { menu = false; batch = true; selected.clear(); selected.add(id); confirmDelete = true },
                                        )
                                    }
                                }
                            }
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
    var showEnd by remember { mutableStateOf(true) }
    val orderBad = start.isNotBlank() && end.isNotBlank() && end < start
    val ok = title.trim().isNotEmpty() && start.isNotBlank() && !orderBad
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("plan.new")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    title,
                    { title = it.take(100) },
                    label = { Text(Lang.t("plan.title")) },
                    placeholder = { Text(Lang.t("plan.titleHint")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                DateField(Lang.t("plan.dateStart"), start, Modifier.fillMaxWidth()) { start = it }
                if (showEnd) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DateField(Lang.t("plan.dateEnd"), end, Modifier.weight(1f)) { end = it }
                        TextButton(onClick = { showEnd = false; end = "" }) { Text(Lang.t("common.clear"), style = MaterialTheme.typography.labelSmall) }
                    }
                } else {
                    TextButton(onClick = { showEnd = true }) {
                        Icon(Icons.Filled.Add, null, Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(Lang.t("plan.dateEnd"), style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (orderBad) {
                    Text(Lang.t("plan.dateOrder"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                onSave(title.trim(), start.trim(), end.trim().ifBlank { null })
            }) {
                Text(Lang.t("common.save"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Lang.t("common.cancel")) } },
    )
}
