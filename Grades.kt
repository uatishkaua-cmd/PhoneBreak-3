package com.example.phonebreak

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Subject(
    val id: Long,
    var name: String,
    var grades: String,      // оцінки через пробіл: "7 10 11 12"
    var target: Double,      // бажаний середній бал
    var rounding: Boolean    // чи округлюється середній бал (11 = від 10.5)
)

object Grades {
    fun load(c: Context): MutableList<Subject> {
        val list = mutableListOf<Subject>()
        try {
            val arr = JSONArray(Prefs.getStr(c, "subjects", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    Subject(
                        o.getLong("id"), o.getString("name"), o.getString("grades"),
                        o.getDouble("target"), o.getBoolean("rounding")
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun save(c: Context, list: List<Subject>) {
        val arr = JSONArray()
        for (s in list) {
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("grades", s.grades)
                    .put("target", s.target)
                    .put("rounding", s.rounding)
            )
        }
        Prefs.setStr(c, "subjects", arr.toString())
    }

    fun parse(s: String): List<Int> =
        s.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toInt() }.filter { it in 1..12 }

    fun average(g: List<Int>): Double = if (g.isEmpty()) 0.0 else g.sum().toDouble() / g.size

    // Скільки і яких оцінок треба отримати, щоб дійти до цілі
    fun advice(g: List<Int>, target: Double, rounding: Boolean): String {
        val n = g.size
        val s = g.sum()
        val thr = if (rounding) target - 0.5 else target
        if (n > 0 && s.toDouble() / n >= thr - 1e-9) return "Ціль уже досягнута."
        if (thr > 12.0) return "Ціль недосяжна: максимальна оцінка — 12."
        for (k in 1..30) {
            val need = Math.ceil(thr * (n + k) - 1e-9).toInt() - s
            if (need <= 12 * k) {
                val base = need / k
                val rem = need % k
                val parts = List(k) { i -> (if (i < rem) base + 1 else base).coerceIn(1, 12) }
                if (k == 1) return "Наступна оцінка має бути не менше ${parts[0]}."
                val word = if (k in 2..4) "оцінки" else "оцінок"
                return "Потрібно ще $k $word, у сумі не менше $need балів. Наприклад: ${parts.joinToString(", ")}."
            }
        }
        return "Навіть 30 дванадцяток не вистачить для такої цілі."
    }
}
