package com.futuristicsound.app.audio

import com.futuristicsound.app.model.SoundPreset
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Generates 24 distinct futuristic sci-fi WAV files at 22050 Hz Mono 16-bit PCM.
 * Total decoded size across all 24 sounds is ~350 KB, staying well below Android 15's
 * 1 MB SoundPool memory cap so EVERY SINGLE SOUND loads & plays reliably on HyperOS!
 */
object SciFiSynthesizer {

    private const val SAMPLE_RATE = 22050

    fun ensurePresetWavFile(cacheDir: File, preset: SoundPreset): File {
        val dir = File(cacheDir, "sci_fi_presets_v2_22k")
        if (!dir.exists()) dir.mkdirs()
        val outFile = File(dir, "${preset.id}.wav")
        if (outFile.exists() && outFile.length() > 100) return outFile

        val pcm = synthesize(preset)
        writeWav(outFile, pcm)
        return outFile
    }

    private fun synthesize(preset: SoundPreset): ShortArray {
        return when (preset) {
            SoundPreset.CYBER_SWOOSH_BACK -> sweep(0.15, 1550.0, 290.0, harmonic = 0.40, noise = 0.14)
            SoundPreset.QUANTUM_RISE -> sweep(0.19, 340.0, 1620.0, harmonic = 0.45, noise = 0.08)
            SoundPreset.HOLO_HOME -> dualTone(0.22, 523.25, 783.99, 1046.5)
            SoundPreset.NOTIF_SHADE_DROP -> cascade(0.24, doubleArrayOf(1040.0, 760.0, 520.0))
            SoundPreset.HYPER_CONTROL_OPEN -> cascade(0.24, doubleArrayOf(620.0, 930.0, 1395.0))
            SoundPreset.NEURAL_CLICK -> shortPulse(0.055, 1780.0, 920.0)
            SoundPreset.APP_LAUNCH_WARP -> sweep(0.21, 410.0, 1280.0, harmonic = 0.50, noise = 0.05)
            SoundPreset.HOLO_KEY_TICK -> shortPulse(0.038, 2250.0, 1180.0)
            SoundPreset.DIALER_PLASMA -> dualTone(0.095, 880.0, 1320.0, 1760.0)
            SoundPreset.FLUID_SCROLL -> shortPulse(0.028, 1450.0, 820.0)
            SoundPreset.GMAIL_BEACON -> cascade(0.38, doubleArrayOf(880.0, 1318.5, 1760.0))
            SoundPreset.MSG_TRANSMIT -> cascade(0.28, doubleArrayOf(1046.5, 1568.0))
            SoundPreset.CHAT_PULSE -> cascade(0.26, doubleArrayOf(784.0, 1174.6, 1568.0))
            SoundPreset.ALERT_SONAR -> sonarPing(0.34, 1180.0)
            SoundPreset.RING_CYBER_SYNTH -> arpeggio(0.90, doubleArrayOf(523.25, 659.25, 783.99, 1046.5, 1318.5, 1046.5))
            SoundPreset.CALL_LINK_UP -> cascade(0.30, doubleArrayOf(440.0, 660.0, 880.0, 1320.0))
            SoundPreset.CALL_LINK_DOWN -> cascade(0.32, doubleArrayOf(880.0, 587.3, 392.0))
            SoundPreset.LOCK_POWER_DOWN -> sweep(0.27, 680.0, 105.0, harmonic = 0.42, noise = 0.05)
            SoundPreset.UNLOCK_BOOT -> cascade(0.32, doubleArrayOf(440.0, 554.37, 659.25, 880.0))
            SoundPreset.CHARGE_SURGE -> sweep(0.45, 220.0, 1760.0, harmonic = 0.60, noise = 0.04)
            SoundPreset.CHARGE_DROP -> sweep(0.24, 920.0, 240.0, harmonic = 0.30, noise = 0.06)
            SoundPreset.VOL_STEP -> shortPulse(0.048, 1280.0, 1620.0)
            SoundPreset.BT_SYNC -> cascade(0.34, doubleArrayOf(587.33, 880.0, 1174.66))
            SoundPreset.SYS_CAPTURE -> dualTone(0.15, 1480.0, 2220.0, 740.0)
        }
    }

    private fun sweep(durationSec: Double, startHz: Double, endHz: Double, harmonic: Double, noise: Double): ShortArray {
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        var phase2 = 0.0
        var seed = 1337
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = startHz * (endHz / startHz).pow(t)
            phase += 2.0 * PI * freq / SAMPLE_RATE
            phase2 += 2.0 * PI * (freq * 1.5) / SAMPLE_RATE
            val env = sin(PI * t).pow(0.60) * exp(-2.0 * t)
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            val n = ((seed.toDouble() / 0x7fffffff) * 2.0 - 1.0) * noise
            val sample = (sin(phase) + harmonic * sin(phase2) + n) * env
            out[i] = clampSample(sample * 0.85)
        }
        return out
    }

    private fun shortPulse(durationSec: Double, startHz: Double, endHz: Double): ShortArray {
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = startHz + (endHz - startHz) * t
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = (1.0 - t).pow(1.6) * (if (t < 0.08) t / 0.08 else 1.0)
            val s = (sin(phase) * 0.72 + sin(phase * 2.0) * 0.28) * env
            out[i] = clampSample(s * 0.90)
        }
        return out
    }

    private fun dualTone(durationSec: Double, f1: Double, f2: Double, f3: Double): ShortArray {
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val tSec = i.toDouble() / SAMPLE_RATE
            val t = i.toDouble() / count
            val env = (if (t < 0.05) t / 0.05 else 1.0) * exp(-4.6 * t)
            val s = (0.50 * sin(2 * PI * f1 * tSec) +
                0.35 * sin(2 * PI * f2 * tSec) +
                0.15 * sin(2 * PI * f3 * tSec)) * env
            out[i] = clampSample(s * 0.90)
        }
        return out
    }

    private fun cascade(durationSec: Double, notes: DoubleArray): ShortArray {
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        val step = (count / notes.size).coerceAtLeast(1)
        for (i in 0 until count) {
            val idx = (i / step).coerceAtMost(notes.size - 1)
            val localT = (i - idx * step).toDouble() / step
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = notes[idx]
            val env = (if (localT < 0.07) localT / 0.07 else 1.0) * exp(-3.2 * localT)
            val s = (0.65 * sin(2 * PI * freq * tSec) + 0.35 * sin(2 * PI * freq * 2.0 * tSec)) * env
            out[i] = clampSample(s * 0.88)
        }
        return out
    }

    private fun sonarPing(durationSec: Double, freq: Double): ShortArray {
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val tSec = i.toDouble() / SAMPLE_RATE
            val t = i.toDouble() / count
            val fm = sin(2 * PI * 18.0 * tSec) * 16.0
            val env = (if (t < 0.04) t / 0.04 else 1.0) * exp(-4.5 * t)
            val s = sin(2 * PI * (freq + fm) * tSec) * env
            out[i] = clampSample(s * 0.90)
        }
        return out
    }

    private fun arpeggio(durationSec: Double, notes: DoubleArray): ShortArray {
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        val step = (count / notes.size).coerceAtLeast(1)
        for (i in 0 until count) {
            val idx = (i / step).coerceAtMost(notes.size - 1)
            val localT = (i - idx * step).toDouble() / step
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = notes[idx]
            val env = (if (localT < 0.05) localT / 0.05 else 1.0) * exp(-2.5 * localT)
            val s = (0.55 * sin(2 * PI * freq * tSec) +
                0.30 * sin(2 * PI * freq * 1.5 * tSec) +
                0.15 * sin(2 * PI * freq * 2.0 * tSec)) * env
            out[i] = clampSample(s * 0.90)
        }
        return out
    }

    private fun clampSample(v: Double): Short {
        return (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
    }

    private fun writeWav(file: File, pcm: ShortArray) {
        val byteDataSize = pcm.size * 2
        val baos = ByteArrayOutputStream(44 + byteDataSize)

        fun writeStr(s: String) = baos.write(s.toByteArray(Charsets.US_ASCII))
        fun writeIntLE(v: Int) {
            baos.write(v and 0xFF)
            baos.write((v shr 8) and 0xFF)
            baos.write((v shr 16) and 0xFF)
            baos.write((v shr 24) and 0xFF)
        }
        fun writeShortLE(v: Int) {
            baos.write(v and 0xFF)
            baos.write((v shr 8) and 0xFF)
        }

        writeStr("RIFF")
        writeIntLE(36 + byteDataSize)
        writeStr("WAVE")
        writeStr("fmt ")
        writeIntLE(16)
        writeShortLE(1)
        writeShortLE(1)
        writeIntLE(SAMPLE_RATE)
        writeIntLE(SAMPLE_RATE * 2)
        writeShortLE(2)
        writeShortLE(16)
        writeStr("data")
        writeIntLE(byteDataSize)

        for (sample in pcm) {
            writeShortLE(sample.toInt())
        }

        FileOutputStream(file).use { it.write(baos.toByteArray()) }
    }
}
