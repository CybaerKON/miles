package com.tripbook.app.ui.mine

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tripbook.app.data.Notifier
import com.tripbook.app.data.Prefs
import com.tripbook.app.i18n.Lang
import com.tripbook.app.ui.HDivider
import com.tripbook.app.ui.SectionLabel
import com.tripbook.app.ui.TCard
import com.tripbook.app.ui.TRow
import com.tripbook.app.ui.TRowSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** R20：设置二级页——通知 / 实时活动 / 通用（语言·语言包导入·主题）/ 关于。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var langDialog by remember { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var themeDialog by remember { mutableStateOf(false) }
    var showDiag by remember { mutableStateOf(false) }

    val langImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val code = Lang.importPack(ctx, uri)
            Toast.makeText(
                ctx,
                if (code != null) Lang.t("settings.importLangOk").replace("{code}", code) else Lang.t("settings.importLangFail"),
                Toast.LENGTH_SHORT,
            ).show()
            if (code != null) {
                // 触发设置页刷新（语言列表变化）
                Lang.set(Prefs.lang.value, persist = false)
            }
        }
    }

    if (langDialog) {
        val packs = Lang.packs(ctx)
        AlertDialog(
            onDismissRequest = { langDialog = false },
            title = { Text(Lang.t("settings.language")) },
            text = {
                Column {
                    packs.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = p.code == Prefs.lang.value,
                                onClick = { Lang.set(p.code); langDialog = false },
                            )
                            Text(p.name + if (p.builtIn) "" else "  (" + p.code + ")")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { langDialog = false }) { Text(Lang.t("common.cancel")) } },
        )
    }
    if (themeDialog) {
        val opts = listOf("system" to "settings.theme.system", "light" to "settings.theme.light", "dark" to "settings.theme.dark")
        AlertDialog(
            onDismissRequest = { themeDialog = false },
            title = { Text(Lang.t("settings.theme")) },
            text = {
                Column {
                    opts.forEach { (v, k) ->
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            RadioButton(selected = Prefs.themeMode.value == v, onClick = { Prefs.setTheme(v); themeDialog = false })
                            Text(Lang.t(k))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { themeDialog = false }) { Text(Lang.t("common.cancel")) } },
        )
    }

    if (showDiag) {
        val lines by produceState<List<String>>(initialValue = emptyList()) {
            value = withContext(Dispatchers.IO) { runCatching { Notifier.diagnostics(ctx) }.getOrDefault(emptyList()) }
        }
        AlertDialog(
            onDismissRequest = { showDiag = false },
            title = { Text(Lang.t("diag.title")) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    lines.forEach { line ->
                        Text(line, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { openNotifSettings(ctx); showDiag = false }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text(Lang.t("settings.liveOpenSettings"))
                    }
                    TextButton(onClick = { openPromoSettings(ctx); showDiag = false }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text(Lang.t("settings.liveOpenPromo"))
                    }
                    TextButton(onClick = { openPromoSettings(ctx); showDiag = false }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text(Lang.t("settings.livePromoOpen"))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDiag = false }) { Text(Lang.t("common.close")) } },
        )
    }

    val themeLabel = when (Prefs.themeMode.value) {
        "light" -> Lang.t("settings.theme.light")
        "dark" -> Lang.t("settings.theme.dark")
        else -> Lang.t("settings.theme.system")
    }
    val langName = Lang.packs(ctx).firstOrNull { it.code == Prefs.lang.value }?.name ?: Prefs.lang.value

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(Lang.t("settings.title")) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, null) } },
        )
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            SectionLabel(Lang.t("settings.notify"))
            TCard {
                TRowSwitch(Lang.t("settings.allowNotify"), sub = Lang.t("settings.allowNotifySub"), checked = Prefs.notifyOn.value) {
                    Prefs.setNotify(it)
                    if (it && Build.VERSION.SDK_INT >= 33 &&
                        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                HDivider()
                TRowSwitch(Lang.t("settings.tripRemind"), checked = Prefs.tripRemind.value) { Prefs.setRemind(it) }
            }

            SectionLabel(Lang.t("settings.live"))
            TCard {
                TRowSwitch(Lang.t("settings.livePush"), sub = Lang.t("settings.livePushSub"), checked = Prefs.livePush.value) {
                    Prefs.setLive(it)
                    if (it && Build.VERSION.SDK_INT >= 36 && Notifier.canPromote(ctx) == false) {
                        openPromoSettings(ctx)
                    }
                }
                if (Build.VERSION.SDK_INT >= 36 && Notifier.canPromote(ctx) == false) {
                    HDivider()
                    TextButton(onClick = { openPromoSettings(ctx) }, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Warning, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                Lang.t("settings.livePromoBanner"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(Icons.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
                HDivider()
                TextButton(onClick = {
                    if (Build.VERSION.SDK_INT >= 33 &&
                        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        Toast.makeText(ctx, Lang.t("diag.previewNeedPerm"), Toast.LENGTH_SHORT).show()
                    } else if (!Notifier.previewPosted(ctx)) {
                        Toast.makeText(ctx, Lang.t("diag.previewNeedPerm"), Toast.LENGTH_SHORT).show()
                    } else {
                        Notifier.postPreview(ctx)
                        Toast.makeText(ctx, Lang.t("diag.previewPosted"), Toast.LENGTH_SHORT).show()
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Lang.t("settings.liveTest"), color = MaterialTheme.colorScheme.onSurface)
                            Text(Lang.t("settings.liveTestSub"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                        Icon(Icons.Filled.PlayArrow, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HDivider()
                TextButton(onClick = { showDiag = true }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Lang.t("settings.liveDiag"), color = MaterialTheme.colorScheme.onSurface)
                            Text(Lang.t("settings.liveDiagSub"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                        Icon(Icons.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
                    }
                }
                HDivider()
                TRowSwitch(Lang.t("settings.lockInfo"), sub = Lang.t("settings.lockInfoSub"), checked = Prefs.lockInfo.value) { Prefs.setLock(it) }
            }

            SectionLabel(Lang.t("settings.general"))
            TCard {
                TextButton(onClick = { langDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(Lang.t("settings.language"), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        Text(langName, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HDivider()
                TextButton(onClick = { langImport.launch(arrayOf("application/json", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(Lang.t("settings.importLang"), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    }
                }
                HDivider()
                TextButton(onClick = { themeDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(Lang.t("settings.theme"), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        Text(themeLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            SectionLabel(Lang.t("settings.about"))
            TCard {
                Text(Lang.t("settings.about.body"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/CybaerKON/miles")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }) { Text("GitHub", fontWeight = FontWeight.Medium) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun openNotifSettings(ctx: android.content.Context) {
    runCatching {
        ctx.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        )
    }
}

private fun openPromoSettings(ctx: android.content.Context) {
    val actions = listOf(
        "android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS",
        "android.settings.MANAGE_APP_PROMOTED_NOTIFICATIONS",
    )
    for (action in actions) {
        val ok = runCatching {
            ctx.startActivity(
                Intent(action)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            )
            true
        }.getOrDefault(false)
        if (ok) return
    }
    openNotifSettings(ctx)
}
