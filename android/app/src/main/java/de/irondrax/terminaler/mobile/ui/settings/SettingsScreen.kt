package de.irondrax.terminaler.mobile.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.irondrax.terminaler.mobile.data.Settings
import de.irondrax.terminaler.mobile.ui.components.SectionLabel
import de.irondrax.terminaler.mobile.update.UpdateState
import de.irondrax.terminaler.mobile.ui.theme.AppColors
import de.irondrax.terminaler.mobile.ui.theme.AppThemeSpec
import de.irondrax.terminaler.mobile.ui.theme.GlowBackground
import de.irondrax.terminaler.mobile.ui.theme.MonoFont
import de.irondrax.terminaler.mobile.ui.theme.MonoStyle
import de.irondrax.terminaler.mobile.ui.theme.TermColors
import de.irondrax.terminaler.mobile.ui.theme.Themes
import androidx.compose.material3.FilterChip
import de.irondrax.terminaler.mobile.widget.WidgetStyle

@Composable
fun SettingsScreen(
    settings: Settings,
    version: String,
    update: UpdateState,
    onChange: ((Settings) -> Settings) -> Unit,
    onClearHistory: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onBack: () -> Unit,
) {
    val t = AppColors.current
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }

    GlowBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zurück") }
                Text("Einstellungen", style = MaterialTheme.typography.titleLarge)
            }
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Card("App-Design") {
                    Themes.app.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { theme ->
                                AppThemeTile(theme, selected = theme.id == settings.appTheme, modifier = Modifier.weight(1f)) {
                                    onChange { it.copy(appTheme = theme.id) }
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                Card("Widget-Hintergrund") {
                    Text("Gilt für alle Widgets auf dem Startbildschirm.", style = MaterialTheme.typography.bodySmall)
                    WidgetStyle.all.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { (id, label) ->
                                FilterChip(
                                    selected = settings.widgetStyle == id,
                                    onClick = { onChange { it.copy(widgetStyle = id) } },
                                    label = { Text(label) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                Card("Terminal-Farben") {
                    Themes.terminal.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { term ->
                                val colors = term.colors ?: Themes.appTheme(settings.appTheme).terminal
                                TerminalTile(term.name, colors, term.id == settings.terminalTheme, Modifier.weight(1f)) {
                                    onChange { it.copy(terminalTheme = term.id) }
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                Card("Schriftgröße im Terminal") {
                    val colors = Themes.resolveTerminal(settings.appTheme, settings.terminalTheme)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.background)
                            .padding(12.dp),
                    ) {
                        Text(
                            buildString { append("mint@server:~$ ls -la") },
                            fontFamily = MonoFont,
                            fontSize = settings.fontSize.sp,
                            color = colors.green,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("A", fontSize = 13.sp, color = t.textMuted)
                        Slider(
                            value = settings.fontSize.toFloat(),
                            onValueChange = { v -> onChange { it.copy(fontSize = Math.round(v)) } },
                            valueRange = Settings.MIN_FONT_SIZE.toFloat()..Settings.MAX_FONT_SIZE.toFloat(),
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                        )
                        Text("A", fontSize = 20.sp, color = t.textMuted)
                    }
                    Text("Tipp: Im Terminal kannst du die Schrift auch mit zwei Fingern größer und kleiner ziehen.", fontSize = 13.sp, color = t.textFaint)
                }

                Card("Bedienung") {
                    SwitchRow(
                        "Vorschläge aus dem Verlauf",
                        "Zeigt passende frühere Befehle über der Befehlszeile an.",
                        settings.suggestions,
                    ) { v -> onChange { it.copy(suggestions = v) } }
                    SwitchRow(
                        "Tastenleiste",
                        "Esc, Tab, Strg, Pfeiltasten und „Stopp“ über der Befehlszeile.",
                        settings.keyBar,
                    ) { v -> onChange { it.copy(keyBar = v) } }
                }

                Card("Verlauf") {
                    Text("Favoriten (★) bleiben beim Löschen erhalten. Passwörter landen nie im Verlauf.", fontSize = 14.sp, color = t.textMuted)
                    OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Verlauf aller Server löschen", color = t.danger)
                    }
                }

                Card("Updates") {
                    SwitchRow(
                        "Automatisch nach Updates suchen",
                        "Beim Start auf GitHub nach einer neuen Version schauen.",
                        settings.autoUpdate,
                    ) { v -> onChange { it.copy(autoUpdate = v) } }
                    val status = when (update) {
                        UpdateState.Checking -> "Suche nach Updates …"
                        UpdateState.UpToDate -> "Terminaler Mobile ist auf dem neuesten Stand."
                        is UpdateState.Available -> "Version ${update.release.version} ist verfügbar."
                        is UpdateState.Downloading -> "Lade Version ${update.release.version} … ${(update.progress * 100).toInt()} %"
                        is UpdateState.Downloaded -> "Version ${update.release.version} ist bereit zur Installation."
                        is UpdateState.Error -> update.message
                        UpdateState.Idle -> "Installierte Version: $version"
                    }
                    Text(status, fontSize = 14.sp, color = t.textMuted)
                    OutlinedButton(
                        onClick = when (update) {
                            is UpdateState.Available -> onDownloadUpdate
                            is UpdateState.Error -> if (update.release != null) onDownloadUpdate else onCheckUpdate
                            is UpdateState.Downloaded -> onInstallUpdate
                            else -> onCheckUpdate
                        },
                        enabled = update !is UpdateState.Checking && update !is UpdateState.Downloading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            when (update) {
                                is UpdateState.Available -> "Jetzt aktualisieren"
                                is UpdateState.Error -> if (update.release != null) "Erneut versuchen" else "Nach Updates suchen"
                                is UpdateState.Downloaded -> "Installieren"
                                else -> "Nach Updates suchen"
                            },
                        )
                    }
                }

                Card("Über") {
                    Text("Terminaler Mobile $version", fontWeight = FontWeight.SemiBold)
                    Text("Einfacher SSH-Client für deinen Linux-Server im Heimnetz.", fontSize = 14.sp, color = t.textMuted)
                    TextButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/irondrax/Terminaler")))
                    }) { Text("Projekt auf GitHub") }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Verlauf löschen?") },
            text = { Text("Alle bisherigen Befehle aller Server werden gelöscht. Favoriten bleiben erhalten.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClearHistory() }) { Text("Löschen", color = t.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun Card(title: String, content: @Composable ColumnScope.() -> Unit) {
    val t = AppColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(t.bgElev)
            .border(1.dp, t.border, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionLabel(title)
        content()
    }
}

@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(detail, fontSize = 13.sp, color = AppColors.current.textMuted)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun AppThemeTile(theme: AppThemeSpec, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val t = AppColors.current
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .border(if (selected) 2.dp else 1.dp, if (selected) t.accent else t.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(theme.bg)
                .background(Brush.radialGradient(listOf(theme.glow1.copy(alpha = if (theme.glow) 0.45f else 0f), Color.Transparent))),
        ) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(width = 34.dp, height = 7.dp).clip(RoundedCornerShape(4.dp)).background(Brush.horizontalGradient(listOf(theme.accent, theme.accent2))))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    theme.cardColors.take(3).forEach { c ->
                        Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).background(c))
                    }
                }
                Box(Modifier.size(width = 44.dp, height = 5.dp).clip(RoundedCornerShape(3.dp)).background(theme.textMuted.copy(alpha = 0.6f)))
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp).clip(CircleShape).background(t.accent),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Check, null, tint = t.onAccent, modifier = Modifier.size(12.dp)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(theme.name, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun TerminalTile(name: String, colors: TermColors, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val t = AppColors.current
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .border(if (selected) 2.dp else 1.dp, if (selected) t.accent else t.border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(6.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(colors.background)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text("~$ ls", style = MonoStyle.copy(fontSize = 11.sp, color = colors.foreground))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 4.dp)) {
                listOf(colors.red, colors.green, colors.yellow, colors.blue, colors.magenta, colors.cyan).forEach { c ->
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c))
                }
            }
        }
        Text(
            name,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp),
        )
    }
}
