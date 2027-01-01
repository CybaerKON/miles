package com.tripbook.app.ui.heatmap

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tripbook.app.data.TripRepo
import com.tripbook.app.data.db.ItemEntity
import com.tripbook.app.i18n.Lang
import com.tripbook.app.ui.HDivider
import com.tripbook.app.util.Val
import java.time.LocalDate
import java.time.YearMonth

/** D3：热力图 = 统计 Tab。四指标（消费/足迹/强度/记录）× 范围（全部/本周/本月/今年）+ 指定行程本（二级选择页带搜索）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeatmapScreen(repo: TripRepo) {
    val items by repo.observeAllItems().collectAsState(initial = emptyList())
    val trips by repo.observeSummaries().collectAsState(initial = emptyList())
    var metric by remember { mutableStateOf(0) }
    var rangeKey by remember { mutableStateOf("all") }
    var tripFilter by remember { mutableStateOf<String?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }
    var monthAnchor by remember { mutableStateOf(YearMonth.now()) }

    LaunchedEffect(trips, tripFilter) {
        if (tripFilter != null && trips.none { it.entity.id == tripFilter }) tripFilter = null
    }

    val today = LocalDate.now()
    val from: String? = if (tripFilter != null) null else when (rangeKey) {
        "week" -> today.minusDays(((today.dayOfWeek.value + 6) % 7).toLong()).toString()
        "month" -> today.withDayOfMonth(1).toString()
        "year" -> today.withDayOfYear(1).toString()
        else -> null
    }
    val filtered = items.filter { r ->
        (tripFilter == null || r.tripId == tripFilter) && (from == null || r.date >= from)
    }
    val selectedTrip = trips.firstOrNull { it.entity.id == tripFilter }

    if (pickerOpen) {
        TripPickerDialog(
            trips = trips,
            items = items,
            selectedTripId = tripFilter,
            onSelect = { tripFilter = it; pickerOpen = false },
            onDismiss = { pickerOpen = false },
        )
    }

    Scaffold(topBar = { TopAppBar(title = { Text(Lang.t("heat.title")) }) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            Spacer(Modifier.height(4.dp))
            // 行程本选择入口（不把计划全部罗列出来）
            Surface(
                onClick = { pickerOpen = true },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Luggage, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Lang.t("heat.filter.plan"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        Text(
                            selectedTrip?.entity?.title ?: Lang.t("heat.plan.all"),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                    Icon(Icons.Filled.ArrowDropDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf(
                    0 to "heat.metric.cost", 1 to "heat.metric.footprint",
                    2 to "heat.metric.intensity", 3 to "heat.metric.records",
                )) { (idx, key) ->
                    FilterChip(selected = metric == idx, onClick = { metric = idx }, label = { Text(Lang.t(key)) })
                }
            }
            if (tripFilter == null) {
                Spacer(Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val ranges = listOf(
                        "all" to Lang.t("heat.range.all"),
                        "week" to Lang.t("heat.range.week"),
                        "month" to Lang.t("heat.range.month"),
                        "year" to Lang.t("heat.range.year"),
                    )
                    items(ranges) { (k, label) ->
                        FilterChip(selected = rangeKey == k, onClick = { rangeKey = k }, label = { Text(label) })
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    Text(
                        Lang.t("heat.plan.selected").replace("{name}", selectedTrip?.entity?.title ?: ""),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { tripFilter = null }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text(Lang.t("heat.plan.all"), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            if (filtered.isEmpty()) {
                Text(Lang.t("heat.empty"), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp))
            } else when (metric) {
                0 -> CostView(filtered)
                1 -> FootprintView(filtered)
                2 -> IntensityView(filtered, monthAnchor) { monthAnchor = it }
                3 -> RecordsView(filtered)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CostView(items: List<ItemEntity>) {
    val byPlace = items.groupBy { it.place }.mapValues { e -> e.value.sumOf { it.cost } }
        .entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(10)
    val max = byPlace.maxOfOrNull { it.value } ?: 1.0
    Text(Lang.t("heat.cost.byPlace"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    Card(shape = RoundedCornerShape(12.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            byPlace.forEach { (place, sum) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(place, Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.bodySmall)
                    Text("¥${Val.fmtMoney(sum)}", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp))
                    Box(Modifier.width(90.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth((sum / max).toFloat().coerceIn(0f, 1f)).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.tertiary))
                    }
                }
            }
        }
    }
}

@Composable
private fun FootprintView(items: List<ItemEntity>) {
    val byPlace = items.groupBy { it.place }.mapValues { it.value.size }.entries.sortedByDescending { it.value }
    Text(Lang.t("heat.footprint.count").replace("{n}", byPlace.size.toString()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    Card(shape = RoundedCornerShape(12.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            byPlace.take(20).forEach { (place, n) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(place, Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.bodySmall)
                    Text(Lang.t("heat.footprint.visits").replace("{n}", n.toString()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun IntensityView(items: List<ItemEntity>, ym: YearMonth, onChange: (YearMonth) -> Unit) {
    val byDay = items.groupBy { it.date }.mapValues { it.value.size }
    val sumByDay = items.groupBy { it.date }.mapValues { e -> e.value.sumOf { it.cost } }
    val max = byDay.values.maxOrNull() ?: 1
    Text(Lang.t("heat.intensity.byDay"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    Card(shape = RoundedCornerShape(12.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onChange(ym.minusMonths(1)) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Filled.KeyboardArrowLeft, null, Modifier.size(18.dp)) }
                Text("${ym.year} · ${ym.monthValue}", style = MaterialTheme.typography.labelMedium)
                IconButton(onClick = { onChange(ym.plusMonths(1)) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Filled.KeyboardArrowRight, null, Modifier.size(18.dp)) }
            }
            Row { listOf("一", "二", "三", "四", "五", "六", "日").forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 9.sp, color = MaterialTheme.colorScheme.outline) } }
            val first = ym.atDay(1)
            val lead = (first.dayOfWeek.value + 6) % 7
            val dim = ym.lengthOfMonth()
            val rows = (lead + dim + 6) / 7
            for (r in 0 until rows) {
                Row {
                    for (c in 0..6) {
                        val num = r * 7 + c - lead + 1
                        val valid = num in 1..dim
                        val ds = if (valid) "%04d-%02d-%02d".format(ym.year, ym.monthValue, num) else ""
                        val cnt = if (valid) (byDay[ds] ?: 0) else 0
                        val alpha = if (cnt > 0) 0.18f + 0.72f * (cnt.toFloat() / max) else 0f
                        Box(
                            Modifier.weight(1f).padding(1.5.dp).height(30.dp).clip(RoundedCornerShape(6.dp))
                                .background(if (cnt > 0) MaterialTheme.colorScheme.primary.copy(alpha = alpha) else MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (valid) Text(num.toString(), fontSize = 10.sp, color = if (alpha > 0.45f) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(Lang.t("heat.intensity.top"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(4.dp))
    Card(shape = RoundedCornerShape(12.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            byDay.entries.sortedByDescending { it.value }.take(5).forEach { (date, n) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(date, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Text("$n 条 · ¥${Val.fmtMoney(sumByDay[date] ?: 0.0)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun RecordsView(items: List<ItemEntity>) {
    val byPlace = items.groupBy { it.place }.mapValues { e ->
        e.value.sumOf { it.noteJson.length / 8 + it.noteJson.split("\"image\"").size.minus(1) * 12 }
    }.entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(10)
    Text(Lang.t("heat.records.byPlace"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    if (byPlace.isEmpty()) {
        Text(Lang.t("heat.empty"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        Card(shape = RoundedCornerShape(12.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                byPlace.forEach { (place, score) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(place, Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.bodySmall)
                        Text(Lang.t("heat.records.score").replace("{n}", score.toString()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

/** 行程本二级选择页：顶部搜索栏，按「计划名」或「行程中的条目名」搜索并关联到所属计划 */
@Composable
private fun TripPickerDialog(
    trips: List<TripRepo.TripSummary>,
    items: List<ItemEntity>,
    selectedTripId: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var q by remember { mutableStateOf("") }
    val placesByTrip = remember(items) {
        items.groupBy { it.tripId }.mapValues { e -> e.value.map { it.place }.filter { it.isNotBlank() }.distinct() }
    }
    val query = q.trim()
    val filtered = if (query.isEmpty()) trips else trips.filter { s ->
        s.entity.title.contains(query, true) || (placesByTrip[s.entity.id]?.any { it.contains(query, true) } == true)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth().padding(14.dp).fillMaxHeight(0.86f),
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Lang.t("heat.plan.finding"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, Lang.t("common.close")) }
                }
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it.take(60) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(Lang.t("heat.plan.searchHint")) },
                    leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (q.isNotEmpty()) {
                            IconButton(onClick = { q = "" }) { Icon(Icons.Filled.Close, Lang.t("common.clear"), Modifier.size(18.dp)) }
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
                if (query.isEmpty()) {
                    Text(
                        Lang.t("heat.plan.count").replace("{n}", trips.size.toString()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                    )
                }
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                    if (query.isEmpty()) {
                        PickRow(
                            title = Lang.t("heat.plan.all"),
                            sub = Lang.t("heat.plan.count").replace("{n}", trips.size.toString()),
                            selected = selectedTripId == null,
                            onClick = { onSelect(null) },
                        )
                        HDivider()
                    }
                    filtered.forEach { s ->
                        val matchedItems = if (query.isEmpty()) emptyList()
                        else (placesByTrip[s.entity.id] ?: emptyList()).filter { it.contains(query, true) }.take(4)
                        val sub = if (matchedItems.isNotEmpty()) {
                            Lang.t("heat.plan.matchItem").replace("{items}", matchedItems.joinToString("、"))
                        } else {
                            "${s.entity.dateStart} – ${s.entity.dateEnd ?: ""} · ${s.dayCount} ${Lang.t("plan.days")} · ${s.itemCount}"
                        }
                        PickRow(
                            title = s.entity.title,
                            sub = sub,
                            selected = selectedTripId == s.entity.id,
                            onClick = { onSelect(s.entity.id) },
                        )
                        HDivider()
                    }
                    if (filtered.isEmpty() && query.isNotEmpty()) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                            Text(Lang.t("heat.plan.noMatch"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickRow(title: String, sub: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
        if (selected) Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
    }
}
