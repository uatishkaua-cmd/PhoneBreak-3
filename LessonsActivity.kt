package com.example.phonebreak

import android.app.Activity
import android.app.TimePickerDialog
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Calendar

class LessonsActivity : Activity() {

    private lateinit var content: LinearLayout
    private val tabButtons = mutableListOf<Button>()
    private lateinit var all: MutableList<Lesson>
    private val dayNames = listOf("Пн", "Вт", "Ср", "Чт", "Пт")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        all = Lessons.load(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        root.addView(TextView(this).apply {
            text = "Розклад уроків"
            textSize = 26f
        })
        root.addView(TextView(this).apply {
            text = "Впиши назву й час початку уроку. За 10 хвилин до нього прийде сповіщення."
            textSize = 13f
        })

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0 until Lessons.DAYS) {
            val b = Button(this).apply {
                text = dayNames[i]
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { show(i) }
            }
            tabButtons.add(b)
            row.addView(b)
        }
        root.addView(row)

        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(content)
        setContentView(ScrollView(this).apply { addView(root) })

        val today = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7
        show(if (today < Lessons.DAYS) today else 0)
    }

    private fun show(day: Int) {
        for (k in tabButtons.indices) tabButtons[k].isEnabled = k != day
        content.removeAllViews()

        for (idx in 0 until Lessons.PER_DAY) {
            val slot = day * Lessons.PER_DAY + idx
            val lesson = all[slot]

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val name = EditText(this).apply {
                hint = "Урок ${idx + 1}"
                setText(lesson.name)
                setSingleLine()
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val time = Button(this)
            fun upd() {
                time.text = if (lesson.min >= 0) Prefs.fmtTime(lesson.min) else "--:--"
            }
            upd()

            name.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    lesson.name = s?.toString() ?: ""
                    Lessons.save(this@LessonsActivity, all)
                    Lessons.schedule(this@LessonsActivity, slot, lesson)
                }
            })
            time.setOnClickListener {
                val cur = if (lesson.min >= 0) lesson.min else 8 * 60
                TimePickerDialog(this, { _, h, m ->
                    lesson.min = h * 60 + m
                    Lessons.save(this, all)
                    Lessons.schedule(this, slot, lesson)
                    upd()
                }, cur / 60, cur % 60, true).show()
            }
            row.addView(name)
            row.addView(time)
            content.addView(row)
        }
    }
}
