package de.irondrax.terminaler.mobile

import android.app.Application
import de.irondrax.terminaler.mobile.data.KeystoreCipher
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.data.Store
import de.irondrax.terminaler.mobile.session.ConnectionService
import de.irondrax.terminaler.mobile.session.SessionManager
import de.irondrax.terminaler.mobile.update.Updater
import de.irondrax.terminaler.mobile.widget.LaunchRequest
import de.irondrax.terminaler.mobile.widget.Widgets
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import java.io.File
import de.irondrax.terminaler.mobile.widget.WidgetPrefs

class TerminalerApp : Application() {
    lateinit var store: Store
        private set
    lateinit var sessions: SessionManager
        private set
    lateinit var updater: Updater
        private set

    /** Zuletzt in einem Widget angetippt und noch nicht bearbeitet. */
    val launchRequest = MutableStateFlow<LaunchRequest?>(null)

    override fun onCreate() {
        super.onCreate()
        store = Store(File(filesDir, "terminaler-data.json"), KeystoreCipher())
        sessions = SessionManager(store) { active, server ->
            // Das Verbindungs-Widget zeigt, mit welchem Server die App gerade verbunden ist.
            val serverId = if (active) server?.id else null
            WidgetPrefs(this).setActive(serverId, System.currentTimeMillis())
            Widgets.updateAll(this)
            if (active && server != null) {
                showConnection(server)
            } else {
                ConnectionService.stop(this)
            }
        }
        updater = Updater(this)
        MainScope().launch {
            store.data.distinctUntilChangedBy(Widgets::relevant).collect { Widgets.updateAll(this@TerminalerApp) }
        }
    }

    fun showConnection(server: Server) =
        ConnectionService.start(this, "Verbunden mit ${server.name}", "${server.username}@${server.address}")

}
