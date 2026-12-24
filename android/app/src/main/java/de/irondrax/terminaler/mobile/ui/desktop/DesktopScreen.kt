package de.irondrax.terminaler.mobile.ui.desktop

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.data.Settings
import de.irondrax.terminaler.mobile.session.SessionManager
import de.irondrax.terminaler.mobile.ui.components.GradientButton
import de.irondrax.terminaler.mobile.ui.terminal.KeyCodes
import de.irondrax.terminaler.mobile.ui.theme.AppColors
import de.irondrax.terminaler.mobile.ui.theme.MonoFont

const val INSTALL_DESKTOP = "sudo apt install -y tigervnc-standalone-server"

private const val SENTINEL = " "

interface DesktopActions {
    /** Zurück zum Terminal; der Desktop läuft auf dem Server weiter. */
    fun close()
    /** Zum Terminal wechseln und TigerVNC installieren. */
    fun install()
    fun setUnits(units: Int)
    fun helpSeen()
    fun message(text: String)
}

/** Sondertasten der Leiste unter dem Desktop: Beschriftung und X11-Name. */
private enum class DesktopKey(val label: String, val keysym: String, val description: String) {
    ESC("Esc", "Escape", "Escape"),
    TAB("Tab", "Tab", "Tabulator"),
    CTRL("Strg", "", "Strg – danach eine Taste drücken, z. B. C"),
    ALT("Alt", "", "Alt – danach eine Taste drücken"),
    LEFT("←", "Left", "Pfeil nach links"),
    UP("↑", "Up", "Pfeil nach oben"),
    DOWN("↓", "Down", "Pfeil nach unten"),
    RIGHT("→", "Right", "Pfeil nach rechts"),
    DELETE("Entf", "Delete", "Entfernen"),
    MENU("Menü", "Super_L", "Startmenü öffnen"),
    F5("F5", "F5", "F5"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopScreen(sessions: SessionManager, server: Server, settings: Settings, actions: DesktopActions) {
    val t = AppColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val imeVisible = WindowInsets.isImeVisible

    var view by remember { mutableStateOf<DesktopView>(DesktopView.Starting) }
    var number by remember { mutableIntStateOf(0) }
    var ctrl by remember { mutableStateOf(false) }
    var alt by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf(TextFieldValue(SENTINEL, TextRange(1))) }

    val controller = remember(number) {
        DesktopController(
            context, sessions, settings.desktopUnits,
            object : DesktopListener {
                override fun onView(next: DesktopView) {
                    view = next
                }

                override fun onClipboard(text: String) = clipboard.setText(AnnotatedString(text))

                override fun onGone() {
                    view = DesktopView.Starting
                    number++
                }
            },
        )
    }
    DisposableEffect(controller) { onDispose { controller.destroy() } }
    LifecycleStartEffect(controller) {
        controller.resume()
        onStopOrDispose { controller.pause() }
    }
    LaunchedEffect(settings.desktopUnits) { controller.setUnits(settings.desktopUnits) }
    val connected = view == DesktopView.Connected
    LaunchedEffect(connected) { if (connected && !settings.desktopHelpSeen) help = true }

    /** Strg/Alt gelten für genau eine Taste. */
    fun send(action: (Boolean, Boolean) -> Unit) {
        action(ctrl, alt)
        ctrl = false
        alt = false
    }

    BackHandler { actions.close() }

    Column(
        Modifier
            .fillMaxSize()
            .background(t.bgElev)
            // Berührungen nicht an das Terminal darunter weiterreichen
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .systemBarsPadding()
            .imePadding(),
    ) {
        // ---------- Kopfzeile ----------
        Row(
            Modifier.fillMaxWidth().height(if (landscape) 40.dp else 52.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = actions::close) {
                Icon(Icons.Outlined.Terminal, null, tint = t.accentHover, modifier = Modifier.size(20.dp))
                Text("  Terminal", color = t.accentHover)
            }
            Text(
                server.name,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                enabled = connected,
                onClick = {
                    if (imeVisible) {
                        keyboard?.hide()
                    } else {
                        focus.requestFocus()
                        keyboard?.show()
                    }
                },
            ) {
                Icon(Icons.Outlined.Keyboard, contentDescription = "Tastatur ein- oder ausblenden", tint = if (imeVisible) t.accentHover else t.text)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "Mehr") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Text vom Handy einfügen") },
                        leadingIcon = { Icon(Icons.Outlined.ContentPaste, null) },
                        enabled = connected,
                        onClick = {
                            menu = false
                            val text = clipboard.getText()?.text
                            if (text.isNullOrEmpty()) actions.message("Die Zwischenablage ist leer.") else controller.paste(text)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Darstellung größer") },
                        leadingIcon = { Icon(Icons.Outlined.ZoomIn, null) },
                        enabled = connected && settings.desktopUnits > Settings.MIN_DESKTOP_UNITS,
                        onClick = { menu = false; actions.setUnits(settings.desktopUnits - Settings.DESKTOP_UNITS_STEP) },
                    )
                    DropdownMenuItem(
                        text = { Text("Darstellung kleiner") },
                        leadingIcon = { Icon(Icons.Outlined.ZoomOut, null) },
                        enabled = connected && settings.desktopUnits < Settings.MAX_DESKTOP_UNITS,
                        onClick = { menu = false; actions.setUnits(settings.desktopUnits + Settings.DESKTOP_UNITS_STEP) },
                    )
                    DropdownMenuItem(
                        text = { Text("Bedienung anzeigen") },
                        leadingIcon = { Icon(Icons.Outlined.TouchApp, null) },
                        onClick = { menu = false; help = true },
                    )
                }
            }
        }

        // ---------- Desktop ----------
        Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
            key(controller) { AndroidView(factory = { controller.webView }, modifier = Modifier.fillMaxSize()) }
            // Unsichtbares Eingabefeld: nimmt die Tastatur entgegen, jede Taste geht sofort an den Desktop.
            BasicTextField(
                value = input,
                onValueChange = { v ->
                    val keys = KeyCodes.diff(SENTINEL, v.text)
                    if (keys.isNotEmpty()) send { c, a -> controller.type(keys, c, a) }
                    input = TextFieldValue(SENTINEL, TextRange(1))
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send { c, a -> controller.type(KeyCodes.ENTER, c, a) } }),
                modifier = Modifier.size(1.dp).alpha(0f).focusRequester(focus).semantics { contentDescription = "Tastatureingabe für den Desktop" },
            )
            DesktopOverlay(view, controller::open, actions)
        }

        // ---------- Sondertasten ----------
        if (!landscape || imeVisible) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DesktopKey.entries.forEach { k ->
                    val on = (k == DesktopKey.CTRL && ctrl) || (k == DesktopKey.ALT && alt)
                    Box(
                        Modifier
                            .defaultMinSize(minWidth = 44.dp)
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (on) t.accent else t.bgElev2)
                            .border(1.dp, if (on) t.accent else t.border, RoundedCornerShape(10.dp))
                            .clickable(enabled = connected) {
                                when (k) {
                                    DesktopKey.CTRL -> ctrl = !ctrl
                                    DesktopKey.ALT -> alt = !alt
                                    else -> send { c, a -> controller.key(k.keysym, c, a) }
                                }
                            }
                            .semantics { contentDescription = k.description }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(k.label, color = if (on) t.onAccent else t.text, fontFamily = MonoFont, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                    }
                }
            }
        }
    }

    if (help) {
        DesktopHelp {
            help = false
            actions.helpSeen()
        }
    }
}

@Composable
private fun DesktopOverlay(view: DesktopView, onOpen: () -> Unit, actions: DesktopActions) {
    val t = AppColors.current
    class Info(val title: String, val text: String, val button: String? = null, val onClick: () -> Unit = {})
    val info = when (view) {
        DesktopView.Connected -> return
        DesktopView.Starting -> Info("Desktop wird geöffnet …", "Beim ersten Mal kann das einige Sekunden dauern.")
        DesktopView.MissingVnc -> Info(
            "Einmalige Einrichtung nötig",
            "Auf dem Server fehlt das Programm TigerVNC, das den Desktop überträgt. Tippe auf „Installieren“, bestätige im " +
                "Terminal mit deinem Passwort oder Fingerabdruck und warte, bis die Installation fertig ist. Öffne danach den Desktop noch einmal.",
            "Installieren", actions::install,
        )
        DesktopView.MissingDesktop -> Info(
            "Keine grafische Oberfläche gefunden", "Auf dem Server ist weder Cinnamon noch MATE oder Xfce installiert.",
        )
        DesktopView.Closed -> Info(
            "Desktop wurde geschlossen", "Du hast dich im Desktop abgemeldet, oder er wurde auf dem Server beendet.", "Neu öffnen", onOpen,
        )
        is DesktopView.Failed -> Info(
            "Desktop konnte nicht geöffnet werden", view.detail.ifBlank { "Unbekannter Fehler." }, "Erneut versuchen", onOpen,
        )
    }
    Box(Modifier.fillMaxSize().background(t.bg).padding(20.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(t.bgElev)
                .border(1.dp, t.border, RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (view == DesktopView.Starting) CircularProgressIndicator(color = t.accent, strokeWidth = 3.dp, modifier = Modifier.size(42.dp))
            Text(info.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(info.text, color = t.textMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
            info.button?.let {
                GradientButton(onClick = info.onClick, modifier = Modifier.fillMaxWidth()) { Text(it, fontWeight = FontWeight.SemiBold) }
            }
            TextButton(onClick = actions::close) { Text("Zum Terminal") }
        }
    }
}

@Composable
private fun DesktopHelp(onDismiss: () -> Unit) {
    val t = AppColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("So bedienst du den Desktop") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Tippen" to "Klicken, zweimal für Doppelklick",
                    "Halten" to "Rechtsklick",
                    "Halten und ziehen" to "Fenster verschieben, Text markieren",
                    "Mit einem Finger wischen" to "Scrollen",
                    "Mit zwei Fingern ziehen" to "Vergrößern und Ausschnitt verschieben",
                    "Tastatur-Symbol oben" to "Text eingeben",
                ).forEach { (gesture, effect) ->
                    Column {
                        Text(gesture, fontWeight = FontWeight.SemiBold, color = t.text)
                        Text(effect, fontSize = 14.sp, color = t.textMuted)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Verstanden") } },
    )
}
