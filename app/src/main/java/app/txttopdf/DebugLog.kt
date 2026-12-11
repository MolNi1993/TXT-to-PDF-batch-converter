package app.txttopdf

import android.content.Context
import android.os.Build
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Detailed debug log as a .txt file in the app's private storage (files/logs).
 * A new file is created for every app start as soon as something is logged while
 * logging is active (see [LogPolicy]). Nothing ever leaves the device unless the
 * user shares or saves a log file.
 */
object DebugLog {
    private const val MAX_FILES = 30

    private lateinit var appContext: Context
    private lateinit var prefs: Prefs
    private var installTime = 0L
    private var appStartTime = 0L

    /** Manual activation for the current app session ("activate now"). */
    @Volatile
    var manualSession = false
        private set

    private val lock = Any()
    private var writer: BufferedWriter? = null
    private var currentFile: File? = null

    private val tsFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)
    private val fileFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT)

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = Prefs(appContext)
        appStartTime = System.currentTimeMillis()
        installTime = runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).firstInstallTime
        }.getOrDefault(appStartTime)
        trimOldFiles()
    }

    fun policy(): LogPolicy = LogPolicy(
        installTime = installTime,
        appStartTime = appStartTime,
        minutesAfterStart = prefs.logMinutesAfterStart,
        permanent = prefs.logPermanent,
        manual = manualSession,
    )

    fun isActive(): Boolean = policy().isActive(System.currentTimeMillis())

    fun setManual(active: Boolean) {
        if (active) {
            manualSession = true
            log("Logging manually activated")
        } else {
            log("Manual activation ended")
            manualSession = false
        }
    }

    fun log(message: String) {
        if (!::appContext.isInitialized || !isActive()) return
        synchronized(lock) {
            runCatching {
                val w = ensureWriter()
                w.write("${tsFormat.format(Date())} [${Thread.currentThread().name}] $message")
                w.newLine()
                w.flush()
            }
        }
    }

    fun log(message: String, error: Throwable) {
        val sw = StringWriter()
        error.printStackTrace(PrintWriter(sw))
        log("$message\n$sw")
    }

    fun logDir(): File = File(appContext.filesDir, "logs").apply { mkdirs() }

    /** All log files, newest first. */
    fun files(): List<File> =
        logDir().listFiles { f -> f.isFile && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.name } ?: emptyList()

    fun flush() {
        synchronized(lock) { runCatching { writer?.flush() } }
    }

    fun deleteAll() {
        synchronized(lock) {
            runCatching { writer?.close() }
            writer = null
            currentFile = null
            files().forEach { it.delete() }
        }
    }

    fun close() {
        synchronized(lock) {
            runCatching { writer?.close() }
            writer = null
        }
    }

    private fun ensureWriter(): BufferedWriter {
        writer?.let { return it }
        val file = File(logDir(), "debug_${fileFormat.format(Date(appStartTime))}.txt")
        val isNew = !file.exists()
        val w = BufferedWriter(OutputStreamWriter(FileOutputStream(file, true), Charsets.UTF_8))
        if (isNew) {
            w.write(header())
            w.newLine()
        }
        writer = w
        currentFile = file
        return w
    }

    private fun header(): String {
        val p = policy()
        return buildString {
            appendLine("==== Debug log ====")
            appendLine("App: ${appContext.packageName} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), edition ${BuildConfig.EDITION}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), device ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("UI language: ${prefs.language}")
            appendLine("App start: ${tsFormat.format(Date(appStartTime))}")
            appendLine("First installation: ${tsFormat.format(Date(installTime))}")
            appendLine("Log policy: minutesAfterStart=${p.minutesAfterStart}, permanent=${p.permanent}, manual=${p.manual}")
            append("===================")
        }
    }

    private fun trimOldFiles() {
        runCatching { files().drop(MAX_FILES).forEach { it.delete() } }
    }
}
