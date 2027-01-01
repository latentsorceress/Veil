package org.veil.app

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

/** Writes the settings MainActivity reads; MainActivity applies whatever changed when it resumes. */
class SettingsActivity : ComponentActivity() {

    private val settings by lazy { Settings(this) }
    private lateinit var status: TextView
    private lateinit var pages: TextView
    private lateinit var notifSwitch: Switch
    private var poller: Poller? = null

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifSwitch.isChecked = granted
        setNotifications(granted)
    }

    private fun setNotifications(on: Boolean) {
        settings.notifications = on
        if (on) Notifications.resetBaseline(this)
        Notifications.reschedule(this, force = true)
    }

    private fun refreshStatus() {
        val t = settings.lastCheckAt
        status.text = if (t == 0L) getString(R.string.not_checked_yet)
        else getString(R.string.last_check, android.text.format.DateUtils.getRelativeTimeSpanString(t), settings.lastCheckSummary)
        pages.text = "Facebook: ${settings.themeFacebook}\nMessenger: ${settings.themeMessenger}\n\nLast notification check\n${settings.notifyDetails}"
    }

    private fun intervalLabel(minutes: Int) = when {
        minutes == 60 -> getString(R.string.every_hour)
        minutes > 60 -> getString(R.string.every_hours, minutes / 60)
        else -> getString(R.string.every_minutes, minutes)
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        Settings.nightOverride(base)?.let { applyOverrideConfiguration(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val dark = settings.isDark(applicationContext.resources.configuration.uiMode and 0x30 == 0x20)
        setTheme(if (dark) R.style.Theme_Veil_Dark else R.style.Theme_Veil_Light)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val fg = if (dark) 0xFFE4E6EB.toInt() else 0xFF1C1E21.toInt()
        val muted = if (dark) 0xFFB0B3B8.toInt() else 0xFF65676B.toInt()

        fun text(s: String, size: Float, color: Int, bold: Boolean = false, top: Int = 0) = TextView(this).apply {
            this.text = s; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(top) }
        }

        fun section(res: Int) = text(getString(res), 13f, muted, bold = true, top = 24)
        fun help(res: Int) = text(getString(res), 13f, muted, top = 4)

        fun toggle(res: Int, checked: Boolean, top: Int = 8, onChange: (Boolean) -> Unit) = Switch(this).apply {
            text = getString(res); setTextColor(fg); textSize = 16f
            isChecked = checked
            setOnCheckedChangeListener { _: CompoundButton, on -> onChange(on) }
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(top) }
        }

        fun radios(current: Int, labels: List<String>, values: List<Int>, onPick: (Int) -> Unit) = RadioGroup(this).apply {
            labels.forEachIndexed { i, l ->
                addView(RadioButton(context).apply {
                    id = View.generateViewId(); text = l; setTextColor(fg); tag = values[i]; isChecked = values[i] == current
                })
            }
            setOnCheckedChangeListener { g, id -> onPick(g.findViewById<View>(id).tag as Int) }
        }

        status = text("", 12f, muted, top = 8)
        notifSwitch = toggle(R.string.notifications_switch, settings.notifications) { on ->
            if (on && !Notifications.canPost(this)) askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            else setNotifications(on)
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(24))

            addView(text(getString(R.string.settings_title), 24f, fg, bold = true))
            val version = packageManager.getPackageInfo(packageName, 0).versionName
            addView(text(getString(R.string.app_version, version), 13f, muted, top = 2))

            addView(section(R.string.section_appearance))
            addView(text(getString(R.string.dark_mode), 16f, fg, top = 8))
            addView(radios(
                settings.dark,
                listOf(R.string.dark_follow_system, R.string.dark_always_light, R.string.dark_always_dark).map(::getString),
                listOf(Settings.DARK_SYSTEM, Settings.DARK_NEVER, Settings.DARK_ALWAYS),
            ) { settings.dark = it; recreate() })

            addView(section(R.string.section_ads))
            addView(toggle(R.string.hide_sponsored, settings.hideSponsored) { settings.hideSponsored = it })
            addView(help(R.string.hide_sponsored_help))

            addView(section(R.string.section_video))
            addView(toggle(R.string.prefer_h264, settings.preferH264) { settings.preferH264 = it })
            addView(help(R.string.prefer_h264_help))
            addView(toggle(R.string.reels_in_facebook, settings.reelsInFacebookTab, top = 12) { settings.reelsInFacebookTab = it })
            addView(help(R.string.reels_in_facebook_help))

            addView(section(R.string.section_pictures))
            addView(toggle(R.string.tap_to_view_image, settings.tapToViewImage) { settings.tapToViewImage = it })
            addView(help(R.string.tap_to_view_image_help))

            addView(section(R.string.section_notifications))
            addView(notifSwitch)
            addView(help(R.string.notifications_help))
            addView(toggle(R.string.notifications_include_messenger, settings.notifyMessenger, top = 12) { settings.notifyMessenger = it })
            addView(text(getString(R.string.check_every), 16f, fg, top = 12))
            addView(radios(
                settings.notifyEveryMinutes,
                Cfg.CHECK_INTERVALS_MINUTES.map(::intervalLabel),
                Cfg.CHECK_INTERVALS_MINUTES,
            ) { settings.notifyEveryMinutes = it; Notifications.reschedule(context, force = true) })
            addView(status)
            addView(Button(context).apply {
                text = getString(R.string.check_now)
                setOnClickListener {
                    if (poller != null) return@setOnClickListener
                    if (!Notifications.canPost(context)) askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    isEnabled = false
                    this@SettingsActivity.status.text = getString(R.string.checking)
                    poller = Poller(applicationContext, manual = true) {
                        poller = null; isEnabled = true; refreshStatus()
                    }.also { it.start() }
                }
            })

            addView(section(R.string.section_messenger))
            addView(text(getString(R.string.desktop_zoom), 16f, fg, top = 8))
            val zooms = listOf(0, 60, 80, 100)
            addView(radios(
                settings.zoom,
                zooms.map { if (it == 0) getString(R.string.zoom_fit) else getString(R.string.zoom_percent, it) },
                zooms,
            ) { settings.zoom = it })

            addView(section(R.string.section_diagnostics))
            pages = text("", 11f, muted, top = 8).apply { setTextIsSelectable(true) }
            addView(pages)
            val rep = CrashLog.report(context).ifEmpty { getString(R.string.no_crashes) }
            addView(text(rep, 11f, muted, top = 8).apply { setTextIsSelectable(true); typeface = android.graphics.Typeface.MONOSPACE })
            addView(Button(context).apply {
                text = getString(R.string.clear); setOnClickListener { CrashLog.clear(context); recreate() }
            })
        }

        refreshStatus()
        setContentView(ScrollView(this).apply {
            addView(col)
            ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
                val i = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                v.setPadding(i.left, i.top, i.right, i.bottom)
                WindowInsetsCompat.CONSUMED
            }
        })
    }

    override fun onDestroy() {
        poller?.cancel(); poller = null
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
