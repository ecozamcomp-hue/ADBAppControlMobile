package com.adbappcontrol.mobile

enum class Language { RU, EN, ZH }
enum class Screen { DEVICE, APPS, TWEAKS, REMOTE, DIAGNOSTICS, LAUNCHERS }
enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED, ERROR }
enum class PackageFilter { ALL, THIRD_PARTY, SYSTEM, DISABLED }
enum class PackageOperation { FREEZE, ENABLE, UNINSTALL, RESTORE, CLEAR_CACHE }
enum class SafetyLevel { CRITICAL, CAUTION, SAFE }
enum class TransportType { WIFI, WIRELESS_PAIRING, USB }
enum class TransferKind { PREPARING, INSTALL, EXPORT }
enum class CaptivePortalPreset { GOOGLE, DISABLED, RESET }
enum class PowerAction { REBOOT, RECOVERY, BOOTLOADER }
enum class SettingsNamespace(val commandName: String) { SYSTEM("system"), SECURE("secure"), GLOBAL("global") }

data class DeviceAddress(val host: String, val port: Int) {
    init {
        require(port in 1..65535)
        val parts = host.split(".")
        require(parts.size == 4)
        require(parts.all { it.isNotEmpty() && it.length <= 3 && it.all { c -> c in '0'..'9' } && it.toIntOrNull() in 0..255 })
    }
    override fun toString(): String = "$host:$port"
}

data class SavedDevice(val host: String, val port: Int, val alias: String = "", val model: String = "")
data class DeviceInfo(val model: String = "", val manufacturer: String = "", val android: String = "", val sdk: Int = 0, val product: String = "", val fingerprint: String = "")
data class AppPackage(val name: String, val system: Boolean, val disabled: Boolean)

data class LauncherActivity(val packageName: String, val activityName: String, val system: Boolean, val enabled: Boolean, val isDefault: Boolean) {
    val component: String get() = "$packageName/$activityName"
}

data class LauncherSnapshot(val activities: List<LauncherActivity> = emptyList(), val defaultComponent: String? = null, val verified: Boolean = false) {
    val activePackages: Set<String> get() = activities.filter { it.enabled }.map { it.packageName }.toSet()
}

data class TransferProgress(val kind: TransferKind, val fileName: String, val transferred: Long = 0L, val total: Long = 0L) {
    val fraction: Float get() = if (total <= 0L) 0f else (transferred.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
}

data class ApkPart(val path: String, val fileName: String, val size: Long)
data class ApkExportPlan(val packageName: String, val parts: List<ApkPart>, val session: Long, val requestId: String) {
    val split: Boolean get() = parts.size > 1
    val fileName: String get() = if (split) "$packageName.apks" else "$packageName.apk"
    val totalSize: Long get() = parts.sumOf { it.size }
}

data class SettingValue(val namespace: SettingsNamespace, val key: String, val value: String)

data class UiState(
    val language: Language = Language.EN,
    val screen: Screen = Screen.DEVICE,
    val connection: ConnectionState = ConnectionState.DISCONNECTED,
    val connectedAddress: String = "",
    val device: DeviceInfo = DeviceInfo(),
    val savedDevices: List<SavedDevice> = emptyList(),
    val packages: List<AppPackage> = emptyList(),
    val packageFilter: PackageFilter = PackageFilter.ALL,
    val busy: Boolean = false,
    val message: String = "",
    val notice: Rc2Text? = null,
    val diagnostics: String = "",
    val settingsBackup: String = "",
    val shellOutput: String = "",
    val packageSnapshotValid: Boolean = false,
    val launchers: LauncherSnapshot = LauncherSnapshot(),
    val transfer: TransferProgress? = null,
    val pendingExport: ApkExportPlan? = null,
    val settingValue: SettingValue? = null,
    val session: Long = 0L
)
