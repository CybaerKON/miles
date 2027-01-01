package com.tripbook.app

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
import androidx.navigation.compose.*
import com.tripbook.app.data.Prefs
import com.tripbook.app.data.TripRepo
import com.tripbook.app.i18n.Lang
import com.tripbook.app.ui.heatmap.HeatmapScreen
import com.tripbook.app.ui.mine.MineScreen
import com.tripbook.app.ui.mine.SettingsScreen
import com.tripbook.app.ui.plan.PlanDetailScreen
import com.tripbook.app.ui.plan.PlanListScreen
import com.tripbook.app.ui.theme.TripBookTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(applicationContext)
        Lang.init(applicationContext)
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
