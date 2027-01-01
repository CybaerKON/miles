package com.tripbook.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.*
import com.tripbook.app.data.Notifier
import com.tripbook.app.data.Prefs
import com.tripbook.app.data.TripRepo
import com.tripbook.app.i18n.Lang
import com.tripbook.app.ui.heatmap.HeatmapScreen
import com.tripbook.app.ui.mine.MineScreen
import com.tripbook.app.ui.mine.SettingsScreen
import com.tripbook.app.ui.plan.PlanDetailScreen
import com.tripbook.app.ui.plan.PlanListScreen
import com.tripbook.app.ui.theme.TripBookTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(applicationContext)
        Lang.init(applicationContext)
        // 进入应用即自动申请通知权限（Android 13+ 运行时权限），用于实况通知与锁屏紧急信息
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001) }
        }
        setContent {
            val mode = Prefs.themeMode.value
            val dark = when (mode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            TripBookTheme(dark = dark) {
                Lang.version.value // 换语言触发重组
                val repo = remember { TripRepo(applicationContext) }
                AppNav(repo)
            }
        }
    }
}

@Composable
fun AppNav(repo: TripRepo) {
    val nav = rememberNavController()
    val back by nav.currentBackStackEntryAsState()
    val route = back?.destination?.route ?: "plans"
    val showBar = route in setOf("plans", "heatmap", "mine")
    val ctx = LocalContext.current

    // 通知同步：行程数据或开关变化时刷新常驻通知（当前行程 / 锁屏紧急信息）
    val trips by repo.observeSummaries().collectAsState(initial = emptyList())
    val allItems by repo.observeAllItems().collectAsState(initial = emptyList())
    val liveOn = Prefs.livePush.value
    val lockOn = Prefs.lockInfo.value
    val notifyOn = Prefs.notifyOn.value
    // 前台每 30 秒重算一次「当前进行中 / 下一项」，让通知内容随时间推进
    val tick by produceState(0L) {
        while (true) {
            delay(30_000L)
            value = value + 1
        }
    }
    LaunchedEffect(trips, allItems, liveOn, lockOn, notifyOn, tick) {
        withContext(Dispatchers.IO) { runCatching { Notifier.sync(ctx, trips, allItems) } }
    }

    Scaffold(bottomBar = {
        if (showBar) {
            NavigationBar {
                NavItem("plans", Lang.t("tab.plans"), Icons.Filled.Luggage, route == "plans") {
                    nav.navigate("plans") { popUpTo("plans") { saveState = true }; launchSingleTop = true; restoreState = true }
                }
                NavItem("heatmap", Lang.t("tab.heatmap"), Icons.Filled.Map, route == "heatmap") {
                    nav.navigate("heatmap") { popUpTo("plans") { saveState = true }; launchSingleTop = true; restoreState = true }
                }
                NavItem("mine", Lang.t("tab.mine"), Icons.Filled.Person, route == "mine") {
                    nav.navigate("mine") { popUpTo("plans") { saveState = true }; launchSingleTop = true; restoreState = true }
                }
            }
        }
    }) { pad ->
        NavHost(navController = nav, startDestination = "plans", modifier = Modifier.padding(pad)) {
            composable("plans") { PlanListScreen(repo, onOpen = { id -> nav.navigate("trip/$id") }) }
            composable("trip/{id}") { e ->
                PlanDetailScreen(repo, e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() })
            }
            composable("heatmap") { HeatmapScreen(repo) }
            composable("mine") { MineScreen(repo, onOpenSettings = { nav.navigate("settings") }) }
            composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
        }
    }
}

@Composable
private fun RowScope.NavItem(key: String, label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, null) },
        label = { Text(label) },
    )
}
