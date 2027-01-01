package org.veil.app

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Local-only diagnostics: nothing is sent anywhere. Shown in Settings so a crash can be read without adb. */
object CrashLog {
    private fun file(ctx: Context) = File(ctx.filesDir, "last_crash.txt")

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        if (prev is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(app, prev))
    }

    private class Handler(val ctx: Context, val prev: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            try { file(ctx).writeText("${Date()}\nthread ${t.name}\n${e.stackTraceToString().take(6000)}") } catch (_: Throwable) {}
            prev?.uncaughtException(t, e)
        }
    }

    /** Last Java crash plus the system's own record of why recent processes died (covers native crashes and OOM kills). */
    fun report(ctx: Context): String {
        val sb = StringBuilder()
        try {
            val wv = android.webkit.WebView.getCurrentWebViewPackage()
            sb.append("WebView ").append(wv?.packageName).append(' ').append(wv?.versionName).append("\n\n")
        } catch (_: Throwable) {}
        val f = file(ctx)
        if (f.exists()) sb.append("Last Java crash:\n").append(f.readText().take(2500)).append("\n\n")
        var shownTrace = false
        if (Build.VERSION.SDK_INT >= 30) {
            val am = ctx.getSystemService(ActivityManager::class.java)
            val exits = am?.getHistoricalProcessExitReasons(ctx.packageName, 0, 6).orEmpty()
                .filter { it.reason != ApplicationExitInfo.REASON_USER_REQUESTED && it.reason != ApplicationExitInfo.REASON_EXIT_SELF }
            for (x in exits) {
                sb.append(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(x.timestamp)))
                    .append("  ").append(reasonName(x.reason)).append("  ").append(x.processName)
                    .append("  rss=").append(x.rss / 1024).append("MB")
                if (!x.description.isNullOrEmpty()) sb.append("  ").append(x.description)
                sb.append('\n')
                if (x.reason == ApplicationExitInfo.REASON_CRASH_NATIVE && !shownTrace) {
                    shownTrace = true
                    sb.append(tombstone(x)).append('\n')
                }
            }
        }
        return sb.toString().trim()
    }

    /** A native crash's tombstone is a protobuf; pull out the readable strings (signal, abort message, library/function names). */
    private fun tombstone(x: ApplicationExitInfo): String = try {
        val bytes = x.traceInputStream?.use { it.readBytes() } ?: return "  (no tombstone available)"
        val out = ArrayList<String>()
        val cur = StringBuilder()
        fun flush() { if (cur.length >= 6) out += cur.toString(); cur.setLength(0) }
        for (b in bytes) { val c = b.toInt() and 0xff; if (c in 32..126) cur.append(c.toChar()) else flush() }
        flush()
        val keep = out.filter { it.contains("SIG") || it.contains(".so") || it.contains("::") || it.contains("Abort") ||
            it.contains("FATAL") || it.contains("chromium", true) || it.contains("libc") || it.contains("Check failed") ||
            it.contains("webview", true) || it.contains("(") }
        "  tombstone:\n" + keep.distinct().take(90).joinToString("\n") { "   " + it.replace(Regex("\\s*B\\(?[0-9a-f]{20,}.*"), "").take(140) }
    } catch (e: Throwable) { "  (tombstone unreadable: ${e.javaClass.simpleName})" }

    fun clear(ctx: Context) { file(ctx).delete() }

    private fun reasonName(r: Int) = when (r) {
        ApplicationExitInfo.REASON_CRASH -> "JAVA CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "NATIVE CRASH"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW MEMORY KILL"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE RESOURCES"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY DIED"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INIT FAILURE"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION CHANGE"
        else -> "reason $r"
    }
}
