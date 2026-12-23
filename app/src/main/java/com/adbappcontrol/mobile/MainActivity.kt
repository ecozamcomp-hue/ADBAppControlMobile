package com.adbappcontrol.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adbappcontrol.mobile.service.AntiBrickGuard

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val colors = if (isSystemInDarkTheme()) {
                darkColorScheme(primary = Color(0xFF8FC8FF), secondary = Color(0xFF79D8BD))
            } else {
                lightColorScheme(primary = Color(0xFF0063A4), secondary = Color(0xFF006C56))
            }
            MaterialTheme(colorScheme = colors) { AppRoot(vm) }
        }
    }
}

private fun Screen.title(): TextId = when (this) {
    Screen.DEVICE -> TextId.DEVICE
    Screen.APPS -> TextId.APPS
    Screen.TWEAKS -> TextId.TWEAKS
    Screen.REMOTE -> TextId.REMOTE
    Screen.DIAGNOSTICS -> TextId.DIAGNOSTICS
    Screen.LAUNCHERS -> TextId.DEVICE
}

private fun Screen.symbol(): String = when (this) {
    Screen.DEVICE -> "◎"
    Screen.APPS -> "▦"
    Screen.TWEAKS -> "⚙"
    Screen.REMOTE -> "TV"
    Screen.DIAGNOSTICS -> "≡"
    Screen.LAUNCHERS -> "⌂"
}

@Composable
private fun AdaptiveNavigationBar(state: UiState, vm: MainViewModel) {
    val destinations = listOf(Screen.DEVICE, Screen.APPS, Screen.TWEAKS, Screen.REMOTE, Screen.DIAGNOSTICS)
    val selected = if (state.screen == Screen.LAUNCHERS) Screen.DEVICE else state.screen

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            destinations.forEach { destination ->
                val active = selected == destination
                Surface(
                    onClick = { vm.screen(destination) }, shape = MaterialTheme.shapes.large,
                    color = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                ) {
                    Column(modifier = Modifier.widthIn(min = 72.dp).padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(destination.symbol(), style = MaterialTheme.typography.titleMedium)
                        Text(tr(state.language, destination.title()), softWrap = false, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRoot(vm: MainViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lang = state.language

    Rc2ExportPicker(state, vm)

    BackHandler(enabled = state.screen == Screen.LAUNCHERS || state.connection == ConnectionState.CONNECTING) {
        if (state.connection == ConnectionState.CONNECTING) vm.cancelConnection() else vm.screen(Screen.DEVICE)
    }

    Scaffold(bottomBar = { AdaptiveNavigationBar(state, vm) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp)) {
            Spacer(Modifier.height(8.dp))
            Text(text = "ADB AppControl Mobile Pro", style = MaterialTheme.typography.titleLarge)
            Text(text = BuildConfig.VERSION_NAME, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Language.entries.forEach { language ->
                    FilterChip(selected = language == lang, onClick = { vm.language(language) }, label = { Text(language.name) })
                }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            ) {
                Text(
                    text = tr(lang, Rc2Text.DISCLAIMER),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp)
                )
            }
            val status = when (state.connection) {
                ConnectionState.CONNECTED -> TextId.CONNECTED
                ConnectionState.CONNECTING -> TextId.CONNECTING
                ConnectionState.DISCONNECTED -> TextId.DISCONNECTED
                ConnectionState.ERROR -> TextId.ERROR
            }
            Text(
                text = "● ${tr(lang, status)} " + state.connectedAddress,
                color = when (state.connection) {
                    ConnectionState.CONNECTED -> Color(0xFF24A46D)
                    ConnectionState.CONNECTING -> Color(0xFFE5A824)
                    else -> MaterialTheme.colorScheme.error
                }
            )
            if (state.busy && state.transfer == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 6.dp))
            if (state.connection == ConnectionState.CONNECTING) {
                OutlinedButton(onClick = { vm.cancelConnection() }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, Rc2Text.CANCEL_CONNECTION)) }
            }
            state.notice?.let { Text(text = tr(lang, it), style = MaterialTheme.typography.bodySmall) }
            if (state.message.isNotBlank()) Text(state.message, style = MaterialTheme.typography.bodySmall)
            if (state.transfer != null) Rc2TransferCard(state, vm)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.weight(1f)) {
                if (state.screen != Screen.DEVICE && state.connection != ConnectionState.CONNECTED) {
                    Button(onClick = { vm.screen(Screen.DEVICE) }) { Text(tr(lang, TextId.CONNECT)) }
                } else {
                    when (state.screen) {
                        Screen.DEVICE -> DeviceScreen(state, vm)
                        Screen.APPS -> AppsScreen(state, vm)
                        Screen.TWEAKS -> TweaksScreen(state, vm)
                        Screen.REMOTE -> RemoteScreen(state, vm)
                        Screen.DIAGNOSTICS -> DiagnosticsScreen(state, vm)
                        Screen.LAUNCHERS -> Rc2LauncherScreen(state, vm)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceScreen(state: UiState, vm: MainViewModel) {
    val lang = state.language
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("5555") }
    var code by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state.connection == ConnectionState.CONNECTED) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(state.device.model, style = MaterialTheme.typography.titleLarge)
                    Text(state.device.manufacturer)
                    Text("Android ${state.device.android}")
                    Text("SDK ${state.device.sdk}")
                    Text("${tr(lang, TextId.APPS)}: ${state.packages.size}")
                }
            }
            Button(onClick = { vm.disconnect() }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, TextId.DISCONNECT)) }
            Rc2InstallerCard(state, vm)
            OutlinedButton(enabled = !state.busy, onClick = { vm.screen(Screen.LAUNCHERS) }, modifier = Modifier.fillMaxWidth()) {
                Text(tr(lang, Rc2Text.LAUNCHERS))
            }
        }
        OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text(tr(lang, TextId.ADDRESS)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = port, onValueChange = { port = it.filter { c -> c in '0'..'9' }.take(5) }, label = { Text(tr(lang, TextId.PORT)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(enabled = !state.busy && host.isNotBlank() && port.isNotBlank(), onClick = { vm.connect(host, port) }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, TextId.CONNECT)) }
        HorizontalDivider()
        Text(tr(lang, TextId.PAIR), style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(value = code, onValueChange = { code = it.filter { char -> char in '0'..'9' }.take(6) }, label = { Text(tr(lang, TextId.PAIR_CODE)) }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedButton(enabled = !state.busy && code.length == 6 && host.isNotBlank() && port.isNotBlank() && state.connection != ConnectionState.CONNECTED, onClick = { vm.pair(host, port, code); code = "" }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, TextId.PAIR)) }
        HorizontalDivider()
        Text(tr(lang, TextId.SAVED), style = MaterialTheme.typography.titleMedium)
        state.savedDevices.forEach { device ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(device.alias.ifBlank { device.model })
                    Text("${device.host}:${device.port}")
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(enabled = !state.busy, onClick = { host = device.host; port = device.port.toString(); vm.connect(host, port) }) { Text(tr(lang, TextId.CONNECT)) }
                        TextButton(onClick = { vm.removeSaved(device) }) { Text(tr(lang, TextId.REMOVE_ADDRESS)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AppsScreen(state: UiState, vm: MainViewModel) {
    val lang = state.language
    var search by rememberSaveable { mutableStateOf("") }
    var removal by remember(state.session) { mutableStateOf<AppPackage?>(null) }

    val packages = remember(state.packages, state.packageFilter, search) {
        state.packages.filter { app ->
            val visible = when (state.packageFilter) {
                PackageFilter.ALL -> true
                PackageFilter.THIRD_PARTY -> !app.system
                PackageFilter.SYSTEM -> app.system
                PackageFilter.DISABLED -> app.disabled
            }
            visible && app.name.contains(search, ignoreCase = true)
        }
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text(tr(lang, TextId.SEARCH)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PackageFilter.entries.forEach { filter ->
                val label = when (filter) {
                    PackageFilter.ALL -> TextId.ALL
                    PackageFilter.THIRD_PARTY -> TextId.THIRD_PARTY
                    PackageFilter.SYSTEM -> TextId.SYSTEM
                    PackageFilter.DISABLED -> TextId.DISABLED
                }
                FilterChip(selected = state.packageFilter == filter, onClick = { vm.filter(filter) }, label = { Text(tr(lang, label)) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${tr(lang, TextId.APPS)}: ${packages.size}")
            Spacer(Modifier.weight(1f))
            TextButton(enabled = !state.busy, onClick = { vm.refreshPackages() }) { Text(tr(lang, TextId.REFRESH)) }
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items = packages, key = { it.name }) { app ->
                val protected = AntiBrickGuard.protected(app)
                val enabled = !state.busy && state.packageSnapshotValid && state.pendingExport == null
                val cardColors = if (protected) {
                    CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
                } else {
                    CardDefaults.cardColors()
                }
                Card(colors = cardColors, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            text = app.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (protected) MaterialTheme.colorScheme.error else Color.Unspecified
                        )
                        if (protected) {
                            Text(
                                text = "🔴 🔒 ${tr(lang, TextId.PROTECTED)}",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            Text(
                                text = "🟢 ${tr(lang, Rc2Text.RISK_SAFE)}",
                                color = Color(0xFF24A46D),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            if (app.disabled) {
                                TextButton(enabled = enabled, onClick = { vm.packageOperation(app, PackageOperation.ENABLE) }) { Text(tr(lang, TextId.ENABLE)) }
                            } else {
                                TextButton(enabled = enabled && !protected, onClick = { vm.packageOperation(app, PackageOperation.FREEZE) }) { Text(tr(lang, TextId.FREEZE)) }
                            }
                            TextButton(enabled = enabled && !protected, onClick = { removal = app }) { Text(tr(lang, TextId.UNINSTALL)) }
                            TextButton(enabled = enabled && !protected, onClick = { vm.packageOperation(app, PackageOperation.CLEAR_CACHE) }) { Text(tr(lang, TextId.CLEAR_CACHE)) }
                            TextButton(enabled = enabled, onClick = { vm.prepareExport(app) }) { Text(tr(lang, Rc2Text.EXPORT_APK)) }
                        }
                    }
                }
            }
        }
    }

    removal?.let { app ->
        Rc2Confirmation(language = lang, title = tr(lang, TextId.UNINSTALL), body = app.name, onConfirm = { removal = null; vm.packageOperation(app, PackageOperation.UNINSTALL) }, onDismiss = { removal = null })
    }
}

@Composable
private fun TweaksScreen(state: UiState, vm: MainViewModel) {
    val lang = state.language
    val enabled = !state.busy
    var dpi by rememberSaveable { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(enabled = enabled, onClick = { vm.adGuard() }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, TextId.PRIVATE_DNS)) }
        OutlinedButton(enabled = enabled, onClick = { vm.automaticDns() }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, TextId.AUTO_DNS)) }
        Rc2CaptivePortal(state, vm)
        HorizontalDivider()
        Text(tr(lang, TextId.ANIMATIONS))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("0", "0.5", "1", "1.5", "2").forEach { value -> OutlinedButton(enabled = enabled, onClick = { vm.animation(value) }) { Text("${value}×") } }
        }
        HorizontalDivider()
        OutlinedTextField(value = dpi, onValueChange = { dpi = it.filter { char -> char in '0'..'9' }.take(3) }, label = { Text(tr(lang, TextId.DENSITY)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = enabled && dpi.toIntOrNull() in 120..960, onClick = { dpi.toIntOrNull()?.let { vm.density(it) } }) { Text("DPI") }
            OutlinedButton(enabled = enabled, onClick = { vm.resetDensity() }) { Text(tr(lang, TextId.RESET)) }
        }
        Text(tr(lang, TextId.REFRESH_RATE))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(60, 90, 120, 144).forEach { hz -> OutlinedButton(enabled = enabled, onClick = { vm.refreshRate(hz) }) { Text("$hz Hz") } }
        }
        HorizontalDivider()
        OutlinedButton(enabled = enabled, onClick = { vm.releaseIdle() }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, TextId.RELEASE_IDLE)) }
        Rc2ShellConsole(state, vm)
        Rc2SettingsEditor(state, vm)
        HorizontalDivider()
        Button(enabled = enabled, onClick = { vm.backupSettings() }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, TextId.BACKUP)) }
        if (state.settingsBackup.isNotEmpty()) SelectionContainer { Text(state.settingsBackup, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RemoteScreen(state: UiState, vm: MainViewModel) {
    val lang = state.language
    val enabled = !state.busy
    var input by remember { mutableStateOf("") }

    @Composable
    fun RemoteKey(label: String, code: Int) {
        Button(enabled = enabled, onClick = { vm.key(code) }, modifier = Modifier.defaultMinSize(minWidth = 72.dp, minHeight = 56.dp)) { Text(label) }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RemoteKey("▲", 19)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { RemoteKey("◀", 21); RemoteKey("OK", 23); RemoteKey("▶", 22) }
        RemoteKey("▼", 20)
        HorizontalDivider()
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RemoteKey(tr(lang, TextId.BACK), 4); RemoteKey(tr(lang, TextId.HOME), 3); RemoteKey(tr(lang, TextId.MENU), 82)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RemoteKey("−", 25); RemoteKey(tr(lang, Rc2Text.MUTE), 164); RemoteKey("+", 24)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { RemoteKey("⏮", 88); RemoteKey("⏯", 85); RemoteKey("⏭", 87) }
        OutlinedTextField(value = input, onValueChange = { input = it.take(200) }, label = { Text(tr(lang, TextId.INPUT_TEXT)) }, modifier = Modifier.fillMaxWidth())
        Button(enabled = enabled && input.isNotBlank(), onClick = { vm.sendText(input); input = "" }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, TextId.SEND)) }
        Rc2PowerMenu(state, vm)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DiagnosticsScreen(state: UiState, vm: MainViewModel) {
    val lang = state.language
    val tests = listOf(TextId.HARDWARE, TextId.EXPRESS, TextId.CRASH, TextId.ANR)
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tests.forEachIndexed { index, id ->
            OutlinedButton(enabled = !state.busy, onClick = { vm.diagnostic(index) }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, id)) }
        }
        HorizontalDivider()
        SelectionContainer { Text(text = state.diagnostics, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.height(24.dp))
    }
}
