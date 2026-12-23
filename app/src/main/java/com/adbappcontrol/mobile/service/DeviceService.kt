package com.adbappcontrol.mobile.service

import com.adbappcontrol.mobile.*
import com.adbappcontrol.mobile.adb.AdbCommandException
import com.adbappcontrol.mobile.adb.AdbTransport
import com.adbappcontrol.mobile.adb.TransferCallback
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DeviceService(private val transport: AdbTransport) {
    companion object {
        private const val MAIN_ACTION = "android.intent.action.MAIN"
        private const val HOME_CATEGORY = "android.intent.category.HOME"
        private const val MAX_PART_SIZE = 8L * 1024L * 1024L * 1024L
        private const val MAX_EXPORT_SIZE = 16L * 1024L * 1024L * 1024L

        val editableSettings = mapOf(
            "global" to setOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale", "private_dns_mode", "private_dns_specifier", "captive_portal_mode"),
            "system" to setOf("screen_brightness", "screen_off_timeout", "peak_refresh_rate", "min_refresh_rate", "accelerometer_rotation", "user_rotation"),
            "secure" to setOf("long_press_timeout", "show_ime_with_hard_keyboard")
        )
    }

    private fun shell(command: String): String = transport.shell(command)
    private fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    fun deviceInfo(): DeviceInfo = DeviceInfo(
        model = shell("getprop ro.product.model").trim(),
        manufacturer = shell("getprop ro.product.manufacturer").trim(),
        android = shell("getprop ro.build.version.release").trim(),
        sdk = shell("getprop ro.build.version.sdk").trim().toIntOrNull() ?: 0,
        product = shell("getprop ro.product.device").trim(),
        fingerprint = shell("getprop ro.build.fingerprint").trim()
    )

    private fun packageSet(flag: String): Set<String> {
        val output = shell("pm list packages $flag --user 0")
        val lines = output.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        require(lines.all { it.startsWith("package:") })
        return lines.map { it.removePrefix("package:") }.onEach { require(AntiBrickGuard.validName(it)) }.toSet()
    }

    fun packages(): List<AppPackage> {
        val all = packageSet("")
        val thirdParty = packageSet("-3")
        val system = packageSet("-s")
        val disabled = packageSet("-d")
        require(all.isNotEmpty())
        require(thirdParty.intersect(system).isEmpty())
        return all.sorted().map { name ->
            AppPackage(name = name, system = name in system || name !in thirdParty, disabled = name in disabled)
        }
    }

    private fun requireUserZero() {
        val current = shell("am get-current-user").trim().toIntOrNull()
        if (current != 0) throw Rc2Exception(Rc2Text.USER_ZERO_ONLY)
    }

    fun packageOperation(app: AppPackage, operation: PackageOperation): String {
        AntiBrickGuard.validate(app, operation)
        val name = app.name
        if (operation == PackageOperation.FREEZE || operation == PackageOperation.UNINSTALL || operation == PackageOperation.ENABLE) {
            val homePackages = queryHomes(includeDisabled = true).map { it.first }.toSet()
            if (name in homePackages) throw Rc2Exception(Rc2Text.GUARD_BLOCKED)
        }
        if (operation != PackageOperation.ENABLE && operation != PackageOperation.RESTORE) {
            val systemPackages = packageSet("-s")
            val thirdPartyPackages = packageSet("-3")
            if (name in systemPackages || name !in thirdPartyPackages) throw Rc2Exception(Rc2Text.GUARD_BLOCKED)
        }
        val command = when (operation) {
            PackageOperation.FREEZE -> "pm disable-user --user 0 $name"
            PackageOperation.ENABLE -> "pm enable --user 0 $name"
            PackageOperation.UNINSTALL -> "pm uninstall --user 0 $name"
            PackageOperation.RESTORE -> "cmd package install-existing --user 0 $name"
            PackageOperation.CLEAR_CACHE -> {
                require(shell("pm help").contains("--cache-only"))
                "pm clear --user 0 --cache-only $name"
            }
        }
        val result = shell(command)
        checkCommandOutput(result)
        when (operation) {
            PackageOperation.FREEZE -> require(name in packageSet("-d"))
            PackageOperation.ENABLE -> require(name in packageSet("") && name !in packageSet("-d"))
            PackageOperation.UNINSTALL -> require(name !in packageSet(""))
            PackageOperation.RESTORE -> require(name in packageSet(""))
            PackageOperation.CLEAR_CACHE -> require(result.contains("Success", ignoreCase = true))
        }
        return result
    }

    private fun checkCommandOutput(result: String) {
        if (result.contains("Failure", ignoreCase = true) || result.contains("Exception", ignoreCase = true) || result.startsWith("Error:")) {
            throw AdbCommandException(result)
        }
    }

    fun installApk(input: InputStream, size: Long, onProgress: TransferCallback) {
        require(size > 0L)
        val result = transport.writeStream(service = "exec:cmd package install -r -S $size", input = input, size = size, onProgress = onProgress)
        val lines = result.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val success = lines.any { it == "Success" }
        val failure = lines.any { it.startsWith("Failure") || it.startsWith("Error:") || it.contains("Exception") }
        if (!success || failure) throw Rc2Exception(Rc2Text.INSTALL_FAILED)
    }

    private fun parseComponent(line: String): Pair<String, String>? {
        val value = line.trim()
        if (value.count { it == '/' } != 1) return null
        val pkg = value.substringBefore("/")
        val raw = value.substringAfter("/")
        if (!AntiBrickGuard.validName(pkg) || !AntiBrickGuard.validActivityName(raw)) return null
        val activity = if (raw.startsWith(".")) pkg + raw else raw
        return pkg to activity
    }

    private fun queryHomes(includeDisabled: Boolean): Set<Pair<String, String>> {
        val flags = if (includeDisabled) "--query-flags 512" else ""
        val response = shell("cmd package query-activities --components --user 0 $flags -a $MAIN_ACTION -c $HOME_CATEGORY")
        val lines = response.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
        if (lines.isEmpty() || lines.any { it.contains("No activities found", ignoreCase = true) }) throw Rc2Exception(Rc2Text.LAUNCHER_UNAVAILABLE)
        return lines.map { parseComponent(it) ?: throw Rc2Exception(Rc2Text.LAUNCHER_UNAVAILABLE) }.toSet()
    }

    private fun resolveDefaultHome(): String? {
        val output = shell("cmd package resolve-activity --brief --user 0 -a $MAIN_ACTION -c $HOME_CATEGORY")
        val component = output.lineSequence().mapNotNull { parseComponent(it) }.toList().singleOrNull() ?: return null
        return "${component.first}/${component.second}"
    }

    fun launcherSnapshot(): LauncherSnapshot {
        requireUserZero()
        val active = queryHomes(includeDisabled = false)
        val all = queryHomes(includeDisabled = true)
        require(all.containsAll(active))
        val disabled = packageSet("-d")
        val system = packageSet("-s")
        val default = resolveDefaultHome()
        val activities = all.map { (pkg, activity) ->
            val component = "$pkg/$activity"
            LauncherActivity(pkg, activity, pkg in system, (pkg to activity) in active && pkg !in disabled, component == default)
        }.sortedWith(compareByDescending<LauncherActivity> { it.isDefault }.thenBy { it.packageName }.thenBy { it.activityName })
        val verified = activities.count { it.enabled && it.isDefault } == 1
        return LauncherSnapshot(activities, default.takeIf { verified }, verified)
    }

    fun setDefaultLauncher(selected: LauncherActivity): LauncherSnapshot {
        val before = launcherSnapshot()
        val target = before.activities.firstOrNull { it.component == selected.component && it.enabled } ?: throw Rc2Exception(Rc2Text.LAUNCHER_FAILED)
        require(AntiBrickGuard.validName(target.packageName) && AntiBrickGuard.validActivityName(target.activityName))
        checkCommandOutput(shell("cmd package set-home-activity --user 0 ${quote(target.component)}"))
        val after = launcherSnapshot()
        if (!after.verified || after.defaultComponent != target.component) throw Rc2Exception(Rc2Text.LAUNCHER_FAILED)
        shell("input keyevent 3")
        return after
    }

    fun changeLauncherEnabled(selected: LauncherActivity, enable: Boolean): LauncherSnapshot {
        val before = launcherSnapshot()
        val target = before.activities.firstOrNull { it.component == selected.component } ?: throw Rc2Exception(Rc2Text.LAUNCHER_FAILED)
        AntiBrickGuard.validateLauncher(before, target)
        if (target.enabled == enable) return before
        val command = if (enable) "pm enable --user 0 ${target.packageName}" else "pm disable-user --user 0 ${target.packageName}"
        checkCommandOutput(shell(command))
        val after = launcherSnapshot()
        val updated = after.activities.firstOrNull { it.component == target.component }
        if (updated == null || updated.enabled != enable || !after.verified || after.defaultComponent != before.defaultComponent) {
            if (!enable) runCatching { shell("pm enable --user 0 ${target.packageName}") }
            throw Rc2Exception(Rc2Text.LAUNCHER_FAILED)
        }
        return after
    }

    private fun validatedApkPath(path: String): String {
        require(path.startsWith("/") && path.endsWith(".apk", true) && path.length in 5..4096)
        require(path.none { it == '\n' || it == '\r' || it == '\u0000' } && path.split("/").none { it == ".." || it == "." })
        val allowedRoots = listOf("/data/app/", "/system/", "/system_ext/", "/product/", "/vendor/", "/odm/", "/apex/", "/mnt/expand/")
        require(allowedRoots.any { path.startsWith(it) })
        return path
    }

    fun apkParts(packageName: String): List<ApkPart> {
        require(AntiBrickGuard.validName(packageName))
        val lines = shell("pm path --user 0 $packageName").lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        require(lines.size in 1..256)
        val paths = lines.map { require(it.startsWith("package:")); validatedApkPath(it.removePrefix("package:")) }.distinct()
        val parts = paths.map { path ->
            val size = shell("stat -c %s ${quote(path)}").trim().toLongOrNull() ?: error("Unknown APK size")
            require(size in 1..MAX_PART_SIZE)
            val name = path.substringAfterLast("/")
            require(name.matches(Regex("[A-Za-z0-9_.+-]+\\.apk")))
            ApkPart(path, name, size)
        }
        require(parts.map { it.fileName }.distinct().size == parts.size && parts.sumOf { it.size } <= MAX_EXPORT_SIZE)
        return parts
    }

    private fun remoteSha256(path: String): String {
        val hash = shell("sha256sum ${quote(path)}").trim().substringBefore(" ").lowercase()
        require(hash.matches(Regex("[0-9a-f]{64}")))
        return hash
    }

    private fun copyApk(part: ApkPart, output: OutputStream, progress: (Long) -> Unit) {
        val path = validatedApkPath(part.path)
        val expectedHash = remoteSha256(path)
        val digest = MessageDigest.getInstance("SHA-256")
        val digestOutput = DigestOutputStream(output, digest)
        val copied = transport.readStream("exec:cat ${quote(path)}", digestOutput, part.size) { t, _ -> progress(t) }
        require(copied == part.size)
        digestOutput.flush()
        val actualHash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
        require(actualHash == expectedHash)
    }

    fun exportApk(plan: ApkExportPlan, destination: OutputStream, onProgress: TransferCallback) {
        val current = apkParts(plan.packageName)
        require(current == plan.parts)
        var completed = 0L
        val total = plan.totalSize
        onProgress(0L, total)
        if (!plan.split) {
            copyApk(current.single(), destination) { onProgress(it, total) }
            destination.flush()
            return
        }
        ZipOutputStream(destination).use { zip ->
            zip.setLevel(0)
            for (part in current) {
                zip.putNextEntry(ZipEntry(part.fileName))
                copyApk(part, zip) { onProgress(completed + it, total) }
                zip.closeEntry()
                completed += part.size
            }
            val metadata = JSONObject().put("schema", 1).put("packageName", plan.packageName).put("createdAt", System.currentTimeMillis()).put("partCount", current.size)
            zip.putNextEntry(ZipEntry("metadata.json"))
            zip.write(metadata.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.finish()
            onProgress(total, total)
        }
    }

    fun setAdGuardDns() {
        require(shell("getprop ro.build.version.sdk").trim().toInt() >= 28)
        shell("settings put global private_dns_specifier dns.adguard-dns.com")
        shell("settings put global private_dns_mode hostname")
        require(readSetting("global", "private_dns_mode") == "hostname" && readSetting("global", "private_dns_specifier") == "dns.adguard-dns.com")
    }

    fun setAutomaticDns() {
        shell("settings put global private_dns_mode opportunistic")
        require(readSetting("global", "private_dns_mode") == "opportunistic")
    }

    fun setAnimationScale(value: String) {
        require(value in setOf("0", "0.5", "1", "1.5", "2"))
        listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale").forEach { writeSetting("global", it, value) }
    }

    fun setDensity(dpi: Int) { require(dpi in 120..960); shell("wm density $dpi") }
    fun resetDensity() { shell("wm density reset") }
    fun setRefreshRate(hz: Int) { require(hz in setOf(60, 90, 120, 144)); writeSetting("system", "peak_refresh_rate", hz.toString()) }
    fun forceIdle() { shell("dumpsys deviceidle force-idle") }
    fun releaseIdle() { shell("dumpsys deviceidle unforce") }

    fun captivePortal(preset: CaptivePortalPreset) {
        val keys = listOf("captive_portal_http_url", "captive_portal_https_url", "captive_portal_mode")
        val original = keys.associateWith { shell("settings get global $it").trim() }
        val updates: Map<String, String?> = when (preset) {
            CaptivePortalPreset.GOOGLE -> linkedMapOf("captive_portal_http_url" to "http://connectivitycheck.gstatic.com/generate_204", "captive_portal_https_url" to "https://www.google.com/generate_204", "captive_portal_mode" to "1")
            CaptivePortalPreset.DISABLED -> mapOf("captive_portal_mode" to "0")
            CaptivePortalPreset.RESET -> keys.associateWith { null }
        }
        val changed = mutableListOf<String>()
        try {
            updates.forEach { (key, value) ->
                changed += key
                if (value == null) shell("settings delete global $key") else shell("settings put global $key ${quote(value)}")
                require(shell("settings get global $key").trim() == (value ?: "null"))
            }
        } catch (error: Exception) {
            changed.asReversed().forEach { key ->
                val prev = original.getValue(key)
                runCatching { if (prev == "null") shell("settings delete global $key") else shell("settings put global $key ${quote(prev)}") }
            }
            throw error
        }
    }

    private val validSettingKey = Regex("[a-zA-Z0-9_.-]{1,128}")

    fun readSetting(namespace: String, key: String): String {
        require(validSettingKey.matches(key))
        return shell("settings get $namespace $key").trim()
    }

    fun writeSetting(namespace: String, key: String, value: String) {
        if (!validSettingKey.matches(key) || value.length > 253) throw Rc2Exception(Rc2Text.SETTING_FAILED)
        if (key in editableSettings[namespace].orEmpty()) {
            val valid = when (key) {
                "window_animation_scale", "transition_animation_scale", "animator_duration_scale" -> value in setOf("0", "0.5", "1", "1.5", "2")
                "private_dns_mode" -> value in setOf("off", "opportunistic", "hostname")
                "private_dns_specifier" -> value.length in 1..253 && value.matches(Regex("[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?")) && !value.contains("..")
                "captive_portal_mode" -> value in setOf("0", "1", "2")
                "screen_brightness" -> value.toIntOrNull() in 1..255
                "screen_off_timeout" -> value.toLongOrNull() in 15_000L..3_600_000L
                "peak_refresh_rate", "min_refresh_rate" -> value in setOf("30", "60", "90", "120", "144")
                "accelerometer_rotation", "show_ime_with_hard_keyboard" -> value == "0" || value == "1"
                "user_rotation" -> value.toIntOrNull() in 0..3
                "long_press_timeout" -> value.toIntOrNull() in 250..2000
                else -> true
            }
            if (!valid) throw Rc2Exception(Rc2Text.SETTING_FAILED)
        }
        shell("settings put $namespace $key ${quote(value)}")
        val actual = readSetting(namespace, key)
        if (actual != value && !(actual.toDoubleOrNull() != null && actual.toDoubleOrNull() == value.toDoubleOrNull())) throw Rc2Exception(Rc2Text.SETTING_FAILED)
    }

    fun runCustomShell(command: String): String {
        val clean = command.trim()
        require(clean.isNotEmpty())
        return try {
            shell(clean)
        } catch (e: AdbCommandException) {
            e.message ?: "Command failed"
        }
    }

    fun settingsBackup(): String {
        val root = JSONObject().put("schema", 1).put("appVersion", BuildConfig.VERSION_NAME).put("createdAt", System.currentTimeMillis()).put("fingerprint", shell("getprop ro.build.fingerprint").trim())
        val namespaces = JSONObject()
        editableSettings.forEach { (ns, keys) ->
            val values = JSONObject()
            keys.sorted().forEach { k -> val v = readSetting(ns, k); values.put(k, if (v == "null") JSONObject.NULL else v) }
            namespaces.put(ns, values)
        }
        return root.put("settings", namespaces).toString(2)
    }

    fun sendKey(keycode: Int) { require(keycode in setOf(3, 4, 19, 20, 21, 22, 23, 24, 25, 66, 67, 82, 85, 86, 87, 88, 164)); shell("input keyevent $keycode") }
    fun sendText(text: String) { require(text.length in 1..200 && text.matches(Regex("[a-zA-Z0-9 .,@_-]+"))); shell("input text ${quote(text.replace(" ", "%s"))}") }
    fun reboot(action: PowerAction) { shell(when (action) { PowerAction.REBOOT -> "reboot"; PowerAction.RECOVERY -> "reboot recovery"; PowerAction.BOOTLOADER -> "reboot bootloader" }) }

    private fun diagnostic(command: String): String = runCatching { shell(command) }.getOrElse { "[N/A]" }
    fun hardwareReport(): String = buildString {
        appendLine("=== DEVICE ==="); appendLine(diagnostic("getprop ro.product.manufacturer")); appendLine(diagnostic("getprop ro.product.model")); appendLine(diagnostic("getprop ro.build.fingerprint")); appendLine()
        appendLine("=== KERNEL ==="); appendLine(diagnostic("uname -a")); appendLine()
        appendLine("=== CPU ==="); appendLine(diagnostic("cat /proc/cpuinfo")); appendLine()
        appendLine("=== MEMORY ==="); appendLine(diagnostic("cat /proc/meminfo")); appendLine()
        appendLine("=== STORAGE ==="); appendLine(diagnostic("df -k /data")); appendLine()
        appendLine("=== BATTERY ==="); appendLine(diagnostic("dumpsys battery")); appendLine()
        appendLine("=== DISPLAY ==="); appendLine(diagnostic("wm size")); appendLine(diagnostic("wm density"))
    }
    fun expressReport(): String = buildString {
        appendLine("=== EXPRESS TEST ==="); appendLine(diagnostic("getprop ro.build.version.release")); appendLine(diagnostic("getprop ro.build.version.security_patch")); appendLine()
        appendLine("=== UPTIME ==="); appendLine(diagnostic("uptime")); appendLine()
        appendLine("=== STORAGE ==="); appendLine(diagnostic("df -k /data")); appendLine()
        appendLine("=== BATTERY ==="); appendLine(diagnostic("dumpsys battery")); appendLine()
        appendLine("=== MEMORY ==="); appendLine(diagnostic("head -n 12 /proc/meminfo"))
    }
    fun crashReport(): String = diagnostic("logcat -b crash -d -t 200")
    fun anrReport(): String = diagnostic("dumpsys activity lastanr")
}
