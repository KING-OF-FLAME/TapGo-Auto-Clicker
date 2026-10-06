@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewTimeline
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.feature.about.AboutScreen
import io.github.kingofflame.tapgo.feature.chain.ChainEditorScreen
import io.github.kingofflame.tapgo.feature.chain.ChainsScreen
import io.github.kingofflame.tapgo.feature.editor.EditorScreen
import io.github.kingofflame.tapgo.feature.help.HelpPermissionsScreen
import io.github.kingofflame.tapgo.feature.history.HistoryScreen
import io.github.kingofflame.tapgo.feature.home.HomeScreen
import io.github.kingofflame.tapgo.feature.onboarding.DisclosureScreen
import io.github.kingofflame.tapgo.feature.onboarding.OnboardingScreen
import io.github.kingofflame.tapgo.feature.privacy.PrivacyScreen
import io.github.kingofflame.tapgo.feature.pro.ProScreen
import io.github.kingofflame.tapgo.feature.quick.QuickClickScreen
import io.github.kingofflame.tapgo.feature.schedule.SchedulesScreen
import io.github.kingofflame.tapgo.feature.settings.SettingsScreen
import io.github.kingofflame.tapgo.feature.workflows.WorkflowsScreen
import io.github.kingofflame.tapgo.ui.navigation.Routes

private data class TopLevel(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    TopLevel(Routes.HOME, "Home", Icons.Rounded.Home),
    TopLevel(Routes.WORKFLOWS, "Workflows", Icons.Rounded.ViewTimeline),
    TopLevel(Routes.PRO, "Plans", Icons.Rounded.WorkspacePremium),
    TopLevel(Routes.SETTINGS, "Settings", Icons.Rounded.Settings),
)

@Composable
fun TapGoAppRoot(startOnboarding: Boolean) {
    val nav = rememberNavController()
    val container = LocalAppContainer.current
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = route in Routes.topLevel

    // Watch Me hands its recording to the editor for review as soon as the user taps ✓.
    LaunchedEffect(container) {
        container?.recordingReady?.collect { nav.navigate(Routes.editor(recording = true)) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = if (startOnboarding) Routes.ONBOARDING else Routes.HOME,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onFinished = {
                    nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                })
            }
            composable(Routes.HOME) { HomeScreen(nav) }
            composable(Routes.WORKFLOWS) { WorkflowsScreen(nav) }
            composable(Routes.PRO) { ProScreen(onBack = null) }
            composable(Routes.SETTINGS) { SettingsScreen(nav) }
            composable(Routes.QUICK) { QuickClickScreen(nav) }
            composable(
                Routes.EDITOR,
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("recording") { type = NavType.BoolType; defaultValue = false },
                ),
            ) {
                if (container != null) EditorScreen(nav, container)
            }
            composable(Routes.CHAINS) { ChainsScreen(nav) }
            composable(
                Routes.CHAIN_EDITOR,
                arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { entry ->
                ChainEditorScreen(nav, entry.arguments?.getString("id"))
            }
            composable(Routes.DISCLOSURE) {
                DisclosureScreen(
                    onBack = { nav.popBackStack() },
                    onAccepted = {
                        nav.navigate(Routes.HELP) { popUpTo(Routes.DISCLOSURE) { inclusive = true } }
                    },
                )
            }
            composable(Routes.HELP) {
                HelpPermissionsScreen(onBack = { nav.popBackStack() }, onOpenDisclosure = { nav.navigate(Routes.DISCLOSURE) })
            }
            composable(Routes.PRIVACY) { PrivacyScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.ABOUT) { AboutScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.HISTORY) { HistoryScreen(onBack = { nav.popBackStack() }, onPlans = { nav.navigate(Routes.PRO) }) }
            composable(Routes.SCHEDULES) { SchedulesScreen(onBack = { nav.popBackStack() }, onPlans = { nav.navigate(Routes.PRO) }) }
        }
    }
}
