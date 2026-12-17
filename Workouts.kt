package com.example.phonebreak

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

// days: біти 0..6 = Пн..Нд; start/end — хвилини від початку доби
data class Workout(
    val id: Int,
    var name: String,
    var details: String,
    var days: Int,
    var start: Int,
    var end: Int,
    var enabled: Boolean
)

object Workouts {
    const val MAX = 15

    fun load(c: Context): MutableList<Workout> {
        val list = mutableListOf<Workout>()
        try {
            val arr = JSONArray(Prefs.getStr(c, "workouts", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    Workout(
                        o.getInt("id"), o.getString("name"), o.getString("details"),
                        o.getInt("days"), o.getInt("start"), o.getInt("end"), o.getBoolean("enabled")
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun save(c: Context, list: List<Workout>) {
        val arr = JSONArray()
        for (w in list) {
            arr.put(
                JSONObject()
                    .put("id", w.id)
                    .put("name", w.name)
                    .put("details", w.details)
                    .put("days", w.days)
                    .put("start", w.start)
                    .put("end", w.end)
                    .put("enabled", w.enabled)
            )
        }
        Prefs.setStr(c, "workouts", arr.toString())
    }

    // Тренування, вікно якого відкрите прямо зараз
    fun activeNow(c: Context): Workout? {
        val cal = Calendar.getInstance()
        val m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val bit = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        return load(c).firstOrNull {
            it.enabled && ((it.days shr bit) and 1) == 1 && m >= it.start && m < it.end
        }
    }

    fun msLeft(w: Workout): Long {
        val cal = Calendar.getInstance()
        val nowSec = cal.get(Calendar.HOUR_OF_DAY) * 3600 + cal.get(Calendar.MINUTE) * 60 + cal.get(Calendar.SECOND)
        return ((w.end * 60 - nowSec) * 1000L).coerceAtLeast(0L)
    }
}
