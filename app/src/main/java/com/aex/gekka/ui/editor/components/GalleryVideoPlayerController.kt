package com.aex.gekka.ui.editor.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes as Media3AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import timber.log.Timber

/**
 * SRP lifecycle controller binding Media3 [ExoPlayer] to a GPU-composited [TextureView] for inline
 * gallery video preview (zero `SurfaceView` translucent-window hole-punching, exact `ContentScale.Fit`
 * aspect-ratio [Matrix] matching the upright poster frame).
 */
internal class GalleryVideoPlayerController {
    private var exoPlayer: ExoPlayer? = null
    private var videoSurface: Surface? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var onFocusLostPause: (() -> Unit)? = null
    private var videoWidth: Int = 0
    private var videoHeight: Int = 0
    private var isPrepared: Boolean = false
    private var desiredMuted: Boolean = true
    private var desiredPaused: Boolean = false
    private var pendingSeekMs: Int? = null

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            pause()
            onFocusLostPause?.invoke()
        }
    }

    @OptIn(UnstableApi::class)
    fun startOnSurface(
        context: Context,
        uri: Uri,
        textureView: TextureView,
        surfaceTexture: SurfaceTexture,
        viewWidth: Int,
        viewHeight: Int,
        posterHint: Bitmap?,
        muted: Boolean,
        startPaused: Boolean,
        resumePositionMs: Int,
        onPreparedDuration: (Int) -> Unit,
        onFirstFrameRendered: () -> Unit,
        onPlaybackStarted: () -> Unit,
        onFocusPaused: () -> Unit = {},
        onError: () -> Unit
    ) {
        release()
        audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        onFocusLostPause = onFocusPaused
        desiredMuted = muted
        desiredPaused = startPaused
        pendingSeekMs = resumePositionMs.takeIf { it > 0 }
        val surface = Surface(surfaceTexture)
        videoSurface = surface

        val playerAudioAttrs = Media3AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(context.applicationContext)
            .setHandleAudioBecomingNoisy(true)
            .setSeekParameters(SeekParameters.EXACT)
            .setAudioAttributes(playerAudioAttrs, /* handleAudioFocus = */ false)
            .build()
        exoPlayer = player

        runCatching {
            player.repeatMode = Player.REPEAT_MODE_ONE
            player.setVideoSurface(surface)
            player.addListener(object : Player.Listener {
                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (exoPlayer !== player) return
                    if (videoSize.width > 0 && videoSize.height > 0) {
                        videoWidth = videoSize.width
                        videoHeight = videoSize.height
                        updateTransform(
                            textureView = textureView,
                            viewWidth = textureView.width.coerceAtLeast(viewWidth),
                            viewHeight = textureView.height.coerceAtLeast(viewHeight),
                            posterHint = posterHint
                        )
                    }
                }

                override fun onRenderedFirstFrame() {
                    if (exoPlayer === player) {
                        onFirstFrameRendered()
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (exoPlayer !== player) return
                    if (playbackState == Player.STATE_READY && !isPrepared) {
                        isPrepared = true
                        val liveMuted = desiredMuted
                        val livePaused = desiredPaused
                        player.volume = if (liveMuted) 0f else 1f
                        if (!liveMuted && !livePaused) requestPlaybackAudioFocus() else abandonPlaybackAudioFocus()

                        val rawDur = player.duration
                        val safeDur = if (rawDur != C.TIME_UNSET && rawDur > 0L) rawDur.toInt() else 0
                        onPreparedDuration(safeDur)

                        val targetSeek = pendingSeekMs
                        pendingSeekMs = null
                        if (targetSeek != null && targetSeek > 0 && (safeDur == 0 || targetSeek <= safeDur)) {
                            player.seekTo(targetSeek.toLong())
                        }
                        player.playWhenReady = !livePaused
                        if (!livePaused) {
                            onPlaybackStarted()
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    if (exoPlayer !== player) return
                    Timber.w(error, "ExoPlayer playback error for %s", uri)
                    release()
                    onError()
                }
            })
            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
        }.onFailure { err ->
            Timber.w(err, "Failed to initialize ExoPlayer for %s", uri)
            release()
            onError()
        }
    }

    fun updateTransform(
        textureView: TextureView,
        viewWidth: Int,
        viewHeight: Int,
        posterHint: Bitmap?
    ) {
        if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) return
        var dispW = videoWidth.toFloat()
        var dispH = videoHeight.toFloat()
        // Match upright poster aspect orientation when coded video dimensions are unrotated
        if (posterHint != null && !posterHint.isRecycled && posterHint.width > 0 && posterHint.height > 0) {
            val posterPortrait = posterHint.height > posterHint.width
            val videoPortrait = dispH > dispW
            if (posterPortrait != videoPortrait) {
                val tmp = dispW
                dispW = dispH
                dispH = tmp
            }
        }
        val viewW = viewWidth.toFloat()
        val viewH = viewHeight.toFloat()
        val viewAspect = viewW / viewH
        val videoAspect = dispW / dispH
        val scaleX = if (videoAspect > viewAspect) 1f else videoAspect / viewAspect
        val scaleY = if (videoAspect > viewAspect) viewAspect / videoAspect else 1f
        val matrix = Matrix().apply {
            setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
        }
        textureView.setTransform(matrix)
    }

    fun pause() {
        desiredPaused = true
        runSafely {
            val player = exoPlayer
            if (player != null && isPrepared) {
                player.playWhenReady = false
                player.pause()
            }
        }
        abandonPlaybackAudioFocus()
    }

    fun resume(muted: Boolean = true) {
        desiredPaused = false
        desiredMuted = muted
        runSafely {
            val player = exoPlayer
            if (player != null && isPrepared) {
                player.volume = if (muted) 0f else 1f
                if (!muted) requestPlaybackAudioFocus() else abandonPlaybackAudioFocus()
                player.playWhenReady = true
                player.play()
            }
        }
    }

    fun seekTo(targetMs: Int) {
        if (!isPrepared) {
            pendingSeekMs = targetMs
            return
        }
        runSafely {
            exoPlayer?.seekTo(targetMs.toLong())
        }
    }

    fun setMuted(muted: Boolean) {
        desiredMuted = muted
        runSafely {
            if (!muted && !desiredPaused) {
                requestPlaybackAudioFocus()
            } else {
                abandonPlaybackAudioFocus()
            }
            exoPlayer?.volume = if (muted) 0f else 1f
        }
    }

    fun currentPositionOrNull(): Int? =
        if (!isPrepared) null else runCatching { exoPlayer?.currentPosition?.toInt() }.getOrNull()

    fun durationOrNull(): Int? =
        if (!isPrepared) null else runCatching {
            val d = exoPlayer?.duration ?: C.TIME_UNSET
            if (d != C.TIME_UNSET && d >= 0L) d.toInt() else null
        }.getOrNull()

    fun release() {
        isPrepared = false
        abandonPlaybackAudioFocus()
        onFocusLostPause = null
        val player = exoPlayer
        exoPlayer = null
        if (player != null) {
            runSafely { player.stop() }
            runSafely { player.clearVideoSurface() }
            runSafely { player.release() }
        }
        videoSurface?.release()
        videoSurface = null
    }

    private fun requestPlaybackAudioFocus() {
        val am = audioManager ?: return
        if (audioFocusRequest != null) return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
            )
            .setOnAudioFocusChangeListener(audioFocusListener)
            .build()
        runSafely { am.requestAudioFocus(req) }
        audioFocusRequest = req
    }

    private fun abandonPlaybackAudioFocus() {
        val req = audioFocusRequest ?: return
        audioFocusRequest = null
        runSafely { audioManager?.abandonAudioFocusRequest(req) }
    }

    private inline fun runSafely(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Timber.d(e, "Best-effort ExoPlayer control during swipe/teardown")
        }
    }
}
