package de.irondrax.terminaler.mobile.widget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import de.irondrax.terminaler.mobile.MainActivity
import de.irondrax.terminaler.mobile.TerminalerApp

/** Wunsch aus einem Widget: Server öffnen, dazu den Desktop zeigen oder einen Befehl in die Befehlszeile setzen. */
data class LaunchRequest(val serverId: String, val desktop: Boolean = false, val command: String? = null)

/**
 * Unsichtbare Zwischenstation der Widgets. Sie ist nicht exportiert, damit keine andere App
 * über [MainActivity] Server öffnen oder Befehle einfügen kann.
 */
class WidgetLaunchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra(EXTRA_DISCONNECT, false)) {
            (application as TerminalerApp).sessions.disconnect()
            finish()
            return
        }
        val serverId = intent.getStringExtra(EXTRA_SERVER)
        if (serverId != null) {
            (application as TerminalerApp).launchRequest.value =
                LaunchRequest(serverId, intent.getBooleanExtra(EXTRA_DESKTOP, false), intent.getStringExtra(EXTRA_COMMAND))
        }
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        private const val EXTRA_SERVER = "server"
        private const val EXTRA_DESKTOP = "desktop"
        const val EXTRA_COMMAND = "command"
        private const val EXTRA_DISCONNECT = "disconnect"

        /** Trennt die aktuelle Verbindung, ohne die App zu öffnen. */
        fun disconnectIntent(context: Context): Intent =
            Intent(context, WidgetLaunchActivity::class.java)
                .putExtra(EXTRA_DISCONNECT, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun intent(context: Context, serverId: String, desktop: Boolean = false): Intent =
            Intent(context, WidgetLaunchActivity::class.java)
                .putExtra(EXTRA_SERVER, serverId)
                .putExtra(EXTRA_DESKTOP, desktop)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
