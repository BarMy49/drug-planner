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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import pl.drugplanner.ui.navigation.ReliabilityRoute
import pl.drugplanner.ui.navigation.SCANNED_EAN_KEY
import pl.drugplanner.ui.navigation.ScannerRoute
import pl.drugplanner.ui.navigation.SettingsRoute
import pl.drugplanner.ui.navigation.TodayRoute
import pl.drugplanner.ui.navigation.TopLevelDestination
import pl.drugplanner.ui.onboarding.OnboardingScreen
import pl.drugplanner.ui.reliability.ReliabilityScreen
import pl.drugplanner.ui.scanner.ScannerScreen
import pl.drugplanner.ui.settings.SettingsScreen
import pl.drugplanner.ui.settings.SettingsViewModel
import pl.drugplanner.ui.today.TodayScreen

@Composable
fun DrugPlannerRoot(settingsViewModel: SettingsViewModel = hiltViewModel()) {
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    when (settings?.onboardingDone) {
        null -> Unit // Wczytywanie ustawień (ułamek sekundy).
        false -> OnboardingScreen(onDone = settingsViewModel::finishOnboarding)
        true -> MainScaffold()
    }
}

@Composable
private fun MainScaffold() {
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
            composable<TodayRoute> {
                TodayScreen(
                    onOpenMedication = { navController.navigate(MedicationDetailRoute(it)) },
                    onOpenReliability = { navController.navigate(ReliabilityRoute) },
                )
            }
            composable<MedicationsRoute> {
                MedicationsScreen(
                    onAdd = { navController.navigate(AddMedicationRoute) },
                    onOpen = { navController.navigate(MedicationDetailRoute(it)) },
                )
            }
            composable<HistoryRoute> { PlaceholderScreen(R.string.placeholder_history) }
            composable<SettingsRoute> { SettingsScreen(onOpenReliability = { navController.navigate(ReliabilityRoute) }) }
            composable<ReliabilityRoute> { ReliabilityScreen(onBack = { navController.popBackStack() }) }
            composable<ScannerRoute> {
                ScannerScreen(
                    onResult = { ean ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(SCANNED_EAN_KEY, ean)
                        navController.popBackStack()
                    },
                    onCancel = { navController.popBackStack() },
                )
            }
            composable<AddMedicationRoute> { entry ->
                val scanned by entry.savedStateHandle.getStateFlow<String?>(SCANNED_EAN_KEY, null).collectAsStateWithLifecycle()
                AddMedicationScreen(
                    onScan = { navController.navigate(ScannerRoute) },
                    scannedEan = scanned,
                    onScannedConsumed = { entry.savedStateHandle[SCANNED_EAN_KEY] = null },
                    onClose = { navController.popBackStack() },
                    onSaved = { id ->
                        navController.navigate(MedicationDetailRoute(id)) {
                            popUpTo<AddMedicationRoute> { inclusive = true }
                        }
                    },
                )
            }
            composable<MedicationDetailRoute> { entry ->
                val scanned by entry.savedStateHandle.getStateFlow<String?>(SCANNED_EAN_KEY, null).collectAsStateWithLifecycle()
                MedicationDetailScreen(
                    onBack = { navController.popBackStack() },
                    onScan = { navController.navigate(ScannerRoute) },
                    scannedEan = scanned,
                    onScannedConsumed = { entry.savedStateHandle[SCANNED_EAN_KEY] = null },
                )
            }
        }
    }
}
