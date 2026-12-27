package com.msls1441.agyclibox.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.msls1441.agyclibox.AgyCliBoxApp
import com.msls1441.agyclibox.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ForegroundService keeping PRoot Ubuntu containers and terminal sessions alive in background
 * with persistent notification, stop action, and optional WakeLock / WifiLock.
 * Author: Gemini&msls1441
 */
class ContainerKeepAliveService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            // Do not display a zombie keep-alive notification if restarted without active sessions.
            stopServiceGracefully(startId)
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_STOP -> {
                if (intent.getBooleanExtra(EXTRA_FROM_NOTIFICATION, false)) {
                    // Await DataStore commit on IO, then stop on Main with startId to avoid lock races
                    // or terminating a concurrently arriving ACTION_START_OR_UPDATE.
                    serviceScope.launch {
                        withContext(NonCancellable) {
                            runCatching {
                                AgyCliBoxApp.instance.settingsRepository.setKeepAlive(enabled = false)
                            }
                        }
                        withContext(Dispatchers.Main.immediate) {
                            stopServiceGracefully(startId)
                        }
                    }
                } else {
                    stopServiceGracefully(startId)
                }
                return START_NOT_STICKY
            }
            else -> {
                val containerName = intent.getStringExtra(EXTRA_CONTAINER_NAME) ?: "Ubuntu 24.04"
                val activeContainers = intent.getIntExtra(EXTRA_ACTIVE_CONTAINERS, 0)
                val activeSessions = intent.getIntExtra(EXTRA_ACTIVE_SESSIONS, 0)
                val useWakeLock = intent.getBooleanExtra(EXTRA_WAKELOCK, false)
                val useWifiLock = intent.getBooleanExtra(EXTRA_WIFILOCK, false)

                val startedForeground = runCatching {
                    val notification = buildNotification(
                        containerName = containerName,
                        activeContainers = activeContainers.coerceAtLeast(1),
                        activeSessions = activeSessions.coerceAtLeast(0),
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                }.isSuccess

                // Must still satisfy startForeground() before stopping on Android 12–15
                // to avoid ForegroundServiceDidNotStartInTimeException.
                if (!startedForeground || (activeContainers <= 0 && activeSessions <= 0)) {
                    stopServiceGracefully(startId)
                    return START_NOT_STICKY
                }

                updateLocks(useWakeLock = useWakeLock, useWifiLock = useWifiLock)
                _isRunning.value = true
                return START_NOT_STICKY
            }
        }
    }

    /**
     * Required on Android 15+ (targetSdk >= 35) for FOREGROUND_SERVICE_TYPE_DATA_SYNC:
     * gracefully release locks and stop the service when the 6-hour OS FGS quota expires
     * instead of crashing with ForegroundServiceDidNotStopInTimeException.
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopServiceGracefully(startId)
    }

    private fun stopServiceGracefully(startId: Int? = null) {
        releaseLocks()
        _isRunning.value = false
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching {
            if (startId != null) stopSelf(startId) else stopSelf()
        }
    }

    override fun onDestroy() {
        releaseLocks()
        _isRunning.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(
        containerName: String,
        activeContainers: Int,
        activeSessions: Int,
    ): Notification {
        val openAppIntent = Intent().apply {
            setClassName(this@ContainerKeepAliveService, "com.msls1441.agyclibox.MainActivity")
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, ContainerKeepAliveService::class.java).apply {
            action = ACTION_STOP
            putExtra(EXTRA_FROM_NOTIFICATION, true)
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val contentText = "容器: $containerName · 运行中 $activeContainers 个 · 终端会话 $activeSessions 个"

        return NotificationCompat.Builder(this, AgyCliBoxApp.KEEPALIVE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_terminal)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "停止保活", stopPendingIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateLocks(useWakeLock: Boolean, useWifiLock: Boolean) {
        if (useWakeLock) {
            runCatching {
                if (wakeLock == null) {
                    val pm = getSystemService(PowerManager::class.java)
                    wakeLock = pm?.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK,
                        "AgyCLIBox::ContainerWakeLock",
                    )?.apply {
                        setReferenceCounted(false)
                    }
                }
                wakeLock?.acquire(WAKELOCK_TIMEOUT_MS)
            }
        } else {
            runCatching {
                if (wakeLock?.isHeld == true) wakeLock?.release()
            }
            wakeLock = null
        }

        if (useWifiLock) {
            runCatching {
                if (wifiLock == null) {
                    val wm = applicationContext.getSystemService(WifiManager::class.java)
                    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                    } else {
                        @Suppress("DEPRECATION")
                        WifiManager.WIFI_MODE_FULL_HIGH_PERF
                    }
                    wifiLock = wm?.createWifiLock(mode, "AgyCLIBox::ContainerWifiLock")?.apply {
                        setReferenceCounted(false)
                    }
                }
                if (wifiLock?.isHeld == false) {
                    wifiLock?.acquire()
                }
            }
        } else {
            runCatching {
                if (wifiLock?.isHeld == true) wifiLock?.release()
            }
            wifiLock = null
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
    }

    companion object {
        const val NOTIFICATION_ID = 1441
        private const val WAKELOCK_TIMEOUT_MS = 6L * 60L * 60L * 1000L
        const val ACTION_START_OR_UPDATE = "com.msls1441.agyclibox.action.KEEPALIVE_START"
        const val ACTION_STOP = "com.msls1441.agyclibox.action.KEEPALIVE_STOP"

        const val EXTRA_CONTAINER_NAME = "extra_container_name"
        const val EXTRA_ACTIVE_CONTAINERS = "extra_active_containers"
        const val EXTRA_ACTIVE_SESSIONS = "extra_active_sessions"
        const val EXTRA_WAKELOCK = "extra_wakelock"
        const val EXTRA_WIFILOCK = "extra_wifilock"
        const val EXTRA_FROM_NOTIFICATION = "extra_from_notification"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun startOrUpdate(
            context: Context,
            activeContainerName: String,
            activeContainers: Int = 1,
            activeSessions: Int = 1,
            wakeLock: Boolean = false,
            wifiLock: Boolean = false,
        ) {
            if (activeContainers <= 0 && activeSessions <= 0) {
                stop(context)
                return
            }
            val intent = Intent(context, ContainerKeepAliveService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_CONTAINER_NAME, activeContainerName)
                putExtra(EXTRA_ACTIVE_CONTAINERS, activeContainers)
                putExtra(EXTRA_ACTIVE_SESSIONS, activeSessions)
                putExtra(EXTRA_WAKELOCK, wakeLock)
                putExtra(EXTRA_WIFILOCK, wifiLock)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ContainerKeepAliveService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.startService(intent)
            }.onFailure {
                runCatching {
                    context.stopService(Intent(context, ContainerKeepAliveService::class.java))
                }
            }
        }
    }
}
