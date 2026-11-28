package pl.drugplanner.data.db

import androidx.room.TypeConverter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Daty i godziny jako tekst ISO (czytelny i sortowalny), chwile jako milisekundy epoki. */
class Converters {
    @TypeConverter fun localDateToString(value: LocalDate?): String? = value?.toString()

    @TypeConverter fun stringToLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter fun localTimeToString(value: LocalTime?): String? = value?.toString()

    @TypeConverter fun stringToLocalTime(value: String?): LocalTime? = value?.let(LocalTime::parse)

    @TypeConverter fun instantToLong(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter fun longToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)
}
