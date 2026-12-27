package com.abhinavxt.voicer.tts

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException

/**
 * Writes what a page says to a file the user picked. Made on the phone, by a downloaded voice: those of Google and of
 * the phone could only do it by way of files of their own. Main thread only.
 */
class AudioSaver(
    private val scope: CoroutineScope,
    private val voices: NeuralTtsEngine,
    private val say: (String) -> Unit,
) {
    private val _progress = MutableStateFlow<Float?>(null)
    /** From 0 to 1; null while nothing is being saved. */
    val progress: StateFlow<Float?> = _progress.asStateFlow()
    private var job: Job? = null

    /** [discard] removes the unfinished file. */
    fun save(script: List<Utterance>, speed: Float, open: () -> ParcelFileDescriptor, discard: () -> Unit) {
        if (job?.isActive == true) return say("Wait until the other page has been saved")
        _progress.value = 0f
        job = scope.launch {
            val problem = runCatching {
                withContext(Dispatchers.IO) {
                    open().use { file ->
                        var writer: M4aWriter? = null
                        try {
                            script.forEachIndexed { i, utterance ->
                                val audio = voices.render(utterance, speed)
                                val out = writer ?: M4aWriter(file, audio.sampleRate).also { writer = it }
                                out.write(resample(audio, out.sampleRate))
                                _progress.value = (i + 1f) / script.size
                            }
                            writer?.finish()
                        } finally {
                            writer?.close()
                        }
                    }
                }
            }.exceptionOrNull()
            voices.rendered()
            _progress.value = null
            if (problem == null) return@launch say("Audio saved")
            // Outlives the cancelling, or half a file would stay.
            scope.launch(Dispatchers.IO) { runCatching(discard) }
            if (problem is CancellationException) throw problem
            say(
                if (problem is OutOfMemoryError) "There is not enough free memory for this voice"
                else "The audio could not be saved: ${problem.message ?: problem.javaClass.simpleName}"
            )
        }
    }

    fun cancel() {
        job?.cancel()
    }
}

/** Models speak at different rates, and a file has only one. */
internal fun resample(audio: Audio, rate: Int): FloatArray {
    val from = audio.samples
    if (audio.sampleRate == rate || from.isEmpty()) return from
    val step = audio.sampleRate.toDouble() / rate
    return FloatArray((from.size / step).toInt()) { i ->
        val at = i * step
        val before = at.toInt()
        val part = (at - before).toFloat()
        from[before] * (1 - part) + from[minOf(before + 1, from.lastIndex)] * part
    }
}

/** An audio file that every phone can play. */
private class M4aWriter(file: ParcelFileDescriptor, val sampleRate: Int) : Closeable {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    private val muxer: MediaMuxer
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var written = 0L

    init {
        try {
            codec.configure(
                MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                    setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                },
                null, null, MediaCodec.CONFIGURE_FLAG_ENCODE,
            )
            codec.start()
            muxer = MediaMuxer(file.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } catch (e: Exception) {
            codec.release()
            throw e
        }
    }

    fun write(samples: FloatArray) {
        var from = 0
        while (from < samples.size) {
            val slot = codec.dequeueInputBuffer(WAIT_US)
            if (slot >= 0) {
                val out = codec.getInputBuffer(slot)!!.apply { clear() }.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer()
                val count = minOf(out.remaining(), samples.size - from)
                for (i in from until from + count) out.put((samples[i].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort())
                codec.queueInputBuffer(slot, 0, count * Short.SIZE_BYTES, time(), 0)
                from += count
                written += count
            }
            drain(false)
        }
    }

    fun finish() {
        var slot: Int
        do {
            slot = codec.dequeueInputBuffer(WAIT_US)
            drain(false)
        } while (slot < 0)
        codec.queueInputBuffer(slot, 0, 0, time(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(true)
        if (track < 0) throw IOException("the phone made no sound of it")
        muxer.stop()
    }

    private fun time() = written * 1_000_000L / sampleRate

    /** Moves what has been encoded into the file; [toEnd] waits for the last of it. */
    private fun drain(toEnd: Boolean) {
        while (true) {
            val slot = codec.dequeueOutputBuffer(info, if (toEnd) WAIT_US else 0)
            when {
                slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                }
                slot >= 0 -> {
                    // The setup data is in the format already.
                    val content = info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                    if (content) muxer.writeSampleData(track, codec.getOutputBuffer(slot)!!, info)
                    codec.releaseOutputBuffer(slot, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
                slot == MediaCodec.INFO_TRY_AGAIN_LATER && !toEnd -> return
            }
        }
    }

    override fun close() {
        runCatching { codec.stop() }
        codec.release()
        // Complains if it never got anything.
        runCatching { muxer.release() }
    }

    private companion object {
        const val WAIT_US = 10_000L
    }
}
