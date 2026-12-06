package pl.drugplanner.reminders

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import pl.drugplanner.MainActivity
import pl.drugplanner.R
import pl.drugplanner.domain.Dose
import pl.drugplanner.domain.DoseKey
import pl.drugplanner.domain.DoseStatus
import pl.drugplanner.domain.Medication
import pl.drugplanner.log.AppLog
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** Publikuje i usuwa powiadomienia. Jedno powiadomienie na punkt czasowy (lokalna data i godzina przyjęcia). */
@Singleton
class NotificationPublisher
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val nm = NotificationManagerCompat.from(context)

        private fun canPost(): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        /** [doses] mają ten sam czas przyjęcia. */
        fun postDoses(
            doses: List<Dose>,
            hideNamesOnLockScreen: Boolean,
        ) {
            if (doses.isEmpty()) return
            if (!canPost()) {
                AppLog.w("Notification", "Brak zgody na powiadomienia: pomijam ${doses.size} dawek")
                return
            }
            val timePoint = doses.first().effectiveTime
            val id = notificationId(timePoint)
            val keys = doses.map { it.key }
            val title = context.getString(R.string.notification_title)
            val builder =
                NotificationCompat
                    .Builder(context, NotificationChannels.REMINDERS)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(title)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setWhen(doses.first().effectiveInstant.toEpochMilli())
                    .setShowWhen(true)
                    .setAutoCancel(false)
                    .setContentIntent(openTodayIntent(id))
                    .setVisibility(
                        if (hideNamesOnLockScreen) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC,
                    ).addExtras(
                        android.os.Bundle().apply {
                            putLongArray(EXTRA_SCHEDULE_IDS, keys.map { it.scheduleId }.toLongArray())
                            putStringArray(EXTRA_DATES, keys.map { it.plannedDate.toString() }.toTypedArray())
                        },
                    )
            if (hideNamesOnLockScreen) builder.setPublicVersion(publicVersion(doses.size))

            if (doses.size == 1) {
                val dose = doses.single()
                builder
                    .setContentText(DoseText.line(context, dose))
                    .addAction(0, context.getString(R.string.action_taken), action(NotificationActionReceiver.ACTION_TAKE, id, keys))
                    .addAction(0, context.getString(R.string.action_skip), action(NotificationActionReceiver.ACTION_SKIP, id, keys))
                    .addAction(0, context.getString(R.string.action_snooze_15), action(NotificationActionReceiver.ACTION_SNOOZE, id, keys))
            } else {
                val style = NotificationCompat.InboxStyle()
                doses.forEach { style.addLine(DoseText.line(context, it)) }
                val summary = context.resources.getQuantityString(R.plurals.notification_doses, doses.size, doses.size)
                builder
                    .setContentText(summary)
                    .setStyle(style.setSummaryText(summary))
                    .setNumber(doses.size)
                    .addAction(0, context.getString(R.string.action_all_taken), action(NotificationActionReceiver.ACTION_TAKE, id, keys))
                    .addAction(0, context.getString(R.string.action_snooze_15), action(NotificationActionReceiver.ACTION_SNOOZE, id, keys))
            }
            @Suppress("MissingPermission")
            nm.notify(TAG_DOSES, id, builder.build())
            AppLog.i("Notification", "Pokazano powiadomienie id=$id, dawek=${doses.size}")
        }

        fun postLowStock(
            medication: Medication,
            daysLeft: Int?,
        ) {
            if (!canPost()) return
            val text =
                if (daysLeft != null) {
                    context.getString(
                        R.string.notification_low_stock_text,
                        medication.name,
                        context.resources.getQuantityString(R.plurals.days, daysLeft, daysLeft),
                    )
                } else {
                    medication.name
                }
            val n =
                NotificationCompat
                    .Builder(context, NotificationChannels.STOCK)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(context.getString(R.string.notification_low_stock_title))
                    .setContentText(text)
                    .setAutoCancel(true)
                    .setContentIntent(openTodayIntent(medication.id.toInt()))
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .build()
            @Suppress("MissingPermission")
            nm.notify(TAG_STOCK, medication.id.toInt(), n)
        }

        fun cancelDoses(id: Int) {
            AppLog.d("Notification", "Usunięto powiadomienie id=$id")
            nm.cancel(TAG_DOSES, id)
        }

        /**
         * Usuwa powiadomienia, których wszystkie dawki są już potwierdzone lub odłożone
         * (np. użytkownik oznaczył je w aplikacji albo na widgecie).
         */
        fun dismissResolved(currentDoses: Map<DoseKey, Dose>) {
            val manager = context.getSystemService<android.app.NotificationManager>() ?: return
            manager.activeNotifications
                .filter { it.tag == TAG_DOSES }
                .forEach { sbn ->
                    val keys = keysOf(sbn.notification)
                    val stillOpen =
                        keys.any { key ->
                            val dose = currentDoses[key]
                            dose != null && !dose.isConfirmed && dose.status != DoseStatus.SNOOZED
                        }
                    if (!stillOpen) nm.cancel(TAG_DOSES, sbn.id)
                }
        }

        private fun publicVersion(count: Int): Notification =
            NotificationCompat
                .Builder(context, NotificationChannels.REMINDERS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.notification_title))
                .setContentText(context.resources.getQuantityString(R.plurals.notification_doses, count, count))
                .build()

        private fun openTodayIntent(requestCode: Int): PendingIntent =
            PendingIntent.getActivity(
                context,
                requestCode,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private fun action(
            action: String,
            notificationId: Int,
            keys: List<DoseKey>,
        ): PendingIntent {
            val intent =
                Intent(context, NotificationActionReceiver::class.java)
                    .setAction(action)
                    .putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                    .putExtra(EXTRA_SCHEDULE_IDS, keys.map { it.scheduleId }.toLongArray())
                    .putExtra(EXTRA_DATES, keys.map { it.plannedDate.toString() }.toTypedArray())
            val code = notificationId * 4 + ACTIONS.indexOf(action)
            return PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        companion object {
            const val TAG_DOSES = "doses"
            const val TAG_STOCK = "stock"
            const val EXTRA_NOTIFICATION_ID = "notification_id"
            const val EXTRA_SCHEDULE_IDS = "schedule_ids"
            const val EXTRA_DATES = "dates"
            private val ACTIONS =
                listOf(
                    NotificationActionReceiver.ACTION_TAKE,
                    NotificationActionReceiver.ACTION_SKIP,
                    NotificationActionReceiver.ACTION_SNOOZE,
                )

            /** Deterministyczne ID z lokalnej daty i godziny: minuty od epoki (mieszczą się w Int do roku ~6000). */
            fun notificationId(timePoint: LocalDateTime): Int =
                (
                    timePoint.toLocalDate().toEpochDay() * 1440 + timePoint.hour * 60 +
                        timePoint.minute
                ).toInt()

            fun keysOf(n: Notification): List<DoseKey> {
                val ids = n.extras.getLongArray(EXTRA_SCHEDULE_IDS) ?: return emptyList()
                val dates = n.extras.getStringArray(EXTRA_DATES) ?: return emptyList()
                return ids.indices.map { DoseKey(ids[it], LocalDate.parse(dates[it])) }
            }

            fun keysOf(intent: Intent): List<DoseKey> {
                val ids = intent.getLongArrayExtra(EXTRA_SCHEDULE_IDS) ?: return emptyList()
                val dates = intent.getStringArrayExtra(EXTRA_DATES) ?: return emptyList()
                return ids.indices.map { DoseKey(ids[it], LocalDate.parse(dates[it])) }
            }
        }
    }
