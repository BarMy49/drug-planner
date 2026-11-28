package pl.drugplanner.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable
import pl.drugplanner.R

@Serializable data object TodayRoute

@Serializable data object MedicationsRoute

@Serializable data object HistoryRoute

@Serializable data object SettingsRoute

enum class TopLevelDestination(
    val route: Any,
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    TODAY(TodayRoute, R.string.nav_today, Icons.Outlined.Today),
    MEDICATIONS(MedicationsRoute, R.string.nav_medications, Icons.AutoMirrored.Outlined.List),
    HISTORY(HistoryRoute, R.string.nav_history, Icons.Outlined.CalendarMonth),
    SETTINGS(SettingsRoute, R.string.nav_settings, Icons.Outlined.Settings),
}

@Serializable data object AddMedicationRoute

@Serializable data class MedicationDetailRoute(
    val id: Long,
)

@Serializable data object ReliabilityRoute

@Serializable data object ScannerRoute

/** Klucz wyniku skanera w SavedStateHandle poprzedniego ekranu. */
const val SCANNED_EAN_KEY = "scanned_ean"
