package com.msls1441.agyclibox

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.Process
import com.msls1441.agyclibox.data.ContainerRepository
import com.msls1441.agyclibox.data.SettingsRepository
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * Application entry point for AgyCLI Box.
 * Author: Gemini&msls1441
 */
class AgyCliBoxApp : Application() {

    val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }
    val containerRepository: ContainerRepository by lazy { ContainerRepository(this) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        if (!isCrashReporterProcess()) {
            installCrashHandler()
            createNotificationChannels()
        }
    }

    private fun isCrashReporterProcess(): Boolean {
        val processName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            runCatching {
                File("/proc/self/cmdline").readText().trim('\u0000', ' ', '\n')
            }.getOrDefault("")
        }
        return processName.endsWith(":crash")
    }

    private fun installCrashHandler() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val report = runCatching { formatCrashReport(thread, throwable) }
                .getOrElse { "AgyCLI Box crash: ${throwable.javaClass.name}: ${throwable.message}" }
            persistCrashReport(report)
            val launched = runCatching {
                val safeExtra = if (report.length > 120_000) {
                    report.take(120_000) + "\n\n... [truncated; full report saved to last_crash.txt]"
                } else {
                    report
                }
                val intent = Intent().apply {
                    setClassName(packageName, CRASH_REPORT_ACTIVITY_CLASS)
                    putExtra(EXTRA_CRASH_REPORT, safeExtra)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                startActivity(intent)
            }.isSuccess

            if (!launched) {
                previousHandler?.uncaughtException(thread, throwable)
            }
            Process.killProcess(Process.myPid())
            exitProcess(10)
        }
    }

    private fun formatCrashReport(thread: Thread, throwable: Throwable): String {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        return buildString {
            appendLine("=== AgyCLI Box Crash Report ===")
            appendLine("Timestamp: $timestamp")
            appendLine("App: ${BuildConfig.APPLICATION_ID} v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("Thread: ${thread.name} (id=${thread.id})")
            appendLine()
            append(sw.toString())
        }
    }

    private fun persistCrashReport(report: String) {
        val targets = buildList {
            add(File(filesDir, "last_crash.txt"))
            getExternalFilesDir(null)?.let { add(File(it, "last_crash.txt")) }
            add(File("/storage/emulated/0/Download/DSH-Shared/agyclibox-crash.txt"))
        }
        for (target in targets) {
            runCatching {
                target.parentFile?.mkdirs()
                target.writeText(report)
            }
        }
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            KEEPALIVE_CHANNEL_ID,
            getString(R.string.notification_channel_keepalive_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_keepalive_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val KEEPALIVE_CHANNEL_ID = "agycli_keepalive_channel"
        const val EXTRA_CRASH_REPORT = "extra_crash_report"
        private const val CRASH_REPORT_ACTIVITY_CLASS =
            "com.msls1441.agyclibox.ui.CrashReportActivity"

        lateinit var instance: AgyCliBoxApp
            private set
    }
}
