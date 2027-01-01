package com.tripbook.app.ui.plan

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** R8：计划列表——右上角新增/删除，删除按钮进入批量删除模式。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanListScreen(onOpen: (String) -> Unit) {
    // M1 接 Room Flow；M0 用内存示例数据验证 UI 骨架
    var trips by remember { mutableStateOf(demoTrips()) }
    var batchMode by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }

    Scaffold(topBar = {
        TopAppBar(title = { Text("旅行计划") }, actions = {
            if (batchMode && selected.isNotEmpty()) {
                TextButton(onClick = {
                    trips = trips.filterNot { it.id in selected }; selected.clear(); batchMode = false
                }) { Text("删除(${selected.size})") }
            }
            IconButton(onClick = { batchMode = !batchMode; selected.clear() }) {
                Icon(Icons.Filled.Delete, "批量删除")
            }
            IconButton(onClick = { /* M1: 新建计划对话框 */ }) { Icon(Icons.Filled.Add, "新增") }
        })
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            items(trips, key = { it.id }) { t ->
                Card(onClick = {
                    if (batchMode) { if (t.id in selected) selected.remove(t.id) else selected.add(t.id) }
                    else onOpen(t.id)
                }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (batchMode) Checkbox(checked = t.id in selected, onCheckedChange = {
                            if (it) selected.add(t.id) else selected.remove(t.id)
                        })
                        Column(Modifier.weight(1f)) {
                            Text(t.title, style = MaterialTheme.typography.titleMedium)
                            Text("${t.range} · ${t.days} 天", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("¥${t.cost}", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}

private data class DemoTrip(val id: String, val title: String, val range: String, val days: Int, val cost: Long)
private fun demoTrips() = listOf(
    DemoTrip("lijing", "丽江 8 日", "2026/12/15 – 12/22", 8, 4403),
)
