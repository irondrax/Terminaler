package de.irondrax.terminaler.mobile.ui.server

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.data.ServerInput
import de.irondrax.terminaler.mobile.ssh.FoundDevice
import de.irondrax.terminaler.mobile.ui.ScanState
import de.irondrax.terminaler.mobile.ui.components.GradientButton
import de.irondrax.terminaler.mobile.ui.theme.AppColors
import de.irondrax.terminaler.mobile.ui.theme.GlowBackground
import de.irondrax.terminaler.mobile.ui.theme.MonoStyle

@Composable
fun ServerEditScreen(
    server: Server?,
    scan: ScanState,
    onStartScan: () -> Unit,
    onSave: (ServerInput, connect: Boolean) -> String?,
    onDelete: (Server) -> Unit,
    onBack: () -> Unit,
) {
    val t = AppColors.current
    var name by rememberSaveable { mutableStateOf(server?.name.orEmpty()) }
    var host by rememberSaveable { mutableStateOf(server?.host.orEmpty()) }
    var port by rememberSaveable { mutableStateOf((server?.port ?: 22).toString()) }
    var username by rememberSaveable { mutableStateOf(server?.username.orEmpty()) }
    // Bewusst nicht "saveable": Das Passwort soll nicht unverschlüsselt im gesicherten App-Zustand landen.
    var password by remember { mutableStateOf("") }
    var passwordTouched by remember { mutableStateOf(false) }
    var keepPassword by rememberSaveable { mutableStateOf(true) }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    fun input() = ServerInput(
        id = server?.id,
        name = name,
        host = host,
        port = port,
        username = username,
        // Beim Bearbeiten: leeres, unberührtes Feld = gespeichertes Passwort behalten.
        password = when {
            server == null -> password
            passwordTouched -> password
            !keepPassword -> ""
            else -> null
        },
        rememberPassword = keepPassword,
    )

    GlowBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zurück") }
                Text(
                    if (server == null) "Server hinzufügen" else "Server bearbeiten",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (server != null) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Server löschen", tint = t.danger)
                    }
                }
            }

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Field(
                    value = name, onChange = { name = it }, label = "Name (frei wählbar)",
                    placeholder = "z. B. Mein Mint-Server", icon = { Icon(Icons.Outlined.Dns, null) },
                    capitalization = KeyboardCapitalization.Sentences,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(
                        value = host, onChange = { host = it.trim() }, label = "Adresse des Servers",
                        placeholder = "z. B. 192.168.178.20", icon = { Icon(Icons.Outlined.Wifi, null) },
                        keyboardType = KeyboardType.Uri, modifier = Modifier.weight(1f), mono = true,
                    )
                    Field(
                        value = port, onChange = { v -> port = v.filter { it.isDigit() }.take(5) }, label = "Port",
                        keyboardType = KeyboardType.Number, modifier = Modifier.width(92.dp), mono = true,
                    )
                }

                ScanSection(scan, onStartScan) { device ->
                    host = device.ip
                    if (name.isBlank()) name = device.name.substringBefore('.').ifBlank { "" }
                }

                Field(
                    value = username, onChange = { username = it.trim() }, label = "Benutzername",
                    placeholder = "dein Benutzername auf dem Server", icon = { Icon(Icons.Outlined.Person, null) },
                    mono = true,
                )
                Field(
                    value = password,
                    onChange = { password = it; passwordTouched = true },
                    label = "Passwort",
                    placeholder = if (server?.hasSavedPassword == true) "gespeichert – leer lassen zum Behalten" else "Passwort des Benutzers",
                    icon = { Icon(Icons.Outlined.Lock, null) },
                    keyboardType = KeyboardType.Password,
                    visual = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailing = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showPassword) "Passwort verbergen" else "Passwort anzeigen",
                            )
                        }
                    },
                    imeAction = ImeAction.Done,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { keepPassword = !keepPassword }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Passwort merken", fontWeight = FontWeight.Medium)
                        Text("Verschlüsselt auf diesem Handy gespeichert", fontSize = 13.sp, color = t.textMuted)
                    }
                    Switch(checked = keepPassword, onCheckedChange = { keepPassword = it })
                }

                error?.let {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(t.dangerSoft)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.ErrorOutline, null, tint = t.danger)
                        Spacer(Modifier.width(10.dp))
                        Text(it, color = t.danger)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GradientButton(onClick = { error = onSave(input(), true) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Speichern & verbinden", fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = { error = onSave(input(), false) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Nur speichern")
                }
            }
        }
    }

    if (confirmDelete && server != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("„${server.name}“ löschen?") },
            text = { Text("Der Server und sein Befehlsverlauf werden von diesem Handy entfernt.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete(server) }) {
                    Text("Löschen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    placeholder: String? = null,
    icon: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Ascii,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    visual: VisualTransformation = VisualTransformation.None,
    imeAction: ImeAction = ImeAction.Next,
    mono: Boolean = false,
) {
    val t = AppColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it, maxLines = 1) } },
        leadingIcon = icon,
        trailingIcon = trailing,
        singleLine = true,
        textStyle = if (mono) MonoStyle.copy(fontSize = 15.sp, color = t.text) else MaterialTheme.typography.bodyLarge,
        visualTransformation = visual,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = capitalization,
            autoCorrectEnabled = false,
            imeAction = imeAction,
        ),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = t.bgElev,
            focusedContainerColor = t.bgElev,
            unfocusedBorderColor = t.border,
            focusedBorderColor = t.accent,
            unfocusedLeadingIconColor = t.textMuted,
            focusedLeadingIconColor = t.accent,
        ),
    )
}

@Composable
private fun ScanSection(scan: ScanState, onStart: () -> Unit, onPick: (FoundDevice) -> Unit) {
    val t = AppColors.current
    when (scan) {
        ScanState.Idle -> OutlinedButton(onClick = onStart, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Outlined.Radar, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Adresse unbekannt? Im WLAN suchen")
        }
        is ScanState.Running -> Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(t.bgElev)
                .border(1.dp, t.border, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Suche Server im WLAN … ${scan.done} / ${scan.total}", color = t.textMuted, fontSize = 14.sp)
            LinearProgressIndicator(
                progress = { if (scan.total == 0) 0f else scan.done.toFloat() / scan.total },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
            )
        }
        is ScanState.Done -> Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(t.bgElev)
                .border(1.dp, t.border, RoundedCornerShape(14.dp))
                .padding(vertical = 8.dp),
        ) {
            val list = scan.devices.filterNot { it.self }
            when {
                scan.noNetwork -> ScanHint("Kein WLAN gefunden. Verbinde dein Handy mit dem WLAN, in dem auch der Server ist.")
                list.isEmpty() -> ScanHint(
                    "Kein Server gefunden. Ist der Server eingeschaltet und SSH installiert? " +
                        "Dein Handy muss im selben WLAN sein.",
                )
                else -> {
                    Text(
                        "Gefunden – zum Übernehmen antippen:",
                        color = t.textMuted, fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    )
                    list.forEach { d ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(d) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(d.ip + if (d.name.isNotEmpty()) "  ·  ${d.name}" else "", style = MonoStyle.copy(color = t.text))
                                Text(d.description, fontSize = 12.sp, color = t.textFaint)
                            }
                            Icon(Icons.Outlined.Check, contentDescription = "Übernehmen", tint = t.accent)
                        }
                    }
                }
            }
            TextButton(onClick = onStart, modifier = Modifier.padding(horizontal = 4.dp)) { Text("Erneut suchen") }
        }
    }
}

@Composable
private fun ScanHint(text: String) {
    Text(text, color = AppColors.current.textMuted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
}
