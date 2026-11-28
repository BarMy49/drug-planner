package pl.drugplanner.reminders

import android.content.Context
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import pl.drugplanner.R

object NotificationChannels {
    const val REMINDERS = "reminders"
    const val STOCK = "stock"

    fun create(context: Context) {
        val nm = NotificationManagerCompat.from(context)
        nm.createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat
                    .Builder(REMINDERS, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName(context.getString(R.string.channel_reminders))
                    .setDescription(context.getString(R.string.channel_reminders_description))
                    .build(),
                NotificationChannelCompat
                    .Builder(STOCK, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName(context.getString(R.string.channel_stock))
                    .setDescription(context.getString(R.string.channel_stock_description))
                    .build(),
            ),
        )
    }
}
