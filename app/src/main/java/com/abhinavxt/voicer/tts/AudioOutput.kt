package com.abhinavxt.voicer.tts

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException

/** Plays [audio] to its end, at a [volume] that may change meanwhile. Cancelling silences it at once. */
suspend fun playAudio(audio: Audio, pitch: Float, volume: () -> Float) = withContext(Dispatchers.Default) {
    val samples = audio.samples
    if (samples.isEmpty()) return@withContext
    val minimum = AudioTrack.getMinBufferSize(
        audio.sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT
    )
    val bufferFrames = maxOf(minimum / Float.SIZE_BYTES, audio.sampleRate / 2)
    val track = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setSampleRate(audio.sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
        )
        .setBufferSizeInBytes(bufferFrames * Float.SIZE_BYTES)
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()
    try {
        if (pitch != 1f) track.playbackParams = PlaybackParams().setSpeed(1f).setPitch(pitch)
        track.setVolume(volume())
        track.play()
        // A track starts only once its buffer is full, so short speech needs silence behind it.
        val padded = samples.copyOf(samples.size + bufferFrames)
        var written = 0
        var heard = 0
        var stalled = 0
        while (heard < samples.size) {
            if (written < padded.size) {
                // Never blocks, so that cancelling always works.
                val count = track.write(padded, written, padded.size - written, AudioTrack.WRITE_NON_BLOCKING)
                if (count < 0) throw IOException("the phone's sound output failed ($count)")
                written += count
            }
            delay(POLL_MS)
            track.setVolume(volume())
            val position = track.playbackHeadPosition
            stalled = if (position == heard) stalled + 1 else 0
            if (stalled * POLL_MS > STALL_MS) throw IOException("the phone's sound output stopped")
            heard = position
        }
    } finally {
        runCatching {
            track.pause()
            track.flush()
        }
        track.release()
    }
}

private const val POLL_MS = 20L
private const val STALL_MS = 5_000L
