package com.tripbook.app.ui.plan

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tripbook.app.data.TripRepo
import com.tripbook.app.data.model.Coord
import com.tripbook.app.data.model.EntryKind
import com.tripbook.app.data.model.Item
import com.tripbook.app.data.model.Trip
import com.tripbook.app.i18n.Lang
import com.tripbook.app.ui.media.MediaImage
import com.tripbook.app.ui.media.MediaThumb
import com.tripbook.app.ui.media.MediaViewerDialog
import com.tripbook.app.ui.media.NoteBlocksView
import com.tripbook.app.ui.media.isVideoName
import com.tripbook.app.util.Val
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/**
 * 详情页：概览（预算分类加和）+ 逐日条 + 迷你日历 + 当天条目卡。
 * 卡片：左侧时间列（开始加粗/结束次行）、大标题、备注折叠 2 行、图片横排最多 3 张 + N、点击进详情页。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanDetailScreen(repo: TripRepo, tripId: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val trip by repo.observeTrip(tripId).collectAsState(initial = null)
    var selDate by remember(tripId) { mutableStateOf("") }
    var editorFor by remember { mutableStateOf<Pair<Item?, String>?>(null) } // (existing|null, date)
    var detail by remember { mutableStateOf<Pair<Item, String>?>(null) }       // 详情面板
    var pendingDelete by remember { mutableStateOf<Pair<Item, String>?>(null) }
    var viewer by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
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

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val t = trip
        if (uri != null && t != null) {
            scope.launch {
                val bytes = repo.exportTripsBundle(listOf(t.id))
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
                Toast.makeText(ctx, Lang.t("data.exportOneDone").replace("{name}", t.title), Toast.LENGTH_SHORT).show()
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

    viewer?.let { (media, idx) ->
        MediaViewerDialog(media, idx, repo.mediaDir(tripId)) { viewer = null }
    }

    pendingDelete?.let { (it, date) ->
        val t = trip
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(Lang.t("common.delete")) },
            text = { Text(Lang.t("entry.deleteConfirm")) },
            confirmButton = {
                TextButton(onClick = {
                    if (t != null) scope.launch { repo.deleteItem(t, it.id) }
                    pendingDelete = null
                }) { Text(Lang.t("common.delete"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(Lang.t("common.cancel")) } },
        )
    }

    if (detail != null && trip != null) {
        val (item, date) = detail!!
        EntryDetailSheet(
            item = item,
            date = date,
            trip = trip!!,
            mediaDir = repo.mediaDir(tripId),
            onDismiss = { detail = null },
            onOpenMedia = { media, idx -> viewer = media to idx },
            onEdit = {
                detail = null
                editorFor = item to date
            },
            onDelete = {
                detail = null
                pendingDelete = item to date
            },
        )
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(trip?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, null) } },
            actions = {
                IconButton(onClick = {
                    val t = trip ?: return@IconButton
                    val safe = t.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "trip" }
                    exportLauncher.launch("$safe.tripbook")
                }) {
                    Icon(Icons.Filled.IosShare, Lang.t("data.exportOne"))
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
                                label = { Text(d.substring(5), fontSize = 13.sp) },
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
                    Text("${dayItems.size} · ¥${Val.fmtMoney(dayItems.sumOf { it.cost })}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            onOpen = { detail = item to selDate },
                            onOpenMedia = { media, idx -> viewer = media to idx },
                            onEdit = { editorFor = item to selDate },
                            onDelete = { pendingDelete = item to selDate },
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
                    Text("¥${Val.fmtMoney(sums[k] ?: 0.0)}", style = MaterialTheme.typography.bodySmall)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Lang.t("overview.total"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text("¥${Val.fmtMoney(t.totalCost)}", color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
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
private fun EntryCard(
    item: Item,
    mediaDir: File,
    onOpen: () -> Unit,
    onOpenMedia: (List<String>, Int) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val media = item.noteBlocks.filter { it.type != "text" && !it.media.isNullOrBlank() }.map { it.media!! }
    val textPreview = item.noteBlocks.filter { it.type == "text" }.mapNotNull { it.content }.joinToString("\n").trim()
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 2.dp, top = 10.dp, bottom = 10.dp)) {
            // ── 左侧时间列 ──
            Column(Modifier.width(52.dp)) {
                Text(
                    item.timeStart,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    lineHeight = 20.sp,
                )
                if (!item.timeEnd.isNullOrBlank()) {
                    Text(
                        item.timeEnd,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 15.sp,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(kindIcon(item.kind), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        item.place,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.5.sp,
                        lineHeight = 22.sp,
                        modifier = Modifier.weight(1f).padding(top = 2.dp),
                    )
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Filled.MoreVert, Lang.t("common.more"))
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(Lang.t("common.edit")) }, onClick = { menu = false; onEdit() })
                            DropdownMenuItem(text = { Text(Lang.t("common.delete")) }, onClick = { menu = false; onDelete() })
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.kind == EntryKind.TRANSPORT && !item.transportMode.isNullOrBlank()) {
                        Text(modeName(item.transportMode), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                    if (item.cost > 0) {
                        if (item.kind == EntryKind.TRANSPORT && !item.transportMode.isNullOrBlank()) Spacer(Modifier.width(8.dp))
                        Text(
                            "¥${Val.fmtMoney(item.cost)}",
                            color = MaterialTheme.colorScheme.tertiary,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                        )
                    }
                }
                if (textPreview.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        textPreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 18.sp,
                    )
                }
                if (media.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        media.take(3).forEachIndexed { idx, name ->
                            Box(
                                Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).clickable { onOpenMedia(media, idx) }
                            ) {
                                MediaThumb(File(mediaDir, name), Modifier.fillMaxSize(), isVideoName(name))
                            }
                        }
                        if (media.size > 3) {
                            Box(
                                Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { onOpenMedia(media, 3) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    Lang.t("entry.photosMore").replace("{n}", (media.size - 3).toString()),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item.coord?.let { c ->
                        AssistChip(
                            onClick = { openAmap(ctx, c) },
                            label = { Text(Lang.t("entry.navigate") + " %.2f, %.2f".format(c.lat, c.lng), fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Filled.Place, null, Modifier.size(14.dp)) },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(Lang.t("entry.tapDetail"), fontSize = 10.5.sp, color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}

/** 点击日程弹出的详情面板：时间/类型/金额/坐标导航 + 完整备注（图文原序）+ 编辑/删除 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryDetailSheet(
    item: Item,
    date: String,
    trip: Trip,
    mediaDir: File,
    onDismiss: () -> Unit,
    onOpenMedia: (List<String>, Int) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val ctx = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val media = item.noteBlocks.filter { it.type != "text" && !it.media.isNullOrBlank() }.map { it.media!! }
    val hasNotes = item.noteBlocks.any { (it.type == "text" && !it.content.isNullOrBlank()) || !it.media.isNullOrBlank() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
        ) {
            if (media.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(14.dp)).clickable { onOpenMedia(media, 0) }) {
                    MediaImage(File(mediaDir, media[0]), Modifier.fillMaxSize(), androidx.compose.ui.layout.ContentScale.Crop)
                    if (media.size > 1) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                        ) {
                            Text(
                                "1 / ${media.size}",
                                color = Color.White,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Text(item.place, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Schedule, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text(
                    buildString {
                        append(date)
                        append("  ")
                        append(item.timeStart)
                        if (!item.timeEnd.isNullOrBlank()) append("–").append(item.timeEnd)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                InfoPill(kindIcon(item.kind), Lang.t("kind.${item.kind.key}"))
                if (item.kind == EntryKind.TRANSPORT && !item.transportMode.isNullOrBlank()) {
                    InfoPill(Icons.Filled.DirectionsBus, modeName(item.transportMode))
                }
                if (item.cost > 0) {
                    InfoPill(Icons.Filled.Payments, "¥${Val.fmtMoney(item.cost)}", color = MaterialTheme.colorScheme.tertiary)
                }
            }
            item.coord?.let { c ->
                Spacer(Modifier.height(10.dp))
                AssistChip(
                    onClick = { openAmap(ctx, c) },
                    label = { Text("${Lang.t("entry.navigate")} · %.4f, %.4f".format(c.lat, c.lng), fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Filled.Place, null, Modifier.size(16.dp)) },
                )
            }
            if (hasNotes) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))
                Text(Lang.t("entry.note"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                NoteBlocksView(item.noteBlocks, mediaDir, onOpenMedia)
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onEdit, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Edit, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(Lang.t("common.edit"))
                }
                OutlinedButton(onClick = onDelete, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Delete, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text(Lang.t("common.delete"), color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun InfoPill(icon: ImageVector, text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(14.dp), tint = color)
            Spacer(Modifier.width(5.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, color = color)
        }
    }
}

fun kindIcon(k: EntryKind): ImageVector = when (k) {
    EntryKind.TRANSPORT -> Icons.Filled.DirectionsBus
    EntryKind.ACTIVITY -> Icons.Filled.Landscape
    EntryKind.MEAL -> Icons.Filled.Restaurant
    EntryKind.OTHER -> Icons.Filled.Place
}

fun modeName(m: String): String = when (m) {
    "bus", "taxi", "train", "flight", "walk", "other" -> Lang.t("mode.$m")
    else -> m
}

fun openAmap(ctx: Context, c: Coord) {
    runCatching {
        val uri = Uri.parse("https://uri.amap.com/marker?position=${c.lng},${c.lat}&coordinate=wgs84&callnative=1")
        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
