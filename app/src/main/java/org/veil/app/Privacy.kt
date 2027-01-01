package org.veil.app

import android.net.Uri

/** Pure URL policy: what to block, what stays in-app, and how to clean links. */
object Privacy {

    /** Hosts that stay inside the app (login, content, CDNs). Everything else opens in your browser. */
    private val ownHosts = listOf("facebook.com", "messenger.com", "fbcdn.net", "fbsbx.com")

    /** Third-party trackers / ad endpoints. Requests to these never leave the device. */
    private val blockedHosts = listOf(
        "connect.facebook.net",      // Facebook SDK / Pixel loader (used on other sites, not needed here)
        "pixel.facebook.com",
        "an.facebook.com",           // Audience Network
        "analytics.facebook.com",
        "google-analytics.com",
        "googletagmanager.com",
        "doubleclick.net",
        "googlesyndication.com",
        "adservice.google.com",
    )

    private val appSchemes = setOf("market", "intent", "fb", "fb-messenger", "fb-messenger-public", "itms-apps")
    private val appStoreHosts = listOf("apps.apple.com", "itunes.apple.com", "onelink.me", "app.adjust.com")

    /** Facebook's own tracking-pixel endpoints on first-party hosts. */
    private val blockedPaths = listOf("/tr", "/tr/", "/impression.php", "/plugins/impression.php")

    /** Query parameters that only exist to identify you / your click. */
    private val trackingParams = setOf(
        "fbclid", "__tn__", "__cft__", "__xts__", "mibextid", "refsrc", "eav", "paipv",
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "gclid",
    )

    /** "Install / open our app" destinations; navigating to these is silently dropped. */
    fun isAppPrompt(uri: Uri) = isAppPrompt(uri.scheme, uri.host, uri.path)

    fun isAppPrompt(scheme: String?, host: String?, path: String?): Boolean {
        if (scheme?.lowercase() in appSchemes) return true
        if (host == null) return false
        if (hostMatches(host, "play.google.com") && path?.startsWith("/store/apps") == true) return true
        return appStoreHosts.any { hostMatches(host, it) }
    }

    fun hostMatches(host: String?, domain: String) =
        host != null && (host == domain || host.endsWith(".$domain"))

    fun isOwn(uri: Uri) = isOwnHost(uri.host)

    fun isOwnHost(host: String?) = ownHosts.any { hostMatches(host, it) }

    fun isMessenger(uri: Uri) = isMessenger(uri.host, uri.path)

    fun isMessenger(host: String?, path: String?): Boolean {
        if (hostMatches(host, "messenger.com")) return true
        if (path == null) return false
        return hostMatches(host, "facebook.com") &&
            (path == "/messages" || path.startsWith("/messages/") || path.startsWith("/messenger"))
    }

    /**
     * Where a Messenger address lives on www.facebook.com, or null if it is already there. messenger.com keeps a login
     * of its own; facebook.com/messages shares the one from the Facebook tab.
     */
    fun messagesUrl(uri: Uri) = messagesUrl(uri.host, uri.path)

    fun messagesUrl(host: String?, path: String?): String? {
        val chat = path.orEmpty().removePrefix("/messages")
        val isChat = chat.startsWith("/t/") || chat.startsWith("/e2ee/t/")
        val moved = hostMatches(host, "messenger.com") ||
            (host != "www.facebook.com" && hostMatches(host, "facebook.com") && (path == "/messages" || path?.startsWith("/messages/") == true))
        return if (!moved) null else if (isChat) "https://www.facebook.com/messages$chat" else Cfg.MESSENGER_HOME
    }

    fun isBlocked(uri: Uri) = isBlocked(uri.host, uri.path)

    fun isBlocked(host: String?, path: String?): Boolean {
        if (host == null) return false
        if (blockedHosts.any { hostMatches(host, it) }) return true
        return hostMatches(host, "facebook.com") && path in blockedPaths
    }

    /** The real destination of a Facebook l.php click-tracker redirect, or null if this isn't one. */
    fun redirectTarget(host: String?, path: String?, u: String?): String? {
        val isWrapper = (host == "l.facebook.com" || host == "lm.facebook.com" || host == "l.messenger.com") && path == "/l.php"
        return if (isWrapper) u else null
    }

    /** Unwrap Facebook's l.facebook.com/l.php?u=… click-tracker redirect, if that's what this is. */
    fun unwrapRedirect(uri: Uri): Uri =
        redirectTarget(uri.host, uri.path, uri.getQueryParameter("u"))?.let { Uri.parse(it) } ?: uri

    /** [params] without the tracking ones, or null if there was nothing to remove. */
    fun withoutTracking(params: List<Pair<String, String>>): List<Pair<String, String>>? =
        if (params.none { it.first in trackingParams }) null else params.filter { it.first !in trackingParams }

    /** Remove tracking query parameters; returns the same instance if nothing changed. */
    fun strip(uri: Uri): Uri {
        val params = uri.queryParameterNames.flatMap { n -> uri.getQueryParameters(n).map { n to it } }
        val kept = withoutTracking(params) ?: return uri
        val b = uri.buildUpon().clearQuery()
        kept.forEach { (k, v) -> b.appendQueryParameter(k, v) }
        return b.build()
    }
}
