package com.ohansoftwares.ohancontacts

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.Icon
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.ohansoftwares.ohancontacts.core.People
import com.ohansoftwares.ohancontacts.core.Person
import kotlin.concurrent.thread

/** Favourites outside the app: long-press shortcuts on the icon, and the home-screen widget. */
object Favourites {
    private const val RAISED = 0xFF262628.toInt()
    private const val GREY = 0xFFA0A0A4.toInt()

    /** Those you can call, in the order the app shows them. */
    fun callable(people: List<Person>) = people.filter { it.starred && it.phones.isNotEmpty() }

    private fun dial(p: Person) = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(p.phones.first().number)))

    /** Their photo in a circle, or their initials in dots, [px] across. [pad] leaves room for an adaptive icon's mask. */
    fun face(c: Context, p: Person, px: Int, pad: Float = 0f): Bitmap {
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val photo = p.photo?.let { uri -> runCatching { c.contentResolver.openInputStream(Uri.parse(uri))?.use(BitmapFactory::decodeStream) }.getOrNull() }
        val r = px / 2f
        if (photo != null) {
            val s = px.toFloat() / minOf(photo.width, photo.height)
            val shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(s, s); postTranslate((px - photo.width * s) / 2, (px - photo.height * s) / 2) })
            }
            cv.drawCircle(r, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader })
        } else {
            cv.drawCircle(r, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RAISED })
            val t = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = c.resources.getFont(R.font.doto); fontVariationSettings = "'wght' 900"
                textSize = (px - pad * 2) * 0.36f; color = Color.WHITE; textAlign = Paint.Align.CENTER
            }
            val fm = t.fontMetrics
            cv.drawText(People.initials(p.name), r, r - (fm.ascent + fm.descent) / 2, t)
        }
        return b
    }

    /** Long-press the app icon to call a favourite. Only rewritten when the list changes. */
    fun shortcuts(c: Context, people: List<Person>) {
        val sm = c.getSystemService(ShortcutManager::class.java) ?: return
        val favs = callable(people).take(minOf(4, sm.maxShortcutCountPerActivity))
        val key = favs.joinToString("|") { it.lookup + it.name + it.phones.first().number + it.photo }
        val prefs = c.getSharedPreferences("contacts", Context.MODE_PRIVATE)
        if (prefs.getString("shortcuts", null) == key) return
        val list = favs.mapIndexed { i, p ->
            ShortcutInfo.Builder(c, "fav-" + p.lookup)
                .setShortLabel(p.name.substringBefore(' ').ifEmpty { p.name })
                .setLongLabel("Call ${p.name}")
                // 108dp canvas, 72dp seen: the face fills it and the launcher masks the edge.
                .setIcon(Icon.createWithAdaptiveBitmap(face(c, p, 216, pad = 36f)))
                .setIntent(dial(p))
                .setRank(i)
                .build()
        }
        if (runCatching { sm.dynamicShortcuts = list }.isSuccess) prefs.edit().putString("shortcuts", key).apply()
    }

    // ---------- The widget ----------

    private val CELLS = listOf(R.id.f1 to R.id.f1n, R.id.f2 to R.id.f2n, R.id.f3 to R.id.f3n, R.id.f4 to R.id.f4n,
        R.id.f5 to R.id.f5n, R.id.f6 to R.id.f6n, R.id.f7 to R.id.f7n, R.id.f8 to R.id.f8n)
    private val FACES = listOf(R.id.f1i, R.id.f2i, R.id.f3i, R.id.f4i, R.id.f5i, R.id.f6i, R.id.f7i, R.id.f8i)

    /** Redraws every favourites widget; reads the phone's contacts, so call it off the main thread. */
    fun widgets(c: Context, people: List<Person>? = null) {
        val awm = AppWidgetManager.getInstance(c)
        val ids = awm.getAppWidgetIds(ComponentName(c, FavouritesWidget::class.java))
        if (ids.isEmpty()) return
        val allowed = c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val list = if (!allowed) null else callable(people ?: runCatching { PhoneContacts(c).load() }.getOrDefault(emptyList()))
        awm.updateAppWidget(ids, build(c, list))
    }

    fun build(c: Context, favs: List<Person>?): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget)
        val open = PendingIntent.getActivity(c, 0, Intent(c, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        v.setOnClickPendingIntent(R.id.title, open)
        val shown = favs.orEmpty().take(CELLS.size)
        v.setViewVisibility(R.id.row2, if (shown.size > 4) View.VISIBLE else View.GONE)
        v.setViewVisibility(R.id.empty, if (shown.isEmpty()) View.VISIBLE else View.GONE)
        v.setViewVisibility(R.id.row1, if (shown.isEmpty()) View.GONE else View.VISIBLE)
        v.setTextViewText(R.id.empty, when {
            favs == null -> "Open OhanContacts to allow contacts"
            else -> "Star someone in OhanContacts to call them from here"
        })
        v.setOnClickPendingIntent(R.id.empty, open)
        CELLS.forEachIndexed { i, (cell, name) ->
            val p = shown.getOrNull(i)
            // Keep empty cells in the first row so faces don't stretch apart.
            v.setViewVisibility(cell, if (p != null) View.VISIBLE else if (i < 4) View.INVISIBLE else View.GONE)
            if (p == null) return@forEachIndexed
            v.setImageViewBitmap(FACES[i], face(c, p, 144))
            v.setTextViewText(name, p.name.substringBefore(' ').ifEmpty { p.name })
            v.setOnClickPendingIntent(cell, PendingIntent.getActivity(c, 100 + i, dial(p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            v.setContentDescription(cell, "Call ${p.name}")
        }
        return v
    }
}

class FavouritesWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, awm: AppWidgetManager, ids: IntArray) {
        val done = goAsync()
        thread { try { runCatching { Favourites.widgets(c) } } finally { done.finish() } }
    }
}
