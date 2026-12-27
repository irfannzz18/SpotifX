package com.spotifx.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import org.json.JSONArray
import org.json.JSONObject

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer
    private var queueJson = JSONArray()
    private var shuffle = false
    private var repeat = false
    @Volatile private var cachedStatus = "{}"
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            refreshSnapshot()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            setHandleAudioBecomingNoisy(true)
            setWakeMode(C.WAKE_MODE_LOCAL)
            addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    refreshSnapshot()
                }
            })
        }
        session = MediaSession.Builder(this, player).build()
        instance = this
        refreshSnapshot()
        pendingQueue?.let { pending ->
            pendingQueue = null
            setQueue(pending.first, pending.second)
        }
        handler.post(ticker)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    fun setQueue(raw: String, index: Int) {
        queueJson = try {
            JSONArray(raw)
        } catch (_: Exception) {
            JSONArray()
        }

        val selectedIndex = index.coerceIn(0, (queueJson.length() - 1).coerceAtLeast(0))
        val items = ArrayList<MediaItem>()

        for (i in 0 until queueJson.length()) {
            val t = queueJson.optJSONObject(i) ?: continue
            val uri = t.optString("uri")
            if (uri.isBlank()) continue

            val metadata = MediaMetadata.Builder()
                .setTitle(t.optString("title", "Unknown track"))
                .setArtist(t.optString("artist", ""))
                .setArtworkUri(t.optString("thumb").takeIf { it.startsWith("http") }?.let(Uri::parse))
                .build()

            items.add(
                MediaItem.Builder()
                    .setUri(Uri.parse(uri))
                    .setMediaMetadata(metadata)
                    .build()
            )
        }

        if (items.isEmpty()) {
            player.clearMediaItems()
            refreshSnapshot()
            return
        }

        player.setMediaItems(items, selectedIndex, 0L)
        player.prepare()
        player.playWhenReady = true
        refreshSnapshot()
    }

    fun control(action: String, value: String) {
        when (action) {
            "toggle" -> if (player.isPlaying) player.pause() else player.play()
            "next" -> if (shuffle && player.mediaItemCount > 1)
                player.seekToDefaultPosition(
                    (0 until player.mediaItemCount)
                        .filter { it != player.currentMediaItemIndex }
                        .random()
                )
            else player.seekToNextMediaItem()

            "prev" -> if (player.currentPosition > 3_000)
                player.seekTo(0)
            else player.seekToPreviousMediaItem()

            "seek" -> value.toDoubleOrNull()?.let {
                player.seekTo((it * 1000).toLong().coerceAtLeast(0))
            }

            "shuffle" -> {
                shuffle = !shuffle
                player.shuffleModeEnabled = shuffle
            }

            "repeat" -> {
                repeat = !repeat
                player.repeatMode = if (repeat) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            }
        }
        refreshSnapshot()
    }

    private fun refreshSnapshot() {
        if (!::player.isInitialized) return

        val index = player.currentMediaItemIndex.coerceAtLeast(0)
        val track = queueJson.optJSONObject(index) ?: JSONObject()

        val state = when (player.playbackState) {
            Player.STATE_BUFFERING -> "loading"
            Player.STATE_READY -> "playing"
            Player.STATE_ENDED -> "stopped"
            else -> "stopped"
        }

        cachedStatus = JSONObject().apply {
            put("track", if (track.length() == 0) JSONObject.NULL else track)
            put("queue", queueJson)
            put("index", index)
            put("state", state)
            put("paused", !player.isPlaying && player.playbackState == Player.STATE_READY)
            put("error", "")
            put("shuffle", shuffle)
            put("repeat", repeat)
            put("position", player.currentPosition / 1000.0)
            put("duration", if (player.duration == C.TIME_UNSET) 0 else player.duration / 1000.0)
        }.toString()
    }

    fun statusJson(): String = cachedStatus

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        instance = null
        session?.run {
            this@PlaybackService.player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instance: PlaybackService? = null
            private set

        @Volatile
        private var pendingQueue: Pair<String, Int>? = null

        fun submitQueue(context: Context, raw: String, index: Int) {
            val service = instance
            if (service != null) service.setQueue(raw, index)
            else {
                pendingQueue = raw to index
                start(context)
            }
        }

        fun start(activity: Context) {
            activity.startService(Intent(activity, PlaybackService::class.java))
        }
    }
}
