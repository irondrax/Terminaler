package de.irondrax.terminaler.mobile.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.irondrax.terminaler.mobile.data.HistoryEntry
import de.irondrax.terminaler.mobile.ui.components.SectionLabel
import de.irondrax.terminaler.mobile.ui.components.relativeTime
import de.irondrax.terminaler.mobile.ui.theme.AppColors
import de.irondrax.terminaler.mobile.ui.theme.MonoStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistorySheet(
    history: List<HistoryEntry>,
    onDismiss: () -> Unit,
    onInsert: (String) -> Unit,
    onRun: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    val t = AppColors.current
    var query by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val filtered = history.filter { query.isBlank() || it.cmd.contains(query.trim(), ignoreCase = true) }
    val pinned = filtered.filter { it.pinned }
    val recent = filtered.filter { !it.pinned }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = t.bgElev,
    ) {
        Column(Modifier.fillMaxHeight(0.92f)) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Verlauf", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = t.text)
                Spacer(Modifier.width(10.dp))
                Text(
                    "${history.size}",
                    color = t.accentHover,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(t.accentSoft)
                        .padding(horizontal = 9.dp, vertical = 2.dp),
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, contentDescription = "Schließen", tint = t.textMuted) }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Befehle durchsuchen") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = t.bgElev2,
                    focusedContainerColor = t.bgElev2,
                    unfocusedBorderColor = t.border,
                ),
            )
            if (filtered.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.History, null, tint = t.textFaint, modifier = Modifier.size(40.dp))
                    Text(
                        if (history.isEmpty()) "Noch keine Befehle.\nAlles, was du eingibst, erscheint hier." else "Nichts gefunden.",
                        color = t.textMuted,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                if (pinned.isNotEmpty()) {
                    item { SectionLabel("★ Favoriten", Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp), color = t.accent3) }
                    items(pinned, key = { "p:" + it.cmd }) { h ->
                        HistoryRow(h, onInsert, onRun, onTogglePin, onRemove)
                    }
                }
                if (recent.isNotEmpty()) {
                    item { SectionLabel("Zuletzt verwendet", Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp)) }
                    items(recent, key = { "r:" + it.cmd }) { h ->
                        HistoryRow(h, onInsert, onRun, onTogglePin, onRemove)
                    }
                }
                if (filtered.isNotEmpty()) {
                    item {
                        Text(
                            "Antippen = in die Befehlszeile übernehmen · ▶ = sofort ausführen · ★ = Favorit",
                            color = t.textFaint,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    h: HistoryEntry,
    onInsert: (String) -> Unit,
    onRun: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    val t = AppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onInsert(h.cmd) }
            .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(h.cmd, style = MonoStyle.copy(fontSize = 14.sp, color = t.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                relativeTime(h.ts) + if (h.count > 1) " · ${h.count}×" else "",
                fontSize = 12.sp,
                color = t.textFaint,
            )
        }
        IconButton(onClick = { onTogglePin(h.cmd) }) {
            Icon(
                if (h.pinned) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                contentDescription = if (h.pinned) "Favorit entfernen" else "Als Favorit merken",
                tint = if (h.pinned) t.accent3 else t.textFaint,
            )
        }
        IconButton(onClick = { onRemove(h.cmd) }) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Aus dem Verlauf löschen", tint = t.textFaint)
        }
        FilledTonalIconButton(
            onClick = { onRun(h.cmd) },
            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = t.accentSoft, contentColor = t.accentHover),
        ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = "Ausführen")
        }
    }
}
