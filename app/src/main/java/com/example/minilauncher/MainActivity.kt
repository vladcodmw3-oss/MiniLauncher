package com.example.minilauncher

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.ViewFlipper
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var flipper: ViewFlipper
    private lateinit var pages: Array<AppAdapter>
    private lateinit var grids: Array<RecyclerView>
    private var allApps: List<AppEntry> = emptyList()

    // Детектор горизонтальных свайпов: перелистывание столов МГНОВЕННОЕ,
    // без анимации (showNext/showPrevious подменяют страницу одним кадром).
    // Вертикальные жесты он игнорирует - скролл внутри стола не мешает.
    private val flipperDetector by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                val start = e1 ?: return false
                val dx = e2.x - start.x
                val dy = e2.y - start.y
                if (abs(dx) < 120 || abs(dx) <= abs(dy)) return false
                if (dx < 0) flipper.showNext() else flipper.showPrevious()
                return true
            }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("mini", MODE_PRIVATE)

        flipper = ViewFlipper(this)
        pages = arrayOf(
            AppAdapter(prefs, 0) { move(it) },
            AppAdapter(prefs, 1) { move(it) }
        )
        grids = arrayOf(buildGrid(), buildGrid())
        grids.forEachIndexed { index, g -> g.adapter = pages[index]; flipper.addView(g) }
        setContentView(flipper)
    }

    private fun buildGrid(): RecyclerView = RecyclerView(this).apply {
        layoutManager = GridLayoutManager(context, 5)
        setBackgroundColor(0xFF000000.toInt())
        setHasFixedSize(true)
        itemAnimator = null
        overScrollMode = RecyclerView.OVER_SCROLL_NEVER
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        flipperDetector.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        val cols = prefs.getInt("columns", 5)
        grids.forEach { (it.layoutManager as GridLayoutManager).spanCount = cols }
        loadApps()
    }

    private fun loadApps() {
        Thread {
            val pm = packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val hidden = prefs.getStringSet("hidden", emptySet()) ?: emptySet()
            allApps = pm.queryIntentActivities(intent, 0)
                .filter { it.activityInfo.packageName != packageName &&
                          it.activityInfo.packageName !in hidden }
                .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo) }
                .sortedBy { it.label.lowercase() }
            runOnUiThread { redistribute() }
        }.start()
    }

    private fun redistribute() {
        val lists = arrayOf(mutableListOf<AppEntry>(), mutableListOf<AppEntry>())
        allApps.forEach { app ->
            val page = prefs.getInt("p:" + app.pkg, 0)
            lists[page.coerceIn(0, 1)].add(app)
        }
        pages[0].submit(lists[0])
        pages[1].submit(lists[1])
    }

    private fun move(app: AppEntry) {
        val from = prefs.getInt("p:" + app.pkg, 0)
        prefs.edit().putInt("p:" + app.pkg, 1 - from).apply()
        redistribute()
    }
}

data class AppEntry(val label: String, val pkg: String, val info: android.content.pm.ActivityInfo)
