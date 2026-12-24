package de.irondrax.terminaler.mobile.ui.desktop

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.data.Settings
import de.irondrax.terminaler.mobile.session.SessionManager
import de.irondrax.terminaler.mobile.ui.components.GradientButton
import de.irondrax.terminaler.mobile.ui.terminal.KeyCodes
import de.irondrax.terminaler.mobile.ui.theme.AppColors
import de.irondrax.terminaler.mobile.ui.theme.MonoFont
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

const val INSTALL_DESKTOP = "sudo apt install -y tigervnc-standalone-server"

private const val SENTINEL = " "

interface DesktopActions {
    /** Zurück zum Terminal; der Desktop läuft auf dem Server weiter. */
    fun close()
    /** Zum Terminal wechseln und TigerVNC installieren. */
    fun install()
    fun setUnits(units: Int)
    /** Neue Lage des schwebenden Knopfes, jeweils 0..1 der freien Fläche. */
    fun moveButton(x: Float, y: Float)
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
    val density = LocalDensity.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    FullscreenLandscape()
    // Erst öffnen, wenn das Handy gedreht ist: Der Desktop startet dann gleich in der richtigen Größe.
    // Lässt sich nicht drehen (z. B. geteilter Bildschirm), geht es nach kurzer Zeit trotzdem los.
    var turned by remember { mutableStateOf(landscape) }
    LaunchedEffect(landscape) {
        if (!landscape) delay(1500)
        turned = true
    }
    if (!turned) {
        Box(Modifier.fillMaxSize().background(Color.Black))
        BackHandler { actions.close() }
        return
    }
    val imeVisible = WindowInsets.isImeVisible

    val screen = LocalView.current
    val edge = remember(landscape) {
        val inset = ScreenCorners.inset(ScreenCorners.radius(screen), screen.rootView.width, screen.rootView.height)
        with(density) { PaddingValues(horizontal = inset.horizontal.toDp(), vertical = inset.vertical.toDp()) }
    }

    var view by remember { mutableStateOf<DesktopView>(DesktopView.Starting) }
    var number by remember { mutableIntStateOf(0) }
    var ctrl by remember { mutableStateOf(false) }
    var alt by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    var drag by rememberSaveable { mutableStateOf(false) }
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
    LaunchedEffect(controller, connected, drag) { if (connected) controller.setDrag(drag) }
    LaunchedEffect(connected) { if (connected && !settings.desktopHelpSeen) help = true }

    /** Strg/Alt gelten für genau eine Taste. */
    fun send(action: (Boolean, Boolean) -> Unit) {
        action(ctrl, alt)
        ctrl = false
        alt = false
    }

    BackHandler { if (menu) menu = false else actions.close() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Berührungen nicht an das Terminal darunter weiterreichen
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .imePadding(),
    ) {
        // ---------- Desktop ----------
        Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
            // Abstand zu den Rundungen nur für das Bild; Knopf und Menü dürfen den ganzen Bildschirm nutzen.
            key(controller) { AndroidView(factory = { controller.webView }, modifier = Modifier.fillMaxSize().padding(edge)) }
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
            if (connected && !menu) {
                FloatingButton(settings.desktopButtonX, settings.desktopButtonY, drag, actions::moveButton) { menu = true }
            }
            if (menu) {
                DesktopMenu(
                    onDismiss = { menu = false },
                    items = listOf(
                        MenuItem("Terminal", Icons.Outlined.Terminal) { actions.close() },
                        MenuItem("Ziehen", Icons.Outlined.OpenWith, active = drag) {
                            drag = !drag
                            actions.message(if (drag) "Wischen verschiebt jetzt Fenster und Dateien" else "Wischen scrollt wieder")
                        },
                        MenuItem("Tastatur", Icons.Outlined.Keyboard) {
                            if (imeVisible) {
                                keyboard?.hide()
                            } else {
                                focus.requestFocus()
                                keyboard?.show()
                            }
                        },
                        MenuItem("Einfügen", Icons.Outlined.ContentPaste) {
                            val text = clipboard.getText()?.text
                            if (text.isNullOrEmpty()) actions.message("Die Zwischenablage ist leer.") else controller.paste(text)
                        },
                        MenuItem("Größer", Icons.Outlined.ZoomIn, settings.desktopUnits > Settings.MIN_DESKTOP_UNITS) {
                            actions.setUnits(settings.desktopUnits - Settings.DESKTOP_UNITS_STEP)
                        },
                        MenuItem("Kleiner", Icons.Outlined.ZoomOut, settings.desktopUnits < Settings.MAX_DESKTOP_UNITS) {
                            actions.setUnits(settings.desktopUnits + Settings.DESKTOP_UNITS_STEP)
                        },
                        MenuItem("Hilfe", Icons.Outlined.TouchApp) { help = true },
                    ),
                )
            }
        }

        // ---------- Sondertasten (nur mit Tastatur, sonst gehört der Platz dem Desktop) ----------
        if (imeVisible && connected) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(t.bgElev)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DesktopKey.entries.forEach { k ->
                    val on = (k == DesktopKey.CTRL && ctrl) || (k == DesktopKey.ALT && alt)
                    Box(
                        Modifier
                            .defaultMinSize(minWidth = 44.dp)
                            .height(34.dp)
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

/** Solange der Desktop zu sehen ist: Querformat und ganzer Bildschirm, ohne Status- und Navigationsleiste. */
@SuppressLint("WrongConstant") // beim Verlassen werden die vorher gelesenen Werte zurückgesetzt
@Composable
private fun FullscreenLandscape() {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(activity) {
        val window = activity.window
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val orientation = activity.requestedOrientation
        val cutout = if (Build.VERSION.SDK_INT >= 28) window.attributes.layoutInDisplayCutoutMode else 0
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        if (Build.VERSION.SDK_INT >= 28) {
            // Auch den Streifen neben der Kamera nutzen
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        onDispose {
            activity.requestedOrientation = orientation
            bars.show(WindowInsetsCompat.Type.systemBars())
            if (Build.VERSION.SDK_INT >= 28) {
                window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = cutout }
            }
        }
    }
}

private fun Context.findActivity(): Activity? = generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

private val BUTTON_SIZE = 40.dp

/** Kleiner, halb durchsichtiger Knopf über dem Desktop; lässt sich an eine freie Stelle ziehen. Farbig, solange „Ziehen“ an ist. */
@Composable
private fun FloatingButton(x: Float, y: Float, dragging: Boolean, onMove: (Float, Float) -> Unit, onClick: () -> Unit) {
    val t = AppColors.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val roomX = with(density) { (maxWidth - BUTTON_SIZE).toPx() }.coerceAtLeast(1f)
        val roomY = with(density) { (maxHeight - BUTTON_SIZE).toPx() }.coerceAtLeast(1f)
        var px by remember(x, roomX) { mutableFloatStateOf(x.coerceIn(0f, 1f) * roomX) }
        var py by remember(y, roomY) { mutableFloatStateOf(y.coerceIn(0f, 1f) * roomY) }
        Box(
            Modifier
                .offset { IntOffset(px.roundToInt(), py.roundToInt()) }
                .size(BUTTON_SIZE)
                // Am Bildschirmrand hätte sonst die Zurück-Geste von Android Vorrang, und er ließe sich nicht ziehen.
                .systemGestureExclusion()
                .alpha(if (dragging) 0.8f else 0.55f)
                .clip(CircleShape)
                .background(if (dragging) t.accent else t.bgElev)
                .border(1.dp, t.textMuted, CircleShape)
                .pointerInput(roomX, roomY, x, y) {
                    val save = { onMove(px / roomX, py / roomY) }
                    detectDragGestures(onDragEnd = save, onDragCancel = save) { change, drag ->
                        change.consume()
                        px = (px + drag.x).coerceIn(0f, roomX)
                        py = (py + drag.y).coerceIn(0f, roomY)
                    }
                }
                .clickable(onClick = onClick)
                .semantics { contentDescription = "Menü des Desktops" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (dragging) Icons.Outlined.OpenWith else Icons.Outlined.MoreHoriz, null, tint = if (dragging) Color.White else t.text, modifier = Modifier.size(24.dp))
        }
    }
}

private class MenuItem(val label: String, val icon: ImageVector, val enabled: Boolean = true, val active: Boolean = false, val onClick: () -> Unit)

/** Menü des schwebenden Knopfes. Kein Popup-Fenster: Das würde die ausgeblendeten Leisten zurückholen. */
@Composable
private fun DesktopMenu(items: List<MenuItem>, onDismiss: () -> Unit) {
    val t = AppColors.current
    Box(
        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(t.bgElev)
                .border(1.dp, t.borderStrong, RoundedCornerShape(24.dp))
                .horizontalScroll(rememberScrollState())
                .padding(6.dp),
        ) {
            items.forEach { item ->
                Column(
                    Modifier
                        .size(width = 78.dp, height = 66.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .alpha(if (item.enabled) 1f else 0.4f)
                        .background(if (item.active) t.accent else Color.Transparent)
                        .semantics { selected = item.active }
                        .clickable(enabled = item.enabled) {
                            onDismiss()
                            item.onClick()
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(item.icon, null, tint = if (item.active) Color.White else t.accentHover, modifier = Modifier.size(24.dp))
                    Text(item.label, fontSize = 12.sp, color = if (item.active) Color.White else t.text, maxLines = 1)
                }
            }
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
                    "Halten und ziehen" to "Fenster und Dateien verschieben, Text markieren. Ziehe los, sobald der Ring um deinen Finger erscheint.",
                    "Mit einem Finger wischen" to "Scrollen",
                    "Mit zwei Fingern ziehen" to "Vergrößern und Ausschnitt verschieben",
                    "Runder Knopf → Ziehen" to "Wischen verschiebt sofort, ohne Halten. Noch einmal tippen: Wischen scrollt wieder.",
                    "Runder Knopf" to "Tastatur, Einfügen, Größe und zurück zum Terminal. Halte ihn und ziehe ihn dorthin, wo er nicht stört.",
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
