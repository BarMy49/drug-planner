package pl.drugplanner.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import pl.drugplanner.R

/** Przy tworzeniu bazy wstawia domyślne pory dnia: Rano 08:00, Południe 13:00, Wieczór 19:00, Przed snem 22:00. */
class DefaultSlotsCallback(
    private val context: Context,
) : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        defaultSlots(context).forEachIndexed { index, (label, time) ->
            val values =
                ContentValues().apply {
                    put("label", label)
                    put("time", time)
                    put("sortOrder", index)
                }
            db.insert("time_slot", SQLiteDatabase.CONFLICT_ABORT, values)
        }
    }

    companion object {
        fun defaultSlots(context: Context): List<Pair<String, String>> =
            listOf(
                context.getString(R.string.slot_morning) to "08:00",
                context.getString(R.string.slot_noon) to "13:00",
                context.getString(R.string.slot_evening) to "19:00",
                context.getString(R.string.slot_bedtime) to "22:00",
            )
    }
}
