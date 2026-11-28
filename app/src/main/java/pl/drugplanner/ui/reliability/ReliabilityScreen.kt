package pl.drugplanner.ui.reliability

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import pl.drugplanner.R
import pl.drugplanner.reminders.ReminderPermissions
import pl.drugplanner.reminders.ReminderReliability

/** Stan zgód odświeżany przy każdym powrocie na ekran (np. z ustawień systemu). */
@Composable
fun rememberReliability(): ReminderReliability {
    val context = LocalContext.current
    var state by remember { mutableStateOf(ReminderPermissions.check(context)) }
    LifecycleResumeEffect(Unit) {
        state = ReminderPermissions.check(context)
        onPauseOrDispose { }
    }
    return state
}

@Composable
fun rememberNotificationPermissionRequest(onResult: (Boolean) -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult(it) }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            ReliabilityIntents.launch(context, ReliabilityIntents.notificationSettings(context))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReliabilityScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberReliability()
    var askedForNotifications by remember { mutableStateOf(false) }
    val requestNotifications = rememberNotificationPermissionRequest { askedForNotifications = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.reliability_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.reliability_intro), style = MaterialTheme.typography.bodyMedium)

            StatusCard(
                ok = state.notificationsEnabled && state.reminderChannelEnabled,
                title = stringResource(R.string.reliability_notifications),
                description = stringResource(R.string.reliability_notifications_description),
                actionLabel = stringResource(R.string.reliability_open_settings),
                onAction = {
                    if (!state.notificationsEnabled && !askedForNotifications) {
                        requestNotifications()
                    } else {
                        ReliabilityIntents.launch(context, ReliabilityIntents.notificationSettings(context))
                    }
                },
            )
            StatusCard(
                ok = state.exactAlarmsAllowed,
                title = stringResource(R.string.reliability_exact_alarms),
                description = stringResource(R.string.reliability_exact_alarms_description),
                actionLabel = stringResource(R.string.reliability_open_settings),
                onAction = { ReliabilityIntents.launch(context, ReliabilityIntents.exactAlarmSettings(context)) },
            )
            StatusCard(
                ok = state.ignoringBatteryOptimizations,
                title = stringResource(R.string.reliability_battery),
                description = stringResource(R.string.reliability_battery_description),
                actionLabel = stringResource(R.string.reliability_battery_action),
                onAction = { ReliabilityIntents.launch(context, ReliabilityIntents.ignoreBatteryOptimizations(context)) },
                optional = true,
            )

            Text(
                stringResource(R.string.reliability_vendor_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            val manufacturer = Build.MANUFACTURER.lowercase()
            VendorHint(
                "Xiaomi / Redmi / POCO",
                stringResource(R.string.reliability_vendor_xiaomi),
                manufacturer in listOf("xiaomi", "redmi", "poco"),
            )
            VendorHint("Huawei / Honor", stringResource(R.string.reliability_vendor_huawei), manufacturer in listOf("huawei", "honor"))
            VendorHint("Samsung", stringResource(R.string.reliability_vendor_samsung), manufacturer == "samsung")
            OutlinedButton(onClick = { ReliabilityIntents.launch(context, ReliabilityIntents.appDetails(context)) }) {
                Text(stringResource(R.string.reliability_app_details))
            }
        }
    }
}

@Composable
private fun StatusCard(
    ok: Boolean,
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
    optional: Boolean = false,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint =
                        when {
                            ok -> MaterialTheme.colorScheme.primary
                            optional -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.error
                        },
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(if (ok) R.string.reliability_status_ok else R.string.reliability_status_missing),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            Text(description, style = MaterialTheme.typography.bodyMedium)
            if (!ok) OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun VendorHint(
    vendor: String,
    text: String,
    highlighted: Boolean,
) {
    Column {
        Text(
            if (highlighted) stringResource(R.string.reliability_vendor_yours, vendor) else vendor,
            style = MaterialTheme.typography.titleSmall,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
