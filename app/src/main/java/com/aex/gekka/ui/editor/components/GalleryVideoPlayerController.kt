package com.aex.gekka.ui.editor.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import timber.log.Timber

/**
 * SRP lifecycle controller binding [MediaPlayer] to a GPU-composited [TextureView] for inline
 * gallery video preview (zero `SurfaceView` translucent-window hole-punching, exact `ContentScale.Fit`
 * aspect-ratio [Matrix] matching the upright poster frame).
 */
internal class GalleryVideoPlayerController {
    private var mediaPlayer: MediaPlayer? = null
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
        val mp = MediaPlayer()
        mediaPlayer = mp
        runCatching {
            mp.setDataSource(context, uri)
            mp.setSurface(surface)
            mp.isLooping = true
            mp.setOnVideoSizeChangedListener { _, w, h ->
                if (w > 0 && h > 0) {
                    videoWidth = w
                    videoHeight = h
                    updateTransform(
                        textureView = textureView,
                        viewWidth = textureView.width.coerceAtLeast(viewWidth),
                        viewHeight = textureView.height.coerceAtLeast(viewHeight),
                        posterHint = posterHint
                    )
                }
            }
            mp.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    onFirstFrameRendered()
                }
                false
            }
            mp.setOnSeekCompleteListener {
                if (mediaPlayer === mp) {
                    onFirstFrameRendered()
                }
            }
            mp.setOnPreparedListener { prepared ->
                if (mediaPlayer !== prepared) return@setOnPreparedListener
                isPrepared = true
                // Read live desiredMuted / desiredPaused / pendingSeekMs so user actions or ON_PAUSE
                // arriving while prepareAsync() was in flight are honored instead of clobbered.
                val liveMuted = desiredMuted
                val livePaused = desiredPaused
                val vol = if (liveMuted) 0f else 1f
                if (!liveMuted && !livePaused) requestPlaybackAudioFocus() else abandonPlaybackAudioFocus()
                prepared.setVolume(vol, vol)
                if (prepared.videoWidth > 0 && prepared.videoHeight > 0) {
                    videoWidth = prepared.videoWidth
                    videoHeight = prepared.videoHeight
                    updateTransform(
                        textureView = textureView,
                        viewWidth = textureView.width.coerceAtLeast(viewWidth),
                        viewHeight = textureView.height.coerceAtLeast(viewHeight),
                        posterHint = posterHint
                    )
                }
                onPreparedDuration(prepared.duration)
                val targetSeek = pendingSeekMs
                pendingSeekMs = null
                if (targetSeek != null && targetSeek > 0 && targetSeek <= prepared.duration) {
                    prepared.seekTo(targetSeek.toLong(), MediaPlayer.SEEK_CLOSEST)
                } else if (livePaused) {
                    // Decode & present frame 0 so paused scrubbing reveals TextureView cleanly
                    prepared.seekTo(0L, MediaPlayer.SEEK_CLOSEST)
                }
                if (!livePaused) {
                    prepared.start()
                    onPlaybackStarted()
                }
            }
            mp.setOnErrorListener { _, _, _ ->
                release()
                onError()
                true
            }
            mp.prepareAsync()
        }.onFailure {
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
        // Match upright poster aspect orientation when MediaPlayer reports unrotated coded dimensions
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
            val mp = mediaPlayer
            if (mp != null && isPrepared && mp.isPlaying) mp.pause()
        }
        abandonPlaybackAudioFocus()
    }

    fun resume(muted: Boolean = true) {
        desiredPaused = false
        desiredMuted = muted
        runSafely {
            val mp = mediaPlayer
            if (mp != null && isPrepared && !mp.isPlaying) {
                val vol = if (muted) 0f else 1f
                mp.setVolume(vol, vol)
                if (!muted) requestPlaybackAudioFocus() else abandonPlaybackAudioFocus()
                mp.start()
            }
        }
    }

    fun seekTo(targetMs: Int) {
        if (!isPrepared) {
            pendingSeekMs = targetMs
            return
        }
        runSafely {
            mediaPlayer?.seekTo(targetMs.toLong(), MediaPlayer.SEEK_CLOSEST)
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
            val vol = if (muted) 0f else 1f
            mediaPlayer?.setVolume(vol, vol)
        }
    }

    fun currentPositionOrNull(): Int? =
        if (!isPrepared) null else runCatching { mediaPlayer?.currentPosition }.getOrNull()

    fun durationOrNull(): Int? =
        if (!isPrepared) null else runCatching { mediaPlayer?.duration }.getOrNull()

    fun release() {
        val wasPrepared = isPrepared
        isPrepared = false
        abandonPlaybackAudioFocus()
        onFocusLostPause = null
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runSafely { mp.setOnPreparedListener(null) }
            runSafely { mp.setOnInfoListener(null) }
            runSafely { mp.setOnSeekCompleteListener(null) }
            runSafely { mp.setOnErrorListener(null) }
            runSafely { mp.setOnVideoSizeChangedListener(null) }
            if (wasPrepared) {
                runSafely { mp.stop() }
            }
            runSafely { mp.reset() }
            runSafely { mp.release() }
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
            Timber.d(e, "Best-effort MediaPlayer control during swipe/teardown")
        }
    }
}
