package org.veil.app

import android.net.Uri

/** Everything app-specific about notification polling. */
object Cfg {
    const val PREFS = "veil"
    const val APP_NAME = "Veil"
    const val FACEBOOK_HOME = "https://m.facebook.com/"
    /** Messages on facebook.com rather than messenger.com: same login as the Facebook tab, and Meta is retiring messenger.com. */
    const val MESSENGER_HOME = "https://www.facebook.com/messages/"

    /** Choices offered for the background check interval (JobScheduler's minimum is 15 minutes). */
    val CHECK_INTERVALS_MINUTES = listOf(15, 30, 60, 120, 240)

    fun isLoginPage(uri: Uri): Boolean {
        val p = uri.path.orEmpty()
        return p.startsWith("/login") || p.startsWith("/checkpoint") || p.startsWith("/recover") ||
            p.startsWith("/two_step_verification") || p.startsWith("/two_factor")
    }

    val sources = listOf(
        Source(
            key = "fb-notif", label = "Facebook", url = "https://www.facebook.com/notifications",
            // The mobile site draws its lists without a single link, so there is nothing to read; the desktop one has them.
            desktop = true, messages = false,
            js = """function(){ ${Js.HELPERS}
              var items=pick(all('a[href*="notif_t="], a[href*="ref=notif"], a[href*="notif_id"]'),12);
              if(!items.length) items=pick(all('[role=main] [role=listitem], [role=listitem]'),25);
              return JSON.stringify({count:cnt('notification'),login:login(),items:items,info:info()}); }""",
        ),
        Source(
            key = "fb-msg", label = "Messenger", url = MESSENGER_HOME,
            desktop = true, messages = true,
            js = """function(){ ${Js.HELPERS}
              var rows=all('[role=row], a[href*="/t/"]').filter(function(r){return /unread/i.test(r.innerText||'')||/unread/i.test(r.getAttribute('aria-label')||'');});
              var items=pick(rows,3), chats={}; items.forEach(function(i){chats[i.h||i.t]=1;});
              return JSON.stringify({count:Math.max(cnt('message|chat'),Object.keys(chats).length),login:login(),items:items,info:info()}); }""",
        ),
    )
}
