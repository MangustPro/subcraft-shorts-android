package com.mangustpro.subcraft.render

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mangustpro.subcraft.MainActivity
import com.mangustpro.subcraft.R
import com.mangustpro.subcraft.model.SubtitleCue
import com.mangustpro.subcraft.model.SubtitleStyle
import com.mangustpro.subcraft.stt.AudioDecoder
import com.mangustpro.subcraft.stt.ParakeetEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ProcessingKind {
    STT,
    EXPORT
}

sealed interface ProcessingEvent {
    data object Idle : ProcessingEvent
    data class Running(
        val kind: ProcessingKind,
        val phase: String,
        val progress: Float,
        val detail: String
    ) : ProcessingEvent
    data class SttCompleted(val cues: List<SubtitleCue>) : ProcessingEvent
    data class ExportCompleted(val saved: SavedExport) : ProcessingEvent
    data class Cancelled(val kind: ProcessingKind) : ProcessingEvent
    data class Failed(val kind: ProcessingKind, val message: String) : ProcessingEvent
}

/**
 * Process-wide bus + payload holder so STT (Parakeet v3) and GPU MP4 Export keep running
 * at full speed in the background when the user switches apps or locks the screen!
 */
object ProcessingBus {
    private val _event = MutableStateFlow<ProcessingEvent>(ProcessingEvent.Idle)
    val event: StateFlow<ProcessingEvent> = _event.asStateFlow()

    internal data class SttRequest(
        val uris: List<Uri>,
        val maxWordsPerCue: Int,
        val applyAutoKeywords: Boolean
    )

    internal data class ExportRequest(
        val uris: List<Uri>,
        val cues: List<SubtitleCue>,
        val style: SubtitleStyle,
        val lumaMap: LumaBandMap?
    )

    @Volatile internal var pendingStt: SttRequest? = null
    @Volatile internal var pendingExport: ExportRequest? = null

    internal fun emit(e: ProcessingEvent) {
        _event.value = e
    }

    fun consumeTerminalEvent() {
        if (_event.value !is ProcessingEvent.Running) {
            _event.value = ProcessingEvent.Idle
        }
    }
}

/**
 * Foreground Service keeping BOTH Parakeet v3 transcription AND Media3 GPU MP4 export alive
 * in the background with WakeLock and live notification progress bar + Stop action.
 */
class ProcessingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeJob: Job? = null
    private var activeKind: ProcessingKind? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotifMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()

        when (intent?.action) {
            ACTION_CANCEL -> {
                val cancelledKind = activeKind ?: ProcessingKind.STT
                activeJob?.cancel()
                activeJob = null
                ProcessingBus.emit(ProcessingEvent.Cancelled(cancelledKind))
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STT -> {
                val req = ProcessingBus.pendingStt
                if (req == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (activeJob?.isActive == true) return START_STICKY
                activeKind = ProcessingKind.STT
                startForegroundSafe(buildProgressNotification("Parakeet v3 (субтитри)", 0.02f, "Витягування аудіо…"))
                runStt(req)
                return START_STICKY
            }
            ACTION_EXPORT -> {
                val req = ProcessingBus.pendingExport
                if (req == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (activeJob?.isActive == true) return START_STICKY
                activeKind = ProcessingKind.EXPORT
                startForegroundSafe(buildProgressNotification("Експорт Shorts MP4", 0.02f, "Підготовка GPU…"))
                runExport(req)
                return START_STICKY
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    private fun runStt(req: ProcessingBus.SttRequest) {
        acquireWakeLock()
        ProcessingBus.emit(ProcessingEvent.Running(ProcessingKind.STT, "Витягування аудіо…", 0.03f, "MediaCodec 16 кГц"))

        activeJob = scope.launch {
            try {
                val decoded = AudioDecoder.decodeClipsTo16kMono(applicationContext, req.uris) { frac ->
                    val p = (0.03f + frac * 0.25f).coerceIn(0.03f, 0.28f)
                    val detail = "${(p * 100).toInt()}%"
                    ProcessingBus.emit(ProcessingEvent.Running(ProcessingKind.STT, "Витягування аудіо…", p, detail))
                    updateNotificationThrottled("Parakeet v3 (субтитри)", p, "Витягування аудіо • $detail")
                }

                if (decoded.samples.isEmpty()) {
                    ProcessingBus.emit(ProcessingEvent.Failed(ProcessingKind.STT, "У відео не знайдено аудіодоріжки."))
                    return@launch
                }

                val engine = getSharedEngine(applicationContext)
                val cues = engine.transcribe(
                    samples = decoded.samples,
                    sampleRate = decoded.sampleRate,
                    maxWordsPerCue = req.maxWordsPerCue,
                    applyAutoKeywords = req.applyAutoKeywords
                ) { phase, frac ->
                    val p = (0.28f + frac * 0.72f).coerceIn(0.28f, 0.99f)
                    val detail = "${(p * 100).toInt()}%"
                    ProcessingBus.emit(ProcessingEvent.Running(ProcessingKind.STT, phase, p, detail))
                    updateNotificationThrottled("Parakeet v3 (субтитри)", p, "$phase • $detail")
                }

                ProcessingBus.emit(ProcessingEvent.SttCompleted(cues))
                showDoneNotification(
                    "Субтитри готові ✓",
                    if (cues.isEmpty()) "Мовлення не знайдено" else "Розпізнано ${cues.size} фраз — відкрий SubCraft"
                )
            } catch (_: CancellationException) {
                ProcessingBus.emit(ProcessingEvent.Cancelled(ProcessingKind.STT))
            } catch (t: Throwable) {
                val msg = t.localizedMessage ?: "невідома помилка"
                ProcessingBus.emit(ProcessingEvent.Failed(ProcessingKind.STT, msg))
                showDoneNotification("Помилка розпізнавання", msg)
            } finally {
                ProcessingBus.pendingStt = null
                activeKind = null
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun runExport(req: ProcessingBus.ExportRequest) {
        acquireWakeLock()
        ProcessingBus.emit(ProcessingEvent.Running(ProcessingKind.EXPORT, "Підготовка експорту…", 0.02f, "Media3 GPU"))

        activeJob = scope.launch {
            try {
                val saved = VideoExporter.exportToGallery(
                    context = applicationContext,
                    clipUris = req.uris,
                    cues = req.cues,
                    style = req.style,
                    lumaMap = req.lumaMap
                ) { phase, frac ->
                    val detail = "${(frac * 100).toInt()}%"
                    ProcessingBus.emit(ProcessingEvent.Running(ProcessingKind.EXPORT, phase, frac, detail))
                    updateNotificationThrottled("Експорт Shorts MP4", frac, "$phase • $detail")
                }

                ProcessingBus.emit(ProcessingEvent.ExportCompleted(saved))
                showDoneNotification(
                    "Відео збережено в Галерею ✓",
                    "${saved.displayName} (Movies/SubCraft)"
                )
            } catch (_: CancellationException) {
                ProcessingBus.emit(ProcessingEvent.Cancelled(ProcessingKind.EXPORT))
            } catch (t: Throwable) {
                val msg = t.localizedMessage ?: "спробуй інше відео"
                ProcessingBus.emit(ProcessingEvent.Failed(ProcessingKind.EXPORT, msg))
                showDoneNotification("Помилка експорту", msg)
            } finally {
                ProcessingBus.pendingExport = null
                activeKind = null
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun startForegroundSafe(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID_PROGRESS, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID_PROGRESS, notification)
        }
    }

    private fun updateNotificationThrottled(title: String, progress: Float, detail: String) {
        val now = System.currentTimeMillis()
        if (now - lastNotifMs < 400L && progress < 0.99f) return
        lastNotifMs = now
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIF_ID_PROGRESS, buildProgressNotification(title, progress, detail))
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Обробка відео та субтитрів",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Фонове розпізнавання Parakeet v3 та рендер Shorts MP4"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun openAppPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            200,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelPendingIntent(): PendingIntent {
        val intent = Intent(this, ProcessingService::class.java).apply {
            action = ACTION_CANCEL
        }
        return PendingIntent.getService(
            this,
            201,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildProgressNotification(title: String, progress: Float, detail: String): Notification {
        val pct = (progress.coerceIn(0f, 1f) * 1000).toInt()
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$title (${pct / 10}%)")
            .setContentText(detail)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(1000, pct, progress <= 0.02f)
            .setContentIntent(openAppPendingIntent())
            .addAction(0, "Зупинити", cancelPendingIntent())
            .build()
    }

    private fun showDoneNotification(title: String, text: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent())
            .build()
        nm.notify(NOTIF_ID_DONE, notif)
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(PowerManager::class.java) ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SubCraft:MediaProcessing").apply {
                setReferenceCounted(false)
                acquire(30 * 60 * 1000L)
            }
        } catch (_: Throwable) {}
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Throwable) {}
        wakeLock = null
    }

    override fun onDestroy() {
        activeJob?.cancel()
        scope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STT = "com.mangustpro.subcraft.action.START_STT"
        const val ACTION_EXPORT = "com.mangustpro.subcraft.action.START_EXPORT"
        const val ACTION_CANCEL = "com.mangustpro.subcraft.action.CANCEL_PROCESSING"
        private const val CHANNEL_ID = "subcraft_processing"
        private const val NOTIF_ID_PROGRESS = 5001
        private const val NOTIF_ID_DONE = 5002

        @Volatile private var sharedEngine: ParakeetEngine? = null

        fun getSharedEngine(context: Context): ParakeetEngine {
            return sharedEngine ?: synchronized(this) {
                sharedEngine ?: ParakeetEngine(context.applicationContext).also { sharedEngine = it }
            }
        }

        fun releaseEngine() {
            synchronized(this) {
                sharedEngine?.release()
                sharedEngine = null
            }
        }

        fun startStt(
            context: Context,
            uris: List<Uri>,
            maxWordsPerCue: Int,
            applyAutoKeywords: Boolean
        ) {
            ProcessingBus.pendingStt = ProcessingBus.SttRequest(uris, maxWordsPerCue, applyAutoKeywords)
            val intent = Intent(context, ProcessingService::class.java).apply { action = ACTION_STT }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startExport(
            context: Context,
            uris: List<Uri>,
            cues: List<SubtitleCue>,
            style: SubtitleStyle,
            lumaMap: LumaBandMap?
        ) {
            ProcessingBus.pendingExport = ProcessingBus.ExportRequest(uris, cues, style, lumaMap)
            val intent = Intent(context, ProcessingService::class.java).apply { action = ACTION_EXPORT }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context) {
            val intent = Intent(context, ProcessingService::class.java).apply { action = ACTION_CANCEL }
            context.startService(intent)
        }
    }
}
