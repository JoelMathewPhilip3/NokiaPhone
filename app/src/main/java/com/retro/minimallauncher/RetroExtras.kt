package com.retro.minimallauncher

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.provider.Settings
import android.widget.Toast
import org.json.JSONObject
import org.json.JSONArray

internal object RetroExtras {
    private var torchOn = false
    fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun next(value: String, options: List<String>) = options[(options.indexOf(value)+1) % options.size]
    fun battery(context: Context) = context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0,100)
    fun color(value: String?) = when(value) { "Green" -> 0xffa9ef98.toInt(); "Amber" -> 0xffffcb74.toInt(); else -> 0xfff1f1f1.toInt() }
    fun torch(context: Context) {
        runCatching {
            val manager = context.getSystemService(CameraManager::class.java)
            val id = manager.cameraIdList.first { manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            manager.setTorchMode(id, !torchOn); torchOn = !torchOn
        }.onFailure { toast(context, "Flashlight unavailable") }
    }
    fun silent(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.isNotificationPolicyAccessGranted) { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); return }
        runCatching { val audio = context.getSystemService(AudioManager::class.java); audio.ringerMode = if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_NORMAL }.onFailure { toast(context, "Silent mode unavailable") }
    }
    private val bools = setOf("haptics", "sounds", "battery", "indicators")
    private val strings = setOf("menu_order", "widget_mode", "clock_size", "clock_font", "clock_color") + (2..9).map { "shortcut_$it" }
    fun export(prefs: SharedPreferences): String {
        val json = JSONObject().put("version", 1)
        prefs.all.forEach { (key,value) -> when { key in bools || key in strings -> json.put(key,value); key == "selected_packages" && value is Set<*> -> json.put(key,JSONArray(value.toList())) } }
        return json.toString(2)
    }
    fun restore(prefs: SharedPreferences, data: String) {
        val json = JSONObject(data); require(json.getInt("version") == 1)
        val edit = prefs.edit()
        bools.forEach { if (json.has(it)) edit.putBoolean(it,json.getBoolean(it)) else edit.remove(it) }
        strings.forEach { if (json.has(it)) edit.putString(it,json.getString(it)) else edit.remove(it) }
        if (json.has("selected_packages")) { val a = json.getJSONArray("selected_packages"); edit.putStringSet("selected_packages", (0 until a.length()).map { a.getString(it) }.toSet()) } else edit.remove("selected_packages")
        edit.apply()
    }
}
