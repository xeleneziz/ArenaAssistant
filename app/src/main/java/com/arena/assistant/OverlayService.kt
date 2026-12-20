package com.arena.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

class OverlayService : Service() {
    companion object {
        const val ACTION_START = "com.arena.assistant.START"
        const val ACTION_UPDATE = "com.arena.assistant.UPDATE"
        const val ACTION_STOP = "com.arena.assistant.STOP"
        @Volatile var isRunning = false
            private set
        private const val CHANNEL_ID = "arena_overlay"
        private const val NOTIFICATION_ID = 401
    }

    private lateinit var wm: WindowManager
    private var bubble: TextView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panel: View? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var expanded = false
    private val purple = Color.rgb(133, 85, 255)
    private val green = Color.rgb(82, 224, 163)
    private val card = Color.rgb(23, 20, 40)
    private val white = Color.WHITE
    private val muted = Color.rgb(181, 175, 202)

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopSelf(); return START_NOT_STICKY }
            ACTION_UPDATE -> { refreshBubble(); refreshPanel(); return START_STICKY }
        }
        if (!android.provider.Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY }
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIFICATION_ID, notification)
        if (bubble == null) {
            MatchStore.beginSession(this)
            createBubble()
        }
        isRunning = true
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Плавающая панель", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Уведомление о работающей панели Arena Assistant"
            })
        }
    }

    private fun buildNotification(): Notification {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        val pending = launch?.let { android.app.PendingIntent.getActivity(this, 0, it, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE) }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle("Arena Assistant активен")
            .setContentText("Нажмите на плавающую кнопку, чтобы открыть панель")
            .setOngoing(true).setContentIntent(pending).build()
    }

    private fun type() = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE

    private fun createBubble() {
        val size = dp(MatchStore.size(this))
        val button = TextView(this).apply {
            text = "🤖"; textSize = 24f; gravity = Gravity.CENTER; setTextColor(white)
            background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(purple) }
            alpha = MatchStore.alpha(this@OverlayService) / 100f
            elevation = dp(8).toFloat()
        }
        val saved = MatchStore.position(this)
        val params = WindowManager.LayoutParams(size, size, type(), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (saved.first >= 0) saved.first else dp(12)
            y = if (saved.second >= 0) saved.second else dp(190)
        }
        button.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0; private var startY = 0; private var touchX = 0f; private var touchY = 0f; private var moved = false
            override fun onTouch(view: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x; startY = params.y; touchX = event.rawX; touchY = event.rawY; moved = false; return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchX).roundToInt(); val dy = (event.rawY - touchY).roundToInt()
                        if (abs(dx) > dp(3) || abs(dy) > dp(3)) moved = true
                        if (moved) {
                            val bounds = screenBounds()
                            params.x = (startX + dx).coerceIn(0, (bounds.first - view.width).coerceAtLeast(0))
                            params.y = (startY + dy).coerceIn(0, (bounds.second - view.height).coerceAtLeast(0))
                            runCatching { wm.updateViewLayout(view, params) }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (moved) MatchStore.savePosition(this@OverlayService, params.x, params.y) else togglePanel()
                        return true
                    }
                }
                return false
            }
        })
        bubble = button
        bubbleParams = params
        runCatching { wm.addView(button, params) }.onFailure { stopSelf() }
    }

    private fun togglePanel() { if (expanded) hidePanel() else showPanel() }

    private fun showPanel() {
        if (panel != null) return
        expanded = true
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(15))
            background = android.graphics.drawable.GradientDrawable().apply { setColor(card); cornerRadius = dp(22).toFloat(); setStroke(dp(1), Color.rgb(78, 61, 112)) }
            elevation = dp(12).toFloat()
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(label("ARENA ASSISTANT", 12, muted, true), LinearLayout.LayoutParams(0, -2, 1f))
        val minimize = action("−", purple, 34)
        val close = action("×", Color.rgb(69, 48, 82), 34)
        top.addView(minimize, lp(34, 34))
        val topGap = View(this)
        top.addView(topGap, LinearLayout.LayoutParams(dp(7), 1))
        top.addView(close, lp(34, 34))
        root.addView(top)
        minimize.setOnClickListener { hidePanel() }
        close.setOnClickListener { hidePanel() }
        root.addView(label("●  Помощник активен", 14, green, true), margin(top = 10))

        val results = MatchStore.all(this)
        val wins = results.count { it.won }
        val stats = label("Матчи  ${results.size}      Победы  $wins  (${if (results.isEmpty()) 0 else wins * 100 / results.size}%)\nКубки  ${signed(results.sumOf { it.trophies })}      Сессия  ${MatchStore.durationLabel(MatchStore.sessionStart(this))}", 13, white, false)
        stats.setLineSpacing(dp(5).toFloat(), 1f)
        root.addView(stats, margin(top = 13))
        root.addView(label("ТАКТИЧЕСКАЯ ПОДСКАЗКА", 11, muted, true), margin(top = 16))
        root.addView(label("После неудачной серии сделайте паузу и пересмотрите выбранную тактику. Меняйте по одному фактору за раз.", 13, white), margin(top = 6))
        root.addView(label("Советы общие: приложение не считывает данные игры.", 11, muted), margin(top = 8))
        val bottom = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val openStats = action("Статистика", purple, 44)
        val openSettings = action("Настройки", Color.rgb(55, 44, 78), 44)
        val stop = action("Стоп", Color.rgb(69, 48, 82), 44)
        bottom.addView(openStats, LinearLayout.LayoutParams(0, dp(42), 1f))
        bottom.addView(View(this), LinearLayout.LayoutParams(dp(6), 1))
        bottom.addView(openSettings, LinearLayout.LayoutParams(0, dp(42), 1f))
        bottom.addView(View(this), LinearLayout.LayoutParams(dp(6), 1))
        bottom.addView(stop, LinearLayout.LayoutParams(0, dp(42), 1f))
        root.addView(bottom, margin(top = 14))
        openStats.setOnClickListener { openAppScreen("stats") }
        openSettings.setOnClickListener { openAppScreen("settings") }
        stop.setOnClickListener { stopSelf() }
        val params = WindowManager.LayoutParams(dp(292), WindowManager.LayoutParams.WRAP_CONTENT, type(), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            val pos = bubbleParams
            val screen = screenBounds()
            x = ((pos?.x ?: dp(12)) - dp(112)).coerceIn(0, (screen.first - dp(292)).coerceAtLeast(0))
            y = ((pos?.y ?: dp(190)) + dp(64)).coerceIn(dp(24), (screen.second - dp(360)).coerceAtLeast(dp(24)))
        }
        panel = root; panelParams = params
        runCatching { wm.addView(root, params) }.onFailure { panel = null; panelParams = null; expanded = false }
    }

    private fun openAppScreen(screen: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
            ?.putExtra(MainActivity.EXTRA_SCREEN, screen)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (launch != null) startActivity(launch)
    }

    private fun hidePanel() {
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null; panelParams = null; expanded = false
    }

    private fun refreshBubble() {
        bubble?.let { view ->
            val targetSize = dp(MatchStore.size(this))
            bubbleParams?.let { params ->
                params.width = targetSize; params.height = targetSize
                runCatching { wm.updateViewLayout(view, params) }
            }
            view.alpha = MatchStore.alpha(this) / 100f
        }
    }

    private fun refreshPanel() {
        if (expanded) { hidePanel(); showPanel() }
    }

    private fun screenBounds(): Pair<Int, Int> {
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= 30) {
            val bounds = wm.currentWindowMetrics.bounds
            return bounds.width() to bounds.height()
        } else {
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
        }
        return metrics.widthPixels to metrics.heightPixels
    }

    override fun onDestroy() {
        hidePanel()
        bubble?.let { runCatching { wm.removeView(it) } }
        bubble = null; bubbleParams = null
        isRunning = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private fun signed(value: Int) = if (value > 0) "+$value" else value.toString()
    private fun label(value: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color); if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun action(value: String, color: Int, height: Int) = TextView(this).apply {
        text = value; textSize = 13f; gravity = Gravity.CENTER; setTextColor(white); setTypeface(typeface, Typeface.BOLD); background = android.graphics.drawable.GradientDrawable().apply { setColor(color); cornerRadius = dp(13).toFloat() }; isClickable = true
    }
    private fun lp(width: Int, height: Int) = LinearLayout.LayoutParams(dp(width), dp(height))
    private fun margin(top: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
}
