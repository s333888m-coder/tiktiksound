package com.futuristicsound.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.SystemClock
import com.futuristicsound.app.data.SoundRepository
import com.futuristicsound.app.model.CustomEventRule
import com.futuristicsound.app.model.SoundEventType
import com.futuristicsound.app.model.SoundPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class FuturisticSoundEngine(
    private val context: Context,
    private val repository: SoundRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile
    private var mediaSoundPool: SoundPool = buildPool(useMedia = true)

    @Volatile
    private var systemSoundPool: SoundPool = buildPool(useMedia = false)

    private val mediaSoundIds = ConcurrentHashMap<String, Int>()
    private val systemSoundIds = ConcurrentHashMap<String, Int>()
    private val loadedMediaIds = ConcurrentHashMap.newKeySet<Int>()
    private val loadedSystemIds = ConcurrentHashMap.newKeySet<Int>()
    private val presetFiles = ConcurrentHashMap<String, File>()
    private val lastPlayedMs = ConcurrentHashMap<String, Long>()

    private fun buildPool(useMedia: Boolean): SoundPool {
        val attrs = AudioAttributes.Builder()
            .setUsage(if (useMedia) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        return SoundPool.Builder()
            .setMaxStreams(10)
            .setAudioAttributes(attrs)
            .build().apply {
                setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) {
                        if (useMedia) loadedMediaIds.add(sampleId) else loadedSystemIds.add(sampleId)
                    }
                }
            }
    }

    fun initializeAsync() {
        scope.launch {
            for (preset in SoundPreset.entries) {
                try {
                    val file = SciFiSynthesizer.ensurePresetWavFile(context.cacheDir, preset)
                    presetFiles[preset.id] = file
                    mediaSoundIds[preset.id] = mediaSoundPool.load(file.absolutePath, 1)
                    systemSoundIds[preset.id] = systemSoundPool.load(file.absolutePath, 1)
                } catch (_: Exception) {
                }
            }
        }
    }

    fun playEvent(eventType: SoundEventType, forcePreview: Boolean = false) {
        if (!forcePreview && !shouldPlayGlobal()) return
        val cfg = repository.getConfig(eventType)
        if (!forcePreview && !cfg.enabled) return

        val cooldown = when (eventType) {
            SoundEventType.KEYBOARD_TAP, SoundEventType.DIALER_TAP -> 35L
            SoundEventType.SCROLL_SWIPE -> 150L
            SoundEventType.SWIPE_BACK, SoundEventType.CONTROL_CENTER, SoundEventType.NOTIF_PANEL -> 280L
            else -> 110L
        }
        val now = SystemClock.uptimeMillis()
        if (!forcePreview) {
            val prev = lastPlayedMs[eventType.id] ?: 0L
            if (now - prev < cooldown) return
        }
        lastPlayedMs[eventType.id] = now

        val finalVol = (cfg.volume * repository.masterVolume.value).coerceIn(0f, 1f)
        if (finalVol <= 0.01f) return

        repository.setLastPlayed("${eventType.title} (${(finalVol * 100).toInt()}%)")

        val customPath = cfg.customFilePath
        if (!customPath.isNullOrBlank() && File(customPath).exists()) {
            playFileWithMediaPlayer(customPath, finalVol)
        } else {
            playPreset(cfg.presetId, finalVol, cfg.pitch)
        }
    }

    fun playCustomRule(rule: CustomEventRule, forcePreview: Boolean = false) {
        if (!forcePreview && (!shouldPlayGlobal() || !rule.enabled)) return

        val now = SystemClock.uptimeMillis()
        if (!forcePreview) {
            val prev = lastPlayedMs["rule_${rule.id}"] ?: 0L
            if (now - prev < 250L) return
        }
        lastPlayedMs["rule_${rule.id}"] = now

        val targetEvent = rule.targetEventId?.let { id ->
            SoundEventType.entries.firstOrNull { it.id == id }
        }
        if (targetEvent != null) {
            playEvent(targetEvent, forcePreview)
            return
        }

        val finalVol = (rule.volume * repository.masterVolume.value).coerceIn(0f, 1f)
        repository.setLastPlayed("Rule: ${rule.label}")

        val customPath = rule.customFilePath
        if (!customPath.isNullOrBlank() && File(customPath).exists()) {
            playFileWithMediaPlayer(customPath, finalVol)
        } else {
            playPreset(rule.presetId, finalVol, 1.0f)
        }
    }

    fun playPreset(presetId: String, volume: Float, pitch: Float = 1.0f) {
        val useMedia = repository.useMediaChannel.value
        val pool = if (useMedia) mediaSoundPool else systemSoundPool
        val ids = if (useMedia) mediaSoundIds else systemSoundIds
        val loaded = if (useMedia) loadedMediaIds else loadedSystemIds

        val sid = ids[presetId]
        if (sid != null && loaded.contains(sid)) {
            val streamId = pool.play(sid, volume, volume, 1, 0, pitch.coerceIn(0.5f, 2.0f))
            if (streamId != 0) return
        }

        // Guaranteed fallback: play directly from generated WAV via MediaPlayer!
        scope.launch {
            val preset = SoundPreset.entries.firstOrNull { it.id == presetId } ?: SoundPreset.NEURAL_CLICK
            val file = presetFiles[preset.id] ?: SciFiSynthesizer.ensurePresetWavFile(context.cacheDir, preset).also {
                presetFiles[preset.id] = it
            }
            playFileWithMediaPlayer(file.absolutePath, volume)
        }
    }

    private fun playFileWithMediaPlayer(filePath: String, volume: Float) {
        try {
            val useMedia = repository.useMediaChannel.value
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(if (useMedia) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(filePath)
                setVolume(volume, volume)
                setOnPreparedListener { it.start() }
                setOnCompletionListener { it.release() }
                setOnErrorListener { player, _, _ ->
                    player.release()
                    true
                }
                prepareAsync()
            }
            // No need to hold reference; releases automatically on completion/error
            mp.hashCode()
        } catch (_: Exception) {
        }
    }

    private fun shouldPlayGlobal(): Boolean {
        if (!repository.masterEnabled.value) return false
        if (repository.respectSilentMode.value) {
            if (audioManager.ringerMode == AudioManager.RINGER_MODE_SILENT) return false
        }
        return true
    }
}
