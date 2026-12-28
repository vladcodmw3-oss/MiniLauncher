package com.example.minilauncher

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
    private val prefs: SharedPreferences,
    private val pageIndex: Int,
    private val onMove: (AppEntry) -> Unit
) : RecyclerView.Adapter<AppAdapter.Holder>() {

    private var apps: List<AppEntry> = emptyList()
    private val monoCache = HashMap<String, Drawable>()
    private val colorCache = HashMap<String, Drawable>()

    fun submit(list: List<AppEntry>) {
        apps = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val tv = TextView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (118 * parent.resources.displayMetrics.density).toInt())
            gravity = Gravity.CENTER or Gravity.BOTTOM
            setPadding(4, 8, 4, 12)
            textSize = 12f
            setLines(1)
        }
        return Holder(tv)
    }

    override fun onBindViewHolder(h: Holder, pos: Int) {
        val app = apps[pos]
        val tv = h.view as TextView
        tv.text = app.label
        tv.setCompoundDrawablesWithIntrinsicBounds(null, iconFor(app, tv.context), null, null)

        tv.setOnClickListener {
            it.context.startActivity(Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(app.pkg, app.info.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        tv.setOnLongClickListener {
            showMenu(it, app)
            true
        }
    }

    override fun getItemCount() = apps.size

    class Holder(val view: View) : RecyclerView.ViewHolder(view)

    // ---------- иконки ----------

    private fun iconFor(app: AppEntry, ctx: Context): Drawable {
        val colored = app.info.loadIcon(ctx.packageManager)
        return if (prefs.getBoolean("mono", true)) {
            monoCache[app.pkg]
                ?: toMono(colored, ctx, Color.WHITE)?.also { monoCache[app.pkg] = it }
                ?: colored.also { colorCache[app.pkg] = it }
        } else {
            colorCache.getOrPut(app.pkg) { colored }
        }
    }

    // Монохром: силуэт реальной иконки, залитый одним цветом.
    // Адаптивные иконки берутся по слою foreground (логотип), а не по всей подложке.
    // Силуэт нормализуется: всегда 78% ячейки, выровнен по центру.
    // Если силуэт построить не удалось - возвращается null и используется цветная иконка.
    private fun toMono(src: Drawable, ctx: Context, color: Int): Drawable? {
        val size = (56 * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(96)

        val source: Drawable = when (src) {
            is AdaptiveIconDrawable -> src.foreground ?: return null
            else -> src
        }

        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        source.setBounds(0, 0, size, size)
        source.draw(Canvas(bmp))
        val alpha = bmp.extractAlpha()
        val box = boundingBox(alpha) ?: return null

        val cropped = Bitmap.createBitmap(
            alpha, box.left, box.top, box.width(), box.height())

        val target = (size * 0.78f).toInt()
        val scale = target.toFloat() / maxOf(box.width(), box.height())
        val w = (box.width() * scale).toInt().coerceAtLeast(1)
        val h = (box.height() * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(cropped, w, h, true)

        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint().apply { setColor(color) }
        c.drawBitmap(scaled, (size - w) / 2f, (size - h) / 2f, paint)
        return BitmapDrawable(ctx.resources, out)
    }

    private fun boundingBox(bmp: Bitmap): Rect? {
        var l = bmp.width; var t = bmp.height; var r = 0; var b = 0
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            if (px[y * bmp.width + x] != 0) {
                if (x < l) l = x
                if (x > r) r = x
                if (y < t) t = y
                if (y > b) b = y
            }
        }
        if (r <= l || b <= t) return null
        return Rect(l, t, r + 1, b + 1)
    }

    // ---------- меню долгого нажатия ----------

    private fun showMenu(view: View, app: AppEntry) {
        val menu = PopupMenu(view.context, view)
        menu.menu.add(if (pageIndex == 0) "На второй стол" else "На первый стол")
        menu.menu.add("Удалить")
        menu.menu.add("Скрыть")
        menu.menu.add("О приложении")
        menu.setOnMenuItemClickListener { mi ->
            when (mi.title) {
                "На второй стол", "На первый стол" -> onMove(app)
                "Удалить" -> view.context.startActivity(
                    Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:" + app.pkg))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "Скрыть" -> {
                    val set = prefs.getStringSet("hidden", emptySet())?.toMutableSet() ?: mutableSetOf()
                    set.add(app.pkg)
                    prefs.edit().putStringSet("hidden", set).apply()
                    submit(apps.filterNot { a -> a.pkg == app.pkg })
                }
                "О приложении" -> view.context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.pkg))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            true
        }
        menu.show()
    }
}
