package erl.bilico.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import erl.bilico.platform.PlatformContext
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.AVPlayerItemStatusReadyToPlay
import platform.AVFoundation.AVPlayerLayer
import platform.AVFoundation.automaticallyWaitsToMinimizeStalling
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.duration
import platform.AVFoundation.muted
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.rate
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.AVFoundation.volume
import platform.CoreGraphics.CGRectZero
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSTimer
import platform.QuartzCore.CATransaction
import platform.UIKit.UIColor
import platform.UIKit.UIView
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@Stable
actual class InlinePreviewPlayer actual constructor(context: PlatformContext) {
    internal val avPlayer: AVPlayer = AVPlayer().apply {
        automaticallyWaitsToMinimizeStalling = true
        muted = true
        volume = 0f
    }

    private var onFirstFrame: (() -> Unit)? = null
    private var onError: (() -> Unit)? = null
    private var endObserver: Any? = null
    private var pollTimer: NSTimer? = null
    private var mediaGeneration = 0
    private var firstFrameReportedGen = -1
    private var errorReportedGen = -1
    private var _muted = true
    private var released = false

    actual val currentPositionMs: Long
        get() {
            val secs = CMTimeGetSeconds(avPlayer.currentTime())
            return if (secs.isFinite() && secs >= 0.0) (secs * 1000.0).toLong() else 0L
        }

    actual val durationMs: Long
        get() {
            val item = avPlayer.currentItem ?: return 0L
            val secs = CMTimeGetSeconds(item.duration)
            return if (secs.isFinite() && secs > 0.0) (secs * 1000.0).toLong() else 0L
        }

    actual var muted: Boolean
        get() = _muted
        set(value) {
            _muted = value
            avPlayer.muted = value
            avPlayer.volume = if (value) 0f else 1f
        }

    actual fun setCallbacks(
        onFirstFrame: () -> Unit,
        onError: () -> Unit,
    ) {
        this.onFirstFrame = onFirstFrame
        this.onError = onError
    }

    actual fun load(
        videoUrl: String,
        audioUrl: String?,
        headers: Map<String, String>,
        isLive: Boolean,
    ) {
        val generation = ++mediaGeneration
        val weakSelf = WeakReference(this)
        dispatch_async(dispatch_get_main_queue()) {
            val self = weakSelf.get() ?: return@dispatch_async
            if (self.released || generation != self.mediaGeneration) return@dispatch_async
            self.stopInternal()
            val item = buildDirectPlayerItem(videoUrl, isAudio = false, headers = headers) ?: run {
                self.onError?.invoke()
                return@dispatch_async
            }
            if (!isLive) {
                self.endObserver = NSNotificationCenter.defaultCenter.addObserverForName(
                    AVPlayerItemDidPlayToEndTimeNotification,
                    item,
                    NSOperationQueue.mainQueue,
                ) { _ ->
                    val current = weakSelf.get() ?: return@addObserverForName
                    if (current.released || generation != current.mediaGeneration) return@addObserverForName
                    current.avPlayer.seekToTime(CMTimeMake(value = 0, timescale = 1))
                    current.avPlayer.play()
                }
            }
            self.avPlayer.muted = self._muted
            self.avPlayer.volume = if (self._muted) 0f else 1f
            self.avPlayer.replaceCurrentItemWithPlayerItem(item)
            self.avPlayer.play()
            self.pollTimer = NSTimer.scheduledTimerWithTimeInterval(interval = 0.12, repeats = true) { timer ->
                val current = weakSelf.get()
                if (current == null || current.released || generation != current.mediaGeneration) {
                    timer?.invalidate()
                    return@scheduledTimerWithTimeInterval
                }
                val currentItem = current.avPlayer.currentItem ?: return@scheduledTimerWithTimeInterval
                when (currentItem.status) {
                    AVPlayerItemStatusReadyToPlay -> {
                        if (current.firstFrameReportedGen != generation && current.avPlayer.rate > 0f) {
                            current.firstFrameReportedGen = generation
                            timer?.invalidate()
                            current.pollTimer = null
                            current.onFirstFrame?.invoke()
                        }
                    }
                    AVPlayerItemStatusFailed -> {
                        if (current.errorReportedGen != generation) {
                            current.errorReportedGen = generation
                            timer?.invalidate()
                            current.pollTimer = null
                            current.onError?.invoke()
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun stopInternal() {
        pollTimer?.invalidate()
        pollTimer = null
        endObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        endObserver = null
        avPlayer.pause()
        avPlayer.replaceCurrentItemWithPlayerItem(null)
    }

    actual fun stop() {
        mediaGeneration++
        val weakSelf = WeakReference(this)
        dispatch_async(dispatch_get_main_queue()) {
            weakSelf.get()?.stopInternal()
        }
    }

    actual fun release() {
        released = true
        mediaGeneration++
        onFirstFrame = null
        onError = null
        stopInternal()
    }
}

@OptIn(ExperimentalForeignApi::class)
private class InlinePreviewContainerView(
    private val playerLayer: AVPlayerLayer,
) : UIView(frame = CGRectZero.readValue()) {
    init {
        backgroundColor = UIColor.clearColor
        clipsToBounds = true
        playerLayer.videoGravity = AVLayerVideoGravityResizeAspectFill
        layer.addSublayer(playerLayer)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        playerLayer.frame = bounds
        CATransaction.commit()
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)
@Composable
actual fun InlinePreviewSurface(
    player: InlinePreviewPlayer,
    modifier: Modifier,
) {
    val playerLayer = remember(player) {
        AVPlayerLayer.playerLayerWithPlayer(player.avPlayer).apply {
            videoGravity = AVLayerVideoGravityResizeAspectFill
        }
    }
    DisposableEffect(player, playerLayer) {
        onDispose {
            playerLayer.player = null
        }
    }
    UIKitView(
        factory = {
            InlinePreviewContainerView(playerLayer)
        },
        update = {
            if (playerLayer.player !== player.avPlayer) {
                playerLayer.player = player.avPlayer
            }
        },
        properties = UIKitInteropProperties(
            interactionMode = null,
            isNativeAccessibilityEnabled = false,
        ),
        modifier = modifier,
    )
}
