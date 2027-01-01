package com.tripbook.app.ui.mine

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

/** R16-R20：我的 = 账号 / 数据（导入导出·同步后端）/ 个人资料（三组可编辑）/ 设置入口。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MineScreen(repo: TripRepo, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var showSync by remember { mutableStateOf(false) }
    var profileGroup by remember { mutableStateOf(-1) }   // 0 基本 1 健康 2 紧急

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
        if (uri != null) {
            scope.launch {
                val bytes = repo.exportAllZip()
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

    Scaffold(topBar = { TopAppBar(title = { Text(Lang.t("tab.mine")) }) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            // 账号卡
            TCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                        Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxSize()) {
                            Box(contentAlignment = Alignment.Center) {
                                Text((Prefs.name.value.ifBlank { "M" }).take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Prefs.name.value.ifBlank { "旅行者" }, fontWeight = FontWeight.SemiBold)
                        Text(Lang.t("mine.accountId") + "：" + Prefs.accountId.value, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Lang.t("mine.synced"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }

            SectionLabel(Lang.t("my.data"))
            TCard {
                TextButton(onClick = { importLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Download, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Text(Lang.t("data.import"), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    }
                }
                HDivider()
                TextButton(onClick = { exportLauncher.launch("Miles-trips.tripbook.zip") }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Upload, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Text(Lang.t("data.exportAll"), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    }
                }
                HDivider()
                TextButton(onClick = { showSync = true }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Cloud, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(Lang.t("sync.title"), color = MaterialTheme.colorScheme.onSurface)
                            Text(Lang.t("sync.rowDesc"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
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
private fun ProfileRow(title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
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

    val title = when (group) { 0 -> Lang.t("profile.basic"); 1 -> Lang.t("profile.health"); else -> Lang.t("profile.emergency") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (group) {
                    0 -> {
                        OutlinedTextField(a, { a = it }, label = { Text(Lang.t("profile.name")) }, singleLine = true)
                        OutlinedTextField(b, { b = it }, label = { Text(Lang.t("profile.age")) }, singleLine = true)
                        OutlinedTextField(c, { c = it }, label = { Text(Lang.t("profile.height")) }, singleLine = true)
                        OutlinedTextField(d, { d = it }, label = { Text(Lang.t("profile.weight")) }, singleLine = true)
                    }
                    1 -> {
                        OutlinedTextField(e, { e = it }, label = { Text(Lang.t("profile.allergies")) })
                        OutlinedTextField(f, { f = it }, label = { Text(Lang.t("profile.blood")) }, singleLine = true)
                    }
                    else -> {
                        OutlinedTextField(g, { g = it }, label = { Text(Lang.t("profile.contact1")) }, singleLine = true)
                        OutlinedTextField(h, { h = it }, label = { Text(Lang.t("profile.contact2")) }, singleLine = true)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Prefs.saveProfile(a, b, c, d, e, f, g, h)
                onDismiss()
            }) { Text(Lang.t("common.save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Lang.t("common.cancel")) } },
    )
}
