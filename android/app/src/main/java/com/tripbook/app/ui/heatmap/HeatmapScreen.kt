package com.tripbook.app.ui.heatmap

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * D3：热力图 = 统计 Tab。指标 × 时间范围两组切换器 + 地图/日历视图区。
 * M0 占位结构；聚合层接口见 docs/05 §D3（输入全部条目 → 指标×范围聚合）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeatmapScreen() {
    var metric by remember { mutableStateOf(0) }
    var range by remember { mutableStateOf(3) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("热力图", style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("💰 消费", "📍 足迹", "🔥 强度", "📝 记录").forEachIndexed { i, label ->
                FilterChip(selected = metric == i, onClick = { metric = i }, label = { Text(label) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("本周", "本月", "今年", "全部", "选年", "选月", "某计划").forEachIndexed { i, label ->
                FilterChip(selected = range == i, onClick = { range = i }, label = { Text(label) })
            }
        }
        ElevatedCard(Modifier.fillMaxWidth().weight(1f)) {
            Box(Modifier.fillMaxSize().padding(16.dp)) {
                Text("地图 / 日历视图区（M2：统一聚合层 + 高德/Apple 地图各端原生渲染）")
            }
        }
    }
}
