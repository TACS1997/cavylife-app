package com.cavylife

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.RingtoneManager
import android.media.ToneGenerator
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

/** Rest-over sounds: 0 beep, 1 double beep, 2 cavy "wheek", 3 the phone's notification sound. Played on the media volume, at Settings.restVolume %. */
object Sounds {
    private fun vol() = App.store.state.value.settings.restVolume.coerceIn(0, 100)

    fun rest(ctx: Context, tone: Int) {
        val v = vol()
        if (v == 0) return
        runCatching {
            when (tone) {
                1 -> ToneGenerator(AudioManager.STREAM_MUSIC, v).startTone(ToneGenerator.TONE_PROP_ACK, 600)
                2 -> wheek(v / 100f)
                3 -> RingtoneManager.getRingtone(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.apply {
                    audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                    volume = v / 100f
                }?.play()
                else -> ToneGenerator(AudioManager.STREAM_MUSIC, v).startTone(ToneGenerator.TONE_PROP_BEEP2, 500)
            }
        }
    }

    /** A short tick for the 3-2-1 warning. */
    fun tick() { val v = vol(); if (v > 0) runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, v * 8 / 10).startTone(ToneGenerator.TONE_PROP_BEEP, 90) } }

    enum class Cavy { WHEEK, CHATTER, PURR }

    /** The cavy's own sounds: only with Me > Your cavy > Cavy sounds on, and never when the phone is on silent or vibrate. */
    fun cavy(ctx: Context, kind: Cavy) {
        if (!App.store.state.value.settings.cavySounds) return
        if (ctx.getSystemService(AudioManager::class.java)?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        runCatching {
            when (kind) {
                Cavy.WHEEK -> wheek(0.5f)
                Cavy.CHATTER -> play(0.5f, 22050, 0.7) { i, rate -> // teeth chattering: quick dry clicks
                    val t = i.toDouble() / rate; val inClick = (t % 0.07) < 0.012
                    if (inClick) (kotlin.random.Random.nextDouble(-1.0, 1.0) * (1 - (t % 0.07) / 0.012)) else 0.0
                }
                Cavy.PURR -> play(0.45f, 22050, 0.9) { i, rate -> // a low happy rumble
                    val t = i.toDouble() / rate
                    sin(2 * PI * 110 * t) * (0.5 + 0.5 * sin(2 * PI * 22 * t)) * sin(PI * t / 0.9)
                }
            }
        }
    }

    /** Makes [sec] seconds of sound from [wave] (-1..1) and plays it once. */
    private fun play(gain: Float, rate: Int, sec: Double, wave: (Int, Int) -> Double) = thread {
        val pcm = ShortArray((rate * sec).toInt()) { (wave(it, rate).coerceIn(-1.0, 1.0) * 0.6 * Short.MAX_VALUE).toInt().toShort() }
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build()
        track.write(pcm, 0, pcm.size); track.setVolume(gain); track.play()
        Thread.sleep(pcm.size * 1000L / rate + 100)
        track.release()
    }

    /** Two rising squeaks, like a guinea pig asking for food. Made in code, so no sound file is needed. */
    private fun wheek(gain: Float) = thread {
        val rate = 22050
        val one = (rate * 0.22).toInt()
        val gap = (rate * 0.08).toInt()
        val pcm = ShortArray(one * 2 + gap)
        var phase = 0.0
        for (n in 0 until 2) for (i in 0 until one) {
            val t = i.toDouble() / one
            val f = 900 + 1500 * t * t // rising pitch
            phase += 2 * PI * f / rate
            val env = sin(PI * t) // soft start and end
            pcm[n * (one + gap) + i] = (sin(phase) * env * 0.6 * Short.MAX_VALUE).toInt().toShort()
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build()
        track.write(pcm, 0, pcm.size)
        track.setVolume(gain)
        track.play()
        Thread.sleep(pcm.size * 1000L / rate + 100)
        track.release()
    }
}
