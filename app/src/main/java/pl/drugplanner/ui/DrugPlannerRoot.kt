package pl.drugplanner.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import pl.drugplanner.R
import pl.drugplanner.ui.medications.AddMedicationScreen
import pl.drugplanner.ui.medications.MedicationDetailScreen
import pl.drugplanner.ui.medications.MedicationsScreen
import pl.drugplanner.ui.navigation.AddMedicationRoute
import pl.drugplanner.ui.navigation.HistoryRoute
import pl.drugplanner.ui.navigation.MedicationDetailRoute
import pl.drugplanner.ui.navigation.MedicationsRoute
import pl.drugplanner.ui.navigation.SettingsRoute
import pl.drugplanner.ui.navigation.TodayRoute
import pl.drugplanner.ui.navigation.TopLevelDestination
import pl.drugplanner.ui.settings.SettingsScreen
import pl.drugplanner.ui.today.TodayScreen

@Composable
fun DrugPlannerRoot() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    Scaffold(
        bottomBar = {
            val onTopLevel =
                currentDestination == null ||
                    TopLevelDestination.entries.any { dest -> currentDestination.hierarchy.any { it.hasRoute(dest.route::class) } }
            if (onTopLevel) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any { it.hasRoute(dest.route::class) } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            // Etykieta tekstowa poniżej opisuje element dla TalkBack, więc ikona nie potrzebuje własnego opisu.
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(stringResource(dest.labelRes)) },
                        )
                    }
                }
            }
        },
        // Ekrany mają własne Scaffoldy; zewnętrzny dodaje tylko odstęp na dolny pasek.
        contentWindowInsets =
            androidx.compose.foundation.layout
                .WindowInsets(0),
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TodayRoute,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable<TodayRoute> { TodayScreen(onOpenMedication = { navController.navigate(MedicationDetailRoute(it)) }) }
            composable<MedicationsRoute> {
                MedicationsScreen(
                    onAdd = { navController.navigate(AddMedicationRoute) },
                    onOpen = { navController.navigate(MedicationDetailRoute(it)) },
                )
            }
            composable<HistoryRoute> { PlaceholderScreen(R.string.placeholder_history) }
            composable<SettingsRoute> { SettingsScreen() }
            composable<AddMedicationRoute> {
                AddMedicationScreen(
                    onClose = { navController.popBackStack() },
                    onSaved = { id ->
                        navController.navigate(MedicationDetailRoute(id)) {
                            popUpTo<AddMedicationRoute> { inclusive = true }
                        }
                    },
                )
            }
            composable<MedicationDetailRoute> { MedicationDetailScreen(onBack = { navController.popBackStack() }) }
        }
    }
}
