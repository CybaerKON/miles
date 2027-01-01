package com.tripbook.app.ui.plan

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** R9：计划详情 = 概览卡 + 横排逐日 chips + 迷你日历（高亮有日程的日期）。M0 结构占位。 */
@Composable
fun PlanDetailScreen(tripId: String) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 概览卡（R12/R14：预算分类自动加和，随条目实时变化）
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("概览 · $tripId", style = MaterialTheme.typography.titleMedium)
                listOf("交通" to 0L, "游玩" to 0L, "吃喝" to 0L, "其他" to 0L).forEach { (k, v) ->
                    Row { Text(k, Modifier.weight(1f)); Text("¥$v") }
                }
                HorizontalDivider()
                Row { Text("总预算", Modifier.weight(1f)); Text("¥0", style = MaterialTheme.typography.titleMedium) }
            }
        }
        // 横排逐日 chips（R9）
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items((15..22).map { "12/$it" }) { d ->
                AssistChip(onClick = { /* 进入当天 */ }, label = { Text(d) })
            }
        }
        // 迷你日历（M1：有日程的日期高亮）
        ElevatedCard(Modifier.fillMaxWidth()) { Text("迷你日历（M1）", Modifier.padding(16.dp)) }
        // 当天页骨架（R15：小摘要 + 正在进行条目）
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("今日摘要（小）", style = MaterialTheme.typography.labelMedium)
                Text("⏱ 正在进行：—（点击跳转条目）", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
