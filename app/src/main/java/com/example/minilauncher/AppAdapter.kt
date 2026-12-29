package com.example.minilauncher

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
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
    private val monoFailed = HashSet<String>()
    private val fgCache = HashMap<String, Drawable>()

    fun submit(list: List<AppEntry>) {
        apps = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val tv = TextView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (118 * parent.resources.displayMetrics.density).toInt())
            gravity = Gravity.CENTER
            compoundDrawablePadding = (6 * parent.resources.displayMetrics.density).toInt()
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

        tv.setOnClickListener { launch(app, it.context) }

        tv.setOnLongClickListener {
            showMenu(it, app)
            true
        }
    }

    override fun getItemCount() = apps.size

    class Holder(val view: View) : RecyclerView.ViewHolder(view)

    // ---------- запуск ----------

    private fun launch(app: AppEntry, ctx: Context) {
        val pm = ctx.packageManager
        val intent = pm.getLaunchIntentForPackage(app.pkg)
            ?: Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(app.pkg, app.info.name)
        intent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        ctx.startActivity(intent)
    }

    // ---------- иконки ----------

    private fun iconFor(app: AppEntry, ctx: Context): Drawable {
        if (prefs.getBoolean("mono2", true)) {
            monoCache[app.pkg]?.let { return it }
            val colored = colorCache[app.pkg]
                ?: app.info.loadIcon(ctx.packageManager).also { colorCache[app.pkg] = it }
            if (app.pkg in monoFailed) return colored
            // Пробуем настоящий слой логотипа из ресурсов приложения;
            // на MIUI loadIcon отдаёт слитую иконку, у которой силуэт - сплошная плашка.
            val src = fgCache[app.pkg]
                ?: rawForeground(app.pkg, ctx).also { if (it != null) fgCache[app.pkg] = it }
            return toMono(src ?: colored, ctx, Color.WHITE)
                ?.also { monoCache[app.pkg] = it }
                ?: colored.also { monoFailed.add(app.pkg) }
        }
        return colorCache.getOrPut(app.pkg) { app.info.loadIcon(ctx.packageManager) }
    }

    // Читаем XML адаптивной иконки прямо из APK приложения и возвращаем
    // слой foreground (логотип) - без MIUI-обёрток и без подложки.
    private fun rawForeground(pkg: String, ctx: Context): Drawable? = try {
        val pm = ctx.packageManager
        val ai = pm.getApplicationInfo(pkg, 0)
        val res = pm.getResourcesForApplication(ai)
        if (ai.icon == 0) null
        else {
            val parser = res.getXml(ai.icon)
            val d = Drawable.createFromXml(res, parser)
            (d as? AdaptiveIconDrawable)?.foreground
        }
    } catch (e: Exception) {
        null
    }

    // Монохром: силуэт логотипа, залитый одним цветом.
    // Если силуэт занимает больше 90% площади - это сплошная плашка
    // (у приложения нет адаптивной иконки): отдаём цветную иконку.
    private fun toMono(src: Drawable, ctx: Context, color: Int): Drawable? {
        val size = (56 * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(96)

        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        src.setBounds(0, 0, size, size)
        src.draw(Canvas(bmp))
        val alpha = bmp.extractAlpha()
        val box = boundingBox(alpha) ?: return null

        val bw = box.width()
        val bh = box.height()
        val px = IntArray(bw * bh)
        alpha.getPixels(px, 0, bw, box.left, box.top, bw, bh)
        var filled = 0
        for (p in px) if (p != 0) filled++
        if (filled * 10 >= bw * bh * 9) return null

        val cropped = Bitmap.createBitmap(alpha, box.left, box.top, bw, bh)

        val target = (size * 0.78f).toInt()
        val scale = target.toFloat() / maxOf(bw, bh)
        val w = (bw * scale).toInt().coerceAtLeast(1)
        val h = (bh * scale).toInt().coerceAtLeast(1)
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
