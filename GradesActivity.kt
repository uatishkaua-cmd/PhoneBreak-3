package com.example.phonebreak

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class GradesActivity : Activity() {

    private lateinit var container: LinearLayout
    private var list = mutableListOf<Subject>()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        root.addView(TextView(this).apply {
            text = "Калькулятор оцінок"
            textSize = 26f
        })
        root.addView(Button(this).apply {
            text = "+ Додати предмет"
            setOnClickListener { editDialog(null) }
        })
        container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(container)
        setContentView(ScrollView(this).apply { addView(root) })
        render()
    }

    private fun render() {
        list = Grades.load(this)
        container.removeAllViews()
        if (list.isEmpty()) {
            container.addView(TextView(this).apply {
                text = "Поки що предметів немає. Додай перший!"
                textSize = 16f
                setPadding(0, dp(16), 0, 0)
            })
        }
        for (s in list) {
            val g = Grades.parse(s.grades)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(16), 0, dp(8))
            }
            card.addView(TextView(this).apply {
                text = s.name
                textSize = 18f
            })
            card.addView(TextView(this).apply {
                text = if (g.isEmpty()) "Оцінок ще немає" else
                    "Оцінки: ${g.joinToString(", ")}\nСередній: ${"%.2f".format(Grades.average(g))}"
                textSize = 14f
            })
            card.addView(TextView(this).apply {
                text = "Ціль: ${"%.1f".format(s.target)}" + (if (s.rounding) " (з округленням)" else "")
                textSize = 14f
            })
            card.addView(TextView(this).apply {
                text = Grades.advice(g, s.target, s.rounding)
                textSize = 16f
                setPadding(0, dp(6), 0, dp(6))
            })
            val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            btns.addView(Button(this).apply {
                text = "+ оцінка"
                setOnClickListener { addGrade(s) }
            })
            btns.addView(Button(this).apply {
                text = "Змінити"
                setOnClickListener { editDialog(s) }
            })
            card.addView(btns)
            container.addView(card)
        }
    }

    private fun addGrade(s: Subject) {
        val input = EditText(this).apply {
            hint = "Оцінка 1–12"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        AlertDialog.Builder(this)
            .setTitle("Нова оцінка: ${s.name}")
            .setView(LinearLayout(this).apply {
                setPadding(dp(20), dp(8), dp(20), 0)
                addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            })
            .setPositiveButton("Додати") { _, _ ->
                val v = input.text.toString().toIntOrNull()
                if (v != null && v in 1..12) {
                    s.grades = (s.grades + " " + v).trim()
                    Grades.save(this, list)
                    render()
                }
            }
            .setNegativeButton("Скасувати", null)
            .show()
    }

    private fun editDialog(s: Subject?) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val name = EditText(this).apply {
            hint = "Предмет (наприклад, Українська мова)"
            setText(s?.name ?: "")
        }
        val grades = EditText(this).apply {
            hint = "Оцінки через пробіл: 7 10 11 12"
            setText(s?.grades ?: "")
        }
        val target = EditText(this).apply {
            hint = "Бажаний середній бал"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(if (s != null) s.target.toString() else "11")
        }
        val rounding = CheckBox(this).apply {
            text = "Середній округлюється (11 = від 10.5)"
            isChecked = s?.rounding ?: true
        }
        box.addView(name)
        box.addView(grades)
        box.addView(target)
        box.addView(rounding)

        val b = AlertDialog.Builder(this)
            .setTitle(if (s == null) "Новий предмет" else "Змінити предмет")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Зберегти") { _, _ ->
                val n = name.text.toString().trim()
                if (n.isNotEmpty()) {
                    val t = (target.text.toString().replace(',', '.').toDoubleOrNull() ?: 11.0).coerceIn(1.0, 12.0)
                    val g = Grades.parse(grades.text.toString()).joinToString(" ")
                    val item = s ?: Subject(System.currentTimeMillis(), n, g, t, true).also { list.add(it) }
                    item.name = n
                    item.grades = g
                    item.target = t
                    item.rounding = rounding.isChecked
                    Grades.save(this, list)
                    render()
                }
            }
            .setNegativeButton("Скасувати", null)
        if (s != null) {
            b.setNeutralButton("Видалити") { _, _ ->
                list.removeAll { it.id == s.id }
                Grades.save(this, list)
                render()
            }
        }
        b.show()
    }
}
