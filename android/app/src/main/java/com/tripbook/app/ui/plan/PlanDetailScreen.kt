package com.tripbook.app.ui.plan

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyItems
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tripbook.app.data.TripRepo
import com.tripbook.app.data.model.Coord
import com.tripbook.app.data.model.EntryKind
import com.tripbook.app.data.model.Item
import com.tripbook.app.data.model.Trip
import com.tripbook.app.i18n.Lang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/** R9-R15：详情 = 概览（自动加和）+ 逐日条 + 迷你日历 + 当天条目（⋮ 编辑/删除）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanDetailScreen(repo: TripRepo, tripId: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val trip by repo.observeTrip(tripId).collectAsState(initial = null)
    var selDate by remember(tripId) { mutableStateOf("") }
    var editorFor by remember { mutableStateOf<Pair<Item?, String>?>(null) } // (existing|null, date)
    var ymState by remember { mutableStateOf(YearMonth.now()) }

    // 首次拿到数据：默认日期 = 今天（在行程内）或最早有日程那天或开始日期
    LaunchedEffect(trip?.id, trip?.dateStart) {
        val t = trip ?: return@LaunchedEffect
        if (selDate.isBlank()) {
            val today = LocalDate.now().toString()
            selDate = when {
                t.days.any { it.date == today } -> today
                today >= t.dateStart && (t.dateEnd == null || today <= t.dateEnd) -> today
                t.days.isNotEmpty() -> t.days.first().date
                else -> t.dateStart
            }
        }
        if (ymState == YearMonth.now()) {
            runCatching { ymState = YearMonth.from(LocalDate.parse(selDate)) }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val t = trip
        if (uri != null && t != null) {
            scope.launch {
                val text = repo.exportTripText(t)
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } }
            }
        }
    }

    editorFor?.let { (existing, date) ->
        val t = trip
        if (t != null) {
            EntryEditorDialog(repo, tripId, date, existing, onDismiss = { editorFor = null }, onSave = { d2, item ->
                scope.launch { repo.upsertItem(t, d2, item) }
                selDate = d2
                editorFor = null
            })
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(trip?.title ?: "", maxLines = 1) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, null) } },
            actions = {
                IconButton(onClick = { exportLauncher.launch("${trip?.title ?: "trip"}.tripbook.json") }) {
                    Icon(Icons.Filled.Share, Lang.t("data.export"))
                }
                IconButton(onClick = { editorFor = null to selDate.ifBlank { trip?.dateStart ?: "" } }) {
                    Icon(Icons.Filled.Add, Lang.t("entry.add"))
                }
            })
    }) { pad ->
        val t = trip
        if (t == null) {
            Box(Modifier.padding(pad).fillMaxSize())
        } else {
            Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp)) {
                Overview(t)
                Spacer(Modifier.height(6.dp))
                if (t.days.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        lazyItems(t.days.map { it.date }) { d ->
                            FilterChip(
                                selected = d == selDate,
                                onClick = {
                                    selDate = d
                                    runCatching { ymState = YearMonth.from(LocalDate.parse(d)) }
                                },
                                label = { Text(d.substring(5), fontSize = 12.sp) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                MiniCal(ymState, t.days.map { it.date }.toSet(), selDate,
                    onPrev = { ymState = ymState.minusMonths(1) },
                    onNext = { ymState = ymState.plusMonths(1) },
                    onSelect = { d -> selDate = d })
                Spacer(Modifier.height(4.dp))

                val dayItems = t.days.firstOrNull { it.date == selDate }?.items ?: emptyList()
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                    Text(selDate.ifBlank { "—" }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Text("${dayItems.size} · ¥${dayItems.sumOf { it.cost }}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (dayItems.isEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Lang.t("day.empty"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Lang.t("day.emptyHint"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                    }
                } else {
                    dayItems.forEach { item ->
                        EntryCard(
                            item = item,
                            mediaDir = repo.mediaDir(tripId),
                            onEdit = { editorFor = item to selDate },
                            onDelete = { scope.launch { repo.deleteItem(t, item.id) } },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Overview(t: Trip) {
    val sums = EntryKind.entries.associateWith { k -> t.days.sumOf { d -> d.items.filter { it.kind == k }.sumOf { it.cost } } }
    Card(shape = RoundedCornerShape(12.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(Lang.t("overview.title"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            EntryKind.entries.forEach { k ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(kindIcon(k), null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(Lang.t("kind.${k.key}"), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Text("¥${sums[k] ?: 0}", style = MaterialTheme.typography.bodySmall)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Lang.t("overview.total"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text("¥${t.totalCost}", color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            }
            Text("${t.days.size} ${Lang.t("plan.days")} · ${t.itemCount} · ${t.photoCount}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun MiniCal(ym: YearMonth, hasData: Set<String>, selected: String, onPrev: () -> Unit, onNext: () -> Unit, onSelect: (String) -> Unit) {
    val first = ym.atDay(1)
    val lead = (first.dayOfWeek.value + 6) % 7
    val dim = ym.lengthOfMonth()
    Card(shape = RoundedCornerShape(12.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrev, modifier = Modifier.size(28.dp)) { Icon(Icons.Filled.KeyboardArrowLeft, null, Modifier.size(18.dp)) }
                Text("${ym.year} · ${ym.monthValue}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(onClick = onNext, modifier = Modifier.size(28.dp)) { Icon(Icons.Filled.KeyboardArrowRight, null, Modifier.size(18.dp)) }
            }
            Row { listOf("一", "二", "三", "四", "五", "六", "日").forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 9.sp, color = MaterialTheme.colorScheme.outline) } }
            val total = lead + dim
            val rows = (total + 6) / 7
            for (r in 0 until rows) {
                Row {
                    for (c in 0..6) {
                        val num = r * 7 + c - lead + 1
                        val ds = "%04d-%02d-%02d".format(ym.year, ym.monthValue, num)
                        val valid = num in 1..dim
                        val isSel = valid && ds == selected
                        val has = valid && ds in hasData
                        Box(
                            Modifier.weight(1f).padding(1.dp).height(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    when {
                                        isSel -> MaterialTheme.colorScheme.primaryContainer
                                        has -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        else -> Color.Transparent
                                    }
                                )
                                .clickable(enabled = valid) { onSelect(ds) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (valid) Text(
                                num.toString(), fontSize = 10.5.sp,
                                color = if (isSel || has) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryCard(item: Item, mediaDir: File, onEdit: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(Lang.t("common.delete")) },
            text = { Text(Lang.t("entry.deleteConfirm")) },
            confirmButton = { TextButton(onClick = { confirm = false; onDelete() }) { Text(Lang.t("common.delete")) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(Lang.t("common.cancel")) } },
        )
    }
    Card(shape = RoundedCornerShape(12.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.timeStart, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.width(38.dp))
                Box(Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    Icon(kindIcon(item.kind), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.place, style = MaterialTheme.typography.bodyMedium)
                    val sub = buildList {
                        if (item.timeEnd != null) add("${item.timeStart}–${item.timeEnd}")
                        if (item.transportMode != null) add(modeName(item.transportMode))
                    }.joinToString(" · ")
                    if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                }
                if (item.cost > 0) Text("¥${item.cost}", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.titleSmall)
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, Lang.t("common.more")) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(Lang.t("common.edit")) }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text(Lang.t("common.delete")) }, onClick = { menu = false; confirm = true })
                    }
                }
            }
            item.noteBlocks.forEach { nb ->
                when (nb.type) {
                    "text" -> if (!nb.content.isNullOrBlank()) {
                        Text(nb.content!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 46.dp, top = 4.dp, end = 8.dp))
                    }
                    "image" -> nb.media?.let { name ->
                        PhotoView(File(mediaDir, name), Modifier.padding(start = 46.dp, top = 6.dp, end = 8.dp).fillMaxWidth().heightIn(max = 170.dp).clip(RoundedCornerShape(8.dp)))
                    }
                }
            }
            item.coord?.let { c ->
                AssistChip(
                    onClick = { openAmap(ctx, c) },
                    label = { Text("导航 %.4f, %.4f".format(c.lat, c.lng), fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Filled.Place, null, Modifier.size(14.dp)) },
                    modifier = Modifier.padding(start = 42.dp, top = 6.dp),
                )
            }
        }
    }
}

@Composable
fun PhotoView(file: File, modifier: Modifier = Modifier) {
    val bmp by produceState<ImageBitmap?>(null, file.path) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull()
        }
    }
    bmp?.let { Image(it, null, modifier, contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
}

fun drawKind(): Unit = Unit

fun kindIcon(k: EntryKind): ImageVector = when (k) {
    EntryKind.TRANSPORT -> Icons.Filled.DirectionsBus
    EntryKind.ACTIVITY -> Icons.Filled.Landscape
    EntryKind.MEAL -> Icons.Filled.Restaurant
    EntryKind.OTHER -> Icons.Filled.Place
}

fun modeName(m: String): String = when (m) {
    "bus", "taxi", "train", "flight", "walk" -> Lang.t("mode.$m")
    else -> m
}

fun openAmap(ctx: Context, c: Coord) {
    runCatching {
        val uri = Uri.parse("https://uri.amap.com/marker?position=${c.lng},${c.lat}&coordinate=wgs84&callnative=1")
        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
