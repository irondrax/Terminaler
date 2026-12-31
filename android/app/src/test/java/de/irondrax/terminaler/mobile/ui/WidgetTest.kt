package de.irondrax.terminaler.mobile.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.irondrax.terminaler.mobile.R
import de.irondrax.terminaler.mobile.TerminalerApp
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.data.ServerInput
import de.irondrax.terminaler.mobile.session.SessionState
import de.irondrax.terminaler.mobile.widget.CommandsService
import de.irondrax.terminaler.mobile.widget.CommandsWidget
import de.irondrax.terminaler.mobile.widget.LaunchRequest
import de.irondrax.terminaler.mobile.widget.WidgetConfigActivity
import de.irondrax.terminaler.mobile.widget.WidgetLaunchActivity
import de.irondrax.terminaler.mobile.widget.WidgetPrefs
import de.irondrax.terminaler.mobile.widget.Widgets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class WidgetTest {
    private val app: TerminalerApp = ApplicationProvider.getApplicationContext()
    private val commands = listOf("df -h", "uptime", "sudo apt update", "docker ps", "systemctl status ssh", "htop", "free -h", "journalctl -f")
    private lateinit var server: Server

    @Before fun setUp() {
        server = addServer("Mint-Server")
        commands.reversed().forEach { pin(server, it) }
        app.store.addHistory(server.id, "ls") // kein Favorit
        app.store.touchServer(server.id)
        WidgetPrefs(app).setServer(7, server.id)
    }

    private fun addServer(name: String) = app.store.saveServer(ServerInput(name = name, host = "192.168.178.20", port = "22", username = "test"))
    private fun pin(s: Server, cmd: String) {
        app.store.addHistory(s.id, cmd)
        app.store.togglePin(s.id, cmd)
    }

    private fun show(views: RemoteViews, w: Int, h: Int): View {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val d = app.resources.displayMetrics.density
        val parent = FrameLayout(activity)
        val v = views.apply(activity, parent)
        val manager = AppWidgetManager.getInstance(app)
        shadowOf(manager).addBoundWidget(7, AppWidgetProviderInfo().apply { provider = ComponentName(app, CommandsWidget::class.java) })
        manager.updateAppWidgetOptions(7, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h) })
        // Die Zeilen liefert auf dem Handy der Startbildschirm über den Dienst; hier direkt.
        v.findViewById<GridView>(R.id.grid)?.adapter = object : android.widget.BaseAdapter() {
            val f = CommandsService.Factory(app, 7).apply { onDataSetChanged() }
            override fun getCount() = f.count
            override fun getItem(p: Int) = null
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, c: View?, g: ViewGroup) = f.getViewAt(p)!!.apply(activity, g)
        }
        parent.addView(v)
        activity.setContentView(parent, ViewGroup.LayoutParams((w * d).toInt(), (h * d).toInt()))
        shadowOf(Looper.getMainLooper()).idle()
        return v
    }

    private fun shoot(v: View, name: String) {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        b.captureRoboImage("build/outputs/roborazzi/widget_$name.png")
    }

    private fun texts(v: View): List<String> = when {
        v.visibility != View.VISIBLE -> emptyList()
        v is TextView -> listOf(v.text.toString())
        v is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }

    @Test fun `Meine Befehle passt Spalten und Zeilen der Groesse an`() {
        fun grid(w: Int, h: Int): Pair<View, GridView> = show(Widgets.commands(app, 7, h), w, h).let { it to it.findViewById(R.id.grid) }
        val expected = mapOf((150 to 200) to 1, (330 to 90) to 2, (330 to 200) to 2, (330 to 330) to 2, (600 to 200) to 4)
        for ((size, columns) in expected) {
            val (v, g) = grid(size.first, size.second)
            assertEquals("Spalten bei $size", columns, g.numColumns)
            assertEquals("Überschrift bei $size", size.second >= 110, texts(v).contains("Meine Befehle"))
            // Mindestens eine Zeile ist ganz zu sehen.
            assertTrue("Zeile bei $size", g.getChildAt(0).bottom <= g.height)
            // Keine angeschnittene Zeile am unteren Rand (höchstens eine Rundung breit).
            for (i in 0 until g.childCount) g.getChildAt(i).let { assertTrue("Anschnitt bei $size", it.bottom <= g.height || it.top >= g.height - 6) }
            shoot(v, "befehle_${size.first}x${size.second}")
        }
        assertTrue(grid(330, 330).second.childCount > grid(330, 90).second.childCount)
    }

    @Test fun `Meine Befehle zeigt nur Favoriten`() {
        val f = CommandsService.Factory(app, 7).apply { onDataSetChanged() }
        assertEquals(commands.size, f.count)
        assertNull(f.getViewAt(99)) // zwischenzeitlich entfernt
    }

    @Test fun `ohne Favoriten steht ein Hinweis da`() {
        commands.forEach { app.store.togglePin(server.id, it) }
        val v = show(Widgets.commands(app, 7, 200), 330, 200)
        assertTrue(texts(v).any { it.startsWith("Noch keine Favoriten") })
        shoot(v, "befehle_leer")
    }

    @Test fun `Schnellstart in allen Designs und in klein`() {
        for (theme in listOf("nachtblau", "polarlicht", "amoled", "tag")) {
            app.store.updateSettings { it.copy(appTheme = theme) }
            val v = show(Widgets.quick(app, 7, 180), 170, 180)
            assertTrue(texts(v).containsAll(listOf("Mint-Server", "Desktop", "Terminal")))
            shoot(v, "schnellstart_$theme")
            shoot(show(Widgets.commands(app, 7, 200), 330, 200), "befehle_$theme")
        }
        shoot(show(Widgets.quick(app, 7, 110), 220, 110), "schnellstart_klein")
    }

    @Test fun `geloeschter Server fuehrt zur Auswahl`() {
        app.store.deleteServer(server.id)
        val v = show(Widgets.quick(app, 7, 180), 170, 180)
        assertEquals(listOf(app.getString(R.string.widget_choose)), texts(v))
        shoot(v, "schnellstart_leer")
    }

    @Test fun `Tipp auf Desktop, Terminal und Befehl`() {
        fun tapped(action: () -> Unit): LaunchRequest? {
            app.launchRequest.value = null
            action()
            shadowOf(Looper.getMainLooper()).idle()
            var i: Intent = shadowOf(app).nextStartedActivity
            while (i.component?.className != WidgetLaunchActivity::class.java.name) i = shadowOf(app).nextStartedActivity
            Robolectric.buildActivity(WidgetLaunchActivity::class.java, i).create()
            return app.launchRequest.value
        }
        val v = show(Widgets.quick(app, 7, 180), 170, 180)
        assertEquals(LaunchRequest(server.id, desktop = true), tapped { v.findViewById<View>(R.id.desktop).performClick() })
        assertEquals(LaunchRequest(server.id), tapped { v.findViewById<View>(R.id.terminal).performClick() })
        val fill = WidgetLaunchActivity.intent(app, server.id).putExtra(WidgetLaunchActivity.EXTRA_COMMAND, "df -h")
        assertEquals(LaunchRequest(server.id, command = "df -h"), tapped { app.startActivity(fill) })
    }

    @Test fun `normale Befehle zeichnen die Widgets nicht neu, neue Favoriten schon`() {
        val before = Widgets.relevant(app.store.data.value)
        app.store.addHistory(server.id, "whoami")
        assertEquals(before, Widgets.relevant(app.store.data.value))
        app.store.togglePin(server.id, "whoami")
        assertNotEquals(before, Widgets.relevant(app.store.data.value))
    }

    @Test fun `ein einziger Server wird ohne Nachfrage uebernommen`() {
        val manager = AppWidgetManager.getInstance(app)
        val id = 42
        shadowOf(manager).addBoundWidget(id, AppWidgetProviderInfo().apply { provider = ComponentName(app, CommandsWidget::class.java) })
        val intent = Intent(app, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        val a = Robolectric.buildActivity(WidgetConfigActivity::class.java, intent).create().get()
        assertTrue(a.isFinishing)
        assertEquals(Activity.RESULT_OK, shadowOf(a).resultCode)
        assertEquals(server.id, WidgetPrefs(app).server(id))
        // Fremde oder unbekannte Nummern werden abgelehnt.
        val b = Robolectric.buildActivity(WidgetConfigActivity::class.java, Intent(intent).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 999)).create().get()
        assertEquals(Activity.RESULT_CANCELED, shadowOf(b).resultCode)
    }

    @Test fun `Wunsch oeffnet den Server und wartet auf die Verbindung`() {
        val vm = AppViewModel(app)
        val request = LaunchRequest(server.id, command = "df -h")
        vm.launch(request)
        assertEquals(Screen.Session, vm.screen.value)
        assertTrue(vm.sessions.state.value is SessionState.NeedPassword) // kein Passwort gespeichert: nachfragen
        assertEquals(request, vm.sessionRequest.value)
        vm.leaveSession()
        assertNull("abgebrochen: später nicht doch noch einfügen", vm.sessionRequest.value)
        vm.launch(LaunchRequest("weg"))
        assertEquals(Screen.Home, vm.screen.value)
        assertFalse(vm.sessions.state.value is SessionState.Connecting)
    }

    @Test fun `Verbindung zeigt Status und Trennen nur bei aktiver Verbindung`() {
        val s = addServer("Mint-Server")
        WidgetPrefs(app).setServer(9, s.id)
        WidgetPrefs(app).setActive(null, 0)
        val off = show(Widgets.connection(app, 9), 300, 200)
        assertTrue(texts(off).any { it == "Nicht verbunden" })
        assertEquals(View.GONE, off.findViewById<View>(R.id.disconnect).visibility)

        WidgetPrefs(app).setActive(s.id, System.currentTimeMillis())
        val on = show(Widgets.connection(app, 9), 300, 200)
        assertTrue(texts(on).any { it.startsWith("Verbunden seit") })
        assertEquals(View.VISIBLE, on.findViewById<View>(R.id.disconnect).visibility)
        WidgetPrefs(app).setActive(null, 0)
    }
}

