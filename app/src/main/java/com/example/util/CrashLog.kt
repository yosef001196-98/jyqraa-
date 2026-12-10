package com.example.util

import android.app.Activity
import android.app.AlertDialog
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
        val crashDir = dir ?: return
        runCatching {
            val file = File(crashDir, "actions.log")
            val kept = if (file.exists()) file.readLines().takeLast(MAX_CRUMBS - 1) else emptyList()
            file.writeText((kept + "${timeStamp()} $message").joinToString("\n"))
        }
    }

    /** Shows the last crash on the next launch, with Share so it can be sent in one tap. */
    fun showPendingCrash(activity: Activity) {
        val crashDir = dir ?: return
        val file = crashDir.listFiles()
            ?.filter { it.name.startsWith("crash-") }
            ?.maxByOrNull { it.lastModified() }
            ?: return
        val report = runCatching { file.readText() }.getOrNull() ?: return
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
            .setTitle("JY Story crashed last time")
            .setView(view)
            .setPositiveButton("Share") { _, _ ->
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "JY Story crash log")
                    putExtra(Intent.EXTRA_TEXT, report)
                }
                runCatching { activity.startActivity(Intent.createChooser(send, "Send crash log")) }
            }
            .setNeutralButton("Delete") { _, _ -> file.delete() }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun writeCrash(crashDir: File, error: Throwable) {
        val actions = File(crashDir, "actions.log").let { if (it.exists()) it.readText() else "(none)" }
        val report = buildString {
            appendLine("JY Story ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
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
