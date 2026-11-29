package de.irondrax.terminaler.mobile.ui.theme

import androidx.compose.ui.graphics.Color

// Farbdesigns – dieselben Werte wie in der Desktop-Version (src/renderer/themes.js).
// Ein Test im Desktop-Projekt (test/android-themes.test.js) prüft, dass beide Dateien übereinstimmen.

/** Wandelt "#rrggbb" oder "#rrggbbaa" (CSS-Reihenfolge) in eine Compose-Farbe um. */
fun hex(value: String): Color {
    val h = value.removePrefix("#")
    val r = h.substring(0, 2).toInt(16)
    val g = h.substring(2, 4).toInt(16)
    val b = h.substring(4, 6).toInt(16)
    val a = if (h.length >= 8) h.substring(6, 8).toInt(16) else 255
    return Color(r, g, b, a)
}

/** Die wichtigsten Terminal-Farben (für Vorschauen in den Einstellungen). */
data class TermColors(
    val background: Color,
    val foreground: Color,
    val cursor: Color,
    val red: Color,
    val green: Color,
    val yellow: Color,
    val blue: Color,
    val magenta: Color,
    val cyan: Color,
)

data class AppThemeSpec(
    val id: String,
    val name: String,
    val dark: Boolean,
    val bg: Color,
    val bgElev: Color,
    val bgElev2: Color,
    val bgHover: Color,
    val border: Color,
    val borderStrong: Color,
    val text: Color,
    val textMuted: Color,
    val textFaint: Color,
    val accent: Color,
    val accentHover: Color,
    val accentSoft: Color,
    val accent2: Color,
    val accent3: Color,
    val onAccent: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val dangerSoft: Color,
    val glow1: Color,
    val glow2: Color,
    val c1: Color,
    val c2: Color,
    val c3: Color,
    val c4: Color,
    val c5: Color,
    val terminal: TermColors,
    /** Farbiger Schimmer im Hintergrund (bei AMOLED aus: reines Schwarz). */
    val glow: Boolean = true,
) {
    /** Kartenfarben für die Serverliste. */
    val cardColors: List<Color> get() = listOf(c1, c2, c3, c4, c5)
}

data class TerminalThemeSpec(val id: String, val name: String, val colors: TermColors?)

object Themes {
    val app: List<AppThemeSpec> = listOf(
        AppThemeSpec(
            id = "nachtblau",
            name = "Nachtblau",
            dark = true,
            bg = hex("#0d1020"), bgElev = hex("#151a30"), bgElev2 = hex("#1c2240"), bgHover = hex("#252c4f"),
            border = hex("#262d4d"), borderStrong = hex("#363f69"),
            text = hex("#e8ebfa"), textMuted = hex("#9aa2c4"), textFaint = hex("#6f779c"),
            accent = hex("#6c8cff"), accentHover = hex("#93abff"), accentSoft = hex("#6c8cff26"),
            accent2 = hex("#b36bff"), accent3 = hex("#ffb86b"), onAccent = hex("#ffffff"),
            success = hex("#4fd6a0"), warning = hex("#ffc46b"), danger = hex("#ff6b8b"), dangerSoft = hex("#ff6b8b1f"),
            glow1 = hex("#6c8cff"), glow2 = hex("#b36bff"),
            c1 = hex("#6c8cff"), c2 = hex("#b36bff"), c3 = hex("#ff7eb6"), c4 = hex("#4fd6c4"), c5 = hex("#ffb86b"),
            terminal = TermColors(
                background = hex("#0a0c19"), foreground = hex("#dfe3f7"), cursor = hex("#93abff"),
                red = hex("#ff6b8b"), green = hex("#5fe0a8"), yellow = hex("#ffcf7a"),
                blue = hex("#7c98ff"), magenta = hex("#c88bff"), cyan = hex("#5ed8e8"),
            ),
        ),
        AppThemeSpec(
            id = "polarlicht",
            name = "Polarlicht",
            dark = true,
            bg = hex("#08151a"), bgElev = hex("#0f1f26"), bgElev2 = hex("#142a32"), bgHover = hex("#1a353e"),
            border = hex("#1b333c"), borderStrong = hex("#284852"),
            text = hex("#e3f5f3"), textMuted = hex("#91b5b2"), textFaint = hex("#628583"),
            accent = hex("#34d6b0"), accentHover = hex("#62e4c5"), accentSoft = hex("#34d6b026"),
            accent2 = hex("#7b6cff"), accent3 = hex("#c6f26b"), onAccent = hex("#04221b"),
            success = hex("#34d6b0"), warning = hex("#f2cc6b"), danger = hex("#ff7088"), dangerSoft = hex("#ff70881f"),
            glow1 = hex("#34d6b0"), glow2 = hex("#7b6cff"),
            c1 = hex("#34d6b0"), c2 = hex("#7b6cff"), c3 = hex("#4fb6ff"), c4 = hex("#4cb86a"), c5 = hex("#ff8fb1"),
            terminal = TermColors(
                background = hex("#061015"), foreground = hex("#d9f1ee"), cursor = hex("#62e4c5"),
                red = hex("#ff7088"), green = hex("#4ee6b4"), yellow = hex("#e8e27a"),
                blue = hex("#5fb8ff"), magenta = hex("#a990ff"), cyan = hex("#4fe0e0"),
            ),
        ),
        AppThemeSpec(
            id = "amoled",
            name = "Schwarz (AMOLED)",
            dark = true,
            bg = hex("#000000"), bgElev = hex("#0a0a0c"), bgElev2 = hex("#121216"), bgHover = hex("#1a1a20"),
            border = hex("#1c1c23"), borderStrong = hex("#2b2b35"),
            text = hex("#f2f2f5"), textMuted = hex("#a3a3ae"), textFaint = hex("#70707c"),
            accent = hex("#7c8cff"), accentHover = hex("#a0acff"), accentSoft = hex("#7c8cff24"),
            accent2 = hex("#ff5fa2"), accent3 = hex("#ffc861"), onAccent = hex("#ffffff"),
            success = hex("#3ddc84"), warning = hex("#ffc861"), danger = hex("#ff4d6d"), dangerSoft = hex("#ff4d6d1f"),
            glow1 = hex("#7c8cff"), glow2 = hex("#ff5fa2"),
            c1 = hex("#7c8cff"), c2 = hex("#ff5fa2"), c3 = hex("#2ee6d6"), c4 = hex("#ff9f43"), c5 = hex("#b36bff"),
            terminal = TermColors(
                background = hex("#000000"), foreground = hex("#e8e8e8"), cursor = hex("#ffffff"),
                red = hex("#ff4d6d"), green = hex("#3ddc84"), yellow = hex("#ffd23f"),
                blue = hex("#4d9bff"), magenta = hex("#d66bff"), cyan = hex("#2ee6d6"),
            ),
            glow = false,
        ),
        AppThemeSpec(
            id = "tag",
            name = "Tag (hell)",
            dark = false,
            bg = hex("#f5f3fb"), bgElev = hex("#ffffff"), bgElev2 = hex("#f0edf8"), bgHover = hex("#e8e4f4"),
            border = hex("#e2ddef"), borderStrong = hex("#cdc6e0"),
            text = hex("#1d1b2e"), textMuted = hex("#5b5873"), textFaint = hex("#77748f"),
            accent = hex("#5b5bf0"), accentHover = hex("#4343d6"), accentSoft = hex("#5b5bf01c"),
            accent2 = hex("#e0569b"), accent3 = hex("#e8851c"), onAccent = hex("#ffffff"),
            success = hex("#1d9b62"), warning = hex("#b7770c"), danger = hex("#d93454"), dangerSoft = hex("#d9345417"),
            glow1 = hex("#7b7bff"), glow2 = hex("#ff7eb6"),
            c1 = hex("#5b5bf0"), c2 = hex("#e0569b"), c3 = hex("#e8851c"), c4 = hex("#13a3a3"), c5 = hex("#8b5cf6"),
            terminal = TermColors(
                background = hex("#fcfbff"), foreground = hex("#24223a"), cursor = hex("#5b5bf0"),
                red = hex("#c8304f"), green = hex("#1f7a3c"), yellow = hex("#8f6400"),
                blue = hex("#3a4fd6"), magenta = hex("#a2389b"), cyan = hex("#0f7f8f"),
            ),
        ),
    )

    /** "auto" übernimmt die Terminal-Farben des gewählten App-Designs. */
    val terminal: List<TerminalThemeSpec> = listOf(
        TerminalThemeSpec(id = "auto", name = "Passend zum Design", colors = null),
        TerminalThemeSpec(
            id = "amoled",
            name = "AMOLED",
            colors = TermColors(
                background = hex("#000000"), foreground = hex("#e8e8e8"), cursor = hex("#ffffff"),
                red = hex("#ff4d6d"), green = hex("#3ddc84"), yellow = hex("#ffd23f"),
                blue = hex("#4d9bff"), magenta = hex("#d66bff"), cyan = hex("#2ee6d6"),
            ),
        ),
        TerminalThemeSpec(
            id = "klassisch",
            name = "Klassisch",
            colors = TermColors(
                background = hex("#0c0c0c"), foreground = hex("#cccccc"), cursor = hex("#ffffff"),
                red = hex("#c50f1f"), green = hex("#13a10e"), yellow = hex("#c19c00"),
                blue = hex("#0037da"), magenta = hex("#881798"), cyan = hex("#3a96dd"),
            ),
        ),
        TerminalThemeSpec(
            id = "neon",
            name = "Neon",
            colors = TermColors(
                background = hex("#0b0014"), foreground = hex("#f4f0ff"), cursor = hex("#ff2bd6"),
                red = hex("#ff2e63"), green = hex("#00ff9c"), yellow = hex("#ffe600"),
                blue = hex("#00b3ff"), magenta = hex("#ff2bd6"), cyan = hex("#00fff0"),
            ),
        ),
        TerminalThemeSpec(
            id = "retro",
            name = "Retro-Grün",
            colors = TermColors(
                background = hex("#07110a"), foreground = hex("#3cff7a"), cursor = hex("#3cff7a"),
                red = hex("#9cff6a"), green = hex("#3cff7a"), yellow = hex("#c8ff6a"),
                blue = hex("#2fd48a"), magenta = hex("#6affb0"), cyan = hex("#5cffc8"),
            ),
        ),
    )

    fun appTheme(id: String): AppThemeSpec = app.firstOrNull { it.id == id } ?: app[0]

    fun terminalTheme(id: String): TerminalThemeSpec = terminal.firstOrNull { it.id == id } ?: terminal[0]

    /** Die tatsächlich verwendeten Terminal-Farben für eine Kombination aus App-Design und Terminal-Auswahl. */
    fun resolveTerminal(appId: String, termId: String): TermColors =
        terminalTheme(termId).colors ?: appTheme(appId).terminal
}
