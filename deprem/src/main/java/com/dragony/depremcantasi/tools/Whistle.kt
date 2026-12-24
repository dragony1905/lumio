package com.dragony.depremcantasi.tools

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

/**
 * Enkaz altında yerini belli etmek için yüksek, kesik kesik düdük sesi.
 * İnsan kulağının en iyi duyduğu 3 kHz civarında çalar.
 */
object Whistle {
    private const val RATE = 44100
    private var track: AudioTrack? = null

    val isPlaying: Boolean get() = track != null

    private fun buildPattern(): ShortArray {
        // 3 kısa + 3 uzun + 3 kısa (SOS), sonra kısa bir sessizlik
        val unit = RATE / 6 // ~167 ms
        val parts = mutableListOf<Pair<Boolean, Int>>()
        repeat(3) { parts += true to unit; parts += false to unit }
        repeat(3) { parts += true to unit * 3; parts += false to unit }
        repeat(3) { parts += true to unit; parts += false to unit }
        parts += false to unit * 4
        val total = parts.sumOf { it.second }
        val out = ShortArray(total)
        var pos = 0
        for ((on, len) in parts) {
            for (i in 0 until len) {
                if (on) {
                    // kenarlarda yumuşak geçiş: tık sesi olmasın
                    val edge = minOf(i, len - i, 200) / 200.0
                    val s = sin(2 * PI * 3150.0 * (pos + i) / RATE) * edge
                    out[pos + i] = (s * Short.MAX_VALUE * 0.95).toInt().toShort()
                }
            }
            pos += len
        }
        return out
    }

    fun start(): Boolean {
        if (track != null) return true
        return try {
            val data = buildPattern()
            val t = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(data.size * 2)
                .build()
            t.write(data, 0, data.size)
            t.setLoopPoints(0, data.size, -1)
            t.setVolume(1f)
            t.play()
            track = t
            true
        } catch (e: Exception) {
            track = null
            false
        }
    }

    fun stop() {
        val t = track ?: return
        track = null
        try { t.stop() } catch (e: Exception) { }
        t.release()
    }
}
