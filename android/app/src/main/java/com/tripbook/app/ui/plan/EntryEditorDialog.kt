package com.tripbook.app.ui.plan

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.tripbook.app.data.TripRepo
import com.tripbook.app.data.model.Coord
import com.tripbook.app.data.model.EntryKind
import com.tripbook.app.data.model.Item
import com.tripbook.app.data.model.NoteBlock
import com.tripbook.app.i18n.Lang
import kotlinx.coroutines.launch

/** 条目新建/编辑。M1 备注形态：一个文字块（在前）+ 若干图片（在后）；图片复制进该旅程 media/。 */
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
    var d by remember { mutableStateOf(date) }
    var tStart by remember { mutableStateOf(existing?.timeStart ?: "") }
    var tEnd by remember { mutableStateOf(existing?.timeEnd ?: "") }
    var place by remember { mutableStateOf(existing?.place ?: "") }
    var kind by remember { mutableStateOf(existing?.kind ?: EntryKind.ACTIVITY) }
    var mode by remember { mutableStateOf(existing?.transportMode ?: "bus") }
    var cost by remember { mutableStateOf(existing?.cost?.takeIf { it > 0 }?.toString() ?: "") }
    var coordText by remember {
        mutableStateOf(existing?.coord?.let { "%.4f,%.4f".format(it.lat, it.lng) } ?: "")
    }
    var note by remember {
        mutableStateOf(existing?.noteBlocks?.firstOrNull { it.type == "text" }?.content ?: "")
    }
    val photos = remember {
        mutableStateListOf<String>().also { l ->
            existing?.noteBlocks?.filter { it.type == "image" }?.forEach { nb -> nb.media?.let { l.add(it) } }
        }
    }
    var kindOpen by remember { mutableStateOf(false) }
    var modeOpen by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(9)) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                uris.forEach { u -> repo.copyPhoto(tripId, u)?.let { photos.add(it) } }
            }
        }
    }

    val dateRe = remember { Regex("^\\d{4}-\\d{2}-\\d{2}$") }
    val timeRe = remember { Regex("^\\d{1,2}:\\d{2}$") }
    val valid = dateRe.matches(d.trim()) && timeRe.matches(tStart.trim()) && place.isNotBlank()

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(if (existing == null) Lang.t("entry.add") else Lang.t("entry.edit"), style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(d, { d = it }, label = { Text(Lang.t("entry.date")) }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(tStart, { tStart = it }, label = { Text(Lang.t("entry.timeStart")) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(tEnd, { tEnd = it }, label = { Text(Lang.t("entry.timeEnd")) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(place, { place = it }, label = { Text(Lang.t("entry.place")) })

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
                OutlinedTextField(cost, { cost = it }, label = { Text(Lang.t("entry.cost")) }, singleLine = true)
                OutlinedTextField(coordText, { coordText = it }, label = { Text(Lang.t("entry.coord")) }, singleLine = true)
                OutlinedTextField(note, { note = it }, label = { Text(Lang.t("entry.note")) }, minLines = 2)
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Filled.Add, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(Lang.t("entry.addPhoto"))
                    }
                    if (photos.isNotEmpty()) {
                        Text(Lang.t("entry.photos").replace("{n}", photos.size.toString()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { photos.clear() }) { Text(Lang.t("common.delete")) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(Lang.t("common.cancel")) }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        enabled = valid,
                        onClick = {
                            val start = tStart.trim().let { if (it.length == 4) "0$it" else it }
                            val blocks = buildList {
                                if (note.isNotBlank()) add(NoteBlock("text", content = note.trim()))
                                photos.forEach { add(NoteBlock("image", media = it)) }
                            }
                            val coord = runCatching {
                                val parts = coordText.split(',', '，', ';')
                                if (parts.size == 2) Coord(parts[0].trim().toDouble(), parts[1].trim().toDouble()) else null
                            }.getOrNull()
                            val item = Item(
                                id = existing?.id ?: java.util.UUID.randomUUID().toString().replace("-", ""),
                                kind = kind,
                                timeStart = start,
                                timeEnd = tEnd.trim().ifBlank { null },
                                place = place.trim(),
                                coord = coord,
                                cost = cost.trim().toLongOrNull()?.coerceAtLeast(0) ?: 0,
                                transportMode = if (kind == EntryKind.TRANSPORT) mode else null,
                                noteBlocks = blocks,
                                updatedAt = com.tripbook.app.data.TripRepo.nowIso(),
                            )
                            onSave(d.trim(), item)
                        },
                    ) { Text(Lang.t("common.save")) }
                }
            }
        }
    }
}
