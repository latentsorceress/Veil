package org.veil.app

import android.content.Context
import android.content.res.Configuration
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Every user-facing setting, with its key and default in one place. Written by SettingsActivity, read everywhere else. */
class Settings(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences(Cfg.PREFS, Context.MODE_PRIVATE)

    /** 0 = follow system, 1 = always dark, 2 = always light. */
    var dark by int("dark", DARK_SYSTEM)
    var hideSponsored by bool("adblock", true)
    var preferH264 by bool("h264", true)
    var reelsInFacebookTab by bool("reels_fb", true)
    /** Tapping a picture shows only the picture instead of the site's viewer with the post on top. */
    var tapToViewImage by bool("tapimg", true)
    /** Messenger desktop zoom percent; 0 fits the page to the screen. */
    var zoom by int("zoom", 0)

    var notifications by bool("notif", false)
    var notifyEveryMinutes by int("notif_every", 30)
    var notifyMessenger by bool("notif_msgs", true)
    var lastCheckAt by long("notif_last", 0L)
    var lastCheckSummary by string("notif_status", "")
    /** What the last check found on each page (counts only), shown under Diagnostics. */
    var notifyDetails by string("notif_details", "")
    /** What the last page of each tab reported about its colours; shown under Diagnostics. */
    var themeFacebook by string("theme_fb", "")
    var themeMessenger by string("theme_msg", "")

    fun isDark(systemDark: Boolean) = dark == DARK_ALWAYS || (dark == DARK_SYSTEM && systemDark)

    private fun bool(key: String, def: Boolean) = object : ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = p.getBoolean(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) = p.edit().putBoolean(key, value).apply()
    }

    private fun int(key: String, def: Int) = object : ReadWriteProperty<Any?, Int> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = p.getInt(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) = p.edit().putInt(key, value).apply()
    }

    private fun long(key: String, def: Long) = object : ReadWriteProperty<Any?, Long> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = p.getLong(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Long) = p.edit().putLong(key, value).apply()
    }

    private fun string(key: String, def: String) = object : ReadWriteProperty<Any?, String> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = p.getString(key, def) ?: def
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) = p.edit().putString(key, value).apply()
    }

    companion object {
        /**
         * A configuration that pins the activity to light or dark whatever the system says, or null to follow the system.
         * Applied with applyOverrideConfiguration so the theme (values-night), the WebView's prefers-color-scheme and
         * everything else resolved from resources agree with the in-app choice.
         */
        fun nightOverride(ctx: Context): Configuration? {
            val night = when (Settings(ctx).dark) {
                DARK_ALWAYS -> Configuration.UI_MODE_NIGHT_YES
                DARK_NEVER -> Configuration.UI_MODE_NIGHT_NO
                else -> return null
            }
            return Configuration().apply { uiMode = night }
        }

        const val DARK_SYSTEM = 0
        const val DARK_ALWAYS = 1
        const val DARK_NEVER = 2
    }
}
