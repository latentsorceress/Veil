package org.veil.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject

/** One page that is checked for new activity. [js] is a function expression returning JSON.stringify({count, items:[{t,h}]}). */
data class Source(
    val key: String,
    val label: String,
    val url: String,
    val desktop: Boolean,
    val messages: Boolean,
    val js: String,
)

/**
 * Native notifications without Google services / FCM: a periodic job loads the notification pages in a hidden
 * WebView (sharing the app's login cookies), reads what is on them and posts system notifications for new items.
 * Off by default. The first check after enabling only records what is already there.
 */
object Notifications {
    private const val JOB_ID = 4711
    private const val CHANNEL = "activity"

    fun prefs(ctx: Context) = ctx.getSharedPreferences(Cfg.PREFS, Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = Settings(ctx).notifications
    fun everyMinutes(ctx: Context) = Settings(ctx).notifyEveryMinutes.coerceAtLeast(15)

    fun canPost(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Switched off in Android's own settings, for the app or just for our channel: posting would silently do nothing. */
    fun blockedBySystem(ctx: Context): Boolean {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return true
        return !nm.areNotificationsEnabled() || nm.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE
    }

    /** Schedules or cancels the periodic job to match the settings. Cheap; call from onCreate and after any change. */
    fun reschedule(ctx: Context, force: Boolean = false) {
        val js = ctx.getSystemService(JobScheduler::class.java) ?: return
        if (!enabled(ctx)) { js.cancel(JOB_ID); return }
        val interval = everyMinutes(ctx) * 60_000L
        if (!force && js.getPendingJob(JOB_ID)?.intervalMillis == interval) return
        js.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(ctx, PollService::class.java))
                .setPeriodic(interval)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build()
        )
    }

    /** Remove our notifications (called when the app comes to the foreground). */
    fun clear(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)?.cancelAll()
    }

    /** Forget what has been seen so the next check starts from a clean baseline. */
    fun resetBaseline(ctx: Context) {
        val e = prefs(ctx).edit()
        for (s in Cfg.sources) e.remove("init_${s.key}").remove("seen_${s.key}").remove("count_${s.key}")
        e.remove("signed_out_notified").apply()
    }

    @SuppressLint("MissingPermission")
    fun post(ctx: Context, id: Int, group: String, title: String, text: String, url: String) {
        if (!canPost(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(Intent.ACTION_VIEW, Uri.parse(url), ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(ctx, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        nm.notify(
            id,
            Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setGroup(group)
                .setOnlyAlertOnce(true)
                .build()
        )
    }
}

class PollService : JobService() {
    private var poller: Poller? = null

    override fun onStartJob(params: JobParameters): Boolean {
        if (!Notifications.enabled(this)) return false
        poller = Poller(applicationContext, manual = false) { poller = null; jobFinished(params, false) }.also { it.start() }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        poller?.cancel(); poller = null
        return true // retry later
    }
}

/** Runs one check of every enabled [Source], one at a time, on the main thread. [done] gets a one-line summary. */
class Poller(ctx: Context, private val manual: Boolean, private val done: (String) -> Unit) {
    private val ctx = ctx.applicationContext
    private val prefs = Notifications.prefs(ctx)
    private val settings = Settings(ctx)
    private val handler = Handler(Looper.getMainLooper())
    private val queue = ArrayDeque(Cfg.sources.filter { !it.messages || settings.notifyMessenger })
    private val results = mutableListOf<String>()
    private val details = mutableListOf<String>()   // what each page looked like, for Settings > Diagnostics; never its text
    private var posted = false
    private var web: WebView? = null
    private var current: Source? = null
    private var token = 0           // bumps per page so late callbacks from a previous page are ignored
    private var finished = false

    fun start() = next()

    fun cancel() { finished = true; token++; handler.removeCallbacksAndMessages(null); teardown() }

    private fun teardown() { web?.let { it.stopLoading(); it.destroy() }; web = null }

    private fun finish() {
        if (finished) return
        finished = true
        teardown()
        var msg = results.joinToString("; ").ifEmpty { "nothing to check" }
        // "Check now" always answers with a notification, so you can see that they arrive even when nothing is new.
        if (manual && !posted) Notifications.post(ctx, 9001, "check", Cfg.APP_NAME, msg, Cfg.FACEBOOK_HOME)
        if (Notifications.blockedBySystem(ctx)) msg += "; " + ctx.getString(R.string.notif_blocked)
        settings.notifyDetails = details.joinToString("\n")
        settings.lastCheckAt = System.currentTimeMillis()
        settings.lastCheckSummary = msg
        done(msg)
    }

    private fun next() {
        if (finished) return
        teardown()
        val s = queue.removeFirstOrNull() ?: return finish()
        current = s
        val my = ++token
        val w = newWebView(s.desktop).also { web = it }
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest) = Privacy.isAppPrompt(req.url)
            override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? = Web.intercept(req)
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {}
            override fun onPageFinished(view: WebView, url: String?) {
                if (my != token) return
                // Single-page apps render after load; give them time, then retry once if nothing is there yet.
                handler.postDelayed({ extract(s, my, 1) }, 6_000)
            }
            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                if (my == token) fail(s, "renderer crashed")
                return true
            }
        }
        handler.postDelayed({ if (my == token) fail(s, "timed out") }, 60_000)
        w.loadUrl(s.url)
    }

    private fun fail(s: Source, why: String) {
        token++
        results += "${s.label}: $why"
        next()
    }

    private fun extract(s: Source, my: Int, attempt: Int) {
        if (my != token) return
        val w = web ?: return
        w.evaluateJavascript("(${s.js})()") { raw ->
            if (my != token) return@evaluateJavascript
            val o = try { JSONObject(JSONArray("[$raw]").getString(0)) } catch (_: Exception) { null }
            if (o == null) return@evaluateJavascript fail(s, "no data")
            val url = Uri.parse(w.url ?: s.url)
            details += "${s.label}: ${url.host}${url.path?.replace(Regex("\\d{5,}"), "#")} ${o.optString("info")} try=$attempt"
            if (Cfg.isLoginPage(url) || o.optBoolean("login")) {
                token++
                results += "${s.label}: signed out"
                if (!manual && !prefs.getBoolean("signed_out_notified", false)) {
                    prefs.edit().putBoolean("signed_out_notified", true).apply()
                    Notifications.post(ctx, 9000, "signin", Cfg.APP_NAME, ctx.getString(R.string.notif_sign_in_again), Cfg.FACEBOOK_HOME)
                }
                return@evaluateJavascript next()
            }
            val items = o.optJSONArray("items") ?: JSONArray()
            if (items.length() == 0 && o.optInt("count") == 0 && attempt < 2) {
                handler.postDelayed({ extract(s, my, attempt + 1) }, 5_000)
                return@evaluateJavascript
            }
            token++
            prefs.edit().remove("signed_out_notified").apply()
            ctx.getSystemService(NotificationManager::class.java)?.cancel(9000)
            results += "${s.label}: ${handle(s, o, items)}"
            next()
        }
    }

    /** Compare against what was seen last time, post notifications for new items. Returns a short summary. */
    private fun handle(s: Source, o: JSONObject, items: JSONArray): String {
        val count = o.optInt("count")
        val init = prefs.getBoolean("init_${s.key}", false)
        val seen = LinkedHashSet(prefs.getStringSet("seen_${s.key}", emptySet()) ?: emptySet())
        val lastCount = prefs.getInt("count_${s.key}", 0)

        data class Item(val hash: String, val text: String, val url: String)
        val list = (0 until items.length()).map { i ->
            val it = items.getJSONObject(i)
            // "Unread" is a label for screen readers; dropping it also keeps an item from looking new once it has been read.
            val text = NotificationText.clean(it.optString("t"))
            val href = Uri.parse(it.optString("h"))
            val own = href.scheme == "https" && Privacy.isOwn(href)
            val link = if (own) Privacy.strip(href).toString() else s.url
            // Hash on text without its age + the permalink without its query, so "59m" -> "1h" is not "new".
            val h = (NotificationText.key(text) + "|" + (if (own) href.buildUpon().clearQuery().fragment(null).build().toString() else "")).hashCode().toString()
            Item(h, text, link)
        }.distinctBy { it.hash }

        val fresh = list.filter { it.hash !in seen }
        val merged = LinkedHashSet<String>().apply { list.forEach { add(it.hash) }; addAll(seen) }.take(300).toSet()
        prefs.edit()
            .putBoolean("init_${s.key}", true)
            .putStringSet("seen_${s.key}", merged)
            .putInt("count_${s.key}", count)
            .apply()

        if (!init) {
            // Everything on the page is old news, but say how much is waiting so it is clear that notifications work.
            if (count > 0) postCount(s, count)
            return if (list.isEmpty() && count == 0) "nothing readable on the page" else "ready (${list.size} items, $count unread)"
        }
        if (list.isEmpty()) {
            // Nothing readable on the page; fall back to the unread count if it grew.
            if (count > lastCount) {
                postCount(s, count)
                return "count $count (+${count - lastCount})"
            }
            return if (count == 0) "nothing readable on the page" else "no change (count $count)"
        }
        if (fresh.isEmpty()) return "no change"
        if (fresh.size <= 3) {
            posted = true
            for (f in fresh) Notifications.post(ctx, f.hash.toInt(), s.key, s.label, f.text.take(200), f.url)
        } else {
            posted = true
            val preview = fresh.take(3).joinToString("\n") { "• " + it.text.take(80) }
            Notifications.post(ctx, s.key.hashCode(), s.key, ctx.getString(R.string.notif_n_new, s.label, fresh.size), preview, s.url)
        }
        return "${fresh.size} new"
    }

    private fun postCount(s: Source, count: Int) {
        posted = true
        val what = ctx.getString(if (s.messages) R.string.notif_unread_messages else R.string.notif_notifications)
        Notifications.post(ctx, s.key.hashCode(), s.key, s.label, "$what: $count", s.url)
    }

    private fun newWebView(desktop: Boolean) = WebView(ctx).apply {
        Web.configure(this, desktop, mediaNeedsGesture = true)
        // Make the hidden page behave as if visible so timers and rendering run.
        onResume(); resumeTimers()
        layout(0, 0, if (desktop) 1280 else 412, if (desktop) 900 else 860)
    }
}

/** JS shared by the per-app extractors. */
object Js {
    const val HELPERS = """
        // Unread count for one kind of thing. The number in the title adds up notifications and messages, so it only
        // stands in for notifications when no label gives a number.
        function cnt(kind){
          var best=0, a=new RegExp('(\\d+)\\+?\\s+(new\\s+|unread\\s+)?('+kind+')','i'), b=new RegExp('(?:'+kind+'|messenger)s?\\W+(\\d+)\\+?\\s+(?:new|unread)','i');
          if(kind==='notification') b=/notifications?\W+(\d+)\+?\s+(?:new|unread)/i;
          document.querySelectorAll('[aria-label]').forEach(function(e){
            var l=e.getAttribute('aria-label')||'';
            var r=a.exec(l)||b.exec(l);
            if(r&&+r[1]>best) best=+r[1];
          });
          var m=/^\s*\((\d+)\+?\)/.exec(document.title);
          return best||(kind==='notification'&&m?+m[1]:0);
        }
        function info(){return 'title='+(/^\s*\(\d+/.test(document.title)?'count':'plain')+' links='+all('a[href]').length+' notif='+all('a[href*="notif"]').length+' chats='+all('a[href*="/t/"]').length+' rows='+all('[role=row],[role=listitem]').length+' width='+innerWidth;}
        // Messenger shows its login form on the home page, without a login address.
        function login(){return !!document.querySelector('input[type=password]');}
        function pick(els,minLen){
          var out=[],seen={};
          els.forEach(function(e){
            var t=(e.innerText||'').replace(/\s+/g,' ').trim();
            if(t.length<minLen||seen[t]) return; seen[t]=1;
            var a=(e.tagName==='A')?e:e.querySelector('a[href]');
            out.push({t:t.slice(0,240),h:a?a.href:''});
          });
          return out.slice(0,40);
        }
        function all(sel,root){return Array.prototype.slice.call((root||document).querySelectorAll(sel));}
    """
}
