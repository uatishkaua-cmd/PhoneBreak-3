package com.example.phonebreak

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

// min — хвилини від початку доби, -1 = час не задано
data class Lesson(var name: String, var min: Int)

// 5 днів (Пн..Пт) по 8 уроків. slot = день * 8 + номер уроку
object Lessons {
    const val DAYS = 5
    const val PER_DAY = 8
    const val TOTAL = DAYS * PER_DAY
    private const val BEFORE_MIN = 10

    fun load(c: Context): MutableList<Lesson> {
        val list = MutableList(TOTAL) { Lesson("", -1) }
        try {
            val arr = JSONArray(Prefs.getStr(c, "lessons", "[]"))
            for (i in 0 until minOf(arr.length(), TOTAL)) {
                val o = arr.getJSONObject(i)
                list[i] = Lesson(o.getString("n"), o.getInt("m"))
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun save(c: Context, list: List<Lesson>) {
        val arr = JSONArray()
        for (l in list) arr.put(JSONObject().put("n", l.name).put("m", l.min))
        Prefs.setStr(c, "lessons", arr.toString())
    }

    private fun pi(c: Context, slot: Int): PendingIntent =
        PendingIntent.getBroadcast(
            c, 2_100_000_000 + slot,
            Intent(c, LessonReceiver::class.java).putExtra("slot", slot),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    // Найближчий момент «за 10 хвилин до уроку»
    fun nextTrigger(slot: Int, l: Lesson): Long? {
        if (l.name.isBlank() || l.min < 0) return null
        val day = slot / PER_DAY
        val now = System.currentTimeMillis()
        for (d in 0..7) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, d)
            cal.set(Calendar.HOUR_OF_DAY, l.min / 60)
            cal.set(Calendar.MINUTE, l.min % 60)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val dow = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
            val t = cal.timeInMillis - BEFORE_MIN * 60_000L
            if (dow == day && t > now) return t
        }
        return null
    }

    fun schedule(c: Context, slot: Int, l: Lesson) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pi(c, slot))
        val t = nextTrigger(slot, l) ?: return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(c, slot))
    }

    fun scheduleAll(c: Context) {
        val list = load(c)
        for (i in list.indices) schedule(c, i, list[i])
    }
}

class LessonReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val slot = i.getIntExtra("slot", -1)
        if (slot < 0 || slot >= Lessons.TOTAL) return
        val l = Lessons.load(c)[slot]
        if (l.name.isBlank() || l.min < 0) return

        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel("lessons", "Уроки", NotificationManager.IMPORTANCE_HIGH)
        )
        val text = "За 10 хвилин урок: ${l.name} (${Prefs.fmtTime(l.min)}). Не забудь приєднатися!"
        val open = PendingIntent.getActivity(
            c, 0, Intent(c, LessonsActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(c, "lessons")
            .setContentTitle("Урок: ${l.name}")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(3000 + slot, n)

        Lessons.schedule(c, slot, l)
    }
}
