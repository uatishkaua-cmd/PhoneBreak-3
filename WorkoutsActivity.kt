package com.example.phonebreak

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.widget.ToggleButton

class WorkoutsActivity : Activity() {

    private lateinit var container: LinearLayout
    private var list = mutableListOf<Workout>()
    private val dayNames = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Нд")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        root.addView(TextView(this).apply {
            text = "Тренування"
            textSize = 26f
        })
        root.addView(TextView(this).apply {
            text = "У вибраний час екран блокується. Для цього має бути натиснуто «Увімкнути» на головному екрані."
            textSize = 13f
        })
        root.addView(Button(this).apply {
            text = "+ Додати тренування"
            setOnClickListener {
                if (Workouts.load(this@WorkoutsActivity).size >= Workouts.MAX) {
                    Toast.makeText(this@WorkoutsActivity, "Максимум ${Workouts.MAX} тренувань", Toast.LENGTH_LONG).show()
                } else {
                    editDialog(null)
                }
            }
        })
        container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(container)
        setContentView(ScrollView(this).apply { addView(root) })
        render()
    }

    private fun daysText(days: Int): String {
        if (days == 127) return "щодня"
        if (days == 0) return "без днів"
        return dayNames.filterIndexed { i, _ -> ((days shr i) and 1) == 1 }.joinToString(", ")
    }

    private fun render() {
        list = Workouts.load(this)
        container.removeAllViews()
        if (list.isEmpty()) {
            container.addView(TextView(this).apply {
                text = "Поки що тренувань немає."
                textSize = 16f
                setPadding(0, dp(16), 0, 0)
            })
        }
        for (w in list) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(12), 0, dp(12))
            }
            val tv = TextView(this).apply {
                text = w.name + (if (w.details.isNotBlank()) " — " + w.details else "") + "\n" +
                    Prefs.fmtTime(w.start) + "–" + Prefs.fmtTime(w.end) + " · " + daysText(w.days)
                textSize = 16f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { editDialog(w) }
            }
            val sw = Switch(this).apply {
                isChecked = w.enabled
                setOnCheckedChangeListener { _, on ->
                    w.enabled = on
                    Workouts.save(this@WorkoutsActivity, list)
                }
            }
            row.addView(tv)
            row.addView(sw)
            container.addView(row)
        }
    }

    private fun editDialog(w: Workout?) {
        var start = w?.start ?: (14 * 60)
        var end = w?.end ?: (14 * 60 + 30)
        var days = w?.days ?: 0

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val name = EditText(this).apply {
            hint = "Вправа (наприклад, віджимання)"
            setText(w?.name ?: "")
        }
        val details = EditText(this).apply {
            hint = "Скільки (наприклад, 3 підходи по 10)"
            setText(w?.details ?: "")
        }
        val startBtn = Button(this)
        val endBtn = Button(this)
        fun refresh() {
            startBtn.text = "З: " + Prefs.fmtTime(start)
            endBtn.text = "До: " + Prefs.fmtTime(end)
        }
        refresh()
        startBtn.setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                start = h * 60 + m
                refresh()
            }, start / 60, start % 60, true).show()
        }
        endBtn.setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                end = h * 60 + m
                refresh()
            }, end / 60, end % 60, true).show()
        }

        val dayRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0..6) {
            dayRow.addView(ToggleButton(this).apply {
                textOn = dayNames[i]
                textOff = dayNames[i]
                textSize = 12f
                isChecked = ((days shr i) and 1) == 1
                setOnCheckedChangeListener { _, on ->
                    days = if (on) days or (1 shl i) else days and (1 shl i).inv()
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        box.addView(name)
        box.addView(details)
        box.addView(startBtn)
        box.addView(endBtn)
        box.addView(dayRow)

        val b = AlertDialog.Builder(this)
            .setTitle(if (w == null) "Нове тренування" else "Змінити тренування")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Зберегти") { _, _ ->
                val n = name.text.toString().trim()
                if (n.isNotEmpty()) {
                    if (end <= start) {
                        end = minOf(start + 30, 24 * 60 - 1)
                        Toast.makeText(this, "«До» має бути пізніше за «З» — виправлено", Toast.LENGTH_LONG).show()
                    }
                    val item = w ?: Workout(
                        (System.currentTimeMillis() % 1_000_000_000L).toInt(),
                        n, "", days, start, end, true
                    ).also { list.add(it) }
                    item.name = n
                    item.details = details.text.toString().trim()
                    item.days = days
                    item.start = start
                    item.end = end
                    Workouts.save(this, list)
                    render()
                }
            }
            .setNegativeButton("Скасувати", null)
        if (w != null) {
            b.setNeutralButton("Видалити") { _, _ ->
                list.removeAll { it.id == w.id }
                Workouts.save(this, list)
                render()
            }
        }
        b.show()
    }
}
