package de.irondrax.terminaler.mobile.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.irondrax.terminaler.mobile.MainActivity
import de.irondrax.terminaler.mobile.TerminalerApp
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.ui.components.GradientBadge
import de.irondrax.terminaler.mobile.ui.components.GradientButton
import de.irondrax.terminaler.mobile.ui.theme.AppColors
import de.irondrax.terminaler.mobile.ui.theme.GlowBackground
import de.irondrax.terminaler.mobile.ui.theme.MonoStyle
import de.irondrax.terminaler.mobile.ui.theme.TerminalerTheme

/** Fragt beim Hinzufügen eines Widgets, welchen Server es zeigen soll. Gibt es nur einen, entfällt die Frage. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        val manager = AppWidgetManager.getInstance(this)
        if (manager.getAppWidgetInfo(id)?.provider?.packageName != packageName) { // nur eigene Widgets
            finish()
            return
        }
        val data = (application as TerminalerApp).store.data.value

        fun choose(server: Server) {
            WidgetPrefs(this).setServer(id, server.id)
            Widgets.update(this, manager, id)
            setResult(RESULT_OK, result)
            finish()
        }
        data.servers.singleOrNull()?.let {
            choose(it)
            return
        }
        enableEdgeToEdge()
        setContent {
            TerminalerTheme(data.settings.appTheme) {
                ServerChoice(data.servers, ::choose) {
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                }
            }
        }
    }
}

@Composable
fun ServerChoice(servers: List<Server>, onChoose: (Server) -> Unit, onOpenApp: () -> Unit) {
    val t = AppColors.current
    GlowBackground {
        LazyColumn(
            Modifier.fillMaxSize().systemBarsPadding(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Widget einrichten", style = MaterialTheme.typography.headlineLarge, color = t.text)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (servers.isEmpty()) "Lege zuerst in der App einen Server an und füge das Widget danach noch einmal hinzu."
                    else "Welchen Server soll das Widget zeigen?",
                    color = t.textMuted,
                )
            }
            if (servers.isEmpty()) {
                item { GradientButton(onClick = onOpenApp, modifier = Modifier.fillMaxWidth()) { Text("App öffnen", fontWeight = FontWeight.SemiBold) } }
            }
            itemsIndexed(servers, key = { _, s -> s.id }) { i, s ->
                val c = t.cardColors
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(t.bgElev)
                        .border(1.dp, t.borderStrong, RoundedCornerShape(20.dp))
                        .clickable { onChoose(s) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GradientBadge(listOf(c[i % c.size], c[(i + 1) % c.size]), size = 44) {
                        Text(s.name.trim().take(1).uppercase().ifEmpty { "?" }, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(s.name, style = MaterialTheme.typography.titleMedium, color = t.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${s.username}@${s.address}", style = MonoStyle.copy(fontSize = 12.5.sp, color = t.textMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
