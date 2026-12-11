package net.ragiljarvis.lara

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Writes an automatic crash log (.txt) to disk whenever the app force-closes from an
 * uncaught exception, so the log can be retrieved WITHOUT adb.
 *
 * Two copies are written (both need no runtime permission):
 *  1. App-specific external dir (always writable):
 *     Android/data/<applicationId>/files/crash/lara_crash_<timestamp>.txt
 *  2. Public Downloads (API 29+, via MediaStore) for easy access/share:
 *     /sdcard/Download/lara-crash/lara_crash_<timestamp>.txt
 *
 * The Java stack trace is written first (fast, guaranteed). A best-effort dump of the
 * app's recent logcat is then appended (bounded by a short timeout) to capture native /
 * Go-panic output that may have hit the log buffer. Install as early as possible so a
 * launch-time crash is captured too.
 */
object CrashHandler {
    private const val CRASH_DIR_NAME = "crash"
    private const val CRASH_PREFIX = "lara_crash_"
    private const val LOGCAT_TIMEOUT_MS = 2000L

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { writeCrashLog(context.applicationContext, thread, throwable) }
            // Chain to the default handler so the system still records / force-closes normally.
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun writeCrashLog(context: Context, thread: Thread, throwable: Throwable) {
        val fileName = crashFileName()
        val javaReport = buildReport(context, thread, throwable)
        val fullReport = javaReport + "\n" + dumpLogcatSafely()

        // 1) App-specific external dir (guaranteed writable, no permission).
        runCatching {
            val dir = File(context.getExternalFilesDir(null), CRASH_DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            File(dir, fileName).writeText(fullReport)
        }

        // 2) Public Downloads via MediaStore (API 29+) so it is easy to find/share.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { saveToDownloads(context, fileName, fullReport) }
        }
    }

    private fun crashFileName(): String {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "$CRASH_PREFIX$ts.txt"
    }

    private fun buildReport(context: Context, thread: Thread, throwable: Throwable): String {
        val sw = StringWriter()
        val pw = PrintWriter(sw)
        throwable.printStackTrace(pw)
        pw.flush()

        val appLabel = runCatching {
            context.applicationInfo.loadLabel(context.packageManager).toString()
        }.getOrDefault(context.packageName)
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
        }.getOrDefault("?")

        return buildString {
            appendLine("=== LARA CRASH LOG ===")
            appendLine("time   : ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine("app    : $appLabel $version (${context.packageName})")
            appendLine("device : ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})")
            appendLine("thread : ${thread.name}")
            appendLine()
            appendLine("--- stack trace ---")
            appendLine(sw.toString())
        }
    }

    /** Best-effort recent-logcat dump (bounded) to catch native/Go panic output. */
    private fun dumpLogcatSafely(): String {
        val result = arrayOf<String?>(null)
        val worker = Thread {
            runCatching {
                val proc = ProcessBuilder("logcat", "-d", "-t", "400")
                    .redirectErrorStream(true)
                    .start()
                val out = proc.inputStream.bufferedReader().use { it.readText() }
                proc.waitFor(LOGCAT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                result[0] = "--- recent logcat (tail) ---\n" + out.takeLast(20000)
            }
        }
        worker.isDaemon = true
        worker.start()
        worker.join(LOGCAT_TIMEOUT_MS)
        return result[0] ?: ""
    }

    private fun saveToDownloads(context: Context, fileName: String, body: String) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/lara-crash")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(uri)?.use { os ->
            os.write(body.toByteArray())
            os.flush()
        }
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    }
}
