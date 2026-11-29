package de.irondrax.terminaler.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.irondrax.terminaler.mobile.ui.theme.AppColors
import de.irondrax.terminaler.mobile.ui.theme.MonoStyle
import de.irondrax.terminaler.mobile.ui.theme.accentGradient

/** Hauptknopf mit Farbverlauf. */
@Composable
fun GradientButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val t = AppColors.current
    Row(
        modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(accentGradient())
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides t.onAccent) {
            content()
        }
    }
}

/** Abgerundetes Symbol mit Farbverlauf (z. B. für Server-Karten). */
@Composable
fun GradientBadge(
    colors: List<Color>,
    modifier: Modifier = Modifier,
    size: Int = 48,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.3).dp))
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) { content() }
    }
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(color),
    )
}

/** Ein Befehl, den man durch Antippen kopieren kann. */
@Composable
fun CopyableCommand(command: String, onCopied: () -> Unit, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    val t = AppColors.current
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(t.bgElev2)
            .border(1.dp, t.border, RoundedCornerShape(12.dp))
            .clickable {
                clipboard.setText(AnnotatedString(command))
                onCopied()
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(command, style = MonoStyle.copy(fontSize = 13.sp, color = t.accentHover), modifier = Modifier.weight(1f, fill = false))
        Icon(Icons.Outlined.ContentCopy, contentDescription = "Kopieren", tint = t.textMuted, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = AppColors.current.textFaint) {
    Text(
        text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
        color = color,
    )
}

/** Zeitangabe wie "vor 5 Min." */
fun relativeTime(ts: Long?, now: Long = System.currentTimeMillis()): String {
    if (ts == null || ts <= 0) return "noch nie verbunden"
    val s = (now - ts) / 1000
    return when {
        s < 60 -> "gerade eben"
        s < 3600 -> "vor ${s / 60} Min."
        s < 86400 -> "vor ${s / 3600} Std."
        s < 2 * 86400 -> "gestern"
        s < 30 * 86400 -> "vor ${s / 86400} Tagen"
        else -> java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.GERMANY).format(java.util.Date(ts))
    }
}
