package com.abhinavxt.voicer.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager

/**
 * Pauses reading for calls, other players and spoken directions. Short interruptions resume by themselves;
 * after a lasting one the listener presses play. Speech is paused rather than made quieter: words under
 * another voice are lost anyway.
 */
class AudioFocus(context: Context, private val player: SpeechPlayer) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private var resumeOnGain = false
    private var held = false

    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener(::onChange)
        .build()

    private fun onChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> if (resumeOnGain) {
                resumeOnGain = false
                player.resume()
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                held = false
                resumeOnGain = false
                player.pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                if (player.state.value.status == SpeechStatus.PLAYING) {
                    resumeOnGain = true
                    player.pause()
                }
        }
    }

    fun onPlaying() {
        resumeOnGain = false
        // Reading goes on even if focus is refused: the listener has just asked for it.
        if (!held) held = manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    /** Focus is kept during a short interruption, or the end of it would never be reported. */
    fun onPaused() {
        if (!resumeOnGain) release()
    }

    fun release() {
        resumeOnGain = false
        held = false
        manager.abandonAudioFocusRequest(request)
    }
}
