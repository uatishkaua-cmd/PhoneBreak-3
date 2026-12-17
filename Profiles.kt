package com.example.phonebreak

import android.content.Context
import java.util.Calendar

// Режими перерв: Школа / Онлайн / Вихідні / Канікули.
// Для Школи й Онлайну окремо налаштовується час «після уроків» (слоти 4 і 5).
object Profiles {
    const val SCHOOL = 0
    const val ONLINE = 1
    const val WEEKEND = 2
    const val HOLIDAY = 3
    const val AFTER_SCHOOL = 4
    const val AFTER_ONLINE = 5
    val names = listOf(
        "Школа", "Онлайн", "Вихідні", "Канікули",
        "Школа (після уроків)", "Онлайн (після уроків)"
    )

    // Школа під час уроків — за замовчуванням без перерв
    fun enabled(c: Context, i: Int) = Prefs.getBool(c, "pf_en_$i", i != SCHOOL)
    fun setEnabled(c: Context, i: Int, v: Boolean) = Prefs.setBool(c, "pf_en_$i", v)

    // Якщо режим ще не налаштовували — беремо старі значення (інтервал і тривалість з попередньої версії)
    fun interval(c: Context, i: Int) =
        Prefs.getInt(c, "pf_int_$i", if (i == AFTER_SCHOOL || i == AFTER_ONLINE) 30 else Prefs.interval(c))

    fun setInterval(c: Context, i: Int, v: Int) = Prefs.setInt(c, "pf_int_$i", v)

    fun breakLen(c: Context, i: Int) = Prefs.getInt(c, "pf_len_$i", Prefs.breakLen(c))
    fun setBreakLen(c: Context, i: Int, v: Int) = Prefs.setInt(c, "pf_len_$i", v)

    // Години уроків (спільні для школи й онлайну)
    fun schoolStart(c: Context) = Prefs.getInt(c, "school_start", 8 * 60)
    fun setSchoolStart(c: Context, v: Int) = Prefs.setInt(c, "school_start", v)
    fun schoolEnd(c: Context) = Prefs.getInt(c, "school_end", 14 * 60)
    fun setSchoolEnd(c: Context, v: Int) = Prefs.setInt(c, "school_end", v)

    // У які дні (Пн..Пт = біти 0..4) я в школі; решта буднів — онлайн
    fun schoolDays(c: Context) = Prefs.getInt(c, "school_days", 31)
    fun setSchoolDays(c: Context, v: Int) = Prefs.setInt(c, "school_days", v)

    fun holidayOn(c: Context) = Prefs.getBool(c, "holiday", false)
    fun setHolidayOn(c: Context, v: Boolean) = Prefs.setBool(c, "holiday", v)

    // Який режим діє просто зараз
    fun current(c: Context): Int {
        if (holidayOn(c)) return HOLIDAY
        val cal = Calendar.getInstance()
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) return WEEKEND
        val bit = (dow + 5) % 7
        val atSchool = ((schoolDays(c) shr bit) and 1) == 1
        val m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val lessons = m >= schoolStart(c) && m < schoolEnd(c)
        return when {
            atSchool && lessons -> SCHOOL
            atSchool -> AFTER_SCHOOL
            lessons -> ONLINE
            else -> AFTER_ONLINE
        }
    }
}
