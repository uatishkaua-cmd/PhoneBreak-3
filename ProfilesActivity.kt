package com.example.phonebreak

import android.app.Activity
import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.ToggleButton

class ProfilesActivity : Activity() {

    private lateinit var content: LinearLayout
    private val tabButtons = mutableListOf<Button>()
    private val dayNames = listOf("Пн", "Вт", "Ср", "Чт", "Пт")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        root.addView(TextView(this).apply {
            text = "Режими перерв"
            textSize = 26f
        })

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0..3) {
            val b = Button(this).apply {
                text = Profiles.names[i]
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

        val cur = Profiles.current(this)
        show(if (cur >= 4) cur - 4 else cur)
    }

    private fun label(t: String, size: Float, top: Int) {
        content.addView(TextView(this).apply {
            text = t
            textSize = size
            setPadding(0, dp(top), 0, dp(4))
        })
    }

    private fun show(i: Int) {
        for (k in tabButtons.indices) tabButtons[k].isEnabled = k != i
        content.removeAllViews()

        label("Зараз діє режим: ${Profiles.names[Profiles.current(this)]}", 14f, 12)

        when (i) {
            Profiles.SCHOOL, Profiles.ONLINE -> {
                if (i == Profiles.SCHOOL) {
                    label("У які дні я в школі (решта буднів — онлайн):", 14f, 8)
                    val dayRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    for (d in 0..4) {
                        dayRow.addView(ToggleButton(this).apply {
                            textOn = dayNames[d]
                            textOff = dayNames[d]
                            textSize = 12f
                            isChecked = ((Profiles.schoolDays(this@ProfilesActivity) shr d) and 1) == 1
                            setOnCheckedChangeListener { _, on ->
                                val cur = Profiles.schoolDays(this@ProfilesActivity)
                                Profiles.setSchoolDays(
                                    this@ProfilesActivity,
                                    if (on) cur or (1 shl d) else cur and (1 shl d).inv()
                                )
                            }
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        })
                    }
                    content.addView(dayRow)
                } else {
                    label("Діє у будні, коли я вдома. Дні, коли я в школі, обираються у вкладці «Школа».", 14f, 8)
                }
                label("Години уроків (спільні для школи й онлайну):", 14f, 12)
                timeButton("Початок уроків", { Profiles.schoolStart(this) }, { Profiles.setSchoolStart(this, it) })
                timeButton("Кінець уроків", { Profiles.schoolEnd(this) }, { Profiles.setSchoolEnd(this, it) })

                label("Під час уроків", 20f, 16)
                section(i)
                label("Після уроків", 20f, 16)
                section(i + 4)
            }
            Profiles.WEEKEND -> {
                label("Діє в суботу й неділю.", 14f, 8)
                section(i)
            }
            Profiles.HOLIDAY -> {
                content.addView(Switch(this).apply {
                    text = "Зараз канікули (цей режим діє замість усіх інших)"
                    isChecked = Profiles.holidayOn(this@ProfilesActivity)
                    setPadding(0, dp(12), 0, dp(8))
                    setOnCheckedChangeListener { _, v -> Profiles.setHolidayOn(this@ProfilesActivity, v) }
                })
                section(i)
            }
        }
    }

    // Перемикач + інтервал + тривалість для одного режиму
    private fun section(slot: Int) {
        content.addView(Switch(this).apply {
            text = "Перерви увімкнені"
            isChecked = Profiles.enabled(this@ProfilesActivity, slot)
            setPadding(0, dp(8), 0, dp(8))
            setOnCheckedChangeListener { _, v -> Profiles.setEnabled(this@ProfilesActivity, slot, v) }
        })
        slider("Нагадувати кожні", 1, 180, Profiles.interval(this, slot)) { Profiles.setInterval(this, slot, it) }
        slider("Тривалість перерви", 1, 60, Profiles.breakLen(this, slot)) { Profiles.setBreakLen(this, slot, it) }
    }

    private fun timeButton(label: String, get: () -> Int, set: (Int) -> Unit) {
        val b = Button(this)
        fun upd() {
            b.text = "$label: ${Prefs.fmtTime(get())}"
        }
        upd()
        b.setOnClickListener {
            val cur = get()
            TimePickerDialog(this, { _, h, m ->
                set(h * 60 + m)
                upd()
            }, cur / 60, cur % 60, true).show()
        }
        content.addView(b)
    }

    private fun slider(label: String, min: Int, max: Int, cur: Int, save: (Int) -> Unit) {
        val tv = TextView(this).apply {
            textSize = 16f
            text = "$label: ${Prefs.fmtMin(cur)}"
            setPadding(0, dp(12), 0, 0)
        }
        val sb = SeekBar(this).apply {
            this.max = max - min
            progress = cur - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = p + min
                    tv.text = "$label: ${Prefs.fmtMin(v)}"
                    if (fromUser) save(v)
                }

                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        content.addView(tv)
        content.addView(sb)
    }
}
