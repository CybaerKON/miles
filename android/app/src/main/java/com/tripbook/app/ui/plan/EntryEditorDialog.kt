package com.tripbook.app.ui.plan

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tripbook.app.data.TripRepo
import com.tripbook.app.data.model.EntryKind
import com.tripbook.app.data.model.Item
import com.tripbook.app.data.model.NoteBlock
import com.tripbook.app.i18n.Lang
import com.tripbook.app.ui.media.MediaThumb
import com.tripbook.app.ui.media.isVideoName
import com.tripbook.app.ui.pickers.DateField
import com.tripbook.app.ui.pickers.TimeField
import com.tripbook.app.util.Val
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalTime
import java.util.Locale

/**
 * 条目新建/编辑：日期/时间走二级选择器，数字输入实时过滤校验；
 * 备注为「块列表」——文字块与图片/视频块可任意穿插、互相之间可插入，实现微信文章式图文混排。
 */
@Composable
fun EntryEditorDialog(
    repo: TripRepo,
    tripId: String,
    date: String,
    existing: Item?,
    onDismiss: () -> Unit,
    onSave: (String, Item) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val mediaDir = repo.mediaDir(tripId)
    var d by remember { mutableStateOf(date) }
    var tStart by remember {
        mutableStateOf(
            existing?.timeStart ?: run {
                val now = LocalTime.now()
                "%02d:%02d".format(now.hour, (now.minute / 5) * 5)
            }
        )
    }
    var tEnd by remember { mutableStateOf(existing?.timeEnd ?: "") }
    var hasEnd by remember { mutableStateOf(!existing?.timeEnd.isNullOrBlank()) }
    var place by remember { mutableStateOf(existing?.place ?: "") }
    var kind by remember { mutableStateOf(existing?.kind ?: EntryKind.ACTIVITY) }
    var mode by remember { mutableStateOf(existing?.transportMode ?: "bus") }
    var cost by remember { mutableStateOf(existing?.cost?.takeIf { it > 0 }?.let { Val.fmtMoney(it) } ?: "") }
    var coordText by remember {
        mutableStateOf(existing?.coord?.let { String.format(Locale.US, "%.4f,%.4f", it.lat, it.lng) } ?: "")
    }
    val blocks = remember {
        mutableStateListOf<NoteBlock>().also { l ->
            existing?.noteBlocks?.forEach { nb -> l.add(nb) }
        }
    }
    val copied = remember { mutableListOf<String>() }
    var kindOpen by remember { mutableStateOf(false) }
    var modeOpen by remember { mutableStateOf(false) }
    var insertAt by remember { mutableStateOf<Int?>(null) }
    var insertMenuAt by remember { mutableStateOf<Int?>(null) }

    fun onPicked(uris: List<Uri>) {
        if (uris.isEmpty()) { insertAt = null; return }
        val at = insertAt
        scope.launch {
            val names = uris.mapNotNull { u -> repo.copyMedia(tripId, u) }
            copied.addAll(names)
            val idx0 = (at ?: blocks.size).coerceIn(0, blocks.size)
            names.forEachIndexed { k, name ->
                blocks.add(
                    (idx0 + k).coerceAtMost(blocks.size),
                    NoteBlock(type = if (isVideoName(name)) "video" else "image", media = name),
                )
            }
            insertAt = null
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(9)) { uris -> onPicked(uris) }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(9)) { uris -> onPicked(uris) }

    fun pickImages(at: Int?) {
        insertAt = at
        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun pickVideos(at: Int?) {
        insertAt = at
        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
    }

    fun removeBlock(i: Int) {
        val b = blocks.getOrNull(i) ?: return
        blocks.removeAt(i)
        val name = b.media
        if (name != null && name in copied && blocks.none { it.media == name }) {
            runCatching { File(mediaDir, name).delete() }
        }
    }

    fun cleanupUnused() {
        copied.filter { name -> blocks.none { it.media == name } }.forEach { name ->
            runCatching { File(mediaDir, name).delete() }
        }
    }

    fun cancel() {
        cleanupUnused()
        onDismiss()
    }

    val dateOk = Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(d)
    val timeOk = Regex("^\\d{1,2}:\\d{2}$").matches(tStart)
    val endOk = !hasEnd || Regex("^\\d{1,2}:\\d{2}$").matches(tEnd)
    val placeOk = place.trim().isNotEmpty()
    val costErrKey = if (cost.isNotBlank() && !Val.validMoney(cost)) "val.money" else null
    val coordErrKey = Val.coordErrorKey(coordText)
    val valid = dateOk && timeOk && endOk && placeOk && costErrKey == null && coordErrKey == null

    Dialog(
        onDismissRequest = { cancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 720.dp).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        if (existing == null) Lang.t("entry.add") else Lang.t("entry.edit"),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                    DateField(Lang.t("entry.date"), d, Modifier.fillMaxWidth()) { d = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TimeField(Lang.t("entry.timeStart"), tStart, Modifier.weight(1f)) { tStart = it }
                        if (hasEnd) {
                            TimeField(Lang.t("entry.timeEnd"), tEnd, Modifier.weight(1f)) { tEnd = it }
                            TextButton(onClick = { hasEnd = false; tEnd = "" }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Text(Lang.t("common.clear"), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (!hasEnd) {
                        TextButton(
                            onClick = { hasEnd = true; if (tEnd.isBlank()) tEnd = tStart },
                            contentPadding = PaddingValues(horizontal = 4.dp),
                        ) {
                            Icon(Icons.Filled.Add, null, Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(Lang.t("entry.schedule"), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    OutlinedTextField(
                        place, { place = it.take(120) },
                        label = { Text(Lang.t("entry.place")) },
                        placeholder = { Text(Lang.t("entry.placeHint")) },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // 类型下拉
                    Box {
                        OutlinedButton(onClick = { kindOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("${Lang.t("entry.kind")}：${Lang.t("kind.${kind.key}")}")
                        }
                        DropdownMenu(expanded = kindOpen, onDismissRequest = { kindOpen = false }) {
                            EntryKind.entries.forEach { k ->
                                DropdownMenuItem(text = { Text(Lang.t("kind.${k.key}")) }, onClick = { kind = k; kindOpen = false })
                            }
                        }
                    }
                    if (kind == EntryKind.TRANSPORT) {
                        Box {
                            OutlinedButton(onClick = { modeOpen = true }, modifier = Modifier.fillMaxWidth()) {
                                Text("${Lang.t("entry.transportMode")}：${Lang.t("mode.$mode")}")
                            }
                            DropdownMenu(expanded = modeOpen, onDismissRequest = { modeOpen = false }) {
                                listOf("bus", "taxi", "train", "flight", "walk", "other").forEach { m ->
                                    DropdownMenuItem(text = { Text(Lang.t("mode.$m")) }, onClick = { mode = m; modeOpen = false })
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = cost,
                        onValueChange = { cost = Val.sanitizeDecimal(it) },
                        label = { Text(Lang.t("entry.cost")) },
                        singleLine = true,
                        isError = costErrKey != null,
                        supportingText = costErrKey?.let { k -> { Text(Lang.t(k)) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = coordText,
                        onValueChange = { coordText = Val.sanitizeCoord(it) },
                        label = { Text(Lang.t("entry.coord")) },
                        placeholder = { Text(Lang.t("entry.coordHint")) },
                        singleLine = true,
                        isError = coordErrKey != null,
                        supportingText = coordErrKey?.let { k -> { Text(Lang.t(k)) } },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // ── 备注：图文块列表 ──
                    Spacer(Modifier.height(2.dp))
                    Text(Lang.t("entry.noteBlocks"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (blocks.isEmpty()) {
                        Text(
                            Lang.t("entry.noteEmpty"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                    blocks.forEachIndexed { i, b ->
                        if (b.type == "text") {
                            Row(verticalAlignment = Alignment.Top) {
                                OutlinedTextField(
                                    value = b.content ?: "",
                                    onValueChange = { blocks[i] = b.copy(content = it.take(5000)) },
                                    modifier = Modifier.weight(1f),
                                    placeholder = { Text(Lang.t("entry.addText")) },
                                    minLines = 2,
                                    maxLines = 8,
                                )
                                IconButton(onClick = { removeBlock(i) }) {
                                    Icon(Icons.Filled.Close, Lang.t("entry.removeBlock"), modifier = Modifier.size(18.dp))
                                }
                            }
                        } else {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(64.dp).clip(RoundedCornerShape(6.dp))) {
                                    MediaThumb(File(mediaDir, b.media ?: ""), Modifier.matchParentSize(), b.type == "video")
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    if (b.type == "video") Lang.t("entry.addVideo") else Lang.t("entry.addImage"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = { removeBlock(i) }) {
                                    Icon(Icons.Filled.Close, Lang.t("entry.removeBlock"), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        if (i < blocks.size - 1) {
                            Box {
                                TextButton(
                                    onClick = { insertMenuAt = i + 1 },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp),
                                ) {
                                    Icon(Icons.Filled.Add, null, Modifier.size(14.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text(Lang.t("entry.insertHere"), style = MaterialTheme.typography.labelSmall)
                                }
                                DropdownMenu(expanded = insertMenuAt == i + 1, onDismissRequest = { insertMenuAt = null }) {
                                    DropdownMenuItem(
                                        text = { Text(Lang.t("entry.insertText")) },
                                        onClick = { insertMenuAt = null; blocks.add(i + 1, NoteBlock("text", content = "")) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(Lang.t("entry.insertImage")) },
                                        onClick = { insertMenuAt = null; pickImages(i + 1) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(Lang.t("entry.insertVideo")) },
                                        onClick = { insertMenuAt = null; pickVideos(i + 1) },
                                    )
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { blocks.add(NoteBlock("text", content = "")) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)) {
                            Icon(Icons.Filled.Notes, null, Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(Lang.t("entry.addText"), fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { pickImages(null) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)) {
                            Icon(Icons.Filled.Image, null, Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(Lang.t("entry.addImage"), fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { pickVideos(null) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)) {
                            Icon(Icons.Filled.Movie, null, Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(Lang.t("entry.addVideo"), fontSize = 12.sp)
                        }
                    }

                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { cancel() }) { Text(Lang.t("common.cancel")) }
                        Spacer(Modifier.width(6.dp))
                        Button(
                            enabled = valid,
                            onClick = {
                                cleanupUnused()
                                val outBlocks = blocks.mapNotNull { nb ->
                                    when {
                                        nb.type == "text" -> nb.content?.trim()?.takeIf { it.isNotEmpty() }?.let { NoteBlock("text", content = it) }
                                        !nb.media.isNullOrBlank() -> NoteBlock(nb.type, media = nb.media)
                                        else -> null
                                    }
                                }
                                val item = Item(
                                    id = existing?.id ?: java.util.UUID.randomUUID().toString().replace("-", ""),
                                    kind = kind,
                                    timeStart = tStart,
                                    timeEnd = if (hasEnd && tEnd.isNotBlank()) tEnd else null,
                                    place = place.trim(),
                                    coord = Val.parseCoord(coordText),
                                    cost = Val.parseMoney(cost),
                                    transportMode = if (kind == EntryKind.TRANSPORT) mode else null,
                                    noteBlocks = outBlocks,
                                    updatedAt = TripRepo.nowIso(),
                                )
                                onSave(d, item)
                            },
                        ) { Text(Lang.t("common.save")) }
                    }
                }
            }
        }
    }
}
