package com.tripbook.app.ui.mine

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tripbook.app.data.Prefs
import com.tripbook.app.data.TripRepo
import com.tripbook.app.i18n.Lang
import com.tripbook.app.ui.HDivider
import com.tripbook.app.ui.SectionLabel
import com.tripbook.app.ui.TCard
import com.tripbook.app.util.Val
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

/** R16-R20：我的 = 账号 / 数据（导入·导出所选·导出全部·同步）/ 个人资料（三组可编辑，带校验）/ 设置入口。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MineScreen(repo: TripRepo, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val trips by repo.observeSummaries().collectAsState(initial = emptyList())
    var showSync by remember { mutableStateOf(false) }
    var profileGroup by remember { mutableStateOf(-1) }
    var showExportPick by remember { mutableStateOf(false) }
    var exportIds by remember { mutableStateOf<List<String>>(emptyList()) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                }
                if (bytes == null) { toast(ctx, Lang.t("data.importFail")); return@launch }
                val n = repo.importBytes(uri.lastPathSegment ?: "", bytes)
                toast(ctx, if (n > 0) Lang.t("data.importOk").replace("{n}", n.toString()) else Lang.t("data.importFail"))
            }
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val ids = exportIds
        exportIds = emptyList()
        if (uri != null && ids.isNotEmpty()) {
            scope.launch {
                val bytes = repo.exportTripsBundle(ids)
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
                toast(ctx, Lang.t("data.exportDone"))
            }
        }
    }

    if (showSync) {
        AlertDialog(
            onDismissRequest = { showSync = false },
            title = { Text(Lang.t("sync.title")) },
            text = { Text(Lang.t("sync.desc")) },
            confirmButton = { TextButton(onClick = { showSync = false }) { Text(Lang.t("common.confirm")) } },
        )
    }
    if (profileGroup >= 0) {
        ProfileDialog(profileGroup) { profileGroup = -1 }
    }
    if (showExportPick) {
        TripExportPickDialog(
            trips = trips,
            onDismiss = { showExportPick = false },
            onExport = { ids ->
                showExportPick = false
                exportIds = ids
                exportLauncher.launch("Miles-计划-${ids.size}.tripbook")
            },
        )
    }

    Scaffold(topBar = { TopAppBar(title = { Text(Lang.t("tab.mine")) }) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            // 账号卡
            TCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(42.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                (Prefs.name.value.ifBlank { "M" }).take(1).uppercase(),
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Prefs.name.value.ifBlank { Lang.t("mine.traveler") }, fontWeight = FontWeight.SemiBold)
                        Text(Lang.t("mine.accountId") + "：" + Prefs.accountId.value, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Lang.t("mine.synced"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }

            SectionLabel(Lang.t("my.data"))
            TCard {
                DataRow(Icons.Filled.Download, Lang.t("data.import"), Lang.t("data.importHint")) {
                    importLauncher.launch(arrayOf("*/*"))
                }
                HDivider()
                DataRow(Icons.Filled.IosShare, Lang.t("data.exportSelected"), Lang.t("data.selectExportHint")) {
                    showExportPick = true
                }
                HDivider()
                DataRow(Icons.Filled.Upload, Lang.t("data.exportAll"), null) {
                    val ids = trips.map { it.entity.id }
                    if (ids.isNotEmpty()) {
                        exportIds = ids
                        exportLauncher.launch("Miles-全部计划.tripbook")
                    }
                }
                HDivider()
                DataRow(Icons.Filled.Cloud, Lang.t("sync.title"), Lang.t("sync.rowDesc")) { showSync = true }
            }

            SectionLabel(Lang.t("profile.title"))
            TCard {
                ProfileRow(
                    title = Lang.t("profile.basic"),
                    sub = listOf(Prefs.name.value, Prefs.age.value, Prefs.height.value, Prefs.weight.value).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { Lang.t("profile.empty") },
                    icon = Icons.Filled.Person,
                ) { profileGroup = 0 }
                HDivider()
                ProfileRow(
                    title = Lang.t("profile.health"),
                    sub = listOf(Prefs.allergies.value, Prefs.blood.value).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { Lang.t("profile.empty") },
                    icon = Icons.Filled.Favorite,
                ) { profileGroup = 1 }
                HDivider()
                ProfileRow(
                    title = Lang.t("profile.emergency"),
                    sub = listOf(Prefs.contact1.value, Prefs.contact2.value).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { Lang.t("profile.empty") },
                    icon = Icons.Filled.Phone,
                ) { profileGroup = 2 }
                HDivider()
                Text(Lang.t("profile.lockNote"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(10.dp))
            }

            SectionLabel(Lang.t("settings.general"))
            TCard {
                TextButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Settings, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(Lang.t("settings.title"), color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "${Lang.t("settings.notify")} · ${Lang.t("settings.live")} · ${Lang.t("settings.general")} · ${Lang.t("settings.language")} · ${Lang.t("settings.about")}",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline,
                            )
                        }
                        Icon(Icons.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DataRow(icon: ImageVector, title: String, sub: String?, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = MaterialTheme.colorScheme.onSurface)
                if (sub != null) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            Icon(Icons.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
        }
    }
}

/** 导出所选计划：多选勾选后打包成 .tripbook（含照片） */
@Composable
private fun TripExportPickDialog(trips: List<TripRepo.TripSummary>, onDismiss: () -> Unit, onExport: (List<String>) -> Unit) {
    val picked = remember { mutableStateListOf<String>() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("data.selectExportTitle")) },
        text = {
            Column {
                Text(Lang.t("data.selectExportHint"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                if (trips.isEmpty()) {
                    Text(Lang.t("plan.empty"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                } else {
                    Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                        trips.forEach { s ->
                            val id = s.entity.id
                            val checked = id in picked
                            Row(
                                Modifier.fillMaxWidth().clickable { if (checked) picked.remove(id) else picked.add(id) }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { c -> if (c) picked.add(id) else picked.remove(id) },
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(s.entity.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                    Text(
                                        "${s.entity.dateStart} – ${s.entity.dateEnd ?: ""} · ${s.dayCount} ${Lang.t("plan.days")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                                Text("¥${Val.fmtMoney(s.totalCost)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = picked.isNotEmpty(), onClick = { onExport(picked.toList()) }) {
                Text(Lang.t("plan.exportSelected").replace("{n}", picked.size.toString()))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Lang.t("common.cancel")) } },
    )
}

@Composable
private fun ProfileRow(title: String, sub: String, icon: ImageVector, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = MaterialTheme.colorScheme.onSurface)
                Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            Icon(Icons.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
private fun ProfileDialog(group: Int, onDismiss: () -> Unit) {
    var a by remember { mutableStateOf(Prefs.name.value) }
    var b by remember { mutableStateOf(Prefs.age.value) }
    var c by remember { mutableStateOf(Prefs.height.value) }
    var d by remember { mutableStateOf(Prefs.weight.value) }
    var e by remember { mutableStateOf(Prefs.allergies.value) }
    var f by remember { mutableStateOf(Prefs.blood.value) }
    var g by remember { mutableStateOf(Prefs.contact1.value) }
    var h by remember { mutableStateOf(Prefs.contact2.value) }

    val ageErr = if (b.isNotBlank() && !Val.validAge(b)) "val.age" else null
    val heightErr = if (c.isNotBlank() && !Val.validHeight(c)) "val.height" else null
    val weightErr = if (d.isNotBlank() && !Val.validWeight(d)) "val.weight" else null
    val c1Err = if (!Val.validPhone(g)) "val.phone" else null
    val c2Err = if (!Val.validPhone(h)) "val.phone" else null
    val ok = ageErr == null && heightErr == null && weightErr == null && c1Err == null && c2Err == null

    val title = when (group) { 0 -> Lang.t("profile.basic"); 1 -> Lang.t("profile.health"); else -> Lang.t("profile.emergency") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when (group) {
                    0 -> {
                        VField(a, { a = it.take(50) }, Lang.t("profile.name"), null)
                        VField(b, { b = Val.sanitizeInt(it, 3) }, Lang.t("profile.age"), ageErr)
                        VField(c, { c = Val.sanitizeDecimal(it, 3, 2) }, Lang.t("profile.height"), heightErr)
                        VField(d, { d = Val.sanitizeDecimal(it, 3, 2) }, Lang.t("profile.weight"), weightErr)
                    }
                    1 -> {
                        VField(e, { e = it.take(300) }, Lang.t("profile.allergies"), null)
                        VField(f, { f = it.take(20) }, Lang.t("profile.blood"), null)
                    }
                    else -> {
                        VField(g, { g = Val.sanitizePhone(it) }, Lang.t("profile.contact1"), c1Err)
                        VField(h, { h = Val.sanitizePhone(it) }, Lang.t("profile.contact2"), c2Err)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                Prefs.saveProfile(a.trim(), b.trim(), c.trim(), d.trim(), e.trim(), f.trim(), g.trim(), h.trim())
                onDismiss()
            }) { Text(Lang.t("common.save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Lang.t("common.cancel")) } },
    )
}

@Composable
private fun VField(value: String, onChange: (String) -> Unit, label: String, errKey: String?) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = errKey != null,
        supportingText = errKey?.let { k -> { Text(Lang.t(k)) } },
        modifier = Modifier.fillMaxWidth(),
    )
}
