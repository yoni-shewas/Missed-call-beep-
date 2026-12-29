package com.pingback.app.overlay

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.pingback.app.MainActivity
import com.pingback.app.R
import com.pingback.core.model.ActiveReminder
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.ReminderEngine
import com.pingback.core.model.ThemeMode
import com.pingback.core.notifications.ReminderNotificationConstants
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Optional, user-initiated floating quick-resolve bubble (off by default).
 *
 * Shows a compact draggable PingBack pulse badge only when:
 * 1. The user explicitly turned on "Floating quick-resolve icon" in Reminder defaults.
 * 2. Android "Display over other apps" permission is granted.
 * 3. At least one active reminder is currently waiting for attention.
 *
 * Automatically hides when reminders reach zero. Never renders ads and never
 * runs a permanent foreground service.
 */
@Singleton
class FloatingIconManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: MonitoringRepository,
    private val reminderEngine: ReminderEngine,
) {
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val windowManager: WindowManager? by lazy {
        context.getSystemService(WindowManager::class.java)
    }

    private var observeJob: Job? = null
    private var bubbleView: View? = null
    private var panelView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var latestReminders: List<ActiveReminder> = emptyList()
    private var latestThemeMode: ThemeMode = ThemeMode.SYSTEM
    private var lastIsDark: Boolean? = null
    private var lastFloatingEnabled: Boolean = false
    private var dismissedUntilNewReminder: Boolean = false
    private var lastReminderIds: Set<String> = emptySet()

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

    fun startObserving() {
        if (observeJob != null) return
        observeJob = mainScope.launch {
            combine(
                repository.observeUserPreferences(),
                repository.observeActiveReminders(),
            ) { prefs, reminders -> prefs to reminders }
                .collect { (prefs, reminders) ->
                    latestThemeMode = prefs.themeMode
                    if (prefs.floatingIconEnabled && !lastFloatingEnabled) {
                        dismissedUntilNewReminder = false
                    }
                    lastFloatingEnabled = prefs.floatingIconEnabled

                    val currentIds = reminders.map { it.id }.toSet()
                    if (currentIds.any { it !in lastReminderIds }) {
                        dismissedUntilNewReminder = false
                    }
                    lastReminderIds = currentIds
                    latestReminders = reminders

                    val canShow = prefs.floatingIconEnabled &&
                        Settings.canDrawOverlays(context) &&
                        reminders.isNotEmpty() &&
                        !dismissedUntilNewReminder

                    if (canShow) {
                        val isDark = isDarkPalette()
                        if (lastIsDark != null && lastIsDark != isDark && bubbleView != null) {
                            val panelWasOpen = panelView != null
                            removeAllViews()
                            showOrUpdateBubble(reminders)
                            if (panelWasOpen) showQuickResolvePanel(reminders)
                        } else {
                            showOrUpdateBubble(reminders)
                        }
                        lastIsDark = isDark
                    } else {
                        lastIsDark = null
                        removeAllViews()
                    }
                }
        }
    }

    fun refreshNow() {
        mainScope.launch {
            val prefs = repository.getUserPreferencesSnapshot()
            val reminders = repository.getActiveRemindersSnapshot()
            latestThemeMode = prefs.themeMode
            latestReminders = reminders
            val canShow = prefs.floatingIconEnabled &&
                Settings.canDrawOverlays(context) &&
                reminders.isNotEmpty() &&
                !dismissedUntilNewReminder
            if (canShow) {
                val isDark = isDarkPalette()
                if (lastIsDark != null && lastIsDark != isDark && bubbleView != null) {
                    val panelWasOpen = panelView != null
                    removeAllViews()
                    showOrUpdateBubble(reminders)
                    if (panelWasOpen) showQuickResolvePanel(reminders)
                } else {
                    showOrUpdateBubble(reminders)
                }
                lastIsDark = isDark
            } else {
                lastIsDark = null
                removeAllViews()
            }
        }
    }

    private fun isDarkPalette(): Boolean = when (latestThemeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    private fun showOrUpdateBubble(reminders: List<ActiveReminder>) {
        val wm = windowManager ?: return
        val existing = bubbleView
        if (existing == null) {
            val view = buildBubbleView(reminders.size)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = context.resources.displayMetrics.widthPixels - dp(72)
                y = context.resources.displayMetrics.heightPixels / 3
            }
            attachDragAndTap(view, params, wm)
            runCatching {
                wm.addView(view, params)
                bubbleView = view
                bubbleParams = params
            }
        } else {
            val badge = existing.findViewWithTag<TextView>("count_badge")
            badge?.text = reminders.size.coerceAtMost(99).toString()
            if (panelView != null) {
                removePanel()
                showQuickResolvePanel(reminders)
            }
        }
    }

    private fun buildBubbleView(count: Int): View {
        val dark = isDarkPalette()
        val primaryBg = if (dark) Color.parseColor("#B8C5FF") else Color.parseColor("#3D50B2")
        val onPrimary = if (dark) Color.parseColor("#161E48") else Color.WHITE
        val borderColor = if (dark) Color.parseColor("#33384A") else Color.parseColor("#DDE1EF")

        val root = FrameLayout(context).apply {
            val pad = dp(4)
            setPadding(pad, pad, pad, pad)
        }

        val circle = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(dp(52), dp(52)).apply {
                gravity = Gravity.CENTER
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(primaryBg)
                setStroke(dp(1), borderColor)
            }
            elevation = dp(6).toFloat()
            val icon = ImageView(context).apply {
                setImageResource(com.pingback.core.notifications.R.drawable.ic_stat_pingback)
                setColorFilter(onPrimary)
                layoutParams = FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER)
            }
            addView(icon)
        }
        root.addView(circle)

        val badge = TextView(context).apply {
            tag = "count_badge"
            text = count.coerceAtMost(99).toString()
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#191D32"))
                setStroke(dp(1), Color.WHITE)
            }
            layoutParams = FrameLayout.LayoutParams(dp(20), dp(20)).apply {
                gravity = Gravity.TOP or Gravity.END
            }
        }
        root.addView(badge)
        return root
    }

    private fun attachDragAndTap(
        view: View,
        params: WindowManager.LayoutParams,
        wm: WindowManager,
    ) {
        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var dragging = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) dragging = true
                    if (dragging) {
                        params.x = initialX + dx
                        params.y = initialY + dy
                        runCatching { wm.updateViewLayout(view, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) {
                        togglePanel()
                    } else {
                        val screenH = context.resources.displayMetrics.heightPixels
                        val screenW = context.resources.displayMetrics.widthPixels
                        if (event.rawY > screenH * 0.86f) {
                            dismissedUntilNewReminder = true
                            removeAllViews()
                        } else {
                            // Snap smoothly to nearest horizontal edge
                            params.x = if (params.x + dp(26) < screenW / 2) dp(12) else screenW - dp(68)
                            params.y = params.y.coerceIn(dp(48), screenH - dp(140))
                            runCatching { wm.updateViewLayout(view, params) }
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun togglePanel() {
        if (panelView != null) {
            removePanel()
        } else if (latestReminders.isNotEmpty()) {
            showQuickResolvePanel(latestReminders)
        }
    }

    private fun showQuickResolvePanel(reminders: List<ActiveReminder>) {
        val wm = windowManager ?: return
        val dark = isDarkPalette()
        val cardBg = if (dark) Color.parseColor("#191C27") else Color.WHITE
        val borderColor = if (dark) Color.parseColor("#33384A") else Color.parseColor("#DDE1EF")
        val textPrimary = if (dark) Color.parseColor("#F0F1FA") else Color.parseColor("#191D32")
        val textMuted = if (dark) Color.parseColor("#ABB1C6") else Color.parseColor("#555D75")
        val accent = if (dark) Color.parseColor("#B8C5FF") else Color.parseColor("#3D50B2")
        val pillBg = if (dark) Color.parseColor("#2D3450") else Color.parseColor("#E1E7FF")

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(cardBg)
                setStroke(dp(1), borderColor)
            }
            elevation = dp(10).toFloat()
        }

        // Header
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            text = "PingBack · ${reminders.size} active"
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = TextView(context).apply {
            text = "Close"
            setTextColor(accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(8), dp(4), dp(4), dp(4))
            setOnClickListener { removePanel() }
        }
        header.addView(title)
        header.addView(closeBtn)
        container.addView(header)

        reminders.take(4).forEach { reminder ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(10), 0, dp(4))
            }
            val appTitle = TextView(context).apply {
                text = reminder.appLabel
                setTextColor(textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
            }
            val timeStr = Instant.ofEpochMilli(reminder.receivedAtMs)
                .atZone(ZoneId.systemDefault())
                .format(timeFormatter)
            val sub = TextView(context).apply {
                text = "Received $timeStr · ${reminder.remindersSent} sent"
                setTextColor(textMuted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            }
            val actions = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(8), 0, 0)
            }
            val snoozeBtn = TextView(context).apply {
                text = "Snooze"
                setTextColor(accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(12), dp(7), dp(12), dp(7))
                background = GradientDrawable().apply {
                    cornerRadius = dp(99).toFloat()
                    setColor(pillBg)
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
                setOnClickListener {
                    mainScope.launch { reminderEngine.snoozeReminder(reminder.id) }
                }
            }
            val dismissBtn = TextView(context).apply {
                text = "Dismiss"
                setTextColor(accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(12), dp(7), dp(12), dp(7))
                background = GradientDrawable().apply {
                    cornerRadius = dp(99).toFloat()
                    setColor(cardBg)
                    setStroke(dp(1), borderColor)
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    mainScope.launch { reminderEngine.dismissReminder(reminder.id) }
                }
            }
            actions.addView(snoozeBtn)
            actions.addView(dismissBtn)
            row.addView(appTitle)
            row.addView(sub)
            row.addView(actions)
            container.addView(row)
        }

        val openAppBtn = TextView(context).apply {
            text = "Open PingBack"
            setTextColor(accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(2))
            setOnClickListener {
                removePanel()
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(ReminderNotificationConstants.EXTRA_OPEN_ACTIVITY_TAB, true)
                }
                runCatching { context.startActivity(intent) }
            }
        }
        container.addView(openAppBtn)

        val panelWidth = (context.resources.displayMetrics.widthPixels - dp(32))
            .coerceAtLeast(dp(240))
            .coerceAtMost(dp(300))
        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
        }
        runCatching {
            wm.addView(container, params)
            panelView = container
        }
    }

    private fun removePanel() {
        val pv = panelView ?: return
        panelView = null
        runCatching { windowManager?.removeView(pv) }
    }

    private fun removeAllViews() {
        removePanel()
        val bv = bubbleView ?: return
        bubbleView = null
        bubbleParams = null
        runCatching { windowManager?.removeView(bv) }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics,
        ).toInt()
}
