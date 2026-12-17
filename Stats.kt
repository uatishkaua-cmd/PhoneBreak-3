package com.example.phonebreak

import android.content.Context
import java.util.Calendar

// Статистика по днях: час за екраном і результати перерв
object Stats {
    // off = 0 — сьогодні, 1 — вчора тощо
    fun key(off: Int = 0): Int {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -off)
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }

    fun addUse(c: Context, ms: Long) {
        val k = "st_use_${key()}"
        Prefs.setLong(c, k, Prefs.getLong(c, k, 0L) + ms)
    }

    // name: done (перерву пройдено), skip (пропущено), emg (відкладено «Екстрено»)
    fun addEvent(c: Context, name: String) {
        val k = "st_${name}_${key()}"
        Prefs.setInt(c, k, Prefs.getInt(c, k, 0) + 1)
    }

    fun use(c: Context, off: Int) = Prefs.getLong(c, "st_use_${key(off)}", 0L)
    fun count(c: Context, name: String, off: Int) = Prefs.getInt(c, "st_${name}_${key(off)}", 0)
}
