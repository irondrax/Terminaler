package de.irondrax.terminaler.mobile.ui.terminal

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.PowerOff
import androidx.compose.material.icons.outlined.TextDecrease
import androidx.compose.material.icons.outlined.TextIncrease
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.text.KeyboardOptions
import de.irondrax.terminaler.mobile.data.HistoryEntry
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.data.Settings
import de.irondrax.terminaler.mobile.session.HostKeyPrompt
import de.irondrax.terminaler.mobile.session.SessionManager
import de.irondrax.terminaler.mobile.session.SessionState
import de.irondrax.terminaler.mobile.session.server
import de.irondrax.terminaler.mobile.ssh.FriendlyError
import de.irondrax.terminaler.mobile.ui.components.CopyableCommand
import de.irondrax.terminaler.mobile.ui.components.GradientButton
import de.irondrax.terminaler.mobile.ui.components.StatusDot
import de.irondrax.terminaler.mobile.ui.desktop.DesktopActions
import de.irondrax.terminaler.mobile.ui.desktop.DesktopScreen
import de.irondrax.terminaler.mobile.ui.desktop.INSTALL_DESKTOP
import de.irondrax.terminaler.mobile.ui.theme.AppColors
import de.irondrax.terminaler.mobile.ui.theme.MonoStyle
import de.irondrax.terminaler.mobile.widget.LaunchRequest

/** Aktionen, die der Terminal-Bildschirm auslösen kann. */
interface SessionActions {
    fun reconnect(server: Server, password: String? = null, remember: Boolean = false)
    fun leave()
    fun editServer(server: Server)
    fun recordCommand(cmd: String)
    fun togglePin(cmd: String)
    fun removeHistory(cmd: String)
    fun setFontSize(size: Int)
    fun setKeyBar(visible: Boolean)
    fun message(text: String)
    /** Gespeichertes (entschlüsseltes) Passwort des Servers oder null. */
    fun savedPassword(server: Server): String?
    fun setDesktopUnits(units: Int)
    fun moveDesktopButton(x: Float, y: Float)
    fun desktopHelpSeen()
}

private const val DIRECT_SENTINEL = " "

@Composable
fun SessionScreen(
    sessions: SessionManager,
    state: SessionState,
    hostKeyPrompt: HostKeyPrompt?,
    history: List<HistoryEntry>,
    settings: Settings,
    actions: SessionActions,
    /** Wunsch aus einem Widget; wird erfüllt, sobald die Verbindung steht. */
    request: LaunchRequest? = null,
    onRequestDone: () -> Unit = {},
) {
    val t = AppColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val server = state.server
    val connected = state is SessionState.Connected

    var prompt by remember { mutableStateOf(PromptState()) }
    var input by remember { mutableStateOf(TextFieldValue("")) }
    var directOverride by remember { mutableStateOf<Boolean?>(null) }
    var ctrlArmed by remember { mutableStateOf(false) }
    var historyIndex by remember { mutableIntStateOf(-1) }
    var shellHasText by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var copyText by remember { mutableStateOf<String?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    var copyRequested by remember { mutableStateOf(false) }
    var showDesktop by remember { mutableStateOf(false) }
    var terminalNumber by remember { mutableIntStateOf(0) }
    /** Text, der nach dem Wechsel von der Direkteingabe zur Befehlszeile im Feld stehen soll. */
    var nextInput by remember { mutableStateOf("") }

    val mode = when {
        directOverride ?: prompt.alt -> InputMode.DIRECT
        prompt.password -> InputMode.PASSWORD
        else -> InputMode.COMMAND
    }
    val currentActions by rememberUpdatedState(actions)
    val currentHistory by rememberUpdatedState(history)
    val currentPrompt by rememberUpdatedState(prompt)
    val currentState by rememberUpdatedState(state)
    val biometricAvailable = remember { BiometricUnlock.isAvailable(context) }
    val canInsertPassword = connected && mode == InputMode.PASSWORD && biometricAvailable &&
        server?.hasSavedPassword == true && !prompt.foreign

    val controller = remember(terminalNumber) {
        TerminalController(
            context = context,
            sessions = sessions,
            fontSize = settings.fontSize,
            appTheme = settings.appTheme,
            terminalTheme = settings.terminalTheme,
            listener = object : TerminalListener {
                override fun onTap() {
                    focus.requestFocus()
                    keyboard?.show()
                }

                override fun onLongPress() {
                    copyRequested = true
                }

                override fun onPromptState(state: PromptState) {
                    prompt = state
                }

                override fun onFontSizeChanged(size: Int) = currentActions.setFontSize(size)

                override fun onCommand(cmd: String) = currentActions.recordCommand(cmd)

                override fun onGone() {
                    terminalNumber++
                }
            },
        )
    }
    DisposableEffect(controller) {
        onDispose { controller.destroy() }
    }
    fun requestCopy() = controller.requestText { copyText = it }
    LaunchedEffect(copyRequested) {
        if (copyRequested) {
            copyRequested = false
            requestCopy()
        }
    }

    LaunchedEffect(settings.appTheme, settings.terminalTheme) { controller.setTheme(settings.appTheme, settings.terminalTheme) }
    LaunchedEffect(settings.fontSize) { controller.setFontSize(settings.fontSize) }
    // Neues/beendetes Vollbildprogramm: wieder automatisch zwischen Befehlszeile und Direkteingabe wählen.
    LaunchedEffect(prompt.alt) { directOverride = null }
    LaunchedEffect(mode) {
        ctrlArmed = false
        input = if (mode == InputMode.DIRECT) TextFieldValue(DIRECT_SENTINEL, TextRange(1)) else TextFieldValue(nextInput, TextRange(nextInput.length))
        nextInput = ""
    }
    LaunchedEffect(connected) {
        // Neue Verbindung: nichts von der vorherigen Shell übernehmen.
        shellHasText = false
        directOverride = null
        showDesktop = false
        if (connected) {
            focus.requestFocus()
        }
    }

    fun send(text: String) = sessions.write(text)

    fun ctrlOf(c: Char): Boolean {
        val code = KeyCodes.ctrl(c) ?: return false
        send(code)
        ctrlArmed = false
        if (c.lowercaseChar() == 'c' || c.lowercaseChar() == 'u') shellHasText = false
        return true
    }

    fun runCommand(cmd: String) {
        if (!connected) return
        if (prompt.alt) {
            actions.message("Im Terminal läuft gerade ein Programm. Bitte erst beenden.")
            return
        }
        if (prompt.password) {
            // Sonst würde der Befehl als Passwort gesendet.
            actions.message("Das Terminal wartet gerade auf ein Passwort.")
            return
        }
        // Eine halb getippte Zeile vorher leeren
        val prefix = if (prompt.typed || shellHasText) KeyCodes.CLEAR_LINE else ""
        send(prefix + cmd + KeyCodes.ENTER)
        actions.recordCommand(cmd)
        shellHasText = false
        historyIndex = -1
        input = TextFieldValue("")
        controller.scrollToBottom()
    }

    /** Setzt einen Befehl zum Ansehen und Anpassen in die Befehlszeile, ohne ihn auszuführen. */
    fun insertCommand(cmd: String) {
        when {
            prompt.alt -> actions.message("Im Terminal läuft gerade ein Programm. Bitte erst beenden.")
            prompt.password -> actions.message("Das Terminal wartet gerade auf ein Passwort.")
            else -> {
                if (mode == InputMode.DIRECT) nextInput = cmd
                directOverride = null
                input = TextFieldValue(cmd, TextRange(cmd.length))
                focus.requestFocus()
            }
        }
    }

    // Steht nach LaunchedEffect(connected), das den Desktop bei einer neuen Verbindung schließt.
    LaunchedEffect(connected, request) {
        if (!connected || request == null || request.serverId != server?.id) return@LaunchedEffect
        showHistory = false
        if (request.desktop) keyboard?.hide()
        showDesktop = request.desktop
        request.command?.let(::insertCommand)
        onRequestDone()
    }

    fun submit() {
        if (!connected) return
        when (mode) {
            InputMode.DIRECT -> {
                controller.captureEnter() // auch direkt getippte Shell-Befehle gehören in den Verlauf
                send(KeyCodes.ENTER)
            }
            InputMode.PASSWORD -> {
                send(input.text + KeyCodes.ENTER)
                input = TextFieldValue("")
            }
            InputMode.COMMAND -> {
                val text = input.text
                if (text.isEmpty() || shellHasText || prompt.typed) {
                    // Die Zeile steht (teilweise) schon in der Shell, z. B. nach Tab: Befehl aus dem Terminal lesen.
                    send(text)
                    controller.captureEnter()
                    send(KeyCodes.ENTER)
                } else {
                    controller.captureText(text)
                    send(text + KeyCodes.ENTER)
                }
                input = TextFieldValue("")
                shellHasText = false
                historyIndex = -1
            }
        }
        controller.scrollToBottom()
    }

    fun onBarKey(key: BarKey) {
        if (!connected) return
        val direct = mode == InputMode.DIRECT
        val cursorKeysToShell = direct || input.text.isEmpty()
        when (key) {
            BarKey.ESC -> send(KeyCodes.ESC)
            BarKey.CTRL -> ctrlArmed = !ctrlArmed
            BarKey.STOP -> {
                send(KeyCodes.CTRL_C)
                shellHasText = false
                if (!direct) input = TextFieldValue("")
            }
            BarKey.TAB -> {
                if (direct || mode == InputMode.PASSWORD) {
                    send(KeyCodes.TAB)
                } else {
                    // Bisher Getipptes an die Shell geben und dort vervollständigen lassen.
                    send(input.text + KeyCodes.TAB)
                    input = TextFieldValue("")
                    shellHasText = true
                }
            }
            BarKey.UP, BarKey.DOWN -> {
                if (direct || (currentHistory.isEmpty() && input.text.isEmpty())) {
                    send(KeyCodes.arrow(if (key == BarKey.UP) KeyCodes.Arrow.UP else KeyCodes.Arrow.DOWN, prompt.app))
                    if (!direct) shellHasText = true
                } else if (mode == InputMode.COMMAND) {
                    // Durch den eigenen Verlauf blättern
                    val list = currentHistory
                    val next = (historyIndex + if (key == BarKey.UP) 1 else -1).coerceIn(-1, list.size - 1)
                    historyIndex = next
                    val text = if (next < 0) "" else list[next].cmd
                    input = TextFieldValue(text, TextRange(text.length))
                }
            }
            BarKey.LEFT, BarKey.RIGHT -> {
                if (cursorKeysToShell) {
                    send(KeyCodes.arrow(if (key == BarKey.LEFT) KeyCodes.Arrow.LEFT else KeyCodes.Arrow.RIGHT, prompt.app))
                } else {
                    val pos = (input.selection.start + if (key == BarKey.LEFT) -1 else 1).coerceIn(0, input.text.length)
                    input = input.copy(selection = TextRange(pos))
                }
            }
            BarKey.SLASH, BarKey.DASH, BarKey.PIPE, BarKey.TILDE -> {
                val ch = key.label
                if (direct) {
                    send(ch)
                } else {
                    val sel = input.selection
                    val text = input.text.replaceRange(sel.min, sel.max, ch)
                    input = TextFieldValue(text, TextRange(sel.min + ch.length))
                }
            }
        }
        if (key != BarKey.CTRL && key != BarKey.STOP) focus.requestFocus()
    }

    fun onInputChange(v: TextFieldValue) {
        if (!connected) return
        if (mode == InputMode.DIRECT) {
            val keys = KeyCodes.diff(DIRECT_SENTINEL, v.text)
            if (keys.isNotEmpty()) {
                val first = keys.firstOrNull { it != '\u007f' }
                if (ctrlArmed && first != null && keys.length == 1) {
                    if (!ctrlOf(first)) send(keys)
                } else {
                    send(keys)
                }
            }
            input = TextFieldValue(DIRECT_SENTINEL, TextRange(1))
            return
        }
        if (ctrlArmed && v.text.length == input.text.length + 1) {
            val pos = (v.selection.start - 1).coerceIn(0, v.text.length - 1)
            if (ctrlOf(v.text[pos])) return
        }
        input = v
        historyIndex = -1
    }

    /** Gespeichertes Passwort nach Fingerabdruck ins Terminal schreiben (z. B. für sudo). */
    fun insertSavedPassword() {
        val srv = server ?: return
        BiometricUnlock.authenticate(
            context = context,
            title = "Passwort einfügen",
            subtitle = "${srv.username}@${srv.address}",
            onSuccess = {
                // Nur senden, wenn der Server jetzt noch nach einem Passwort fragt –
                // sonst stünde es womöglich als Befehl sichtbar in der Shell.
                if (currentState !is SessionState.Connected || !currentPrompt.password || currentPrompt.foreign) {
                    actions.message("Keine Passwortabfrage mehr – nichts eingefügt.")
                    return@authenticate
                }
                val pw = actions.savedPassword(srv)
                if (pw.isNullOrEmpty()) {
                    actions.message("Für diesen Server ist kein Passwort gespeichert.")
                } else {
                    sessions.write(pw + KeyCodes.ENTER)
                    input = TextFieldValue("")
                    controller.scrollToBottom()
                }
            },
            onError = { actions.message(it) },
        )
    }

    fun paste() {
        val text = clipboard.getText()?.text ?: return
        if (mode == InputMode.DIRECT) {
            send(text.replace("\r\n", "\r").replace("\n", "\r"))
        } else {
            val sel = input.selection
            val single = text.trimEnd('\r', '\n').replace(Regex("[\\r\\n]+"), " ")
            input = TextFieldValue(input.text.replaceRange(sel.min, sel.max, single), TextRange(sel.min + single.length))
        }
    }

    BackHandler {
        when {
            showHistory -> showHistory = false
            state is SessionState.Connected -> confirmLeave = true
            else -> actions.leave()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(t.bg)
            // Im Desktop gehört die Tastatur ihm: Das Terminal darunter behält seine Größe.
            .then(if (showDesktop) Modifier else Modifier.imePadding()),
    ) {
        // ---------- Kopfzeile ----------
        Row(
            Modifier
                .fillMaxWidth()
                .background(t.bgElev)
                .statusBarsPadding()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { if (connected) confirmLeave = true else actions.leave() }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zur Übersicht")
            }
            Column(Modifier.weight(1f)) {
                Text(
                    server?.name.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(
                        when (state) {
                            is SessionState.Connected -> t.success
                            is SessionState.Connecting, is SessionState.NeedPassword -> t.warning
                            else -> t.danger
                        },
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        server?.let { "${it.username}@${it.address}" }.orEmpty(),
                        style = MonoStyle.copy(fontSize = 12.sp, color = t.textMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                enabled = connected,
                onClick = {
                    keyboard?.hide()
                    showDesktop = true
                },
            ) {
                Icon(Icons.Outlined.DesktopWindows, contentDescription = "Desktop des Servers anzeigen")
            }
            IconButton(onClick = { showHistory = true }) {
                Icon(Icons.Outlined.History, contentDescription = "Verlauf", tint = t.accentHover)
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "Mehr")
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Text kopieren") },
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                        onClick = { showMenu = false; requestCopy() },
                    )
                    DropdownMenuItem(
                        text = { Text("Einfügen") },
                        leadingIcon = { Icon(Icons.Outlined.ContentPaste, null) },
                        enabled = connected,
                        onClick = { showMenu = false; paste() },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Schrift größer") },
                        leadingIcon = { Icon(Icons.Outlined.TextIncrease, null) },
                        onClick = { actions.setFontSize(settings.fontSize + 1) },
                    )
                    DropdownMenuItem(
                        text = { Text("Schrift kleiner") },
                        leadingIcon = { Icon(Icons.Outlined.TextDecrease, null) },
                        onClick = { actions.setFontSize(settings.fontSize - 1) },
                    )
                    DropdownMenuItem(
                        text = { Text(if (settings.keyBar) "Tastenleiste ausblenden" else "Tastenleiste einblenden") },
                        leadingIcon = { Icon(Icons.Outlined.Keyboard, null) },
                        onClick = { showMenu = false; actions.setKeyBar(!settings.keyBar) },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Trennen", color = t.danger) },
                        leadingIcon = { Icon(Icons.Outlined.PowerSettingsNew, null, tint = t.danger) },
                        onClick = { showMenu = false; actions.leave() },
                    )
                }
            }
        }

        // ---------- Terminal ----------
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            key(controller) { AndroidView(factory = { controller.webView }, modifier = Modifier.fillMaxSize()) }
            if (server != null) {
                SessionOverlay(state, server, actions, onCopied = { actions.message("Befehl kopiert") })
            }
        }

        // ---------- Eingabe ----------
        Column(
            Modifier
                .fillMaxWidth()
                .background(t.bgElev)
                .navigationBarsPadding()
                .padding(top = 6.dp),
        ) {
            AnimatedVisibility(visible = canInsertPassword) {
                PasswordAssist(onClick = ::insertSavedPassword)
            }
            AnimatedVisibility(visible = connected && mode == InputMode.COMMAND && settings.suggestions) {
                val suggestions = remember(history, input.text) { Suggestions.forInput(history, input.text) }
                SuggestionRow(suggestions) { cmd ->
                    input = TextFieldValue(cmd, TextRange(cmd.length))
                    focus.requestFocus()
                }
            }
            if (settings.keyBar) {
                KeyBar(ctrlArmed = ctrlArmed, onKey = ::onBarKey)
            }
            CommandBar(
                mode = mode,
                value = input,
                onValueChange = ::onInputChange,
                onSend = ::submit,
                onToggleDirect = {
                    directOverride = mode != InputMode.DIRECT
                    focus.requestFocus()
                    keyboard?.show()
                },
                focusRequester = focus,
                enabled = connected,
            )
        }
    }

    if (showDesktop && connected && server != null) {
        DesktopScreen(
            sessions, server, settings,
            object : DesktopActions {
                override fun close() {
                    showDesktop = false
                }

                override fun install() {
                    showDesktop = false
                    runCommand(INSTALL_DESKTOP)
                }

                override fun setUnits(units: Int) = actions.setDesktopUnits(units)
                override fun moveButton(x: Float, y: Float) = actions.moveDesktopButton(x, y)
                override fun helpSeen() = actions.desktopHelpSeen()
                override fun message(text: String) = actions.message(text)
            },
        )
    }

    if (showHistory) {
        HistorySheet(
            history = history,
            onDismiss = { showHistory = false },
            onInsert = { cmd ->
                showHistory = false
                insertCommand(cmd)
            },
            onRun = { cmd ->
                showHistory = false
                runCommand(cmd)
            },
            onTogglePin = actions::togglePin,
            onRemove = actions::removeHistory,
        )
    }

    copyText?.let { text ->
        CopyDialog(text, onDismiss = { copyText = null }, onCopyAll = {
            clipboard.setText(AnnotatedString(text))
            copyText = null
            actions.message("Text kopiert")
        })
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            icon = { Icon(Icons.Outlined.PowerOff, null) },
            title = { Text("Verbindung trennen?") },
            text = { Text("Um zur Übersicht zu wechseln, wird die Verbindung zum Server getrennt.") },
            confirmButton = { TextButton(onClick = { confirmLeave = false; actions.leave() }) { Text("Trennen") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Abbrechen") } },
        )
    }

    if (state is SessionState.NeedPassword) {
        PasswordDialog(
            server = state.server,
            wrong = state.wrongPassword,
            onConnect = { pw, remember -> actions.reconnect(state.server, pw, remember) },
            onCancel = actions::leave,
        )
    }

    hostKeyPrompt?.let { p ->
        HostKeyDialog(p, onAnswer = { sessions.answerHostKey(it) })
    }
}

@Composable
private fun SessionOverlay(state: SessionState, server: Server, actions: SessionActions, onCopied: () -> Unit) {
    val t = AppColors.current
    val content: (@Composable () -> Unit)? = when (state) {
        is SessionState.Connecting -> {
            {
                CircularProgressIndicator(color = t.accent, strokeWidth = 3.dp, modifier = Modifier.size(42.dp))
                Spacer(Modifier.height(18.dp))
                Text("Verbinde mit ${server.name} …", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text("${server.username}@${server.address}", style = MonoStyle.copy(fontSize = 13.sp, color = t.textMuted))
                Spacer(Modifier.height(18.dp))
                OutlinedButton(onClick = actions::leave) { Text("Abbrechen") }
            }
        }
        is SessionState.Failed -> {
            { ErrorContent(state.error, onCopied) {
                GradientButton(onClick = { actions.reconnect(server) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Erneut versuchen", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(onClick = { actions.editServer(server) }, modifier = Modifier.fillMaxWidth()) { Text("Server bearbeiten") }
                TextButton(onClick = actions::leave, modifier = Modifier.fillMaxWidth()) { Text("Zur Übersicht") }
            } }
        }
        is SessionState.Ended -> {
            {
                val err = state.error ?: FriendlyError("Verbindung beendet", "Die Sitzung auf dem Server wurde geschlossen.")
                ErrorContent(err, onCopied, info = state.error == null) {
                    GradientButton(onClick = { actions.reconnect(server) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Erneut verbinden", fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = actions::leave, modifier = Modifier.fillMaxWidth()) { Text("Zur Übersicht") }
                }
            }
        }
        else -> null
    }
    if (content == null) return
    Box(
        Modifier
            .fillMaxSize()
            .background(t.bg.copy(alpha = 0.82f))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(t.bgElev)
                .border(1.dp, t.border, RoundedCornerShape(24.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun ErrorContent(
    error: FriendlyError,
    onCopied: () -> Unit,
    info: Boolean = false,
    buttons: @Composable () -> Unit,
) {
    val t = AppColors.current
    val color = if (info) t.accent else t.danger
    Box(
        Modifier.size(56.dp).clip(CircleShape).background(color.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (info) Icons.Outlined.PowerOff else Icons.Outlined.ErrorOutline, null, tint = color, modifier = Modifier.size(28.dp))
    }
    Spacer(Modifier.height(12.dp))
    Text(error.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    if (error.detail.isNotBlank()) {
        Spacer(Modifier.height(4.dp))
        Text(error.detail, color = t.textMuted, textAlign = TextAlign.Center, fontSize = 14.sp)
    }
    error.command?.let {
        Spacer(Modifier.height(10.dp))
        CopyableCommand(it, onCopied)
    }
    Spacer(Modifier.height(16.dp))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
}

@Composable
private fun PasswordDialog(server: Server, wrong: Boolean, onConnect: (String, Boolean) -> Unit, onCancel: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var remember by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Passwort für ${server.username}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (wrong) {
                    Text("Das Passwort war falsch. Bitte erneut eingeben.", color = MaterialTheme.colorScheme.error)
                } else {
                    Text("Bitte gib das Passwort für ${server.username}@${server.address} ein.")
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    label = { Text("Passwort") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = remember, onCheckedChange = { remember = it })
                    Text("Passwort merken (verschlüsselt)")
                }
            }
        },
        confirmButton = {
            TextButton(enabled = password.isNotEmpty(), onClick = { onConnect(password, remember) }) { Text("Verbinden") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Abbrechen") } },
    )
}

@Composable
private fun HostKeyDialog(p: HostKeyPrompt, onAnswer: (Boolean) -> Unit) {
    val t = AppColors.current
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        icon = { Icon(Icons.Outlined.WarningAmber, null, tint = if (p.changed) t.danger else t.warning) },
        title = { Text(if (p.changed) "Achtung: Server hat sich verändert" else "Neuer Server") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (p.changed) {
                    Text(
                        "Der Fingerabdruck von ${p.info.host} ist anders als beim letzten Mal. " +
                            "Das passiert z. B. nach einer Neuinstallation des Servers – es kann aber auch ein Angriff sein. " +
                            "Verbinde dich nur, wenn du weißt, warum.",
                    )
                } else {
                    Text("Du verbindest dich zum ersten Mal mit ${p.info.host}. Terminaler merkt sich den Server und warnt dich, falls er sich ändert.")
                }
                Text("Fingerabdruck (${p.info.keyType}):", fontSize = 13.sp, color = t.textMuted)
                SelectionContainer {
                    Text(p.info.fingerprint, style = MonoStyle.copy(fontSize = 12.sp, color = t.text))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAnswer(true) }) {
                Text(if (p.changed) "Trotzdem verbinden" else "Vertrauen & verbinden", color = if (p.changed) t.danger else t.accent)
            }
        },
        dismissButton = { TextButton(onClick = { onAnswer(false) }) { Text("Abbrechen") } },
    )
}

@Composable
private fun CopyDialog(text: String, onDismiss: () -> Unit, onCopyAll: () -> Unit) {
    val t = AppColors.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(t.bgElev)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Text kopieren", style = MaterialTheme.typography.titleLarge)
                    Text("Mit dem Finger markieren oder alles kopieren.", fontSize = 13.sp, color = t.textMuted)
                }
                TextButton(onClick = onDismiss) { Text("Schließen") }
            }
            val scroll = rememberScrollState()
            LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(t.terminal.background)
                    .verticalScroll(scroll)
                    .padding(12.dp),
            ) {
                SelectionContainer {
                    Text(
                        text.ifEmpty { "(Das Terminal ist leer.)" },
                        style = MonoStyle.copy(fontSize = 12.sp, color = t.terminal.foreground, lineHeight = 16.sp),
                    )
                }
            }
            GradientButton(onClick = onCopyAll, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Icon(Icons.Outlined.ContentCopy, null)
                Spacer(Modifier.width(8.dp))
                Text("Alles kopieren", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
