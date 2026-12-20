package com.arena.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import kotlin.math.roundToInt

class MainActivity : Activity() {
    companion object { const val EXTRA_SCREEN = "screen" }

    private val bg = Color.rgb(14, 11, 27)
    private val card = Color.rgb(23, 20, 40)
    private val purple = Color.rgb(133, 85, 255)
    private val green = Color.rgb(82, 224, 163)
    private val muted = Color.rgb(168, 162, 190)
    private var screen = "home"
    private var sessionDurationValue: TextView? = null
    private val sessionHandler = Handler(Looper.getMainLooper())
    private val sessionTicker = object : Runnable {
        override fun run() {
            sessionDurationValue?.text = MatchStore.durationLabel(MatchStore.sessionStart(this@MainActivity))
            if (sessionDurationValue != null) sessionHandler.postDelayed(this, 30_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        screen = savedInstanceState?.getString("screen")
            ?: intent.getStringExtra(EXTRA_SCREEN)?.takeIf { it == "stats" || it == "settings" }
            ?: "home"
        MatchStore.sessionStart(this)
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("screen", screen)
        super.onSaveInstanceState(outState)
    }

    @Deprecated("Deprecated by Android in favor of predictive back dispatch")
    override fun onBackPressed() {
        if (screen != "home") {
            screen = "home"
            render()
        } else {
            super.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        if (screen == "home") render() else scheduleSessionTicker()
    }

    override fun onPause() {
        sessionHandler.removeCallbacks(sessionTicker)
        super.onPause()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()
    private fun render() {
        sessionHandler.removeCallbacks(sessionTicker)
        sessionDurationValue = null
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        root.setOnApplyWindowInsetsListener { view, insets ->
            view.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            insets
        }
        val scroll = ScrollView(this)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(30))
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        scroll.addView(body)
        when (screen) {
            "settings" -> settings(body)
            "stats" -> stats(body)
            else -> home(body)
        }
        setContentView(root)
        body.alpha = 0f
        body.animate().alpha(1f).setDuration(220).start()
        scheduleSessionTicker()
    }

    private fun scheduleSessionTicker() {
        sessionHandler.removeCallbacks(sessionTicker)
        if (screen == "stats" && sessionDurationValue != null) {
            sessionDurationValue?.text = MatchStore.durationLabel(MatchStore.sessionStart(this))
            sessionHandler.postDelayed(sessionTicker, 30_000)
        }
    }

    private fun header(body: LinearLayout, title: String, back: Boolean = false) {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        if (back) {
            val b = button("‹", purple).apply { textSize = 28f; setPadding(0, 0, 0, dp(4)) }
            row.addView(b, LinearLayout.LayoutParams(dp(48), dp(48)))
            b.setOnClickListener { screen = "home"; render() }
        }
        val titleView = text(title, 27, Color.WHITE, true)
        row.addView(titleView, LinearLayout.LayoutParams(0, -2, 1f))
        body.addView(row)
    }

    private fun home(body: LinearLayout) {
        header(body, "Arena Assistant")
        body.addView(text("Версия 0.1  ·  помощник для игровых сессий", 13, muted), margin(top = 5, bottom = 20))
        val running = OverlayService.isRunning
        val status = card("СТАТУС РАБОТЫ", if (running) "●  Панель активна" else "●  Остановлена", if (running) green else muted)
        body.addView(status, margin(bottom = 14))
        val permission = Settings.canDrawOverlays(this)
        val permButton = button(if (permission) "✓  Разрешение поверх окон выдано" else "Разрешить отображение поверх окон", if (permission) green else purple)
        body.addView(permButton, margin(bottom = 10))
        permButton.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else Toast.makeText(this, "Разрешение уже выдано", Toast.LENGTH_SHORT).show()
        }
        val start = button(if (running) "Панель запущена" else "Запустить плавающую панель", purple)
        body.addView(start, margin(bottom = 10))
        start.isEnabled = !running
        start.alpha = if (running) 0.6f else 1f
        start.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Сначала разрешите отображение поверх окон", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                return@setOnClickListener
            }
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 20)
            }
            startForegroundService(Intent(this, OverlayService::class.java).setAction(OverlayService.ACTION_START))
            render()
        }
        val stop = button("Остановить панель", Color.rgb(65, 49, 86))
        body.addView(stop, margin(bottom = 22))
        stop.setOnClickListener { stopService(Intent(this, OverlayService::class.java)); render() }
        body.addView(text("БЫСТРЫЙ ОБЗОР", 12, muted, true), margin(bottom = 10))
        val all = MatchStore.all(this)
        val wins = all.count { it.won }
        val trophies = all.sumOf { it.trophies }
        val overview = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        overview.addView(metric("${all.size}", "матчей"), LinearLayout.LayoutParams(0, dp(92), 1f))
        overview.addView(space(10), LinearLayout.LayoutParams(dp(10), 1))
        overview.addView(metric("${if (all.isEmpty()) 0 else wins * 100 / all.size}%", "побед"), LinearLayout.LayoutParams(0, dp(92), 1f))
        overview.addView(space(10), LinearLayout.LayoutParams(dp(10), 1))
        overview.addView(metric("${signed(trophies)}", "кубки"), LinearLayout.LayoutParams(0, dp(92), 1f))
        body.addView(overview, margin(bottom = 14))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val settings = button("⚙  Настройки", card)
        val stats = button("▤  Статистика", card)
        actions.addView(settings, LinearLayout.LayoutParams(0, dp(54), 1f))
        actions.addView(space(10), LinearLayout.LayoutParams(dp(10), 1))
        actions.addView(stats, LinearLayout.LayoutParams(0, dp(54), 1f))
        body.addView(actions)
        settings.setOnClickListener { screen = "settings"; render() }
        stats.setOnClickListener { screen = "stats"; render() }
    }

    private fun settings(body: LinearLayout) {
        header(body, "Настройки", true)
        body.addView(text("Настройте отображение помощника под себя.", 14, muted), margin(top = 5, bottom = 18))
        val sizeLabel = text("Размер кнопки · ${MatchStore.size(this)} dp", 15, Color.WHITE)
        body.addView(sizeLabel, margin(bottom = 4))
        val size = SeekBar(this).apply { max = 36; progress = MatchStore.size(this@MainActivity) - 44; progressTintList = android.content.res.ColorStateList.valueOf(purple); thumbTintList = android.content.res.ColorStateList.valueOf(purple) }
        body.addView(size, margin(bottom = 16))
        size.setOnSeekBarChangeListener(simpleSeek { value ->
            val actual = value + 44; MatchStore.setSize(this, actual); sizeLabel.text = "Размер кнопки · $actual dp"
            sendOverlayUpdate()
        })
        val alphaLabel = text("Прозрачность · ${MatchStore.alpha(this)}%", 15, Color.WHITE)
        body.addView(alphaLabel, margin(bottom = 4))
        val alpha = SeekBar(this).apply { max = 65; progress = MatchStore.alpha(this@MainActivity) - 35; progressTintList = android.content.res.ColorStateList.valueOf(purple); thumbTintList = android.content.res.ColorStateList.valueOf(purple) }
        body.addView(alpha, margin(bottom = 22))
        alpha.setOnSeekBarChangeListener(simpleSeek { value ->
            val actual = value + 35; MatchStore.setAlpha(this, actual); alphaLabel.text = "Прозрачность · $actual%"; sendOverlayUpdate()
        })
        body.addView(card("ПОДСКАЗКИ", "Тактические советы в версии 0.1 — общие и не считывают данные игры.", Color.WHITE), margin(bottom = 12))
        body.addView(card("КОНФИДЕНЦИАЛЬНОСТЬ", "Результаты матчей сохраняются только на этом устройстве. Автоматического чтения экрана или изменения игры нет.", muted))
        body.addView(text("Для перемещения плавающей кнопки удерживайте её и перетащите. Нажмите один раз, чтобы открыть панель.", 13, muted), margin(top = 18))
    }

    private fun stats(body: LinearLayout) {
        header(body, "Статистика", true)
        val all = MatchStore.all(this)
        val wins = all.count { it.won }
        val losses = all.size - wins
        val trophies = all.sumOf { it.trophies }
        body.addView(text("Сводка по вручную добавленным результатам", 13, muted), margin(top = 5, bottom = 16))
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listOf(
            listOf("${all.size}" to "Матчей", "$wins" to "Побед"),
            listOf("$losses" to "Поражений", "${if (all.isEmpty()) 0 else wins * 100 / all.size}%" to "Процент побед"),
            listOf(signed(trophies) to "Изменение кубков", MatchStore.durationLabel(MatchStore.sessionStart(this)) to "Текущая сессия")
        ).forEach { rowData ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowData.forEachIndexed { index, pair ->
                row.addView(metric(pair.first, pair.second), LinearLayout.LayoutParams(0, dp(86), 1f))
                if (index == 0) row.addView(space(10), LinearLayout.LayoutParams(dp(10), 1))
            }
            grid.addView(row, margin(bottom = 10))
        }
        body.addView(grid)
        val add = button("＋  Добавить результат матча", purple)
        body.addView(add, margin(top = 7, bottom = 18))
        add.setOnClickListener { addMatchDialog() }
        val historyTitle = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        historyTitle.addView(text("ИСТОРИЯ", 12, muted, true), LinearLayout.LayoutParams(0, -2, 1f))
        if (all.isNotEmpty()) {
            val reset = TextView(this).apply { text = "Сбросить"; setTextColor(Color.rgb(255, 110, 130)); textSize = 13f; setPadding(dp(10), dp(8), 0, dp(8)) }
            historyTitle.addView(reset)
            reset.setOnClickListener { AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle("Сбросить статистику?").setMessage("История матчей будет удалена без возможности восстановления.").setNegativeButton("Отмена", null).setPositiveButton("Сбросить") { _, _ -> MatchStore.clear(this); render() }.show() }
        }
        body.addView(historyTitle, margin(bottom = 8))
        if (all.isEmpty()) body.addView(card("ПОКА НЕТ МАТЧЕЙ", "Нажмите «Добавить результат матча», чтобы начать вести историю.", muted))
        all.take(60).forEach { result ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(11), dp(14), dp(11)); background = rounded(card, 16) }
            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            details.addView(text(if (result.won) "Победа" else "Поражение", 15, if (result.won) green else Color.rgb(255, 110, 130), true))
            details.addView(text(MatchStore.dateLabel(result.time), 12, muted), margin(top = 3))
            line.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(text(signed(result.trophies), 17, Color.WHITE, true))
            body.addView(line, margin(bottom = 8))
        }
    }

    private fun addMatchDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(8), dp(22), 0) }
        val outcome = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Победа", "Поражение")) }
        val trophies = EditText(this).apply { hint = "Кубки: например, 8 или -5"; inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED; setTextColor(Color.WHITE); setHintTextColor(muted) }
        layout.addView(outcome)
        layout.addView(trophies, margin(top = 8))
        val dialog = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Результат матча")
            .setView(layout)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val delta = trophies.text.toString().trim().toIntOrNull()
                if (delta == null) {
                    trophies.error = "Введите целое число кубков"
                    trophies.requestFocus()
                } else {
                    MatchStore.add(this, outcome.selectedItemPosition == 0, delta)
                    dialog.dismiss()
                    render()
                }
            }
        }
        dialog.show()
    }

    private fun simpleSeek(onChange: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { onChange(progress) }
        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
    }

    private fun sendOverlayUpdate() {
        if (OverlayService.isRunning) startService(Intent(this, OverlayService::class.java).setAction(OverlayService.ACTION_UPDATE))
    }
    private fun signed(value: Int) = if (value > 0) "+$value" else value.toString()
    private fun text(value: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color); if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun button(label: String, color: Int) = TextView(this).apply {
        text = label; textSize = 14f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD)
        background = rounded(color, 17); setPadding(dp(10), dp(10), dp(10), dp(10)); isClickable = true; isFocusable = true
    }
    private fun card(title: String, description: String, color: Int): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(15), dp(16), dp(15)); background = rounded(card, 18) }
        box.addView(text(title, 12, muted, true))
        box.addView(text(description, 15, color, true), margin(top = 7))
        return box
    }
    private fun metric(value: String, label: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = rounded(card, 17); setPadding(dp(8), dp(10), dp(8), dp(10))
        val valueView = text(value, 20, Color.WHITE, true)
        if (label == "Текущая сессия") sessionDurationValue = valueView
        addView(valueView); addView(text(label, 11, muted), margin(top = 4))
    }
    private fun rounded(color: Int, radius: Int) = android.graphics.drawable.GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun space(width: Int) = View(this)
    private fun margin(top: Int = 0, bottom: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top); bottomMargin = dp(bottom) }
}
