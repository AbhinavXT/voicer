package com.abhinavxt.voicer.tts

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import android.os.PowerManager
import com.abhinavxt.voicer.MainActivity
import com.abhinavxt.voicer.R
import com.abhinavxt.voicer.VoicerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/**
 * Keeps reading alive in the background, with media controls. It only follows [SpeechPlayer]'s state.
 *
 * The notification and lock screen never say what is being read: this is a private browser.
 */
class SpeechService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as VoicerApp
    private val player get() = app.player
    private lateinit var focus: AudioFocus
    private lateinit var media: MediaSession
    private lateinit var wakeLock: PowerManager.WakeLock

    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = player.pause()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Reading aloud", NotificationManager.IMPORTANCE_LOW)
        )
        focus = AudioFocus(this, player)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Voicer:reading")
            .apply { setReferenceCounted(false) }
        media = MediaSession(this, "Voicer").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = player.resume()
                override fun onPause() = player.pause()
                override fun onStop() = player.stop()
                override fun onSkipToNext() = player.skip(1)
                override fun onSkipToPrevious() = player.skip(-1)
            })
            setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, "Reading aloud")
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, getString(R.string.app_name))
                    .build()
            )
            isActive = true
        }
        registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        startForeground(NOTIFICATION, notification(player.state.value.status))
        scope.launch {
            player.state.distinctUntilChangedBy { it.status }.collect { follow(it.status) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            TOGGLE -> player.toggle()
            PREVIOUS -> player.skip(-1)
            NEXT -> player.skip(1)
            STOP -> player.stop()
        }
        return START_NOT_STICKY
    }

    private fun follow(status: SpeechStatus) {
        when (status) {
            SpeechStatus.IDLE -> {
                stopSelf()
                return
            }
            SpeechStatus.LOADING -> Unit
            SpeechStatus.PLAYING -> {
                focus.onPlaying()
                // The limit only matters if something goes wrong; it is far longer than one page takes.
                wakeLock.acquire(4 * 60 * 60 * 1000L)
            }
            SpeechStatus.PAUSED -> {
                focus.onPaused()
                if (wakeLock.isHeld) wakeLock.release()
            }
        }
        val playing = status != SpeechStatus.PAUSED
        media.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_STOP or PlaybackState.ACTION_SKIP_TO_NEXT or
                        PlaybackState.ACTION_SKIP_TO_PREVIOUS
                )
                .setState(
                    if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (playing) 1f else 0f
                )
                .build()
        )
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(status))
    }

    private fun notification(status: SpeechStatus): Notification {
        val paused = status == SpeechStatus.PAUSED
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_headphones)
            .setContentTitle(if (paused) "Reading paused" else "Reading aloud")
            .setContentIntent(open)
            .setOngoing(!paused)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(action(R.drawable.ic_previous, "Previous sentence", PREVIOUS))
            .addAction(
                if (paused) action(R.drawable.ic_play, "Play", TOGGLE) else action(R.drawable.ic_pause, "Pause", TOGGLE)
            )
            .addAction(action(R.drawable.ic_next, "Next sentence", NEXT))
            .addAction(action(R.drawable.ic_close, "Stop", STOP))
            .setStyle(
                Notification.MediaStyle().setMediaSession(media.sessionToken).setShowActionsInCompactView(0, 1, 2)
            )
            .build()
    }

    private fun action(icon: Int, title: String, action: String): Notification.Action {
        val intent = Intent(this, SpeechService::class.java).setAction(action)
        val pending = PendingIntent.getService(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(Icon.createWithResource(this, icon), title, pending).build()
    }

    /** Swiping the app away ends the private session, speech included. */
    override fun onTaskRemoved(rootIntent: Intent?) = app.browser.clearEverything()

    override fun onDestroy() {
        scope.cancel()
        unregisterReceiver(unplugged)
        focus.release()
        if (wakeLock.isHeld) wakeLock.release()
        media.release()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "reading"
        private const val NOTIFICATION = 1
        private const val TOGGLE = "toggle"
        private const val PREVIOUS = "previous"
        private const val NEXT = "next"
        private const val STOP = "stop"

        fun start(context: Context) {
            context.startForegroundService(Intent(context, SpeechService::class.java))
        }
    }
}
