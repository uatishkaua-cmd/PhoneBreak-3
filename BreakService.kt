package com.example.phonebreak

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar

class BreakService : Service() {

    companion object {
        const val ACTION_TEST = "com.example.phonebreak.TEST"
        const val ACTION_TEST_TEETH = "com.example.phonebreak.TEST_TEETH"
        private const val TEETH_MIN = 10
        private const val TEETH_CHANNEL = "teeth_channel"
        private const val CHANNEL = "break_channel"
        private const val NOTIF_ID = 1
    }

    private val handler = Handler(Looper.getMainLooper())
    private var usedMs = 0L
    private var lastTick = 0L
    private var screenOn = true
    private var screenOffAt = 0L
    private var overlay: View? = null          // вікно перерви
    private var countdown: TextView? = null
    private var breakEnd = 0L
    private var sleepOverlay: View? = null     // вікно режиму сну
    private var snoozeUntil = 0L
    private var teethOverlay: View? = null     // вікно чистки зубів
    private var teethCountdown: TextView? = null
    private var teethEnd = 0L
    private val teethNotified = IntArray(2)
    private var workoutOverlay: View? = null   // вікно тренування
    private var workoutCountdown: TextView? = null
    private var workoutId = -1
    private var workoutSnoozeUntil = 0L
    private val workoutSkipped = HashMap<Int, Int>()
    private var breakSnoozeUntil = 0L          // «Екстрено +30 хв» для перерви
    private var pendingUse = 0L                // час за екраном, ще не записаний у статистику
    private var stretchView: TextView? = null
    private var breakStart = 0L
    private var stretchBase = 0
    private var lastNotifText = ""
    private var receiverRegistered = false

    private val loop = object : Runnable {
        override fun run() {
            tick()
            handler.postDelayed(this, 1000)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val now = SystemClock.elapsedRealtime()
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    tick()
                    flushStats()
                    screenOn = false
                    screenOffAt = now
                    removeSleepOverlay()
                }
                Intent.ACTION_SCREEN_ON -> {
                    if (screenOffAt > 0 && overlay == null &&
                        now - screenOffAt >= Profiles.breakLen(c, Profiles.current(c)) * 60_000L
                    ) {
                        usedMs = 0
                    }
                    screenOn = true
                    lastTick = now
                    tick()
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        val n = buildNotification("Працює")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }

        if (!receiverRegistered) {
            val f = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }
            registerReceiver(receiver, f)
            receiverRegistered = true
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            screenOn = pm.isInteractive
            lastTick = SystemClock.elapsedRealtime()
            handler.post(loop)
        }

        if (intent?.action == ACTION_TEST) startBreak()
        if (intent?.action == ACTION_TEST_TEETH) showTeeth(SystemClock.elapsedRealtime())
        return START_STICKY
    }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        if (screenOn) {
            pendingUse += (now - lastTick).coerceIn(0L, 5_000L)
            if (pendingUse >= 30_000L) flushStats()
        }
        handleTeeth(now)
        handleWorkouts(now)
        handleSleep(now)
        if (teethOverlay == null && workoutOverlay == null) {
            if (overlay != null) {
                val left = breakEnd - now
                if (left <= 0) {
                    endBreak()
                } else {
                    countdown?.text = fmtClock(left)
                    updateStretch(now)
                }
            } else if (screenOn && sleepOverlay == null) {
                val pf = Profiles.current(this)
                if (!Profiles.enabled(this, pf)) {
                    usedMs = 0
                } else {
                    usedMs += now - lastTick
                    if (usedMs >= Profiles.interval(this, pf) * 60_000L && now >= breakSnoozeUntil) startBreak()
                }
            }
        }
        lastTick = now
        updateNotification()
    }

    // ---------- Режим сну ----------

    private fun inNight(): Boolean {
        val cal = Calendar.getInstance()
        val m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val bed = Prefs.bedMin(this)
        val wake = Prefs.wakeMin(this)
        return when {
            bed == wake -> false
            bed > wake -> m >= bed || m < wake
            else -> m in bed until wake
        }
    }

    private fun handleSleep(now: Long) {
        if (teethOverlay != null || workoutOverlay != null) return
        val active = Prefs.sleepEnabled(this) && inNight()
        if (sleepOverlay != null) {
            if (!active) removeSleepOverlay()
            return
        }
        if (active && screenOn && now >= snoozeUntil) showSleep()
    }

    private fun showSleep() {
        if (!Settings.canDrawOverlays(this)) return
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F20B1026"))
            setPadding(64, 64, 64, 64)
        }
        root.addView(TextView(this).apply {
            text = "Час спати \uD83C\uDF19"
            textSize = 32f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "Режим сну діє до ${Prefs.fmtTime(Prefs.wakeMin(this@BreakService))}.\nПоклади телефон і лягай спати."
            textSize = 18f
            setTextColor(Color.parseColor("#C9D1F0"))
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 48)
        })
        if (Prefs.sleepSnooze(this)) {
            root.addView(Button(this).apply {
                text = "Ще ${Prefs.fmtMin(Prefs.snoozeMin(this@BreakService))}"
                setOnClickListener {
                    snoozeUntil = SystemClock.elapsedRealtime() +
                        Prefs.snoozeMin(this@BreakService) * 60_000L
                    removeSleepOverlay()
                }
            })
        }
        if (addOverlay(root)) {
            sleepOverlay = root
            vibrate(300)
        }
    }

    private fun removeSleepOverlay() {
        removeView(sleepOverlay)
        sleepOverlay = null
    }

    // ---------- Чистка зубів ----------

    private fun handleTeeth(now: Long) {
        if (teethOverlay != null) {
            val left = teethEnd - now
            if (left <= 0) endTeeth() else teethCountdown?.text = fmtClock(left)
            return
        }
        if (!Prefs.teethEnabled(this)) return
        val cal = Calendar.getInstance()
        val m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val day = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        for (slot in 0..1) {
            val t = if (slot == 0) Prefs.teethMorning(this) else Prefs.teethEvening(this)
            if (m < t || m >= t + 120) continue          // вікно: від часу нагадування + 2 години
            if (Prefs.teethDay(this, slot) == day) continue
            if (screenOn) {
                Prefs.setTeethDay(this, slot, day)
                showTeeth(now)
                return
            } else if (teethNotified[slot] != day) {
                teethNotified[slot] = day
                notifyTeeth()
            }
        }
    }

    private fun showTeeth(now: Long) {
        if (teethOverlay != null) return
        if (!Settings.canDrawOverlays(this)) return
        removeSleepOverlay()
        removeBreakOverlay()
        removeWorkoutOverlay()
        usedMs = 0
        teethEnd = now + TEETH_MIN * 60_000L

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F2102A33"))
            setPadding(64, 64, 64, 64)
        }
        root.addView(TextView(this).apply {
            text = "Час чистити зуби \uD83E\uDDB7"
            textSize = 30f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "Піди почисти зуби.\nТелефон розблокується, коли таймер закінчиться."
            textSize = 18f
            setTextColor(Color.parseColor("#C9E8F0"))
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 0)
        })
        val timer = TextView(this).apply {
            text = fmtClock(TEETH_MIN * 60_000L)
            textSize = 64f
            setTextColor(Color.parseColor("#7CE0A3"))
            gravity = Gravity.CENTER
            setPadding(0, 48, 0, 48)
        }
        root.addView(timer)
        if (Prefs.teethEmergency(this)) {
            root.addView(Button(this).apply {
                text = "Екстрено"
                setOnClickListener { removeTeethOverlay() }
            })
        }
        if (addOverlay(root)) {
            teethOverlay = root
            teethCountdown = timer
            vibrate(500)
        }
    }

    private fun endTeeth() {
        removeTeethOverlay()
        vibrate(250)
    }

    private fun removeTeethOverlay() {
        removeView(teethOverlay)
        teethOverlay = null
        teethCountdown = null
    }

    private fun notifyTeeth() {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, TEETH_CHANNEL)
            .setContentTitle("Час чистити зуби")
            .setContentText("Увімкни екран: телефон заблокується на 10 хвилин.")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(2, n)
    }

    // ---------- Тренування ----------

    private fun dayKey(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }

    private fun handleWorkouts(now: Long) {
        if (teethOverlay != null) return
        val active = Workouts.activeNow(this)
        if (workoutOverlay != null) {
            if (active == null || active.id != workoutId) {
                removeWorkoutOverlay()
            } else {
                workoutCountdown?.text = fmtClock(Workouts.msLeft(active))
            }
            return
        }
        if (active != null && screenOn && now >= workoutSnoozeUntil &&
            workoutSkipped[active.id] != dayKey()
        ) {
            showWorkout(active)
        }
    }

    private fun showWorkout(w: Workout) {
        if (workoutOverlay != null) return
        if (!Settings.canDrawOverlays(this)) return
        removeSleepOverlay()
        removeBreakOverlay()
        usedMs = 0

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F2201810"))
            setPadding(64, 64, 64, 64)
        }
        root.addView(TextView(this).apply {
            text = "Час тренуватись \uD83D\uDCAA"
            textSize = 30f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = w.name + (if (w.details.isNotBlank()) "\n" + w.details else "")
            textSize = 22f
            setTextColor(Color.parseColor("#F0E2C9"))
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 0)
        })
        val timer = TextView(this).apply {
            text = fmtClock(Workouts.msLeft(w))
            textSize = 64f
            setTextColor(Color.parseColor("#7CE0A3"))
            gravity = Gravity.CENTER
            setPadding(0, 48, 0, 48)
        }
        root.addView(timer)
        root.addView(Button(this).apply {
            text = "Екстрено +30 хв"
            setOnClickListener {
                workoutSnoozeUntil = SystemClock.elapsedRealtime() + 30 * 60_000L
                removeWorkoutOverlay()
            }
        })
        root.addView(Button(this).apply {
            text = "Пропустити"
            setOnClickListener {
                workoutSkipped[w.id] = dayKey()
                removeWorkoutOverlay()
            }
        })
        if (addOverlay(root)) {
            workoutOverlay = root
            workoutCountdown = timer
            workoutId = w.id
            vibrate(500)
        }
    }

    private fun removeWorkoutOverlay() {
        removeView(workoutOverlay)
        workoutOverlay = null
        workoutCountdown = null
        workoutId = -1
    }

    // ---------- Перерва ----------

    private fun startBreak() {
        if (overlay != null || sleepOverlay != null || teethOverlay != null || workoutOverlay != null) return
        if (!Settings.canDrawOverlays(this)) {
            usedMs = 0
            return
        }
        val pf = Profiles.current(this)
        val dur = Profiles.breakLen(this, pf)
        breakEnd = SystemClock.elapsedRealtime() + dur * 60_000L

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F2101820"))
            setPadding(64, 64, 64, 64)
        }
        val title = TextView(this).apply {
            text = "Ви за телефоном понад ${Prefs.fmtMin(Profiles.interval(this@BreakService, pf))}.\nЗробіть перерву ${Prefs.fmtMin(dur)}."
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val timer = TextView(this).apply {
            text = fmtClock(dur * 60_000L)
            textSize = 64f
            setTextColor(Color.parseColor("#7CE0A3"))
            gravity = Gravity.CENTER
            setPadding(0, 48, 0, 48)
        }
        root.addView(title)
        root.addView(timer)
        if (Prefs.stretch(this)) {
            stretchBase = (Math.random() * Stretches.list.size).toInt()
            breakStart = SystemClock.elapsedRealtime()
            val sv = TextView(this).apply {
                textSize = 18f
                setTextColor(Color.parseColor("#C9E8F0"))
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 48)
            }
            root.addView(sv)
            stretchView = sv
            updateStretch(breakStart)
        }
        root.addView(Button(this).apply {
            text = "Екстрено +30 хв"
            setOnClickListener {
                breakSnoozeUntil = SystemClock.elapsedRealtime() + 30 * 60_000L
                Stats.addEvent(this@BreakService, "emg")
                removeBreakOverlay()
            }
        })
        if (Prefs.allowSkip(this)) {
            root.addView(Button(this).apply {
                text = "Пропустити"
                setOnClickListener {
                    Stats.addEvent(this@BreakService, "skip")
                    removeBreakOverlay()
                    usedMs = 0
                }
            })
        }
        countdown = timer

        if (addOverlay(root)) {
            overlay = root
            vibrate(400)
        } else {
            countdown = null
            usedMs = 0
        }
    }

    // Нова вправа кожні 40 секунд
    private fun updateStretch(now: Long) {
        val sv = stretchView ?: return
        val i = (stretchBase + ((now - breakStart) / 40_000L).toInt()) % Stretches.list.size
        val (title, text) = Stretches.list[i]
        sv.text = "$title\n$text"
    }

    private fun flushStats() {
        if (pendingUse > 0) {
            Stats.addUse(this, pendingUse)
            pendingUse = 0
        }
    }

    private fun endBreak() {
        Stats.addEvent(this, "done")
        removeBreakOverlay()
        usedMs = 0
        vibrate(250)
    }

    private fun removeBreakOverlay() {
        removeView(overlay)
        overlay = null
        countdown = null
        stretchView = null
    }

    // ---------- Загальне ----------

    private fun addOverlay(v: View): Boolean {
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        return try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(v, lp)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun removeView(v: View?) {
        if (v == null) return
        try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v)
        } catch (_: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrate(ms: Long) {
        val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun fmtClock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return "%02d:%02d".format(s / 60, s % 60)
    }

    private fun createChannel() {
        val ch = NotificationChannel(CHANNEL, "Нагадування про перерви", NotificationManager.IMPORTANCE_LOW)
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(ch)
        nm.createNotificationChannel(
            NotificationChannel(TEETH_CHANNEL, "Чистка зубів", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun buildNotification(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setContentTitle("Перерва")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification() {
        val text = when {
            teethOverlay != null -> "Чистка зубів"
            sleepOverlay != null -> "Режим сну"
            overlay != null -> "Триває перерва"
            else -> {
                val pf = Profiles.current(this)
                if (!Profiles.enabled(this, pf)) {
                    "Перерви вимкнено (${Profiles.names[pf]})"
                } else {
                    val leftMin = ((Profiles.interval(this, pf) * 60_000L - usedMs) / 60_000L + 1).coerceAtLeast(1)
                    "${Profiles.names[pf]}: до перерви ~${Prefs.fmtMin(leftMin.toInt())}"
                }
            }
        }
        if (text != lastNotifText) {
            lastNotifText = text
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .notify(NOTIF_ID, buildNotification(text))
        }
    }

    override fun onDestroy() {
        flushStats()
        handler.removeCallbacks(loop)
        if (receiverRegistered) {
            unregisterReceiver(receiver)
            receiverRegistered = false
        }
        removeBreakOverlay()
        removeSleepOverlay()
        removeTeethOverlay()
        removeWorkoutOverlay()
        super.onDestroy()
    }
}
