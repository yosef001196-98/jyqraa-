package com.example.util

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.widget.ScrollView
import android.widget.TextView
import com.example.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Records what the app was doing and saves the stack trace when it dies, so a crash on a phone we
 * cannot attach a debugger to can be read back on the next launch and shared in one tap.
 */
object CrashLog {
    private const val TAG = "JyStory"
    private const val MAX_CRUMBS = 80
    private var dir: File? = null

    fun install(context: Context) {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val crashDir = File(base, "jy-story-logs")
        crashDir.mkdirs()
        dir = crashDir
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { writeCrash(crashDir, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** One short line per meaningful action, so a report says what came just before. */
    fun crumb(message: String) {
        // Logcat as well as the file: a test run in CI can only read logcat, and the file lives in
        // the app's external storage where adb cannot reach it on a modern Android.
        Log.d(TAG, message)
        val crashDir = dir ?: return
        runCatching {
            val file = File(crashDir, "actions.log")
            val kept = if (file.exists()) file.readLines().takeLast(MAX_CRUMBS - 1) else emptyList()
            file.writeText((kept + "${timeStamp()} $message").joinToString("\n"))
        }
    }

    /**
     * Shows the last crash on the next launch, with Share so it can be sent in one tap.
     *
     * If the app was closed without an exception (the phone stopping it for memory, a stuck app, a
     * kill signal) there is no stack trace to show, so the reason the phone recorded is shown
     * instead, with the same action trail attached.
     */
    fun showPendingCrash(activity: Activity) {
        val crashDir = dir ?: return
        val crashFile = crashDir.listFiles()
            ?.filter { it.name.startsWith("crash-") }
            ?.maxByOrNull { it.lastModified() }

        if (crashFile != null) {
            val report = runCatching { crashFile.readText() }.getOrNull()
            if (report != null) {
                // Kept on disk after it is shown, under a name that will not be shown again, so
                // closing the dialog cannot lose the evidence.
                show(activity, "Qraa crashed last time", report) {
                    runCatching {
                        crashFile.renameTo(File(crashDir, "kept-${crashFile.name}"))
                    }
                }
                return
            }
        }

        val reason = lastExitReason(activity) ?: return
        val actions = File(crashDir, "actions.log").let { if (it.exists()) it.readText() else "(none)" }
        val report = buildString {
            appendLine("Qraa ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.SDK_INT}")
            appendLine()
            appendLine("No crash report was saved, so the app did not throw an error.")
            appendLine("The phone says the last session ended because: $reason")
            appendLine()
            appendLine("--- last actions ---")
            appendLine(actions)
        }
        show(activity, "Qraa closed on its own last time", report) { rememberReported() }
    }

    private fun show(activity: Activity, title: String, report: String, onDone: () -> Unit) {
        val view = ScrollView(activity).apply {
            addView(
                TextView(activity).apply {
                    text = report
                    textSize = 10f
                    setTextIsSelectable(true)
                    setPadding(48, 24, 48, 24)
                },
            )
        }
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setView(view)
            .setPositiveButton("Share") { _, _ ->
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Qraa log")
                    putExtra(Intent.EXTRA_TEXT, report)
                }
                runCatching { activity.startActivity(Intent.createChooser(send, "Send the log")) }
                onDone()
            }
            .setNegativeButton("Close") { _, _ -> onDone() }
            .show()
    }

    /**
     * Why the phone says the previous run ended, when it was not a normal close. Null on older
     * Android versions that do not record it, and for a normal exit or the user swiping the app away.
     */
    fun lastExitReason(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val manager = context.getSystemService(ActivityManager::class.java) ?: return null
        val reasons = runCatching {
            manager.getHistoricalProcessExitReasons(context.packageName, 0, 5)
        }.getOrNull() ?: return null
        val lastReported = runCatching { File(dir, "reported-exit.txt").readText().trim().toLong() }.getOrNull()
        val now = System.currentTimeMillis()
        // Nothing from before this install is his problem, and nothing already reported is repeated.
        val firstLaunch = runCatching { File(dir, "first-launch.txt").readText().trim().toLong() }.getOrNull()
            ?: now.also { runCatching { File(dir, "first-launch.txt").writeText(now.toString()) } }
        val since = maxOf(lastReported ?: 0L, firstLaunch)
        val exit = reasons.firstOrNull { it.timestamp < now - 3_000L && it.timestamp > since }
            ?: return null
        val text = when (exit.reason) {
            ApplicationExitInfo.REASON_LOW_MEMORY -> "the phone stopped it to free memory"
            ApplicationExitInfo.REASON_ANR -> "it stopped responding"
            ApplicationExitInfo.REASON_CRASH -> "it crashed"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "it crashed in native code"
            ApplicationExitInfo.REASON_SIGNALED -> "the system killed it"
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE ->
                if (Build.VERSION.SDK_INT >= 34) "it was using too much of the phone" else return null
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "it failed to start"
            else -> return null
        }
        pendingExitTimestamp = exit.timestamp
        val at = SimpleDateFormat("HH:mm", Locale.US).format(Date(exit.timestamp))
        return "$text (at $at, ${(now - exit.timestamp) / 60_000L} minutes before this launch)"
    }

    private var pendingExitTimestamp: Long = 0L

    private fun rememberReported() {
        if (pendingExitTimestamp <= 0L) return
        runCatching { File(dir, "reported-exit.txt").writeText(pendingExitTimestamp.toString()) }
    }

    private fun writeCrash(crashDir: File, error: Throwable) {
        val actions = File(crashDir, "actions.log").let { if (it.exists()) it.readText() else "(none)" }
        val report = buildString {
            appendLine("Qraa ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.SDK_INT}")
            appendLine("when: ${Date()}")
            appendLine()
            appendLine(error.stackTraceToString())
            appendLine("--- last actions ---")
            appendLine(actions)
        }
        File(crashDir, "crash-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.txt")
            .writeText(report)
        Log.e(TAG, report)
    }

    private fun timeStamp(): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
}
