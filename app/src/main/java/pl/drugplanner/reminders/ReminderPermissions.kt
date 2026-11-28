package pl.drugplanner.reminders

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService

/** Stan zgód potrzebnych do niezawodnych przypomnień. */
data class ReminderReliability(
    val notificationsEnabled: Boolean,
    val reminderChannelEnabled: Boolean,
    val exactAlarmsAllowed: Boolean,
    val ignoringBatteryOptimizations: Boolean,
) {
    val hasProblem: Boolean get() = !notificationsEnabled || !reminderChannelEnabled || !exactAlarmsAllowed
}

object ReminderPermissions {
    fun exactAlarmsAllowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.getSystemService<AlarmManager>()!!.canScheduleExactAlarms()

    fun check(context: Context): ReminderReliability {
        val nm = NotificationManagerCompat.from(context)
        val channel = nm.getNotificationChannelCompat(NotificationChannels.REMINDERS)
        return ReminderReliability(
            notificationsEnabled = nm.areNotificationsEnabled(),
            reminderChannelEnabled = channel == null || channel.importance != NotificationManagerCompat.IMPORTANCE_NONE,
            exactAlarmsAllowed = exactAlarmsAllowed(context),
            ignoringBatteryOptimizations =
                context.getSystemService<PowerManager>()!!.isIgnoringBatteryOptimizations(context.packageName),
        )
    }
}
