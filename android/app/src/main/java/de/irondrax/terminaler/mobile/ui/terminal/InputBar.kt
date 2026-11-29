package de.irondrax.terminaler.mobile.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardReturn
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.irondrax.terminaler.mobile.data.HistoryEntry
import de.irondrax.terminaler.mobile.ui.theme.AppColors
import de.irondrax.terminaler.mobile.ui.theme.MonoFont
import de.irondrax.terminaler.mobile.ui.theme.MonoStyle
import de.irondrax.terminaler.mobile.ui.theme.accentGradient

enum class InputMode { COMMAND, PASSWORD, DIRECT }

/** Tasten der Tastenleiste. */
enum class BarKey(val label: String, val description: String) {
    ESC("Esc", "Escape"),
    TAB("Tab", "Tabulator – vervollständigt Namen"),
    CTRL("Strg", "Strg – danach eine Taste drücken, z. B. X"),
    STOP("Stopp", "Laufenden Befehl abbrechen (Strg+C)"),
    UP("↑", "Pfeil nach oben"),
    DOWN("↓", "Pfeil nach unten"),
    LEFT("←", "Pfeil nach links"),
    RIGHT("→", "Pfeil nach rechts"),
    SLASH("/", "Schrägstrich"),
    DASH("-", "Minus"),
    PIPE("|", "Senkrechter Strich"),
    TILDE("~", "Tilde (Home-Ordner)"),
}

@Composable
fun KeyBar(ctrlArmed: Boolean, onKey: (BarKey) -> Unit) {
    val t = AppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BarKey.entries.forEach { key ->
            val active = key == BarKey.CTRL && ctrlArmed
            val stop = key == BarKey.STOP
            val bg = when {
                active -> t.accent
                stop -> t.dangerSoft
                else -> t.bgElev2
            }
            val fg = when {
                active -> t.onAccent
                stop -> t.danger
                else -> t.text
            }
            Box(
                Modifier
                    .defaultMinSize(minWidth = 44.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bg)
                    .border(1.dp, if (active) t.accent else t.border, RoundedCornerShape(10.dp))
                    .clickable { onKey(key) }
                    .semantics { contentDescription = key.description }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    key.label,
                    color = fg,
                    fontFamily = MonoFont,
                    fontWeight = if (key.label.length > 1) FontWeight.Medium else FontWeight.Bold,
                    fontSize = if (key.label.length > 1) 13.sp else 16.sp,
                )
            }
        }
    }
}

@Composable
fun SuggestionRow(items: List<HistoryEntry>, onPick: (String) -> Unit) {
    if (items.isEmpty()) return
    val t = AppColors.current
    LazyRow(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(items, key = { it.cmd }) { h ->
            Row(
                Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (h.pinned) t.accent3.copy(alpha = 0.14f) else t.accentSoft)
                    .clickable { onPick(h.cmd) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (h.pinned) {
                    Icon(Icons.Outlined.Star, null, tint = t.accent3, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    h.cmd,
                    style = MonoStyle.copy(fontSize = 12.5.sp, color = t.text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 220.dp),
                )
            }
        }
    }
}

/** Bei einer Passwortabfrage: gespeichertes Passwort nach Fingerabdruck einfügen. */
@Composable
fun PasswordAssist(onClick: () -> Unit) {
    val t = AppColors.current
    Row(
        Modifier
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(t.warning.copy(alpha = 0.14f))
            .border(1.dp, t.warning.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Outlined.Fingerprint, contentDescription = null, tint = t.warning, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            "Passwort per Fingerabdruck einfügen",
            color = t.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Die Befehlszeile unten auf dem Bildschirm. */
@Composable
fun CommandBar(
    mode: InputMode,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSend: () -> Unit,
    onToggleDirect: () -> Unit,
    focusRequester: FocusRequester,
    enabled: Boolean,
) {
    val t = AppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Umschalter: Befehlszeile <-> Direkteingabe (jede Taste geht sofort an den Server)
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (mode == InputMode.DIRECT) t.accent else t.bgElev2)
                .clickable(onClick = onToggleDirect),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Keyboard,
                contentDescription = if (mode == InputMode.DIRECT) "Direkteingabe ausschalten" else "Direkteingabe einschalten",
                tint = if (mode == InputMode.DIRECT) t.onAccent else t.textMuted,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(8.dp))

        val placeholder = when (mode) {
            InputMode.COMMAND -> "Befehl eingeben …"
            InputMode.PASSWORD -> "Passwort – wird nicht gespeichert"
            InputMode.DIRECT -> "Direkteingabe: Tasten gehen sofort an den Server"
        }
        val border = when (mode) {
            InputMode.PASSWORD -> t.warning
            InputMode.DIRECT -> t.accent
            else -> t.border
        }
        Row(
            Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(t.bgElev)
                .border(1.5.dp, border.copy(alpha = if (mode == InputMode.COMMAND) 1f else 0.8f), RoundedCornerShape(24.dp))
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (mode == InputMode.PASSWORD) {
                Icon(Icons.Outlined.Lock, null, tint = t.warning, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                val showPlaceholder = if (mode == InputMode.DIRECT) true else value.text.isEmpty()
                if (showPlaceholder) {
                    Text(
                        placeholder,
                        color = t.textFaint,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = true,
                    textStyle = MonoStyle.copy(
                        fontSize = 15.sp,
                        // In der Direkteingabe ist das Feld nur Empfänger der Tastatur und bleibt leer.
                        color = if (mode == InputMode.DIRECT) Color.Transparent else t.text,
                    ),
                    cursorBrush = if (mode == InputMode.DIRECT) SolidColor(Color.Transparent) else SolidColor(t.accent),
                    visualTransformation = if (mode == InputMode.PASSWORD) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (mode == InputMode.COMMAND) KeyboardType.Ascii else KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(onSend = { onSend() }, onDone = { onSend() }, onGo = { onSend() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
            // Senden-Knopf (bei leerem Feld: nur Enter)
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accentGradient())
                    .clickable(enabled = enabled, onClick = onSend),
                contentAlignment = Alignment.Center,
            ) {
                val empty = mode == InputMode.DIRECT || value.text.isEmpty()
                Icon(
                    if (empty) Icons.AutoMirrored.Outlined.KeyboardReturn else Icons.AutoMirrored.Outlined.Send,
                    contentDescription = if (empty) "Enter" else "Senden",
                    tint = t.onAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
