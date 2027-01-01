package org.veil.app

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream

/** WebView setup shared by the browsing tabs and the background notification checker, so privacy settings can't drift apart. */
object Web {
    private fun chromeMajor(ctx: Context) =
        Regex("Chrome/(\\d+)").find(WebSettings.getDefaultUserAgent(ctx))?.groupValues?.get(1) ?: "140"

    /** The mobile site pushes the Messenger app, so messages get a desktop Chrome identity, with this WebView's own version. */
    fun desktopUserAgent(ctx: Context) =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${chromeMajor(ctx)}.0.0.0 Safari/537.36"

    /** The Sec-CH-UA hints go out beside the user agent and would otherwise still say "Android, mobile". */
    private fun desktopHints(view: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) return
        val v = chromeMajor(view.context)
        val brands = listOf("Chromium", "Google Chrome").map {
            UserAgentMetadata.BrandVersion.Builder().setBrand(it).setMajorVersion(v).setFullVersion("$v.0.0.0").build()
        }
        WebSettingsCompat.setUserAgentMetadata(
            view.settings,
            UserAgentMetadata.Builder().setBrandVersionList(brands).setFullVersion("$v.0.0.0")
                .setPlatform("Linux").setPlatformVersion("").setArchitecture("x86").setBitness(64).setModel("").setMobile(false).build(),
        )
    }

    /** The default WebView user agent without the "; wv" and "Version/4.0" giveaways. */
    fun mobileUserAgent(ctx: Context) =
        WebSettings.getDefaultUserAgent(ctx).replace("; wv", "").replace("Version/4.0 ", "")

    /** An empty 204 for blocked tracker requests, or null to let the request through. */
    fun intercept(req: WebResourceRequest): WebResourceResponse? =
        if (Privacy.isBlocked(req.url))
            WebResourceResponse("text/plain", "utf-8", 204, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        else null

    /** The locked-down settings every Veil WebView uses. Callers add what only they need. */
    @SuppressLint("SetJavaScriptEnabled") // Facebook doesn't function without it.
    fun configure(view: WebView, desktop: Boolean, mediaNeedsGesture: Boolean) {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, false)
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION") allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION") allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setGeolocationEnabled(false)
            @Suppress("DEPRECATION") saveFormData = false
            @Suppress("DEPRECATION") savePassword = false
            safeBrowsingEnabled = false // Safe Browsing pings Google with visited URLs
            mediaPlaybackRequiresUserGesture = mediaNeedsGesture
            javaScriptCanOpenWindowsAutomatically = false
            userAgentString = if (desktop) desktopUserAgent(view.context) else mobileUserAgent(view.context)
            if (desktop) {
                useWideViewPort = true
                loadWithOverviewMode = true
            }
        }
        if (desktop) desktopHints(view)
    }
}
