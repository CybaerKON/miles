package com.tripbook.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.compose.*
import com.tripbook.app.ui.heatmap.HeatmapScreen
import com.tripbook.app.ui.mine.MineScreen
import com.tripbook.app.ui.plan.PlanDetailScreen
import com.tripbook.app.ui.plan.PlanListScreen
import com.tripbook.app.ui.theme.TripBookTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TripBookTheme {
                val nav = rememberNavController()
                Scaffold(bottomBar = {
                    NavigationBar {
                        val back by nav.currentBackStackEntryAsState()
                        val cur = back?.destination?.route
                        listOf(
                            Triple("plans", "旅行计划", Icons.Filled.Luggage),
                            Triple("heatmap", "热力图", Icons.Filled.Map),
                            Triple("mine", "我的", Icons.Filled.Person),
                        ).forEach { (route, label, icon) ->
                            NavigationBarItem(
                                selected = cur == route,
                                onClick = {
                                    nav.navigate(route) {
                                        popUpTo("plans") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(icon, null) }, label = { Text(label) })
                        }
                    }
                }) { pad ->
                    NavHost(navController = nav, startDestination = "plans", modifier = Modifier.padding(pad)) {
                        composable("plans") { PlanListScreen(onOpen = { nav.navigate("trip/$it") }) }
                        composable("trip/{tripId}") { PlanDetailScreen(it.arguments?.getString("tripId") ?: "") }
                        composable("heatmap") { HeatmapScreen() }
                        composable("mine") { MineScreen() }
                    }
                }
            }
        }
    }
}
