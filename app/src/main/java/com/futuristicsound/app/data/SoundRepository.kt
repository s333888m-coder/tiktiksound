package com.futuristicsound.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.futuristicsound.app.model.CapturedSystemEvent
import com.futuristicsound.app.model.CustomEventRule
import com.futuristicsound.app.model.SoundConfig
import com.futuristicsound.app.model.SoundEventType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

class SoundRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("futuristic_sound_v2_prefs", Context.MODE_PRIVATE)

    private val _masterEnabled = MutableStateFlow(prefs.getBoolean(KEY_MASTER_ENABLED, true))
    val masterEnabled: StateFlow<Boolean> = _masterEnabled.asStateFlow()

    private val _masterVolume = MutableStateFlow(prefs.getFloat(KEY_MASTER_VOLUME, 1.0f))
    val masterVolume: StateFlow<Float> = _masterVolume.asStateFlow()

    // Default TRUE: plays on Media channel so HyperOS muted system-touch sounds NEVER silence our app!
    private val _useMediaChannel = MutableStateFlow(prefs.getBoolean(KEY_USE_MEDIA_CHANNEL, true))
    val useMediaChannel: StateFlow<Boolean> = _useMediaChannel.asStateFlow()

    private val _respectSilentMode = MutableStateFlow(prefs.getBoolean(KEY_RESPECT_SILENT, false))
    val respectSilentMode: StateFlow<Boolean> = _respectSilentMode.asStateFlow()

    private val _edgeGestureHelper = MutableStateFlow(prefs.getBoolean(KEY_EDGE_HELPER, true))
    val edgeGestureHelper: StateFlow<Boolean> = _edgeGestureHelper.asStateFlow()

    private val _debugCatcherEnabled = MutableStateFlow(prefs.getBoolean(KEY_DEBUG_CATCHER, false))
    val debugCatcherEnabled: StateFlow<Boolean> = _debugCatcherEnabled.asStateFlow()

    private val _configs = MutableStateFlow(loadAllConfigs())
    val configs: StateFlow<Map<String, SoundConfig>> = _configs.asStateFlow()

    private val _customRules = MutableStateFlow(loadCustomRules())
    val customRules: StateFlow<List<CustomEventRule>> = _customRules.asStateFlow()

    private val _capturedEvents = MutableStateFlow<List<CapturedSystemEvent>>(emptyList())
    val capturedEvents: StateFlow<List<CapturedSystemEvent>> = _capturedEvents.asStateFlow()

    private val _lastPlayedLabel = MutableStateFlow("Ready — Tap any sound or perform a gesture")
    val lastPlayedLabel: StateFlow<String> = _lastPlayedLabel.asStateFlow()

    private var eventSeq = 0L

    fun setMasterEnabled(enabled: Boolean) {
        _masterEnabled.value = enabled
        prefs.edit().putBoolean(KEY_MASTER_ENABLED, enabled).apply()
    }

    fun setMasterVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        _masterVolume.value = clamped
        prefs.edit().putFloat(KEY_MASTER_VOLUME, clamped).apply()
    }

    fun setUseMediaChannel(useMedia: Boolean) {
        _useMediaChannel.value = useMedia
        prefs.edit().putBoolean(KEY_USE_MEDIA_CHANNEL, useMedia).apply()
    }

    fun setRespectSilentMode(respect: Boolean) {
        _respectSilentMode.value = respect
        prefs.edit().putBoolean(KEY_RESPECT_SILENT, respect).apply()
    }

    fun setEdgeGestureHelper(enabled: Boolean) {
        _edgeGestureHelper.value = enabled
        prefs.edit().putBoolean(KEY_EDGE_HELPER, enabled).apply()
    }

    fun setDebugCatcherEnabled(enabled: Boolean) {
        _debugCatcherEnabled.value = enabled
        prefs.edit().putBoolean(KEY_DEBUG_CATCHER, enabled).apply()
    }

    fun setLastPlayed(label: String) {
        _lastPlayedLabel.value = label
    }

    fun getConfig(eventType: SoundEventType): SoundConfig {
        return _configs.value[eventType.id] ?: defaultConfig(eventType)
    }

    fun updateConfig(config: SoundConfig) {
        val updated = _configs.value.toMutableMap()
        updated[config.eventId] = config
        _configs.value = updated
        saveConfig(config)
    }

    /**
     * Copies a user-selected audio file into internal storage so Android 15
     * NEVER revokes URI permissions after reboot or HyperOS sleep!
     */
    fun importCustomAudio(uri: Uri, keyPrefix: String): Pair<String, String>? {
        return try {
            val displayName = resolveDisplayName(uri)
            val ext = displayName.substringAfterLast('.', "mp3").take(6).lowercase()
            val dir = File(context.filesDir, "custom_sounds")
            if (!dir.exists()) dir.mkdirs()
            val safeKey = keyPrefix.replace(Regex("[^a-zA-Z0-9_]"), "_")
            val destFile = File(dir, "${safeKey}_${System.currentTimeMillis()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            Pair(destFile.absolutePath, displayName)
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && idx >= 0) cursor.getString(idx) else "CustomAudio.mp3"
            } ?: "CustomAudio.mp3"
        } catch (_: Exception) {
            "CustomAudio.mp3"
        }
    }

    fun addCustomRule(rule: CustomEventRule) {
        val updated = listOf(rule) + _customRules.value.filterNot { it.id == rule.id }
        _customRules.value = updated
        saveCustomRules(updated)
    }

    fun updateCustomRule(rule: CustomEventRule) {
        val updated = _customRules.value.map { if (it.id == rule.id) rule else it }
        _customRules.value = updated
        saveCustomRules(updated)
    }

    fun deleteCustomRule(ruleId: String) {
        val updated = _customRules.value.filterNot { it.id == ruleId }
        _customRules.value = updated
        saveCustomRules(updated)
    }

    fun recordCapturedEvent(
        eventType: Int,
        eventTypeName: String,
        packageName: String,
        className: String,
        windowTitle: String,
        text: String,
        contentDesc: String,
        matchedAction: String?
    ): CapturedSystemEvent {
        val ev = CapturedSystemEvent(
            id = ++eventSeq,
            timestamp = System.currentTimeMillis(),
            eventType = eventType,
            eventTypeName = eventTypeName,
            packageName = packageName,
            className = className,
            windowTitle = windowTitle.take(60),
            text = text.take(80),
            contentDesc = contentDesc.take(80),
            matchedAction = matchedAction
        )
        _capturedEvents.value = (listOf(ev) + _capturedEvents.value).take(80)
        return ev
    }

    fun clearCapturedEvents() {
        _capturedEvents.value = emptyList()
    }

    private fun defaultConfig(type: SoundEventType) = SoundConfig(
        eventId = type.id,
        enabled = type.defaultEnabled,
        volume = type.defaultVolume,
        pitch = 1.0f,
        presetId = type.defaultPreset.id,
        customFilePath = null,
        customFileName = null
    )

    private fun loadAllConfigs(): Map<String, SoundConfig> {
        val map = mutableMapOf<String, SoundConfig>()
        for (type in SoundEventType.entries) {
            val raw = prefs.getString("cfg_${type.id}", null)
            if (raw != null) {
                try {
                    val obj = JSONObject(raw)
                    map[type.id] = SoundConfig(
                        eventId = type.id,
                        enabled = obj.optBoolean("enabled", type.defaultEnabled),
                        volume = obj.optDouble("volume", type.defaultVolume.toDouble()).toFloat(),
                        pitch = obj.optDouble("pitch", 1.0).toFloat(),
                        presetId = obj.optString("presetId", type.defaultPreset.id),
                        customFilePath = obj.optString("customFilePath", "").ifBlank { null },
                        customFileName = obj.optString("customFileName", "").ifBlank { null }
                    )
                } catch (_: Exception) {
                    map[type.id] = defaultConfig(type)
                }
            } else {
                map[type.id] = defaultConfig(type)
            }
        }
        return map
    }

    private fun saveConfig(config: SoundConfig) {
        val obj = JSONObject().apply {
            put("enabled", config.enabled)
            put("volume", config.volume.toDouble())
            put("pitch", config.pitch.toDouble())
            put("presetId", config.presetId)
            put("customFilePath", config.customFilePath ?: "")
            put("customFileName", config.customFileName ?: "")
        }
        prefs.edit().putString("cfg_${config.eventId}", obj.toString()).apply()
    }

    private fun loadCustomRules(): List<CustomEventRule> {
        val raw = prefs.getString(KEY_CUSTOM_RULES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<CustomEventRule>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    CustomEventRule(
                        id = o.getString("id"),
                        label = o.getString("label"),
                        packageName = o.optString("packageName", ""),
                        classNameContains = o.optString("classNameContains", ""),
                        windowTitleContains = o.optString("windowTitleContains", ""),
                        eventTypeMask = o.optInt("eventTypeMask", 0),
                        textOrDescContains = o.optString("textOrDescContains", ""),
                        targetEventId = o.optString("targetEventId", "").ifBlank { null },
                        presetId = o.optString("presetId", "neural_click"),
                        volume = o.optDouble("volume", 0.92).toFloat(),
                        customFilePath = o.optString("customFilePath", "").ifBlank { null },
                        customFileName = o.optString("customFileName", "").ifBlank { null },
                        enabled = o.optBoolean("enabled", true)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveCustomRules(rules: List<CustomEventRule>) {
        val arr = JSONArray()
        for (r in rules) {
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("label", r.label)
                put("packageName", r.packageName)
                put("classNameContains", r.classNameContains)
                put("windowTitleContains", r.windowTitleContains)
                put("eventTypeMask", r.eventTypeMask)
                put("textOrDescContains", r.textOrDescContains)
                put("targetEventId", r.targetEventId ?: "")
                put("presetId", r.presetId)
                put("volume", r.volume.toDouble())
                put("customFilePath", r.customFilePath ?: "")
                put("customFileName", r.customFileName ?: "")
                put("enabled", r.enabled)
            })
        }
        prefs.edit().putString(KEY_CUSTOM_RULES, arr.toString()).apply()
    }

    companion object {
        private const val KEY_MASTER_ENABLED = "master_enabled"
        private const val KEY_MASTER_VOLUME = "master_volume"
        private const val KEY_USE_MEDIA_CHANNEL = "use_media_channel"
        private const val KEY_RESPECT_SILENT = "respect_silent"
        private const val KEY_EDGE_HELPER = "edge_helper"
        private const val KEY_DEBUG_CATCHER = "debug_catcher"
        private const val KEY_CUSTOM_RULES = "custom_rules_v2_json"
    }
}
