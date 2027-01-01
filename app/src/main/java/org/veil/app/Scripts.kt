package org.veil.app

import android.content.Context

/** The JavaScript Veil injects into pages. Sources live in assets/js; each is read once and cached. */
object Scripts {
    private val cache = HashMap<String, String>()

    private fun load(ctx: Context, name: String): String = synchronized(cache) {
        cache.getOrPut(name) { ctx.assets.open("js/$name.js").bufferedReader().use { it.readText() } }
    }

    /** Hides posts labelled "Sponsored" / "Paid partnership". */
    fun sponsored(ctx: Context) = load(ctx, "watch") + "\n" + load(ctx, "sponsored")

    /** Hides "open in app" banners and app-store links. */
    fun appPrompts(ctx: Context) = load(ctx, "watch") + "\n" + load(ctx, "app_prompts")

    /** Tells the page this device can't decode VP9 / AV1 / HEVC so it serves H.264. */
    fun h264(ctx: Context) = load(ctx, "h264")

    /** Describes the colour scheme the page was asked for and the one it uses, for Settings > Diagnostics. */
    fun themeReport(ctx: Context) = load(ctx, "theme_report")

    /** Turns a tap on a large picture into a veilimg:// navigation so the app can show it alone. */
    fun tapImage(ctx: Context) = load(ctx, "tap_image")

    /** Finds the picture under a long-press; replace __X__ / __Y__ with CSS-pixel coordinates. */
    fun imageAt(ctx: Context, x: Float, y: Float) =
        load(ctx, "image_at").replace("__X__", x.toString()).replace("__Y__", y.toString())

    /** True when a press is on a button or link that doesn't wrap a big picture; replace __X__ / __Y__. */
    fun controlAt(ctx: Context, x: Float, y: Float) =
        load(ctx, "control_at").replace("__X__", x.toString()).replace("__Y__", y.toString())

    /** Turns a tap on a reel inside Messenger into a navigation the Facebook tab can handle. */
    fun messengerReels(ctx: Context) = load(ctx, "msg_reels")
}
