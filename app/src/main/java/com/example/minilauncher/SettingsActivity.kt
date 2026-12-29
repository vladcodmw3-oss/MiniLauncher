package com.example.minilauncher

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = getSharedPreferences("mini", MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF000000.toInt())
            setPadding(48, 64, 48, 32)
        }

        root.addView(TextView(this).apply {
            text = "Колонок в сетке: " + p.getInt("columns", 5)
            textSize = 16f
            setPadding(0, 0, 0, 16)
        })

        root.addView(SeekBar(this).apply {
            max = 3
            progress = p.getInt("columns", 5) - 3
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, pr: Int, fromUser: Boolean) {
                    p.edit().putInt("columns", pr + 3).apply()
                    (root.getChildAt(0) as TextView).text = "Колонок в сетке: " + (pr + 3)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })

        root.addView(TextView(this).apply {
            text = "Ярлыки"
            textSize = 16f
            setPadding(0, 24, 0, 8)
        })

        val monoBtn = Button(this)
        fun refreshMonoBtn() {
            monoBtn.text = "Монохромные ярлыки: " +
                if (p.getBoolean("mono2", true)) "ВКЛ" else "ВЫКЛ"
        }
        refreshMonoBtn()
        monoBtn.setOnClickListener {
            p.edit().putBoolean("mono2", !p.getBoolean("mono2", true)).apply()
            refreshMonoBtn()
        }
        root.addView(monoBtn)

        root.addView(Button(this).apply {
            text = "Показать все скрытые приложения"
            setOnClickListener { p.edit().putStringSet("hidden", emptySet()).apply() }
        })

        root.addView(Button(this).apply {
            text = "Готово"
            setOnClickListener { finish() }
        })

        setContentView(root)
    }
}
