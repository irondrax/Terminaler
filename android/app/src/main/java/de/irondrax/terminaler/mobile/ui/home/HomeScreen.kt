package de.irondrax.terminaler.mobile.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.update.UpdateState
import de.irondrax.terminaler.mobile.ui.components.CopyableCommand
import de.irondrax.terminaler.mobile.ui.components.GradientBadge
import de.irondrax.terminaler.mobile.ui.components.GradientButton
import de.irondrax.terminaler.mobile.ui.components.StatusDot
import de.irondrax.terminaler.mobile.ui.components.relativeTime
import de.irondrax.terminaler.mobile.ui.theme.AppColors
import de.irondrax.terminaler.mobile.ui.theme.GlowBackground
import de.irondrax.terminaler.mobile.ui.theme.MonoStyle

@Composable
fun HomeScreen(
    servers: List<Server>,
    activeServerId: String?,
    update: UpdateState,
    onConnect: (Server) -> Unit,
    onAdd: () -> Unit,
    onEdit: (Server) -> Unit,
    onDelete: (Server) -> Unit,
    onSettings: () -> Unit,
    onUpdateDownload: () -> Unit,
    onUpdateInstall: () -> Unit,
    onUpdateDismiss: () -> Unit,
    onCopied: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf<Server?>(null) }
    // "vor 5 Min." usw. jede Minute aktualisieren
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = System.currentTimeMillis()
        }
    }

    GlowBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Kopfzeile
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GradientBadge(listOf(AppColors.current.accent, AppColors.current.accent2), size = 34) {
                    Icon(Icons.Outlined.Terminal, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    "Terminaler",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    " Mobile",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                    color = AppColors.current.textMuted,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Einstellungen", tint = AppColors.current.textMuted)
                }
            }

            UpdateBanner(update, onUpdateDownload, onUpdateInstall, onUpdateDismiss)

            if (servers.isEmpty()) {
                EmptyState(onAdd, onCopied)
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Column(Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp)) {
                            Text("Meine Server", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                            Spacer(Modifier.height(4.dp))
                            Text("Tippe auf einen Server, um dich zu verbinden.", color = AppColors.current.textMuted)
                        }
                    }
                    itemsIndexed(servers, key = { _, s -> s.id }) { index, server ->
                        ServerCard(
                            server = server,
                            index = index,
                            active = server.id == activeServerId,
                            now = now,
                            onClick = { onConnect(server) },
                            onEdit = { onEdit(server) },
                            onDelete = { confirmDelete = server },
                        )
                    }
                }
            }
        }

        if (servers.isNotEmpty()) {
            GradientButton(
                onClick = onAdd,
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Server hinzufügen", fontWeight = FontWeight.SemiBold)
            }
        }
    }

    confirmDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("„${s.name}“ löschen?") },
            text = { Text("Der Server und sein Befehlsverlauf werden von diesem Handy entfernt.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = null; onDelete(s) }) {
                    Text("Löschen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Abbrechen") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServerCard(
    server: Server,
    index: Int,
    active: Boolean,
    now: Long,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val t = AppColors.current
    val colors = t.cardColors
    val c1 = colors[index % colors.size]
    val c2 = colors[(index + 1) % colors.size]
    var menu by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(t.bgElev)
            .background(Brush.horizontalGradient(listOf(c1.copy(alpha = 0.16f), c2.copy(alpha = 0.03f))))
            .border(1.dp, if (active) t.success.copy(alpha = 0.7f) else c1.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = { menu = true }),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GradientBadge(listOf(c1, c2), size = 50) {
                Text(
                    server.name.trim().take(1).uppercase().ifEmpty { "?" },
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    server.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = t.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${server.username}@${server.address}",
                    style = MonoStyle.copy(fontSize = 12.5.sp, color = t.textMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (active) {
                        StatusDot(t.success)
                        Spacer(Modifier.width(6.dp))
                        Text("Verbunden", fontSize = 12.sp, color = t.success, fontWeight = FontWeight.SemiBold)
                    } else {
                        Text(relativeTime(server.lastUsed, now), fontSize = 12.sp, color = t.textFaint)
                    }
                }
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "Mehr", tint = t.textMuted)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Bearbeiten") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                        onClick = { menu = false; onEdit() },
                    )
                    DropdownMenuItem(
                        text = { Text("Löschen", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit, onCopied: () -> Unit) {
    val t = AppColors.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(Modifier.padding(top = 20.dp, bottom = 4.dp)) {
                Text("Willkommen!", style = MaterialTheme.typography.headlineLarge, color = t.text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Verbinde dich mit deinem Linux-Server im Heimnetz. In drei Schritten bist du startklar:",
                    color = t.textMuted,
                )
            }
        }
        item {
            Step(1, "SSH auf dem Server einschalten", "Öffne auf deinem Linux-Mint-Server ein Terminal und gib ein:") {
                CopyableCommand("sudo apt install openssh-server", onCopied)
            }
        }
        item {
            Step(2, "Adresse herausfinden", "Gib auf dem Server diesen Befehl ein – oder lass die App im WLAN suchen:") {
                CopyableCommand("hostname -I", onCopied)
            }
        }
        item {
            Step(3, "Server hier hinzufügen", "Adresse, Benutzername und Passwort eintragen – fertig.", null)
        }
        item {
            GradientButton(onClick = onAdd, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Ersten Server hinzufügen", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Step(num: Int, title: String, text: String, extra: (@Composable () -> Unit)?) {
    val t = AppColors.current
    val color = t.cardColors[(num - 1) % t.cardColors.size]
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(t.bgElev)
            .border(1.dp, t.border, RoundedCornerShape(18.dp))
            .padding(16.dp),
    ) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(color.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
        ) {
            Text("$num", color = color, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = t.text)
            Text(text, color = t.textMuted, fontSize = 14.sp)
            extra?.invoke()
        }
    }
}

@Composable
private fun UpdateBanner(
    state: UpdateState,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val t = AppColors.current
    val (title, detail) = when (state) {
        is UpdateState.Available -> "Neue Version ${state.release.version} verfügbar" to "Jetzt aktualisieren – deine Server bleiben erhalten."
        is UpdateState.Downloading -> "Update wird geladen …" to "Version ${state.release.version}"
        is UpdateState.Downloaded -> "Update bereit" to "Tippe auf „Installieren“."
        is UpdateState.Error -> if (state.release != null) "Update fehlgeschlagen" to state.message else return
        else -> return
    }
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(t.accent.copy(alpha = 0.22f), t.accent2.copy(alpha = 0.18f))))
            .border(1.dp, t.accent.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.SystemUpdate, contentDescription = null, tint = t.accentHover)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, color = t.text)
                Text(detail, fontSize = 13.sp, color = t.textMuted)
            }
        }
        if (state is UpdateState.Downloading) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)))
        } else {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Später", color = t.textMuted) }
                Spacer(Modifier.width(4.dp))
                GradientButton(
                    onClick = if (state is UpdateState.Downloaded) onInstall else onDownload,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.height(40.dp),
                ) {
                    Text(
                        when (state) {
                            is UpdateState.Downloaded -> "Installieren"
                            is UpdateState.Error -> "Erneut versuchen"
                            else -> "Aktualisieren"
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

