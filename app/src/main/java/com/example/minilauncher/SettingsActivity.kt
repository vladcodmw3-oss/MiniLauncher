package com.example.minilauncher

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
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
            text = "Монохромные иконки"
            textSize = 16f
            setPadding(0, 24, 0, 8)
        })

        root.addView(Switch(this).apply {
            isChecked = p.getBoolean("mono2", true)
            setOnCheckedChangeListener { _, v -> p.edit().putBoolean("mono2", v).apply() }
        })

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
