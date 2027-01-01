package org.veil.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageView
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Two isolated-by-settings WebViews sharing one cookie jar:
 *  - Facebook  : mobile site (m.facebook.com), mobile user agent
 *  - Messenger : messenger.com with a *desktop* user agent and wide viewport,
 *                because the mobile site pushes you to install the Messenger app.
 */
class MainActivity : ComponentActivity() {

    private enum class Tab { FACEBOOK, MESSENGER }

    private lateinit var facebook: WebView
    private lateinit var messenger: WebView
    private lateinit var progress: ProgressBar
    private lateinit var btnFb: BarTab
    private lateinit var btnMsg: BarTab
    private var current = Tab.FACEBOOK

    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private val permQueue = ArrayDeque<PermissionRequest>()
    private var permActive: PermissionRequest? = null
    private var popup: WebView? = null
    private lateinit var content: FrameLayout

    private val appSettings by lazy { Settings(this) }

    private val filePicker =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            val data = r.data
            val uris = if (r.resultCode == RESULT_OK && data != null) {
                data.clipData?.let { c -> Array(c.itemCount) { c.getItemAt(it).uri } }
                    ?: data.data?.let { arrayOf(it) }
            } else null
            fileCallback?.onReceiveValue(uris)
            fileCallback = null
        }

    private val mediaPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            val req = permActive
            permActive = null
            if (req != null) answer(req)
            pumpPermissions()
        }

    private fun neededFor(req: PermissionRequest) = req.resources.mapNotNull {
        when (it) {
            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> Manifest.permission.CAMERA
            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> Manifest.permission.RECORD_AUDIO
            else -> null
        }
    }

    /** Grant whatever the OS now allows (camera/mic only), deny the rest. Never throws. */
    private fun answer(req: PermissionRequest) {
        val granted = req.resources.filter {
            (it == PermissionRequest.RESOURCE_VIDEO_CAPTURE && has(Manifest.permission.CAMERA)) ||
                (it == PermissionRequest.RESOURCE_AUDIO_CAPTURE && has(Manifest.permission.RECORD_AUDIO))
        }
        try { if (granted.isEmpty()) req.deny() else req.grant(granted.toTypedArray()) }
        catch (_: IllegalStateException) { /* request was cancelled or already answered */ }
    }

    /** Handle web permission requests one at a time so overlapping ones don't clobber each other. */
    private fun pumpPermissions() {
        if (permActive != null) return
        val req = permQueue.removeFirstOrNull() ?: return
        val missing = neededFor(req).filter { !has(it) }
        if (missing.isEmpty()) { answer(req); pumpPermissions(); return }
        permActive = req
        mediaPermissions.launch(missing.toTypedArray())
    }

    private fun closePopup() {
        val w = popup ?: return
        popup = null
        (w.parent as? ViewGroup)?.removeView(w)
        w.destroy()
    }

    private fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    /** The real system setting: the app context is never overridden, unlike this activity's own resources. */
    private val systemDark get() = applicationContext.resources.configuration.uiMode and 0x30 == 0x20
    private val isDark get() = appSettings.isDark(systemDark)
    private var appliedDark = false

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        Settings.nightOverride(base)?.let { applyOverrideConfiguration(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        appliedDark = isDark
        appliedAdblock = appSettings.hideSponsored
        appliedZoom = appSettings.zoom
        setTheme(if (appliedDark) R.style.Theme_Veil_Dark else R.style.Theme_Veil_Light)
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Never hand cookies to third parties; this is global for the process.
        CookieManager.getInstance().setAcceptCookie(true)

        facebook = newWebView(desktop = false)
        messenger = newWebView(desktop = true)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; visibility = View.GONE
        }

        content = FrameLayout(this).apply {
            addView(facebook, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(messenger, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(progress, FrameLayout.LayoutParams(MATCH_PARENT, dp(3)))
        }

        btnFb = barTab(R.drawable.ic_tab_feed, getString(R.string.tab_facebook), accent = if (appliedDark) 0xFF4599FF.toInt() else 0xFF1877F2.toInt()) { select(Tab.FACEBOOK) }
        btnMsg = barTab(R.drawable.ic_tab_chat, getString(R.string.tab_messenger), accent = if (appliedDark) 0xFFC084FC.toInt() else 0xFF8B3FD9.toInt()) { select(Tab.MESSENGER) }
        val btnMore = barTab(R.drawable.ic_tab_more, getString(R.string.tab_more), accent = barMuted) { showMenu(it) }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(60)   // grows with the system font size instead of clipping
            addView(btnFb.root); addView(btnMsg.root); addView(btnMore.root)
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (appliedDark) 0xFF242526.toInt() else 0xFFFFFFFF.toInt())
            addView(View(this@MainActivity).apply { setBackgroundColor(if (appliedDark) 0xFF3E4042.toInt() else 0xFFDADDE1.toInt()) }, LinearLayout.LayoutParams(MATCH_PARENT, 1))
            addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(content, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val i = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            WindowInsetsCompat.CONSUMED
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val wv = active()
                if (customView != null) hideCustom()
                else if (popup != null) closePopup()
                else if (wv.canGoBack()) wv.goBack()
                else if (current == Tab.MESSENGER) select(Tab.FACEBOOK)
                else { isEnabled = false; onBackPressedDispatcher.onBackPressed() }
            }
        })

        if (savedInstanceState != null) {
            facebook.restoreState(savedInstanceState.getBundle("fb") ?: Bundle())
            messenger.restoreState(savedInstanceState.getBundle("msg") ?: Bundle())
            select(Tab.entries[savedInstanceState.getInt("tab")])
        } else {
            facebook.loadUrl(Cfg.FACEBOOK_HOME)
            select(Tab.FACEBOOK)
            handleIntent(intent)
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (appSettings.dark == Settings.DARK_SYSTEM && isDark != appliedDark) recreate()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (intent.action == Intent.ACTION_VIEW && uri.scheme == "https" && Privacy.isOwn(uri)) route(Privacy.strip(uri))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", current.ordinal)
        outState.putBundle("fb", Bundle().also { facebook.saveState(it) })
        outState.putBundle("msg", Bundle().also { messenger.saveState(it) })
    }

    override fun onDestroy() {
        hideCustom()
        fileCallback?.onReceiveValue(null)
        closePopup()
        for (w in listOf(facebook, messenger)) { (w.parent as? ViewGroup)?.removeView(w); w.destroy() }
        super.onDestroy()
    }

    // ---- UI ---------------------------------------------------------------

    /** The Messenger tab has nothing useful in it (signed out, or it wandered off to another page): load it afresh when opened. */
    private var messengerStale = false

    /** Both tabs use facebook.com's cookies, so one login covers both. */
    private fun signedIn() = CookieManager.getInstance().getCookie("https://www.facebook.com/")?.contains("c_user=") == true

    private fun active() = if (current == Tab.FACEBOOK) facebook else messenger

    private fun select(tab: Tab) {
        current = tab
        facebook.visibility = if (tab == Tab.FACEBOOK) View.VISIBLE else View.GONE
        messenger.visibility = if (tab == Tab.MESSENGER) View.VISIBLE else View.GONE
        if (tab == Tab.MESSENGER && (messenger.url == null || messengerStale)) { messengerStale = false; messenger.loadUrl(Cfg.MESSENGER_HOME) }
        facebook.onResume(); messenger.onResume()
        (if (tab == Tab.FACEBOOK) messenger else facebook).onPause()
        btnFb.setSelected(tab == Tab.FACEBOOK)
        btnMsg.setSelected(tab == Tab.MESSENGER)
        progress.visibility = View.GONE
    }

    private val barMuted get() = if (appliedDark) 0xFFB0B3B8.toInt() else 0xFF65676B.toInt()

    /** One entry in the bottom bar: an icon in a pill that fills with the tab's colour when selected, and a label under it. */
    private inner class BarTab(val root: LinearLayout, private val pill: View, private val icon: ImageView, private val label: TextView, private val accent: Int) {
        fun setSelected(on: Boolean) {
            val tint = if (on) accent else barMuted
            icon.setColorFilter(tint)
            label.setTextColor(tint)
            label.typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            pill.background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(if (on) (accent and 0x00FFFFFF) or 0x2E000000 else 0)
            }
        }
    }

    private fun barTab(iconRes: Int, text: String, accent: Int, onClick: (View) -> Unit): BarTab {
        val icon = ImageView(this).apply { setImageResource(iconRes); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        val pill = FrameLayout(this).apply { addView(icon, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)) }
        val label = TextView(this).apply { this.text = text; textSize = 12f; gravity = Gravity.CENTER; maxLines = 1; ellipsize = null; includeFontPadding = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
            setPadding(dp(4), dp(8), dp(4), dp(8))
            addView(pill, LinearLayout.LayoutParams(dp(64), dp(32)))
            addView(label, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(2) })
            val a = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
            foreground = a.getDrawable(0); a.recycle()
            contentDescription = text
            setOnClickListener(onClick)
        }
        return BarTab(root, pill, icon, label, accent).also { it.setSelected(false) }
    }

    private fun showMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, R.string.menu_reload)
            menu.add(0, 2, 1, R.string.menu_open_in_browser)
            menu.add(0, 3, 2, R.string.menu_settings)
            menu.add(0, 4, 3, R.string.menu_log_out)
            setOnMenuItemClickListener {
                when (it.itemId) {
                    1 -> active().reload()
                    2 -> active().url?.let { u -> openExternal(Uri.parse(u)) }
                    3 -> startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                    4 -> wipe()
                }
                true
            }
            show()
        }
    }

    override fun onPause() { super.onPause(); CookieManager.getInstance().flush() }

    /** Settings are edited in SettingsActivity; apply whatever changed when we come back. */
    private var appliedAdblock = true
    private var appliedZoom = 0

    override fun onResume() {
        super.onResume()
        Notifications.clear(this); Notifications.reschedule(this)
        if (isDark != appliedDark) { recreate(); return }
        if (appSettings.hideSponsored != appliedAdblock) { appliedAdblock = appSettings.hideSponsored; facebook.reload() }
        val zoom = appSettings.zoom
        if (zoom != appliedZoom) { appliedZoom = zoom; messenger.setInitialScale(zoom); messenger.reload() }
    }

    private fun wipe() {
        for (w in listOf(facebook, messenger)) { w.clearCache(true); w.clearHistory(); w.clearFormData() }
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        Notifications.resetBaseline(this)
        WebStorage.getInstance().deleteAllData()
        facebook.loadUrl(Cfg.FACEBOOK_HOME)
        messenger.loadUrl("about:blank"); messengerStale = true
        select(Tab.FACEBOOK)
        Toast.makeText(this, R.string.toast_cleared, Toast.LENGTH_SHORT).show()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // ---- Navigation policy -----------------------------------------------

    /** Send a (cleaned, in-app) URL to the right tab. */
    private fun route(uri: Uri) {
        if (Privacy.isMessenger(uri)) {
            messengerStale = false; messenger.loadUrl(Privacy.messagesUrl(uri) ?: uri.toString()); select(Tab.MESSENGER)
        } else {
            facebook.loadUrl(uri.toString()); select(Tab.FACEBOOK)
        }
    }

    /** Show just the picture, full width, with pinch zoom. Back returns to the page. */
    private fun viewImage(view: WebView, url: String) {
        val esc = url.replace("&", "&amp;").replace("\"", "&quot;")
        val html = "<html><head><meta name='viewport' content='width=device-width,initial-scale=1,minimum-scale=0.5,maximum-scale=8,user-scalable=yes'></head>" +
            "<body data-veilviewer style='margin:0;background:#000;display:flex;align-items:center;min-height:100vh'><img src=\"$esc\" style='width:100%;height:auto'></body></html>"
        view.loadDataWithBaseURL(if (view === messenger) "https://www.facebook.com/" else "https://m.facebook.com/", html, "text/html", "utf-8", null)
    }

    /** Ask before saving: a long-press is easy to do by accident. */
    private fun confirmSave(url: String) {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.save_image_title)
            .setMessage(R.string.save_image_message)
            .setPositiveButton(R.string.save) { _, _ ->
                Toast.makeText(this, R.string.toast_saving_image, Toast.LENGTH_SHORT).show()
                saveImage(url)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Save to Pictures/Veil via MediaStore (no storage permission needed on Android 10+). */
    private fun saveImage(url: String) {
        if (android.os.Build.VERSION.SDK_INT < 29) { openExternal(Uri.parse(url)); return }
        Thread {
            val msg = try {
                val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 15_000; readTimeout = 30_000
                    setRequestProperty("User-Agent", Web.mobileUserAgent(this@MainActivity))
                }
                val type = conn.contentType?.substringBefore(';')?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
                val ext = when (type) { "image/png" -> "png"; "image/webp" -> "webp"; "image/gif" -> "gif"; else -> "jpg" }
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "veil-${System.currentTimeMillis()}.$ext")
                    put(android.provider.MediaStore.Images.Media.MIME_TYPE, type)
                    put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Veil")
                }
                val out = contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw java.io.IOException("can't create file")
                contentResolver.openOutputStream(out)!!.use { o -> conn.inputStream.use { it.copyTo(o) } }
                "Saved to Pictures/Veil"
            } catch (e: Exception) { "Couldn't save: ${e.message}" }
            runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
        }.start()
    }

    private fun openExternal(uri: Uri) {
        if (uri.scheme != "https" && uri.scheme != "http" && uri.scheme != "mailto" && uri.scheme != "tel") return
        try { startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)) }
        catch (_: Exception) { Toast.makeText(this, R.string.toast_no_app, Toast.LENGTH_SHORT).show() }
    }

    private inner class Client(private val desktop: Boolean, private val isPopup: Boolean) : WebViewClient() {
        /** The web renderer died (crash or OOM). Without this handler Android kills the whole app. */
        override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
            Toast.makeText(this@MainActivity, R.string.toast_page_crashed, Toast.LENGTH_LONG).show()
            finish()
            startActivity(Intent(this@MainActivity, MainActivity::class.java))
            return true
        }

        override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
            val raw = req.url
            if (raw.scheme == "veilimg") {                      // tap on a picture: show it alone
                raw.getQueryParameter("u")?.let { u ->
                    val p = Uri.parse(u)
                    if (p.scheme == "https" && Privacy.isOwn(p)) viewImage(view, u)
                }
                return true
            }
            val uri = Privacy.strip(Privacy.unwrapRedirect(raw))
            if (Privacy.isAppPrompt(uri)) return true   // "open in app" redirects: ignore
            if (uri.scheme != "https") { openExternal(uri); return true }
            if (!Privacy.isOwn(uri)) { openExternal(uri); return true }
            // Facebook's mobile site can't do Messenger: hand it to the desktop-mode tab.
            if (isPopup) return if (uri != raw) { view.loadUrl(uri.toString()); true } else false
            if (!desktop && Privacy.isMessenger(uri)) { route(uri); return true }
            if (desktop && Cfg.isLoginPage(uri)) {
                if (signedIn()) return false   // a security check on a live login: it has to be answered here
                messengerStale = true
                Toast.makeText(this@MainActivity, R.string.toast_log_in_once, Toast.LENGTH_LONG).show()
                facebook.loadUrl(Cfg.FACEBOOK_HOME); select(Tab.FACEBOOK)
                return true
            }
            if (desktop && !Privacy.isMessenger(uri)) { route(uri); return true }
            if (desktop) Privacy.messagesUrl(uri)?.let { view.loadUrl(it); return true }
            if (uri != raw) { view.loadUrl(uri.toString()); return true }
            return false
        }

        /** facebook.com/messages can move to the rest of the desktop site without a navigation; that belongs in the Facebook tab. */
        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            val uri = Uri.parse(url ?: return)
            if (view !== messenger || current != Tab.MESSENGER || !Privacy.hostMatches(uri.host, "facebook.com")) return
            if (Privacy.isMessenger(uri) || Cfg.isLoginPage(uri)) return
            messengerStale = true
            route(Privacy.strip(uri))
        }

        override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? = Web.intercept(req)

        /**
         * The video and reel scripts run both when the page starts and when it finishes: depending on the WebView
         * version the first injection can land before the new document exists. Each script guards against running twice.
         */
        private fun injectCore(view: WebView, uri: Uri) {
            if (appSettings.preferH264 && Privacy.isOwn(uri)) view.evaluateJavascript(Scripts.h264(this@MainActivity), null)
            if (desktop && !isPopup && appSettings.reelsInFacebookTab && Privacy.isMessenger(uri))
                view.evaluateJavascript(Scripts.messengerReels(this@MainActivity), null)
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            if (view === active()) progress.visibility = View.VISIBLE
            injectCore(view, Uri.parse(url ?: "about:blank"))
        }

        override fun onPageFinished(view: WebView, url: String?) {
            val uri = Uri.parse(url ?: "about:blank")
            injectCore(view, uri)
            if (!isPopup && appSettings.tapToViewImage && Privacy.isOwn(uri))
                view.evaluateJavascript(Scripts.tapImage(this@MainActivity), null)
            if (!desktop && Privacy.isOwn(uri)) {
                view.evaluateJavascript(Scripts.appPrompts(this@MainActivity), null)
                if (appSettings.hideSponsored) view.evaluateJavascript(Scripts.sponsored(this@MainActivity), null)
            }
            if (view === active()) progress.visibility = View.GONE
            // For Settings > Diagnostics: which colour scheme the page was asked for and which one it came back with.
            if (!isPopup && Privacy.isOwn(uri)) view.postDelayed({
                if (!isDestroyed) view.evaluateJavascript(Scripts.themeReport(this@MainActivity)) { raw ->
                    val r = try { org.json.JSONArray("[$raw]").getString(0) } catch (_: Exception) { return@evaluateJavascript }
                    val line = "app=${if (appliedDark) "dark" else "light"} $r"
                    if (desktop) appSettings.themeMessenger = line else appSettings.themeFacebook = line
                }
            }, 3_000)
        }
    }

    private var customView: View? = null
    private var customCb: WebChromeClient.CustomViewCallback? = null

    private fun hideCustom() {
        val v = customView ?: return
        customView = null
        (v.parent as? ViewGroup)?.removeView(v)
        customCb?.onCustomViewHidden(); customCb = null
        WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
    }

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, p: Int) {
            if (view === active()) { progress.progress = p; progress.visibility = if (p < 100) View.VISIBLE else View.GONE }
        }

        override fun onShowFileChooser(w: WebView, cb: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            fileCallback?.onReceiveValue(null)
            fileCallback = cb
            return try { filePicker.launch(params.createIntent()); true }
            catch (_: Exception) { fileCallback = null; false }
        }

        // Camera/mic for Messenger calls and voice notes: only when the page asks, and only the origin we trust.
        override fun onPermissionRequest(req: PermissionRequest) {
            if (!Privacy.isOwn(req.origin)) { req.deny(); return }
            val needed = req.resources.mapNotNull {
                when (it) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> Manifest.permission.CAMERA
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> Manifest.permission.RECORD_AUDIO
                    else -> null
                }
            }
            if (needed.isEmpty()) { req.deny(); return }
            permQueue.addLast(req)
            pumpPermissions()
        }

        override fun onPermissionRequestCanceled(req: PermissionRequest) {
            permQueue.remove(req)
            if (permActive === req) permActive = null
        }

        // Messenger starts calls in a popup window; show it as an overlay and close it when the page says so.
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, msg: android.os.Message): Boolean {
            if (!isUserGesture || popup != null) return false
            val w = newWebView(desktop = view === messenger, isPopup = true)
            popup = w
            content.addView(w, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            (msg.obj as WebView.WebViewTransport).webView = w
            msg.sendToTarget()
            return true
        }

        override fun onCloseWindow(window: WebView) = closePopup()

        // Fullscreen video (reels, clips). Without these the page's fullscreen request has nowhere to go.
        override fun onShowCustomView(view: View, cb: CustomViewCallback) {
            if (customView != null) { cb.onCustomViewHidden(); return }
            customView = view; customCb = cb
            (window.decorView as ViewGroup).addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }

        override fun onHideCustomView() = hideCustom()

        // Location is never granted.
        override fun onGeolocationPermissionsShowPrompt(origin: String, cb: android.webkit.GeolocationPermissions.Callback) =
            cb.invoke(origin, false, false)
    }

    private fun newWebView(desktop: Boolean, isPopup: Boolean = false) = WebView(this).apply {
        webViewClient = Client(desktop, isPopup)
        webChromeClient = Chrome()
        // Calls open in a fresh popup that has had no tap yet; let Messenger/call media start without one.
        // The Facebook feed keeps the tap requirement.
        Web.configure(this, desktop, mediaNeedsGesture = !(desktop || isPopup))
        settings.apply {
            setSupportMultipleWindows(true)   // calls open in a popup; only honoured on a user tap
            if (desktop) {
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                setInitialScale(appSettings.zoom)
            }
        }
        setBackgroundColor(if (appliedDark) 0xFF18191A.toInt() else 0xFFFFFFFF.toInt())
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            settings.isAlgorithmicDarkeningAllowed = appliedDark
        } else if (android.os.Build.VERSION.SDK_INT >= 29) {
            @Suppress("DEPRECATION")
            settings.forceDark = if (appliedDark) WebSettings.FORCE_DARK_ON else WebSettings.FORCE_DARK_OFF
        }
        // Keep the visible page's renderer at high priority so video/audio start promptly.
        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        // Don't autofill into pages and don't expose any JS bridge (none is ever added).
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        setDownloadListener { url, _, _, _, _ -> openExternal(Uri.parse(url)) }
        // Long-press a picture to save it (found even under an overlay). A tap shows it alone (see Scripts.tapImage).
        if (!isPopup) {
            var downX = 0f; var downY = 0f
            var onControl = false   // is the finger on a reaction/like/menu button? Decided at touch-down, long before the long-press fires.
            setOnTouchListener { v, e ->
                if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                    downX = e.x; downY = e.y; onControl = false
                    @Suppress("DEPRECATION") val sc = (v as WebView).scale.takeIf { it > 0f } ?: resources.displayMetrics.density
                    v.evaluateJavascript(Scripts.controlAt(this@MainActivity, downX / sc, downY / sc)) { onControl = it == "true" }
                }
                false
            }
            setOnLongClickListener { v ->
                if (onControl) return@setOnLongClickListener false   // let the page handle it (reaction picker etc.)
                @Suppress("DEPRECATION") val dpr = (v as WebView).scale.takeIf { it > 0f } ?: resources.displayMetrics.density
                v.evaluateJavascript(Scripts.imageAt(this@MainActivity, downX / dpr, downY / dpr)) { raw ->
                    val url = try { org.json.JSONArray("[$raw]").getString(0) } catch (_: Exception) { "" }
                    if (url.startsWith("https://") && Privacy.isOwn(Uri.parse(url))) confirmSave(url)
                }
                true
            }
        }
    }
}
