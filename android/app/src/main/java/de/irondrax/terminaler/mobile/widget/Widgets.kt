package de.irondrax.terminaler.mobile.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import de.irondrax.terminaler.mobile.R
import de.irondrax.terminaler.mobile.TerminalerApp
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.data.StoreData
import de.irondrax.terminaler.mobile.ui.theme.AppThemeSpec
import de.irondrax.terminaler.mobile.ui.theme.Themes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Merkt sich, welchen Server ein Widget zeigt. */
class WidgetPrefs(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    fun server(widgetId: Int): String? = prefs.getString("$widgetId", null)
    fun setServer(widgetId: Int, serverId: String) = prefs.edit().putString("$widgetId", serverId).apply()
    fun remove(ids: IntArray) = prefs.edit().apply { ids.forEach { remove("$it") } }.apply()

    /** Server, mit dem die App gerade verbunden ist (null = keine Verbindung) und seit wann. */
    fun activeServer(): String? = prefs.getString("active", null)
    fun activeSince(): Long = prefs.getLong("activeSince", 0L)
    fun setActive(serverId: String?, since: Long) = prefs.edit().putString("active", serverId).putLong("activeSince", since).apply()
}

/** Hintergründe der Widgets, nach den Vorlagen des Bayto Launchers (Milchglas, Liquid Glass, Smoke). */
object WidgetStyle {
    val all = listOf("transparent" to "Transparent", "milchglas" to "Milchglas", "liquid" to "Liquid Glass", "smoke" to "Smoke")

    /** Farbe der Karte (ARGB). Transparent = unsichtbar. */
    fun card(style: String): Int = when (style) {
        "milchglas" -> 0x6B16182C
        "liquid" -> 0x801E2038.toInt()
        "smoke" -> 0x8C0C0C12.toInt()
        else -> 0x00000000
    }

    /** Farbe des feinen Randes (ARGB). */
    fun border(style: String): Int = when (style) {
        "milchglas" -> 0x47FFFFFF
        "liquid" -> 0x8CFFFFFF.toInt()
        "smoke" -> 0x14FFFFFF
        else -> 0x00000000
    }
}

object Widgets {
    private val providers = listOf(QuickWidget::class.java, CommandsWidget::class.java, ConnectionWidget::class.java)

    /** Nur was die Widgets zeigen: Andere Änderungen (z. B. jeder ausgeführte Befehl) zeichnen sie nicht neu. */
    fun relevant(d: StoreData): Any = Triple(
        listOf(d.settings.appTheme, d.settings.widgetStyle),
        d.servers.map { listOf(it.id, it.name, it.address, it.lastUsed) },
        d.servers.associate { it.id to favorites(d, it.id) },
    )

    fun favorites(d: StoreData, serverId: String?): List<String> =
        serverId?.let { d.history[it] }.orEmpty().filter { it.pinned }.map { it.cmd }

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        for (p in providers) manager.getAppWidgetIds(ComponentName(context, p)).forEach { update(context, manager, it) }
    }

    fun update(context: Context, manager: AppWidgetManager, id: Int) {
        val provider = manager.getAppWidgetInfo(id)?.provider?.className ?: return
        if (provider == CommandsWidget::class.java.name) {
            manager.updateAppWidget(id, forSize(manager, id) { commands(context, id, it) })
            manager.notifyAppWidgetViewDataChanged(id, R.id.grid)
        } else if (provider == ConnectionWidget::class.java.name) {
            manager.updateAppWidget(id, connection(context, id))
        } else {
            manager.updateAppWidget(id, forSize(manager, id) { quick(context, id, it) })
        }
    }

    /** Android meldet die Höhe im Querformat als MIN_HEIGHT und im Hochformat als MAX_HEIGHT. 0 = noch unbekannt. */
    private fun forSize(manager: AppWidgetManager, id: Int, build: (heightDp: Int) -> RemoteViews): RemoteViews {
        val o = manager.getAppWidgetOptions(id)
        return RemoteViews(
            build(o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)),
            build(o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)),
        )
    }

    private fun data(context: Context) = (context.applicationContext as TerminalerApp).store.data.value

    fun quick(context: Context, id: Int, heightDp: Int): RemoteViews {
        val d = data(context)
        val t = Themes.appTheme(d.settings.appTheme)
        val views = RemoteViews(context.packageName, R.layout.widget_quick)
        val server = frame(context, views, id, d, t) ?: return views
        views.setImageViewBitmap(R.id.badge, badge(context, d, server, t, 40))
        views.text(R.id.name, server.name, t.text)
        views.text(R.id.last_used, lastUsed(server), t.textMuted)
        // Wenig Höhe: Platz für die Knöpfe lassen, nur der Name bleibt.
        val details = if (heightDp in 1 until DETAILS_FROM_DP) View.GONE else View.VISIBLE
        views.setViewVisibility(R.id.badge, details)
        views.setViewVisibility(R.id.last_used, details)
        views.tint(R.id.desktop_bg, t.accent)
        views.tint(R.id.desktop_fade, t.accent2)
        views.tint(R.id.desktop_icon, t.onAccent)
        views.setTextColor(R.id.desktop_text, t.onAccent.toArgb())
        views.tint(R.id.terminal_bg, t.bgHover)
        views.tint(R.id.terminal_icon, t.accentHover)
        views.setTextColor(R.id.terminal_text, t.accentHover.toArgb())
        views.setOnClickPendingIntent(R.id.desktop, open(context, id, server.id, desktop = true))
        views.setOnClickPendingIntent(R.id.terminal, open(context, id, server.id, desktop = false))
        return views
    }

    fun commands(context: Context, id: Int, heightDp: Int): RemoteViews {
        val d = data(context)
        val t = Themes.appTheme(d.settings.appTheme)
        val views = RemoteViews(context.packageName, R.layout.widget_commands)
        val server = frame(context, views, id, d, t) ?: return views
        // Eine Zeile hoch: nur Befehle, keine Überschrift.
        views.setViewVisibility(R.id.header, if (heightDp in 1 until HEADER_FROM_DP) View.GONE else View.VISIBLE)
        views.setImageViewBitmap(R.id.badge, badge(context, d, server, t, 22))
        views.setTextColor(R.id.title, t.text.toArgb())
        views.text(R.id.name, server.name, t.textMuted)

        // Die Adresse macht den Auftrag je Widget eindeutig.
        val service = Intent(context, CommandsService::class.java).setData(Uri.parse("terminaler:widget/$id"))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        @Suppress("DEPRECATION") // Der Ersatz braucht Android 12
        views.setRemoteAdapter(R.id.grid, service)
        views.setPendingIntentTemplate(
            R.id.grid,
            PendingIntent.getActivity(
                context, id, WidgetLaunchActivity.intent(context, server.id).setData(Uri.parse("terminaler:command/$id")),
                // Veränderlich, weil jede Zeile ihren Befehl ergänzt. Das Ziel ist fest vorgegeben.
                PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0,
            ),
        )
        if (favorites(d, server.id).isEmpty()) {
            views.setViewVisibility(R.id.empty, View.VISIBLE)
            views.text(R.id.empty, context.getString(R.string.widget_no_favorites), t.textMuted)
            views.setViewVisibility(R.id.header, View.GONE)
            views.setOnClickPendingIntent(R.id.empty, open(context, id, server.id, desktop = false))
        }
        return views
    }

    /** Eine Zeile im Widget „Meine Befehle“. */
    fun commandItem(context: Context, cmd: String, t: AppThemeSpec, heightDp: Float = ROW_DP) = RemoteViews(context.packageName, R.layout.widget_command_item).apply {
        setInt(R.id.item, "setMinimumHeight", (heightDp * context.resources.displayMetrics.density).toInt())
        tint(R.id.item_bg, t.bgHover)
        tint(R.id.item_icon, t.accentHover)
        text(R.id.item_text, cmd, t.text)
        setOnClickFillInIntent(R.id.item, Intent().putExtra(WidgetLaunchActivity.EXTRA_COMMAND, cmd))
    }

    /** Höhe einer Zeile, damit so viele ganze Zeilen wie möglich das Widget ohne angeschnittenen Rest füllen. */
    fun rowHeight(widgetHeightDp: Int): Float {
        val space = widgetHeightDp - 2 * PADDING_DP - if (widgetHeightDp >= HEADER_FROM_DP) HEADER_DP else 0f
        val rows = ((space + GAP_DP) / (ROW_DP + GAP_DP)).toInt()
        return if (rows < 1) ROW_DP else (space - (rows - 1) * GAP_DP) / rows
    }

    /** Rahmen und Farben. Liefert den Server des Widgets oder null, wenn (noch) keiner gewählt ist. */
    private fun frame(context: Context, views: RemoteViews, id: Int, d: StoreData, t: AppThemeSpec): Server? {
        views.tintInt(R.id.card, WidgetStyle.card(d.settings.widgetStyle))
        views.tintInt(R.id.border, WidgetStyle.border(d.settings.widgetStyle))
        val server = d.servers.firstOrNull { it.id == WidgetPrefs(context).server(id) }
        views.setViewVisibility(R.id.content, if (server != null) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.empty, if (server != null) View.GONE else View.VISIBLE)
        if (server == null) {
            views.text(R.id.empty, context.getString(R.string.widget_choose), t.textMuted)
            val choose = Intent(context, WidgetConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            views.setOnClickPendingIntent(
                R.id.empty,
                PendingIntent.getActivity(context, id, choose, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        }
        return server
    }

    private fun open(context: Context, id: Int, serverId: String, desktop: Boolean): PendingIntent = PendingIntent.getActivity(
        context, id,
        WidgetLaunchActivity.intent(context, serverId, desktop).setData(Uri.parse("terminaler:open/$id/$desktop")),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Buntes Feld mit dem Anfangsbuchstaben, in denselben Farben wie in der Serverliste. */
    private fun badge(context: Context, d: StoreData, server: Server, t: AppThemeSpec, dp: Int): Bitmap {
        val size = (dp * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
        val s = size.toFloat()
        val index = d.servers.indexOfFirst { it.id == server.id }.coerceAtLeast(0)
        val colors = t.cardColors
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, s, s, colors[index % colors.size].toArgb(), colors[(index + 1) % colors.size].toArgb(), Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(0f, 0f, s, s, s * 0.3f, s * 0.3f, paint)
        paint.shader = null
        paint.color = android.graphics.Color.WHITE
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = s * 0.46f
        val letter = server.name.trim().take(1).uppercase().ifEmpty { "?" }
        canvas.drawText(letter, s / 2, s / 2 - (paint.ascent() + paint.descent()) / 2, paint)
        return bitmap
    }

    /** Fester Zeitpunkt statt "vor 5 Min.": Der bliebe stehen, denn das Widget läuft im Hintergrund nicht mit. */
    private fun lastUsed(server: Server): String {
        val ts = server.lastUsed ?: return server.address
        return "Zuletzt " + SimpleDateFormat("d.M.", Locale.GERMANY).format(Date(ts))
    }

    private fun RemoteViews.tint(id: Int, color: Color) = setInt(id, "setColorFilter", color.toArgb())
    private fun RemoteViews.tintInt(id: Int, argb: Int) = setInt(id, "setColorFilter", argb)

    /** Verbindungs-Widget: zeigt den Server des Widgets und ob die App gerade mit ihm verbunden ist. */
    fun connection(context: Context, id: Int): RemoteViews {
        val d = data(context)
        val t = Themes.appTheme(d.settings.appTheme)
        val views = RemoteViews(context.packageName, R.layout.widget_connection)
        val server = frame(context, views, id, d, t) ?: return views
        val prefs = WidgetPrefs(context)
        val connected = prefs.activeServer() == server.id
        val minutes = ((System.currentTimeMillis() - prefs.activeSince()) / 60_000).coerceAtLeast(0)
        views.setImageViewBitmap(R.id.badge, badge(context, d, server, t, 40))
        views.text(R.id.name, server.name, t.text)
        if (connected) {
            views.text(R.id.status, context.getString(R.string.widget_connected_since, minutes), Color(0xFF86EFAC))
        } else {
            views.text(R.id.status, context.getString(R.string.widget_not_connected), t.textMuted)
        }
        views.setOnClickPendingIntent(R.id.terminal, open(context, id, server.id, desktop = false))
        views.setViewVisibility(R.id.disconnect, if (connected) View.VISIBLE else View.GONE)
        if (connected) {
            views.setOnClickPendingIntent(R.id.disconnect, PendingIntent.getActivity(
                context, id,
                WidgetLaunchActivity.disconnectIntent(context).setData(Uri.parse("terminaler:disconnect/$id")),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ))
        }
        return views
    }

    private fun RemoteViews.text(id: Int, text: String, color: Color) {
        setTextViewText(id, text)
        setTextColor(id, color.toArgb())
    }

    private const val HEADER_FROM_DP = 110
    private const val DETAILS_FROM_DP = 150

    // Maße aus widget_commands.xml
    private const val ROW_DP = 48f
    private const val GAP_DP = 8f
    private const val PADDING_DP = 12f
    private const val HEADER_DP = 32f
}

abstract class TerminalerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = ids.forEach { Widgets.update(context, manager, it) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        Widgets.update(context, manager, id)

    override fun onDeleted(context: Context, ids: IntArray) = WidgetPrefs(context).remove(ids)
}

/** Ein Server mit zwei großen Knöpfen: Desktop und Terminal. */
class QuickWidget : TerminalerWidget()

/** Die Favoriten aus dem Verlauf eines Servers. */
class CommandsWidget : TerminalerWidget()

class ConnectionWidget : TerminalerWidget()

/** Liefert dem Startbildschirm die Zeilen für [CommandsWidget]. */
class CommandsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Factory(applicationContext, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID))

    class Factory(private val context: Context, private val widgetId: Int) : RemoteViewsFactory {
        private var rowHeight = Widgets.rowHeight(0)
        private var items: List<String> = emptyList()
        private var theme: AppThemeSpec = Themes.appTheme("")

        override fun onCreate() = Unit
        override fun onDataSetChanged() {
            val d = (context.applicationContext as TerminalerApp).store.data.value
            theme = Themes.appTheme(d.settings.appTheme)
            rowHeight = Widgets.rowHeight(
                AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
            )
            items = Widgets.favorites(d, WidgetPrefs(context).server(widgetId))
        }
        override fun onDestroy() = Unit
        override fun getCount() = items.size
        override fun getViewAt(position: Int): RemoteViews? = items.getOrNull(position)?.let { Widgets.commandItem(context, it, theme, rowHeight) }
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = position.toLong()
        override fun hasStableIds() = false
    }
}
