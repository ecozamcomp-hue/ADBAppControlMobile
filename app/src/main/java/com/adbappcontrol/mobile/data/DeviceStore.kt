package com.adbappcontrol.mobile.data

import android.content.Context
import com.adbappcontrol.mobile.Language
import com.adbappcontrol.mobile.SavedDevice
import org.json.JSONArray
import org.json.JSONObject

class DeviceStore(context: Context) {
    private val prefs = context.getSharedPreferences("adb_appcontrol", Context.MODE_PRIVATE)

    fun language(): Language {
        val value = prefs.getString("ui_language", "EN")
        return Language.entries.firstOrNull { it.name == value } ?: Language.EN
    }

    fun setLanguage(language: Language) {
        prefs.edit().putString("ui_language", language.name).apply()
    }

    fun devices(): List<SavedDevice> {
        val raw = prefs.getString("saved_devices", "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val host = item.optString("host")
                    val port = item.optInt("port")
                    if (host.isBlank() || port !in 1..65535) continue
                    add(SavedDevice(host, port, item.optString("alias"), item.optString("model")))
                }
            }.distinctBy { it.host to it.port }
        }.getOrDefault(emptyList())
    }

    fun save(device: SavedDevice) {
        val existing = devices()
        val previous = existing.firstOrNull { it.host == device.host && it.port == device.port }
        val merged = device.copy(alias = device.alias.ifBlank { previous?.alias.orEmpty() })
        val updated = listOf(merged) + existing.filterNot { it.host == device.host && it.port == device.port }
        write(updated.take(50))
    }

    fun remove(device: SavedDevice) {
        write(devices().filterNot { it.host == device.host && it.port == device.port })
    }

    private fun write(devices: List<SavedDevice>) {
        val array = JSONArray()
        devices.forEach { device ->
            array.put(
                JSONObject()
                    .put("host", device.host)
                    .put("port", device.port)
                    .put("alias", device.alias)
                    .put("model", device.model)
            )
        }
        prefs.edit().putString("saved_devices", array.toString()).apply()
    }
}
