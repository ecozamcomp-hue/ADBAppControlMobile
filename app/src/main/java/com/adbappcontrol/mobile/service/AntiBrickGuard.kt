package com.adbappcontrol.mobile.service

import com.adbappcontrol.mobile.*

object AntiBrickGuard {
    private val validPackage = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)*")
    private val validActivity = Regex("\\.?[A-Za-z_][A-Za-z0-9_.$]*")

    private val criticalPackages = setOf(
        "android", "com.android.systemui", "com.android.settings", "com.android.phone",
        "com.android.server.telecom", "com.android.providers.settings", "com.android.providers.media",
        "com.android.providers.downloads", "com.android.providers.contacts",
        "com.android.packageinstaller", "com.google.android.packageinstaller",
        "com.android.permissioncontroller", "com.google.android.permissioncontroller",
        "com.android.networkstack", "com.google.android.networkstack",
        "com.android.shell", "com.android.bluetooth", "com.android.inputmethod.latin",
        "com.google.android.inputmethod.latin", "com.google.android.gms",
        "com.google.android.gsf", "com.android.vending", "com.google.android.setupwizard",
        "com.android.keychain", "com.android.documentsui", "com.android.externalstorage",
        "com.android.webview", "com.google.android.webview", "com.android.captiveportallogin",
        "com.google.android.captiveportallogin", "com.android.se", "com.android.nfc",
        "com.miui.securitycenter", "com.miui.home", "com.samsung.android.lool",
        "com.huawei.systemmanager", "com.dofun.carsettings", "com.dofun.bt",
        "com.dofun.radio", "com.dofun.variety", "com.adbappcontrol.mobile"
    )

    private val criticalPrefixes = listOf(
        "com.android.providers.", "com.android.networkstack.", "com.android.overlay.",
        "com.android.car.", "com.syu.", "com.tw.", "com.ts.", "com.fyt.",
        "com.qf.", "com.goodocom.", "com.xyauto.", "com.ex.dabplayer.",
        "com.microntek.", "com.hct.", "com.hzb."
    )

    private val criticalKeywords = listOf(
        ".mcu", ".canbus", ".modem", ".ril", ".biometrics", ".fingerprint", ".inputmethod"
    )

    private val knownLauncherPackages = setOf(
        "com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx", "com.android.launcher3"
    )

    fun validName(name: String): Boolean = name.length <= 255 && validPackage.matches(name)
    fun validActivityName(activity: String): Boolean = activity.length <= 512 && validActivity.matches(activity)

    fun critical(name: String): Boolean {
        if (!validName(name)) return true
        if (name in criticalPackages) return true
        if (criticalPrefixes.any { name.startsWith(it) }) return true
        if (criticalKeywords.any { name.contains(it, ignoreCase = true) }) return true
        return false
    }

    fun safetyLevel(app: AppPackage): SafetyLevel {
        if (critical(app.name) || app.name in knownLauncherPackages || app.system) return SafetyLevel.CRITICAL
        return SafetyLevel.SAFE
    }

    fun protected(app: AppPackage): Boolean = safetyLevel(app) == SafetyLevel.CRITICAL

    fun validate(app: AppPackage, operation: PackageOperation) {
        if (!validName(app.name)) throw Rc2Exception(Rc2Text.GUARD_BLOCKED)
        when (operation) {
            PackageOperation.ENABLE, PackageOperation.RESTORE -> return
            PackageOperation.FREEZE, PackageOperation.UNINSTALL, PackageOperation.CLEAR_CACHE -> {
                if (protected(app)) throw Rc2Exception(Rc2Text.GUARD_BLOCKED)
            }
        }
    }

    fun canChangeLauncher(snapshot: LauncherSnapshot, target: LauncherActivity): Boolean {
        if (!snapshot.verified) return false
        if (critical(target.packageName)) return false
        if (!validActivityName(target.activityName)) return false
        if (snapshot.activities.none { it.component == target.component }) return false
        if (snapshot.activePackages.size < 2) return false
        val default = snapshot.activities.firstOrNull { it.isDefault && it.enabled } ?: return false
        if (default.packageName == target.packageName) return false
        return default.packageName in snapshot.activePackages
    }

    fun validateLauncher(snapshot: LauncherSnapshot, target: LauncherActivity) {
        if (!canChangeLauncher(snapshot, target)) throw Rc2Exception(Rc2Text.GUARD_BLOCKED)
    }
}
