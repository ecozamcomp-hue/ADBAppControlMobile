package com.adbappcontrol.mobile

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.adbappcontrol.mobile.adb.AdbTransport
import com.adbappcontrol.mobile.adb.NetworkAdbTransport
import com.adbappcontrol.mobile.data.DeviceStore
import com.adbappcontrol.mobile.data.DocumentRepository
import com.adbappcontrol.mobile.service.DeviceService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class MainViewModel(application: Application) : AndroidViewModel(application) {
    companion object {
        private const val CONNECT_TIMEOUT = 30_000L
        private const val COMMAND_TIMEOUT = 60_000L
        private const val TRANSFER_TIMEOUT = 30L * 60L * 1000L
    }

    private val store = DeviceStore(application)
    private val documents = DocumentRepository(application)
    private val generation = AtomicLong(0)
    private val commandLock = Mutex()
    private val activeTransport = AtomicReference<AdbTransport?>(null)
    private val pendingTransport = AtomicReference<AdbTransport?>(null)
    private var operationJob: Job? = null
    private var timeoutJob: Job? = null

    private val _state = MutableStateFlow(UiState(language = store.language(), savedDevices = store.devices()))
    val state: StateFlow<UiState> = _state.asStateFlow()

    private fun current(session: Long): Boolean = generation.get() == session
    private fun notice(id: Rc2Text) { _state.update { it.copy(notice = id, message = "") } }
    fun language(language: Language) { store.setLanguage(language); _state.update { it.copy(language = language) } }
    fun screen(screen: Screen) { _state.update { it.copy(screen = screen) }; if (screen == Screen.LAUNCHERS) refreshLaunchers() }
    fun filter(filter: PackageFilter) { _state.update { it.copy(packageFilter = filter) } }
    private fun address(host: String, port: String) = DeviceAddress(host.trim(), requireNotNull(port.toIntOrNull()))

    private fun closeAsync(transport: AdbTransport?) {
        if (transport == null) return
        Thread({ runCatching { transport.close() } }, "ADB-RC2-Close").apply { isDaemon = true; start() }
    }

    private fun startTimeout(session: Long, duration: Long) {
        timeoutJob?.cancel()
        timeoutJob = viewModelScope.launch {
            delay(duration)
            if (current(session) && _state.value.busy) resetConnection(Rc2Text.CONNECTION_TIMEOUT)
        }
    }

    private fun stopTimeout() { timeoutJob?.cancel(); timeoutJob = null }

    private fun resetConnection(result: Rc2Text? = null) {
        val next = generation.incrementAndGet()
        stopTimeout()
        operationJob?.cancel(); operationJob = null
        val pending = pendingTransport.getAndSet(null)
        val active = activeTransport.getAndSet(null)
        closeAsync(pending)
        if (active !== pending) closeAsync(active)
        _state.update {
            it.copy(
                session = next, screen = Screen.DEVICE, connection = ConnectionState.DISCONNECTED,
                busy = false, connectedAddress = "", device = DeviceInfo(), packages = emptyList(),
                packageSnapshotValid = false, launchers = LauncherSnapshot(), transfer = null,
                pendingExport = null, settingValue = null, diagnostics = "", settingsBackup = "", shellOutput = "",
                message = "", notice = result
            )
        }
    }

    fun disconnect() = resetConnection()
    fun cancelConnection() { if (_state.value.connection == ConnectionState.CONNECTING) resetConnection(Rc2Text.CONNECTION_CANCELLED) }
    fun cancelTransfer() { if (_state.value.transfer != null) resetConnection(Rc2Text.TRANSFER_CANCELLED) }

    fun connect(host: String, port: String) {
        if (_state.value.busy) return
        val target = runCatching { address(host, port) }.getOrElse { notice(Rc2Text.INVALID_ADDRESS); return }
        resetConnection()
        val session = generation.get()
        _state.update { it.copy(session = session, busy = true, connection = ConnectionState.CONNECTING, connectedAddress = target.toString(), notice = null) }
        startTimeout(session, CONNECT_TIMEOUT)
        operationJob = viewModelScope.launch {
            var candidate: AdbTransport? = null
            try {
                val result = withContext(Dispatchers.IO) {
                    commandLock.withLock {
                        runInterruptible {
                            check(current(session))
                            val connection = NetworkAdbTransport(getApplication())
                            candidate = connection
                            if (!current(session)) { connection.close(); throw CancellationException() }
                            pendingTransport.set(connection)
                            if (!current(session)) { pendingTransport.compareAndSet(connection, null); connection.close(); throw CancellationException() }
                            connection.connect(target)
                            check(current(session))
                            DeviceService(connection).deviceInfo()
                        }
                    }
                }
                if (!current(session)) { closeAsync(candidate); return@launch }
                val connection = requireNotNull(candidate)
                pendingTransport.compareAndSet(connection, null)
                activeTransport.set(connection)
                stopTimeout()
                store.save(SavedDevice(target.host, target.port, model = result.model))
                _state.update { it.copy(connection = ConnectionState.CONNECTED, device = result, busy = false, savedDevices = store.devices(), notice = null) }
                refreshPackages()
            } catch (cancelled: CancellationException) {
                if (activeTransport.get() !== candidate) closeAsync(candidate)
                throw cancelled
            } catch (_: Exception) {
                pendingTransport.compareAndSet(candidate, null)
                closeAsync(candidate)
                if (current(session)) { stopTimeout(); _state.update { it.copy(connection = ConnectionState.ERROR, busy = false, notice = Rc2Text.CONNECTION_FAILED) } }
            }
        }
    }

    fun pair(host: String, port: String, code: String) {
        if (_state.value.busy || _state.value.connection == ConnectionState.CONNECTED) return
        val target = runCatching { address(host, port) }.getOrElse { notice(Rc2Text.INVALID_ADDRESS); return }
        val session = generation.incrementAndGet()
        _state.update { it.copy(session = session, connection = ConnectionState.CONNECTING, busy = true, connectedAddress = target.toString(), notice = null) }
        startTimeout(session, CONNECT_TIMEOUT)
        operationJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    commandLock.withLock {
                        runInterruptible {
                            check(current(session))
                            NetworkAdbTransport(getApplication()).use { candidate ->
                                pendingTransport.set(candidate)
                                try { check(current(session)); candidate.pair(target, code) }
                                finally { pendingTransport.compareAndSet(candidate, null) }
                            }
                        }
                    }
                }
                if (current(session)) {
                    stopTimeout()
                    _state.update { it.copy(busy = false, connectedAddress = "", connection = ConnectionState.DISCONNECTED, notice = Rc2Text.PAIRED) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (current(session)) { stopTimeout(); _state.update { it.copy(busy = false, connection = ConnectionState.ERROR, notice = Rc2Text.PAIR_FAILED) } }
            }
        }
    }

    fun removeSaved(device: SavedDevice) { store.remove(device); _state.update { it.copy(savedDevices = store.devices()) } }

    private fun <T> execute(timeout: Long = COMMAND_TIMEOUT, failure: Rc2Text = Rc2Text.FAILED, transfer: TransferProgress? = null, action: (DeviceService) -> T, success: (T) -> Unit) {
        val snapshot = _state.value
        if (snapshot.busy || snapshot.connection != ConnectionState.CONNECTED) return
        val active = activeTransport.get() ?: return
        val session = generation.get()
        _state.update { it.copy(busy = true, transfer = transfer, notice = null, message = "") }
        startTimeout(session, timeout)
        operationJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    commandLock.withLock {
                        runInterruptible {
                            check(current(session) && activeTransport.get() === active)
                            action(DeviceService(active))
                        }
                    }
                }
                if (current(session) && activeTransport.get() === active) {
                    stopTimeout()
                    _state.update { it.copy(busy = false, transfer = null) }
                    success(result)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (current(session) && activeTransport.get() === active) {
                    stopTimeout()
                    _state.update { it.copy(busy = false, transfer = null, notice = if (error is Rc2Exception) error.textId else failure) }
                }
            }
        }
    }

    fun refreshPackages(completionNotice: Rc2Text? = null) {
        if (_state.value.busy || _state.value.connection != ConnectionState.CONNECTED) return
        _state.update { it.copy(packageSnapshotValid = false) }
        execute(failure = Rc2Text.REFRESH_FAILED, action = { it.packages() }, success = { packages ->
            _state.update { it.copy(packages = packages, packageSnapshotValid = true, notice = completionNotice) }
            if (_state.value.screen == Screen.LAUNCHERS) refreshLaunchers(completionNotice)
        })
    }

    fun packageOperation(app: AppPackage, operation: PackageOperation) {
        val snapshot = _state.value
        if (snapshot.busy || !snapshot.packageSnapshotValid || app !in snapshot.packages) return
        _state.update { it.copy(packageSnapshotValid = false) }
        execute(action = { s -> s.packageOperation(app, operation); s.packages() }, success = { packages ->
            _state.update { it.copy(packages = packages, packageSnapshotValid = true, notice = Rc2Text.DONE) }
        })
    }

    private fun progressReporter(session: Long, kind: TransferKind, name: String): (Long, Long) -> Unit {
        var lastUpdate = 0L
        return { done, total ->
            if (!current(session) || Thread.currentThread().isInterrupted) throw CancellationException()
            val now = SystemClock.elapsedRealtime()
            if (now - lastUpdate >= 100L || done == total || done == 0L) {
                lastUpdate = now
                _state.update { s -> if (s.session != session || !s.busy) s else s.copy(transfer = TransferProgress(kind, name, done, total)) }
            }
        }
    }

    fun installApk(uri: Uri, pickerSession: Long) {
        if (!current(pickerSession)) { notice(Rc2Text.WRONG_SESSION); return }
        val session = generation.get()
        execute(timeout = TRANSFER_TIMEOUT, failure = Rc2Text.INSTALL_FAILED, transfer = TransferProgress(TransferKind.PREPARING, "APK"), action = { service ->
            val prep = progressReporter(session, TransferKind.PREPARING, "APK")
            documents.withApkInput(uri, { prep(it, 0L) }) { input, size, name ->
                service.installApk(input, size, progressReporter(session, TransferKind.INSTALL, name))
            }
        }, success = { refreshPackages(Rc2Text.INSTALL_OK) })
    }

    fun prepareExport(app: AppPackage) {
        val snapshot = _state.value
        if (!snapshot.packageSnapshotValid || app !in snapshot.packages || snapshot.pendingExport != null) return
        val session = generation.get()
        execute(failure = Rc2Text.EXPORT_FAILED, action = { it.apkParts(app.name) }, success = { parts ->
            _state.update { it.copy(pendingExport = ApkExportPlan(app.name, parts, session, UUID.randomUUID().toString())) }
        })
    }

    fun cancelExportPicker() = _state.update { it.copy(pendingExport = null) }

    fun exportApk(uri: Uri, requestId: String) {
        val plan = _state.value.pendingExport ?: return
        if (plan.requestId != requestId || !current(plan.session)) { cancelExportPicker(); notice(Rc2Text.WRONG_SESSION); return }
        if (_state.value.busy) return
        cancelExportPicker()
        execute(timeout = TRANSFER_TIMEOUT, failure = Rc2Text.EXPORT_FAILED, transfer = TransferProgress(TransferKind.EXPORT, plan.fileName, total = plan.totalSize), action = { service ->
            documents.writeDocument(uri) { service.exportApk(plan, it, progressReporter(plan.session, TransferKind.EXPORT, plan.fileName)) }
        }, success = { notice(Rc2Text.EXPORT_OK) })
    }

    fun refreshLaunchers(completionNotice: Rc2Text? = null) {
        if (_state.value.busy || _state.value.connection != ConnectionState.CONNECTED) return
        _state.update { it.copy(launchers = LauncherSnapshot()) }
        execute(failure = Rc2Text.LAUNCHER_UNAVAILABLE, action = { it.launcherSnapshot() }, success = { s -> _state.update { it.copy(launchers = s, notice = completionNotice) } })
    }

    fun setDefaultLauncher(launcher: LauncherActivity) = execute(failure = Rc2Text.LAUNCHER_FAILED, action = { it.setDefaultLauncher(launcher) }, success = { s -> _state.update { it.copy(launchers = s, notice = Rc2Text.LAUNCHER_CHANGED) } })

    fun launcherEnabled(launcher: LauncherActivity, enable: Boolean) {
        if (_state.value.busy) return
        _state.update { it.copy(packageSnapshotValid = false) }
        execute(failure = Rc2Text.LAUNCHER_FAILED, action = { s -> s.changeLauncherEnabled(launcher, enable) to s.packages() }, success = { res ->
            _state.update { it.copy(launchers = res.first, packages = res.second, packageSnapshotValid = true, notice = Rc2Text.DONE) }
        })
    }

    private fun operation(action: (DeviceService) -> Unit) = execute(action = action, success = { notice(Rc2Text.DONE) })
    fun adGuard() = operation { it.setAdGuardDns() }
    fun automaticDns() = operation { it.setAutomaticDns() }
    fun animation(value: String) = operation { it.setAnimationScale(value) }
    fun density(value: Int) = operation { it.setDensity(value) }
    fun resetDensity() = operation { it.resetDensity() }
    fun refreshRate(value: Int) = operation { it.setRefreshRate(value) }
    fun forceIdle() = operation { it.forceIdle() }
    fun releaseIdle() = operation { it.releaseIdle() }
    fun key(code: Int) = operation { it.sendKey(code) }
    fun sendText(text: String) = operation { it.sendText(text) }
    fun captivePortal(preset: CaptivePortalPreset) = operation { it.captivePortal(preset) }
    fun settingKeys(namespace: SettingsNamespace): List<String> = DeviceService.editableSettings[namespace.commandName].orEmpty().sorted()

    fun readSetting(namespace: SettingsNamespace, key: String) = execute(failure = Rc2Text.SETTING_FAILED, action = { it.readSetting(namespace.commandName, key) }, success = { v -> _state.update { it.copy(settingValue = SettingValue(namespace, key, v)) } })
    fun writeSetting(namespace: SettingsNamespace, key: String, value: String) = execute(failure = Rc2Text.SETTING_FAILED, action = { s -> s.writeSetting(namespace.commandName, key, value.trim()); s.readSetting(namespace.commandName, key) }, success = { actual -> _state.update { it.copy(settingValue = SettingValue(namespace, key, actual), notice = Rc2Text.DONE) } })

    fun reboot(action: PowerAction) = execute(timeout = 20_000L, failure = Rc2Text.FAILED, action = { service ->
        try { service.reboot(action); Rc2Text.REBOOT_REQUESTED }
        catch (e: Exception) { if (e is java.io.IOException || e.message.orEmpty().contains("Incomplete ADB", true)) Rc2Text.REBOOT_UNKNOWN else throw e }
    }, success = { resetConnection(it) })

    fun diagnostic(type: Int) = execute(action = { s -> when (type) { 0 -> s.hardwareReport(); 1 -> s.expressReport(); 2 -> s.crashReport(); 3 -> s.anrReport(); else -> error("Unknown") } }, success = { r -> _state.update { it.copy(diagnostics = r) } })
    fun backupSettings() = execute(action = { it.settingsBackup() }, success = { b -> _state.update { it.copy(settingsBackup = b) } })

    fun runShell(command: String) {
        val clean = command.trim()
        if (clean.isEmpty()) return
        execute(action = { it.runCustomShell(clean) }, success = { output ->
            val entry = "$ $clean\n${output.ifBlank { "[OK]" }}"
            _state.update { s ->
                val combined = if (s.shellOutput.isBlank()) entry else "${s.shellOutput}\n\n$entry"
                s.copy(shellOutput = combined.takeLast(16_000))
            }
        })
    }

    fun clearShell() = _state.update { it.copy(shellOutput = "") }

    override fun onCleared() {
        generation.incrementAndGet(); stopTimeout(); operationJob?.cancel()
        closeAsync(pendingTransport.getAndSet(null)); closeAsync(activeTransport.getAndSet(null))
        super.onCleared()
    }
}
