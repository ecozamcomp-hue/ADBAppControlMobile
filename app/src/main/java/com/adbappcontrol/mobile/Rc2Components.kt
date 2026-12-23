package com.adbappcontrol.mobile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.adbappcontrol.mobile.service.AntiBrickGuard
import java.util.Locale

private fun formatSize(bytes: Long): String = String.format(Locale.ROOT, "%.2f MiB", bytes.toDouble() / (1024.0 * 1024.0))

@Composable
fun Rc2TransferCard(state: UiState, vm: MainViewModel) {
    val transfer = state.transfer ?: return
    val lang = state.language
    val title = when (transfer.kind) {
        TransferKind.PREPARING -> Rc2Text.PREPARING
        TransferKind.INSTALL -> Rc2Text.INSTALLING
        TransferKind.EXPORT -> Rc2Text.EXPORTING
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(lang, title), style = MaterialTheme.typography.titleMedium)
            Text(transfer.fileName)
            if (transfer.total > 0L) {
                LinearProgressIndicator(progress = { transfer.fraction }, modifier = Modifier.fillMaxWidth())
                Text("${formatSize(transfer.transferred)} / ${formatSize(transfer.total)}   ${(transfer.fraction * 100).toInt()}%")
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(formatSize(transfer.transferred))
            }
            TextButton(onClick = { vm.cancelTransfer() }) { Text(tr(lang, TextId.CANCEL)) }
        }
    }
}

@Composable
fun Rc2InstallerCard(state: UiState, vm: MainViewModel) {
    val lang = state.language
    var pickerSession by rememberSaveable { mutableLongStateOf(-1L) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.installApk(uri, pickerSession)
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(lang, Rc2Text.INSTALL_APK), style = MaterialTheme.typography.titleMedium)
            Button(
                enabled = !state.busy && state.connection == ConnectionState.CONNECTED,
                onClick = { pickerSession = state.session; picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(tr(lang, Rc2Text.SELECT_APK)) }
        }
    }
}

@Composable
fun Rc2ExportPicker(state: UiState, vm: MainViewModel) {
    var requestId by rememberSaveable { mutableStateOf("") }
    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")) { uri ->
        if (uri == null) vm.cancelExportPicker() else vm.exportApk(uri, requestId)
        requestId = ""
    }
    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) vm.cancelExportPicker() else vm.exportApk(uri, requestId)
        requestId = ""
    }
    val plan = state.pendingExport
    LaunchedEffect(plan?.requestId) {
        if (plan != null && requestId != plan.requestId) {
            requestId = plan.requestId
            if (plan.split) zipPicker.launch(plan.fileName) else apkPicker.launch(plan.fileName)
        }
    }
}

@Composable
fun Rc2Confirmation(language: Language, title: String, body: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(tr(language, TextId.CONFIRM)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(language, TextId.CANCEL)) } }
    )
}

@Composable
fun Rc2LauncherScreen(state: UiState, vm: MainViewModel) {
    val lang = state.language
    val snapshot = state.launchers
    var selected by remember(state.session) { mutableStateOf<LauncherActivity?>(null) }
    var makeDefault by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr(lang, Rc2Text.LAUNCHERS), style = MaterialTheme.typography.titleLarge)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.screen(Screen.DEVICE) }) { Text(tr(lang, TextId.BACK)) }
            Button(enabled = !state.busy, onClick = { vm.refreshLaunchers() }) { Text(tr(lang, TextId.REFRESH)) }
        }
        Rc2InstallerCard(state, vm)
        Text("${tr(lang, Rc2Text.ACTIVE_LAUNCHERS)}: ${snapshot.activePackages.size}")
        Text("${tr(lang, Rc2Text.DEFAULT_LAUNCHER)}: ${snapshot.defaultComponent ?: tr(lang, Rc2Text.UNKNOWN)}")
        Text(tr(lang, Rc2Text.GUARD_RULE), style = MaterialTheme.typography.bodySmall)

        snapshot.activities.forEach { launcher ->
            key(launcher.component) {
                val canChange = AntiBrickGuard.canChangeLauncher(snapshot, launcher)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(launcher.packageName, style = MaterialTheme.typography.titleSmall)
                        Text(launcher.activityName, style = MaterialTheme.typography.bodySmall)
                        if (launcher.isDefault) Text("✓ " + tr(lang, Rc2Text.DEFAULT_LAUNCHER), color = MaterialTheme.colorScheme.primary)
                        if (launcher.system) Text(tr(lang, TextId.SYSTEM))
                        if (!launcher.enabled) Text(tr(lang, TextId.DISABLED))
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(enabled = !state.busy && launcher.enabled && !launcher.isDefault, onClick = { selected = launcher; makeDefault = true }) {
                                Text(tr(lang, Rc2Text.SET_DEFAULT))
                            }
                            TextButton(enabled = !state.busy && canChange, onClick = { selected = launcher; makeDefault = false }) {
                                Text(tr(lang, if (launcher.enabled) TextId.FREEZE else TextId.ENABLE))
                            }
                        }
                        if (!canChange) Text("🔒 " + tr(lang, TextId.PROTECTED), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    selected?.let { launcher ->
        val title = if (makeDefault) tr(lang, Rc2Text.SET_DEFAULT) else tr(lang, if (launcher.enabled) TextId.FREEZE else TextId.ENABLE)
        Rc2Confirmation(
            language = lang, title = title, body = "${launcher.component}\n\n${tr(lang, Rc2Text.LAUNCHER_WARNING)}",
            onConfirm = { selected = null; if (makeDefault) vm.setDefaultLauncher(launcher) else vm.launcherEnabled(launcher, !launcher.enabled) },
            onDismiss = { selected = null }
        )
    }
}

@Composable
fun Rc2CaptivePortal(state: UiState, vm: MainViewModel) {
    val lang = state.language
    var confirmDisable by remember { mutableStateOf(false) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(lang, Rc2Text.CAPTIVE_PORTAL), style = MaterialTheme.typography.titleMedium)
            OutlinedButton(enabled = !state.busy, onClick = { vm.captivePortal(CaptivePortalPreset.GOOGLE) }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, Rc2Text.GOOGLE)) }
            OutlinedButton(enabled = !state.busy, onClick = { confirmDisable = true }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, Rc2Text.DISABLE_DETECTION)) }
            OutlinedButton(enabled = !state.busy, onClick = { vm.captivePortal(CaptivePortalPreset.RESET) }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, TextId.RESET)) }
        }
    }
    if (confirmDisable) {
        Rc2Confirmation(
            language = lang, title = tr(lang, Rc2Text.DISABLE_DETECTION), body = tr(lang, Rc2Text.PORTAL_WARNING),
            onConfirm = { confirmDisable = false; vm.captivePortal(CaptivePortalPreset.DISABLED) }, onDismiss = { confirmDisable = false }
        )
    }
}

@Composable
fun Rc2ShellConsole(state: UiState, vm: MainViewModel) {
    val lang = state.language
    val enabled = !state.busy
    var command by rememberSaveable { mutableStateOf("") }
    val presets = listOf(
        "settings put global adb_wifi_enabled 1",
        "settings put global adb_enabled 1",
        "setprop service.adb.tcp.port 5555",
        "pm list packages -3",
        "getprop ro.build.fingerprint"
    )

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(lang, Rc2Text.SHELL_CONSOLE), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                singleLine = true,
                label = { Text(tr(lang, Rc2Text.SHELL_HINT)) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                presets.forEach { preset ->
                    SuggestionChip(enabled = enabled, onClick = { command = preset }, label = { Text(preset, maxLines = 1) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = enabled && command.isNotBlank(), onClick = { vm.runShell(command) }, modifier = Modifier.weight(1f)) {
                    Text(tr(lang, Rc2Text.RUN))
                }
                OutlinedButton(enabled = state.shellOutput.isNotEmpty(), onClick = { vm.clearShell() }) {
                    Text(tr(lang, Rc2Text.CLEAR))
                }
            }
            if (state.shellOutput.isNotEmpty()) {
                Surface(
                    color = androidx.compose.ui.graphics.Color(0xFF14171A),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(
                            text = state.shellOutput,
                            color = androidx.compose.ui.graphics.Color(0xFF8CE99A),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun Rc2SettingsEditor(state: UiState, vm: MainViewModel) {
    val lang = state.language
    var namespace by rememberSaveable { mutableStateOf(SettingsNamespace.SYSTEM) }
    val keys = remember(namespace) { vm.settingKeys(namespace) }
    var settingKey by remember(namespace) { mutableStateOf(keys.first()) }
    var customKey by rememberSaveable { mutableStateOf("") }
    var value by remember(namespace, settingKey, customKey) { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    val effectiveKey = customKey.trim().ifEmpty { settingKey }
    val current = state.settingValue?.takeIf { it.namespace == namespace && it.key == effectiveKey }

    LaunchedEffect(current) { if (current != null && current.value != "null") value = current.value }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr(lang, Rc2Text.SETTINGS_EDITOR), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsNamespace.entries.forEach { item ->
                    val title = when (item) { SettingsNamespace.SYSTEM -> Rc2Text.NS_SYSTEM; SettingsNamespace.SECURE -> Rc2Text.NS_SECURE; SettingsNamespace.GLOBAL -> Rc2Text.NS_GLOBAL }
                    FilterChip(selected = item == namespace, onClick = { namespace = item; expanded = false }, label = { Text(tr(lang, title)) })
                }
            }
            Text(tr(lang, Rc2Text.SETTING))
            Box {
                OutlinedButton(enabled = !state.busy, onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text("$settingKey ▾") }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    keys.forEach { key -> DropdownMenuItem(text = { Text(key) }, onClick = { settingKey = key; customKey = ""; expanded = false }) }
                }
            }
            OutlinedTextField(
                value = customKey,
                onValueChange = { customKey = it.take(128) },
                singleLine = true,
                label = { Text(tr(lang, Rc2Text.CUSTOM_KEY)) },
                modifier = Modifier.fillMaxWidth()
            )
            Text("${tr(lang, Rc2Text.CURRENT_VALUE)}: ${current?.value ?: "—"}")
            OutlinedTextField(value = value, onValueChange = { value = it.take(253) }, singleLine = true, label = { Text(tr(lang, Rc2Text.NEW_VALUE)) }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !state.busy && effectiveKey.isNotBlank(), onClick = { vm.readSetting(namespace, effectiveKey) }) { Text(tr(lang, Rc2Text.READ)) }
                Button(enabled = !state.busy && effectiveKey.isNotBlank() && value.isNotBlank(), onClick = { vm.writeSetting(namespace, effectiveKey, value) }) { Text(tr(lang, Rc2Text.APPLY)) }
            }
        }
    }
}

private fun PowerAction.title(): Rc2Text = when (this) { PowerAction.REBOOT -> Rc2Text.REBOOT; PowerAction.RECOVERY -> Rc2Text.RECOVERY; PowerAction.BOOTLOADER -> Rc2Text.BOOTLOADER }

@Composable
fun Rc2PowerMenu(state: UiState, vm: MainViewModel) {
    val lang = state.language
    var selected by remember(state.session) { mutableStateOf<PowerAction?>(null) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(lang, Rc2Text.POWER), style = MaterialTheme.typography.titleMedium)
            PowerAction.entries.forEach { action ->
                OutlinedButton(enabled = !state.busy, onClick = { selected = action }, modifier = Modifier.fillMaxWidth()) { Text(tr(lang, action.title())) }
            }
        }
    }
    selected?.let { action ->
        Rc2Confirmation(
            language = lang, title = tr(lang, action.title()), body = "${state.device.model}\n${state.connectedAddress}\n\n${tr(lang, Rc2Text.POWER_WARNING)}",
            onConfirm = { selected = null; vm.reboot(action) }, onDismiss = { selected = null }
        )
    }
}
