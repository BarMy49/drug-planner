package pl.drugplanner.log

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.annotation.RequiresApi
import pl.drugplanner.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Dziennik zdarzeń aplikacji. Zawsze pisze do logcat; w wersji testowej ([BuildConfig.FILE_LOGGING])
 * dopisuje też linie do pliku `Pobrane/PlanerLekow/planer-lekow-RRRR-MM-DD.log`.
 * Zapis odbywa się na osobnym wątku, a błąd zapisu nigdy nie przerywa działania aplikacji.
 */
object AppLog {
    private const val LOGCAT_TAG = "DrugPlanner"
    private const val DIR = "PlanerLekow"
    private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    @Volatile private var sink: FileSink? = null

    val isFileLoggingEnabled: Boolean get() = sink != null

    /** Wywoływane raz, w `Application.onCreate`. */
    fun init(context: Context) {
        if (!BuildConfig.FILE_LOGGING || sink != null) return
        sink = FileSink(context.applicationContext)
        installCrashHandler()
        i(
            "App",
            "Start procesu pid=${Process.myPid()} wersja=${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) " +
                "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) ${Build.MANUFACTURER} ${Build.MODEL}",
        )
    }

    fun d(
        tag: String,
        message: String,
    ) = write("D", tag, message, null)

    fun i(
        tag: String,
        message: String,
    ) = write("I", tag, message, null)

    fun w(
        tag: String,
        message: String,
        error: Throwable? = null,
    ) = write("W", tag, message, error)

    fun e(
        tag: String,
        message: String,
        error: Throwable? = null,
    ) = write("E", tag, message, error)

    private fun write(
        level: String,
        tag: String,
        message: String,
        error: Throwable?,
    ) {
        val text = "[$tag] $message"
        // runCatching: w zwykłych testach JVM android.util.Log nie jest dostępny.
        runCatching {
            when (level) {
                "D" -> Log.d(LOGCAT_TAG, text, error)
                "I" -> Log.i(LOGCAT_TAG, text, error)
                "W" -> Log.w(LOGCAT_TAG, text, error)
                else -> Log.e(LOGCAT_TAG, text, error)
            }
        }
        val s = sink ?: return
        val line =
            buildString {
                append(LocalDateTime.now().format(TIME)).append(' ')
                append(level).append(' ')
                append('[').append(Thread.currentThread().name).append("] ")
                append(text)
                if (error != null) append('\n').append(stackTrace(error))
                append('\n')
            }
        s.append(line)
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                e("Crash", "Nieobsłużony wyjątek w wątku ${thread.name}", error)
                sink?.flush(timeoutMillis = 2000)
            } catch (_: Throwable) {
                // Zapis dziennika nie może zablokować systemowej obsługi awarii.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun stackTrace(error: Throwable): String = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString().trimEnd()

    /** Dopisuje tekst do pliku dziennika danego dnia w katalogu Pobrane. */
    private class FileSink(
        private val context: Context,
    ) {
        private val executor =
            Executors.newSingleThreadExecutor { r -> Thread(r, "AppLog").apply { isDaemon = true } }
        private var day: LocalDate? = null
        private var uri: Uri? = null
        private var file: File? = null
        private var reportedFailure = false

        fun append(text: String) {
            executor.execute {
                try {
                    open().use { it.write(text.toByteArray()) }
                } catch (t: Throwable) {
                    // Np. plik usunięty ręcznie: przy następnej linii spróbujemy utworzyć nowy.
                    uri = null
                    file = null
                    if (!reportedFailure) {
                        reportedFailure = true
                        Log.e(LOGCAT_TAG, "Nie udało się zapisać dziennika do Pobranych", t)
                    }
                }
            }
        }

        fun flush(timeoutMillis: Long) {
            executor.submit {}.get(timeoutMillis, TimeUnit.MILLISECONDS)
        }

        private fun open(): OutputStream {
            val today = LocalDate.now()
            if (today != day) {
                day = today
                uri = null
                file = null
            }
            val name = "planer-lekow-$today.log"
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val target = uri ?: findOrCreate(name).also { uri = it }
                context.contentResolver.openOutputStream(target, "wa")
                    ?: error("Brak strumienia dla $target")
            } else {
                // Android 8–9: Pobrane wymagają uprawnienia do pamięci, więc piszemy do Pobranych aplikacji
                // (Android/data/<pakiet>/files/Download/PlanerLekow).
                val target =
                    file ?: File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), DIR)
                        .apply { mkdirs() }
                        .resolve(name)
                        .also { file = it }
                FileOutputStream(target, true)
            }
        }

        @RequiresApi(Build.VERSION_CODES.Q)
        private fun findOrCreate(name: String): Uri {
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$DIR/"
            context.contentResolver
                .query(
                    collection,
                    arrayOf(MediaStore.Downloads._ID),
                    "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.RELATIVE_PATH} = ?",
                    arrayOf(name, relativePath),
                    null,
                )?.use { c ->
                    if (c.moveToFirst()) return ContentUris.withAppendedId(collection, c.getLong(0))
                }
            val values =
                ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    // Typ zgodny z rozszerzeniem, inaczej system mógłby dopisać np. „.txt”.
                    put(
                        MediaStore.Downloads.MIME_TYPE,
                        MimeTypeMap.getSingleton().getMimeTypeFromExtension("log") ?: "application/octet-stream",
                    )
                    put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                }
            return context.contentResolver.insert(collection, values) ?: error("Nie można utworzyć $name w Pobranych")
        }
    }
}
