package pl.drugplanner.ui.onboarding

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.drugplanner.R
import pl.drugplanner.domain.TimeSlot
import pl.drugplanner.ui.common.TimePickerDialog
import pl.drugplanner.ui.common.formatted
import pl.drugplanner.ui.reliability.ReliabilityIntents
import pl.drugplanner.ui.reliability.rememberNotificationPermissionRequest
import pl.drugplanner.ui.reliability.rememberReliability
import pl.drugplanner.ui.settings.SettingsViewModel

/** Pierwsze uruchomienie: opis, zgody na powiadomienia i dokładne alarmy, godziny pór dnia. */
@Composable
fun OnboardingScreen(
    onDone: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val reliability = rememberReliability()
    val requestNotifications = rememberNotificationPermissionRequest()
    val slots by viewModel.slots.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<TimeSlot?>(null) }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    stringResource(
                        listOf(
                            R.string.onboarding_welcome_title,
                            R.string.onboarding_permissions_title,
                            R.string.onboarding_slots_title,
                        )[page],
                    ),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                when (page) {
                    0 -> {
                        Text(stringResource(R.string.onboarding_welcome_text), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.settings_disclaimer), style = MaterialTheme.typography.bodyMedium)
                    }
                    1 -> {
                        Text(stringResource(R.string.onboarding_permissions_text), style = MaterialTheme.typography.bodyLarge)
                        PermissionRow(
                            granted = reliability.notificationsEnabled,
                            label = stringResource(R.string.reliability_notifications),
                            onGrant = requestNotifications,
                        )
                        PermissionRow(
                            granted = reliability.exactAlarmsAllowed,
                            label = stringResource(R.string.reliability_exact_alarms),
                            onGrant = { ReliabilityIntents.launch(context, ReliabilityIntents.exactAlarmSettings(context)) },
                        )
                    }
                    else -> {
                        Text(stringResource(R.string.settings_slots_hint), style = MaterialTheme.typography.bodyLarge)
                        slots.forEach { slot ->
                            ListItem(
                                headlineContent = { Text(slot.label) },
                                trailingContent = { Text(slot.time.formatted(), style = MaterialTheme.typography.titleMedium) },
                                modifier = Modifier.fillMaxWidth().clickable { editing = slot },
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (page >
                    0
                ) {
                    TextButton(onClick = { page-- }) { Text(stringResource(R.string.action_back)) }
                } else {
                    TextButton(onClick = onDone) {
                        Text(stringResource(R.string.action_skip))
                    }
                }
                Button(onClick = { if (page < 2) page++ else onDone() }) {
                    Text(stringResource(if (page < 2) R.string.action_next else R.string.onboarding_finish))
                }
            }
        }
    }

    editing?.let { slot ->
        TimePickerDialog(slot.time, onDismiss = { editing = null }) {
            viewModel.saveSlot(slot.copy(time = it))
            editing = null
        }
    }
}

@Composable
private fun PermissionRow(
    granted: Boolean,
    label: String,
    onGrant: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(top = 12.dp))
        if (granted) {
            Text(
                stringResource(R.string.reliability_status_ok),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 12.dp),
            )
        } else {
            OutlinedButton(onClick = onGrant) { Text(stringResource(R.string.onboarding_grant)) }
        }
    }
}
