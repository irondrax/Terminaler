package de.irondrax.terminaler.mobile

import android.app.Application
import de.irondrax.terminaler.mobile.data.KeystoreCipher
import de.irondrax.terminaler.mobile.data.Store
import de.irondrax.terminaler.mobile.session.ConnectionService
import de.irondrax.terminaler.mobile.session.SessionManager
import de.irondrax.terminaler.mobile.update.Updater
import java.io.File

class TerminalerApp : Application() {
    lateinit var store: Store
        private set
    lateinit var sessions: SessionManager
        private set
    lateinit var updater: Updater
        private set

    override fun onCreate() {
        super.onCreate()
        store = Store(File(filesDir, "terminaler-data.json"), KeystoreCipher())
        sessions = SessionManager(store) { active, server ->
            if (active && server != null) {
                ConnectionService.start(this, "Verbunden mit ${server.name}", "${server.username}@${server.address}")
            } else {
                ConnectionService.stop(this)
            }
        }
        updater = Updater(this)
    }

}
