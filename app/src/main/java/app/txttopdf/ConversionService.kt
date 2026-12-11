package app.txttopdf

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Current state of the conversion, shared between service and UI. */
sealed interface JobState {
    data object Idle : JobState

    data class Running(
        val startedAt: Long,
        val fraction: Float,
        val fileIndex: Int,
        val fileCount: Int,
        val fileName: String,
    ) : JobState

    data class Finished(
        val ok: Int,
        val total: Int,
        val failures: List<String>,
        val cancelled: Boolean,
        val timedOut: Boolean,
        val durationMs: Long,
    ) : JobState
}

object ConversionRepository {
    private val _state = MutableStateFlow<JobState>(JobState.Idle)
    val state: StateFlow<JobState> = _state

    internal fun set(value: JobState) { _state.value = value }

    fun clearResult() {
        if (_state.value !is JobState.Running) _state.value = JobState.Idle
    }
}

/**
 * Foreground service so the conversion keeps running while the app is in the
 * background (type "dataSync"; Android 15+ limits it to 6 hours per day and then
 * calls [onTimeout]).
 */
class ConversionService : Service() {

    companion object {
        private const val ACTION_START = "app.txttopdf.action.START"
        private const val ACTION_CANCEL = "app.txttopdf.action.CANCEL"
        private const val EXTRA_URIS = "uris"
        private const val EXTRA_NAMES = "names"
        private const val EXTRA_OUTPUT = "output"
        private const val CHANNEL_ID = "conversion"
        private const val NOTIFICATION_ID = 1
        private const val DONE_NOTIFICATION_ID = 2
        private const val WAKE_LOCK_TIMEOUT_MS = 6L * 60 * 60 * 1000

        fun start(context: Context, files: List<SourceFile>, outputTree: Uri) {
            val intent = Intent(context, ConversionService::class.java).apply {
                action = ACTION_START
                putParcelableArrayListExtra(EXTRA_URIS, ArrayList(files.map { it.uri }))
                putStringArrayListExtra(EXTRA_NAMES, ArrayList(files.map { it.name }))
                putExtra(EXTRA_OUTPUT, outputTree)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context) {
            if (ConversionRepository.state.value !is JobState.Running) return
            runCatching {
                context.startService(
                    Intent(context, ConversionService::class.java).setAction(ACTION_CANCEL)
                )
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    @Volatile private var cancelled = false
    @Volatile private var timedOut = false
    private var lastNotificationUpdate = 0L

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                DebugLog.log("Cancel requested")
                cancelled = true
            }
            ACTION_START -> handleStart(intent)
            else -> {
                // Restarted without data: nothing to do
                if (job?.isActive != true) stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun handleStart(intent: Intent) {
        createChannel()
        if (job?.isActive == true) {
            // Android expects startForeground() after every startForegroundService()
            val running = ConversionRepository.state.value as? JobState.Running
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID,
                buildProgressNotification(running?.fraction ?: 0f, running?.fileIndex ?: 1, running?.fileCount ?: 1, null),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
            )
            DebugLog.log("Start ignored: a conversion is already running")
            return
        }
        val uris: List<Uri> = if (Build.VERSION.SDK_INT >= 33)
            intent.getParcelableArrayListExtra(EXTRA_URIS, Uri::class.java) ?: emptyList()
        else intent.getParcelableArrayListExtra(EXTRA_URIS) ?: emptyList()
        val names = intent.getStringArrayListExtra(EXTRA_NAMES) ?: emptyList<String>()
        val output: Uri? = if (Build.VERSION.SDK_INT >= 33)
            intent.getParcelableExtra(EXTRA_OUTPUT, Uri::class.java)
        else intent.getParcelableExtra(EXTRA_OUTPUT)

        val startedAt = System.currentTimeMillis()
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, buildProgressNotification(0f, 1, uris.size, null),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        )
        acquireWakeLock()
        cancelled = false
        timedOut = false
        lastLoggedDecile = -1

        val files = uris.zip(names) { u, n -> SourceFile(u, n) }
        ConversionRepository.set(JobState.Running(startedAt, 0f, 1, files.size, files.firstOrNull()?.name ?: ""))
        DebugLog.log("Conversion started: ${files.size} file(s), output=$output")

        job = scope.launch {
            try {
                run(files, output, startedAt)
            } finally {
                finishService()
            }
        }
    }

    private fun run(files: List<SourceFile>, output: Uri?, startedAt: Long) {
        val outDir = output?.let { DocumentFile.fromTreeUri(this, it) }
        var ok = 0
        val failures = mutableListOf<String>()

        if (outDir == null) {
            DebugLog.log("Output folder not accessible: $output")
            files.forEach { failures += "${it.name}: ${getString(R.string.err_create_output)}" }
        } else {
            val sizes = files.map { f ->
                runCatching { DocumentFile.fromSingleUri(this, f.uri)?.length() ?: 0L }.getOrDefault(0L)
            }
            DebugLog.log("File sizes (bytes): $sizes")

            for ((index, f) in files.withIndex()) {
                if (cancelled) break
                val fileStart = System.currentTimeMillis()
                DebugLog.log("File ${index + 1}/${files.size}: '${f.name}' (${sizes[index]} bytes)")
                val result = PdfConverter.convertFile(
                    context = this,
                    sourceUri = f.uri,
                    sourceName = f.name,
                    outputDir = outDir,
                    sizeHint = sizes[index],
                    onProgress = { p -> publish(startedAt, Eta.overall(sizes, index, p), index, files.size, f.name) },
                    isCancelled = { cancelled },
                )
                when (result) {
                    is PdfConverter.Result.Success -> ok++
                    is PdfConverter.Result.Error -> if (result.failure != PdfConverter.Failure.CANCELLED) {
                        failures += "${result.fileName}: ${failureText(result)}"
                    }
                }
                DebugLog.log("File ${index + 1} done in ${System.currentTimeMillis() - fileStart} ms: $result")
            }
        }

        val duration = System.currentTimeMillis() - startedAt
        DebugLog.log("Conversion finished: ok=$ok/${files.size}, failures=${failures.size}, cancelled=$cancelled, timedOut=$timedOut, duration=${duration} ms")
        ConversionRepository.set(
            JobState.Finished(ok, files.size, failures, cancelled && !timedOut, timedOut, duration)
        )
        postDoneNotification(ok, files.size)
    }

    private fun failureText(r: PdfConverter.Result.Error): String = when (r.failure) {
        PdfConverter.Failure.CREATE_OUTPUT -> getString(R.string.err_create_output)
        PdfConverter.Failure.OPEN_OUTPUT -> getString(R.string.err_open_output)
        PdfConverter.Failure.READ -> getString(R.string.err_read)
        PdfConverter.Failure.OUT_OF_MEMORY -> getString(R.string.err_memory)
        PdfConverter.Failure.CANCELLED -> getString(R.string.err_cancelled)
        PdfConverter.Failure.OTHER -> r.detail ?: getString(R.string.err_read)
    }

    private var lastLoggedDecile = -1

    private fun publish(startedAt: Long, fraction: Float, index: Int, count: Int, name: String) {
        ConversionRepository.set(JobState.Running(startedAt, fraction, index + 1, count, name))
        val decile = (fraction * 10).toInt()
        if (decile != lastLoggedDecile) {
            lastLoggedDecile = decile
            DebugLog.log("Progress ${(fraction * 100).toInt()} %")
        }
        val now = System.currentTimeMillis()
        if (now - lastNotificationUpdate >= 700) {
            lastNotificationUpdate = now
            val remaining = Eta.remainingMs(now - startedAt, fraction)
            notifySafely(NOTIFICATION_ID, buildProgressNotification(fraction, index + 1, count, remaining))
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15+: the daily background limit for "dataSync" is used up
        DebugLog.log("onTimeout from Android (fgsType=$fgsType): stopping")
        timedOut = true
        cancelled = true
    }

    private fun finishService() {
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        DebugLog.log("Service destroyed")
        cancelled = true
        scope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    // ---- Notifications ------------------------------------------------------

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun buildProgressNotification(fraction: Float, fileNo: Int, count: Int, remainingMs: Long?) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(
                getString(R.string.notif_text, (fraction * 100).toInt(), fileNo, count) +
                    (remainingMs?.let { " · " + getString(R.string.remaining, TimeFormat.duration(it)) } ?: "")
            )
            .setProgress(100, (fraction * 100).toInt(), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            .addAction(
                0, getString(R.string.cancel),
                PendingIntent.getService(
                    this, 1,
                    Intent(this, ConversionService::class.java).setAction(ACTION_CANCEL),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .build()

    private fun postDoneNotification(ok: Int, total: Int) {
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notif_done))
            .setContentText(getString(R.string.result_summary, ok, total))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        notifySafely(DONE_NOTIFICATION_ID, n)
    }

    private fun notifySafely(id: Int, notification: android.app.Notification) {
        val allowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (allowed) runCatching { NotificationManagerCompat.from(this).notify(id, notification) }
    }

    // ---- Wake lock ----------------------------------------------------------

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TxtToPdf:conversion").apply {
                setReferenceCounted(false)
                acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }
}
