package com.example.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.data.WeaponType
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class ArcadeSoundEngine {
    @Volatile
    var isMuted: Boolean = false

    private val sampleRate = 22050
    private val shotPistol by lazy { buildNoiseBurst(durationMs = 85, startFreq = 420f, endFreq = 110f, noiseMix = 0.55f) }
    private val shotSmg by lazy { buildNoiseBurst(durationMs = 55, startFreq = 540f, endFreq = 170f, noiseMix = 0.45f) }
    private val shotShotgun by lazy { buildNoiseBurst(durationMs = 150, startFreq = 260f, endFreq = 65f, noiseMix = 0.75f) }
    private val shotRail by lazy { buildNoiseBurst(durationMs = 135, startFreq = 1150f, endFreq = 260f, noiseMix = 0.18f) }
    private val shotBlast by lazy { buildNoiseBurst(durationMs = 210, startFreq = 180f, endFreq = 45f, noiseMix = 0.85f) }
    private val splatHit by lazy { buildNoiseBurst(durationMs = 70, startFreq = 310f, endFreq = 90f, noiseMix = 0.7f) }
    private val killChime by lazy { buildToneChime(freqA = 620f, freqB = 930f, durationMs = 130) }
    private val reloadClick by lazy { buildToneChime(freqA = 390f, freqB = 520f, durationMs = 80) }

    fun playWeaponFire(weapon: WeaponType) {
        if (isMuted) return
        val pcm = when (weapon) {
            WeaponType.PISTOL -> shotPistol
            WeaponType.DUAL_SMG -> shotSmg
            WeaponType.SHOTGUN -> shotShotgun
            WeaponType.RAIL_RIFLE -> shotRail
            WeaponType.BLAST_LAUNCHER -> shotBlast
        }
        playBuffer(pcm, volume = 0.35f)
    }

    fun playBloodHit() {
        if (isMuted) return
        playBuffer(splatHit, volume = 0.25f)
    }

    fun playKill() {
        if (isMuted) return
        playBuffer(killChime, volume = 0.3f)
    }

    fun playReload() {
        if (isMuted) return
        playBuffer(reloadClick, volume = 0.28f)
    }

    private fun playBuffer(samples: ShortArray, volume: Float) {
        try {
            val bufferBytes = samples.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(samples, 0, samples.size)
            track.setVolume(volume)
            track.setNotificationMarkerPosition(samples.size)
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack?) {
                    try {
                        t?.stop()
                        t?.release()
                    } catch (_: Exception) {
                    }
                }

                override fun onPeriodicNotification(t: AudioTrack?) {}
            })
            track.play()
        } catch (_: Exception) {
            // Audio device unavailable in headless/test environments; ignore safely
        }
    }

    private fun buildNoiseBurst(
        durationMs: Int,
        startFreq: Float,
        endFreq: Float,
        noiseMix: Float
    ): ShortArray {
        val count = (sampleRate * durationMs) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val env = exp(-t * 5.0f)
            val freq = startFreq + (endFreq - startFreq) * t
            phase += 2.0 * PI * freq / sampleRate
            val tone = sin(phase).toFloat()
            val noise = Random.nextFloat() * 2f - 1f
            val mixed = (tone * (1f - noiseMix) + noise * noiseMix) * env
            out[i] = (mixed.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun buildToneChime(freqA: Float, freqB: Float, durationMs: Int): ShortArray {
        val count = (sampleRate * durationMs) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val env = (1f - t) * exp(-t * 2.2f)
            val freq = if (t < 0.45f) freqA else freqB
            phase += 2.0 * PI * freq / sampleRate
            val sample = sin(phase).toFloat() * env
            out[i] = (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
