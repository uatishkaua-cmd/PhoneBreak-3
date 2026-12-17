package com.example.phonebreak

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Calendar

class StatsActivity : Activity() {

    private lateinit var container: LinearLayout
    private val dayNames = listOf("Нд", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        root.addView(TextView(this).apply {
            text = "Статистика"
            textSize = 26f
        })
        container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(container)
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun minutes(ms: Long) = (ms / 60_000L).toInt()

    private fun render() {
        container.removeAllViews()

        container.addView(TextView(this).apply {
            text = "Сьогодні"
            textSize = 20f
            setPadding(0, dp(16), 0, dp(4))
        })
        container.addView(TextView(this).apply {
            text = "За телефоном: ${Prefs.fmtMin(minutes(Stats.use(this@StatsActivity, 0)))}\n" +
                "Перерв зроблено: ${Stats.count(this@StatsActivity, "done", 0)}\n" +
                "Пропущено: ${Stats.count(this@StatsActivity, "skip", 0)}\n" +
                "Відкладено «Екстрено»: ${Stats.count(this@StatsActivity, "emg", 0)}"
            textSize = 16f
        })

        container.addView(TextView(this).apply {
            text = "Останні 7 днів"
            textSize = 20f
            setPadding(0, dp(24), 0, dp(4))
        })

        var total = 0
        val sb = StringBuilder()
        for (off in 0..6) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -off)
            val m = minutes(Stats.use(this, off))
            total += m
            val label = dayNames[cal.get(Calendar.DAY_OF_WEEK) - 1] + " " +
                "%02d.%02d".format(cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1)
            val bar = "█".repeat((m / 30).coerceAtMost(20))
            sb.append(label).append("  ").append(Prefs.fmtMin(m).padEnd(10)).append(bar).append("\n")
        }
        container.addView(TextView(this).apply {
            text = sb.toString().trimEnd()
            textSize = 14f
            typeface = Typeface.MONOSPACE
        })
        container.addView(TextView(this).apply {
            text = "Разом за тиждень: ${Prefs.fmtMin(total)}\nВ середньому на день: ${Prefs.fmtMin(total / 7)}"
            textSize = 16f
            setPadding(0, dp(12), 0, 0)
        })
        container.addView(TextView(this).apply {
            text = "Один блок = 30 хвилин. Статистика збирається, поки натиснуто «Увімкнути»."
            textSize = 12f
            setPadding(0, dp(12), 0, 0)
        })
    }
}
