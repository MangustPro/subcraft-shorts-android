package com.mangustpro.subcraft.stt

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mangustpro.subcraft.MainActivity
import com.mangustpro.subcraft.R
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

sealed interface ModelDownloadEvent {
    data object Idle : ModelDownloadEvent
    data class Running(val progress: ModelDownloadProgress) : ModelDownloadEvent
    data object Completed : ModelDownloadEvent
    data object Paused : ModelDownloadEvent
    data class Failed(val message: String) : ModelDownloadEvent
}

/**
 * Shared process-wide state bus so UI always stays in sync even after app is backgrounded or reopened.
 */
object ModelDownloadBus {
    private val _event = MutableStateFlow<ModelDownloadEvent>(ModelDownloadEvent.Idle)
    val event: StateFlow<ModelDownloadEvent> = _event.asStateFlow()

    internal fun emit(value: ModelDownloadEvent) {
        _event.value = value
    }

    fun resetToIdle() {
        if (_event.value !is ModelDownloadEvent.Running) {
            _event.value = ModelDownloadEvent.Idle
        }
    }
}

/**
 * Foreground Service (dataSync) with WakeLock + system notification progress bar.
 * Keeps Parakeet v3 downloading at full speed in background, with screen off, or after closing UI.
 */
class ModelDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotifMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()

        when (intent?.action) {
            ACTION_CANCEL -> {
                downloadJob?.cancel()
                downloadJob = null
                ModelDownloadBus.emit(ModelDownloadEvent.Paused)
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                if (downloadJob?.isActive == true) {
                    return START_STICKY
                }
                startForegroundSafe(
                    buildProgressNotification(
                        phase = "Завантаження Parakeet v3…",
                        progress = 0.01f,
                        detail = "Підключення (6 потоків)…"
                    )
                )
                startDownloadJob()
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startDownloadJob() {
        acquireWakeLock()
        ModelDownloadBus.emit(
            ModelDownloadEvent.Running(
                ModelDownloadProgress("Завантаження Parakeet v3…", 0.01f, "Підключення…")
            )
        )

        downloadJob = serviceScope.launch {
            try {
                ModelManager.downloadAndExtractModel(applicationContext) { progress ->
                    ModelDownloadBus.emit(ModelDownloadEvent.Running(progress))
                    val now = System.currentTimeMillis()
                    if (now - lastNotifMs > 450L || progress.progress >= 0.99f) {
                        lastNotifMs = now
                        val nm = getSystemService(NotificationManager::class.java)
                        nm?.notify(
                            NOTIF_ID_PROGRESS,
                            buildProgressNotification(progress.phase, progress.progress, progress.detail)
                        )
                    }
                }

                ModelDownloadBus.emit(ModelDownloadEvent.Completed)
                showCompletedNotification()
            } catch (_: CancellationException) {
                ModelDownloadBus.emit(ModelDownloadEvent.Paused)
            } catch (t: Throwable) {
                val msg = t.localizedMessage ?: "Перевір з'єднання — прогрес збережено для докачки"
                ModelDownloadBus.emit(ModelDownloadEvent.Failed(msg))
                showErrorNotification(msg)
            } finally {
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun startForegroundSafe(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID_PROGRESS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIF_ID_PROGRESS, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Завантаження AI-моделі",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Фонове завантаження локальної моделі Parakeet v3"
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
            100,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelPendingIntent(): PendingIntent {
        val intent = Intent(this, ModelDownloadService::class.java).apply {
            action = ACTION_CANCEL
        }
        return PendingIntent.getService(
            this,
            101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildProgressNotification(
        phase: String,
        progress: Float,
        detail: String
    ): Notification {
        val pct = (progress.coerceIn(0f, 1f) * 1000).toInt()
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$phase (${pct / 10}%)")
            .setContentText(detail)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(1000, pct, progress <= 0.01f)
            .setContentIntent(openAppPendingIntent())
            .addAction(0, "Пауза", cancelPendingIntent())
            .build()
    }

    private fun showCompletedNotification() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Parakeet v3 готовий ✓")
            .setContentText("Локальна AI-модель встановлена і працює 100% офлайн")
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent())
            .build()
        nm.notify(NOTIF_ID_DONE, notif)
    }

    private fun showErrorNotification(msg: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Завантаження призупинено")
            .setContentText("Прогрес збережено — відкрий SubCraft для докачки ($msg)")
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent())
            .build()
        nm.notify(NOTIF_ID_DONE, notif)
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(PowerManager::class.java) ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SubCraft:ParakeetDownload").apply {
                setReferenceCounted(false)
                acquire(30 * 60 * 1000L) // Safe 30-min cap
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
        downloadJob?.cancel()
        serviceScope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.mangustpro.subcraft.action.START_MODEL_DOWNLOAD"
        const val ACTION_CANCEL = "com.mangustpro.subcraft.action.CANCEL_MODEL_DOWNLOAD"
        private const val CHANNEL_ID = "subcraft_model_download"
        private const val NOTIF_ID_PROGRESS = 4001
        private const val NOTIF_ID_DONE = 4002

        fun start(context: Context) {
            val intent = Intent(context, ModelDownloadService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            val intent = Intent(context, ModelDownloadService::class.java).apply {
                action = ACTION_CANCEL
            }
            context.startService(intent)
        }
    }
}
