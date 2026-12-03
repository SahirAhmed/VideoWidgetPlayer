package com.uservideo.widgetplayer.player

import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.util.TypedValue
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import coil.load
import coil.size.Scale
import com.uservideo.widgetplayer.data.MediaEntity
import com.uservideo.widgetplayer.util.ContentBounds
import com.uservideo.widgetplayer.util.VideoBoundsDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.min

@OptIn(UnstableApi::class)
class MediaPagerAdapter(
    private val items: List<MediaEntity>,
    private val scope: CoroutineScope,
    private val onDismissRequested: () -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val attachedVideoHolders = mutableSetOf<VideoViewHolder>()
    private val attachedImageHolders = mutableSetOf<ImageSetViewHolder>()
    private var activePosition = 0

    companion object {
        private const val TYPE_VIDEO = 0
        private const val TYPE_IMAGE_SET = 1

        private fun createFastLocalLoadControl(): DefaultLoadControl {
            return DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    1500, // minBufferMs
                    5000, // maxBufferMs
                    250,  // bufferForPlaybackMs — instant local start
                    500   // bufferForPlaybackAfterRebufferMs
                )
                .build()
        }
    }

    override fun getItemViewType(position: Int) =
        if (items[position].type == "VIDEO") TYPE_VIDEO else TYPE_IMAGE_SET

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == TYPE_VIDEO) {
            val container = FrameLayout(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(Color.BLACK)
            }
            val textureView = TextureView(parent.context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            val thumb = ImageView(parent.context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(Color.BLACK)
            }
            container.addView(textureView)
            container.addView(thumb)
            VideoViewHolder(container, textureView, thumb, scope)
        } else {
            val container = FrameLayout(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(Color.BLACK)
            }
            val viewPager = ViewPager2(parent.context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                orientation = ViewPager2.ORIENTATION_HORIZONTAL
                offscreenPageLimit = 1
            }
            val density = parent.resources.displayMetrics
            val dp12 = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 12f, density).toInt()
            val dp6 = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 6f, density).toInt()
            val dp28 = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 28f, density).toInt()
            val counterPill = TextView(parent.context).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.MONOSPACE
                gravity = Gravity.CENTER
                visibility = View.GONE
                setPadding(dp12, dp6, dp12, dp6)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp28.toFloat()
                    setColor(Color.parseColor("#AA0A0A0A"))
                    setStroke(1, Color.parseColor("#44FFFFFF"))
                }
            }
            val counterParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                bottomMargin = dp28
            }
            container.addView(viewPager)
            container.addView(counterPill, counterParams)
            ImageSetViewHolder(container, viewPager, counterPill)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = items[position]
        if (holder is VideoViewHolder) {
            holder.bind(item, autoPlay = (position == activePosition))
        } else if (holder is ImageSetViewHolder) {
            holder.bind(item, autoPlayAudio = (position == activePosition))
        }
    }

    override fun onViewAttachedToWindow(holder: RecyclerView.ViewHolder) {
        if (holder is VideoViewHolder) {
            attachedVideoHolders.add(holder)
            if (holder.bindingAdapterPosition == activePosition) holder.play() else holder.pause()
        }
        if (holder is ImageSetViewHolder) {
            attachedImageHolders.add(holder)
            if (holder.bindingAdapterPosition == activePosition) holder.startAudio() else holder.stopAudio()
        }
    }

    override fun onViewDetachedFromWindow(holder: RecyclerView.ViewHolder) {
        if (holder is VideoViewHolder) {
            holder.pause()
            attachedVideoHolders.remove(holder)
        }
        if (holder is ImageSetViewHolder) {
            holder.stopAudio()
            attachedImageHolders.remove(holder)
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is VideoViewHolder) holder.release()
        if (holder is ImageSetViewHolder) holder.release()
    }

    override fun getItemCount() = items.size

    fun playPosition(position: Int) {
        activePosition = position
        attachedVideoHolders.forEach {
            if (it.bindingAdapterPosition == position) it.play() else it.pause()
        }
        attachedImageHolders.forEach {
            if (it.bindingAdapterPosition == position) it.startAudio() else it.stopAudio()
        }
    }

    fun releaseAll() {
        attachedVideoHolders.forEach { it.release() }
        attachedVideoHolders.clear()
        attachedImageHolders.forEach { it.release() }
        attachedImageHolders.clear()
    }

    class VideoViewHolder(
        private val container: FrameLayout,
        private val textureView: TextureView,
        private val thumbnailView: ImageView,
        private val scope: CoroutineScope
    ) : RecyclerView.ViewHolder(container) {

        private var player: ExoPlayer? = null
        private var boundsJob: Job? = null
        private var videoWidth = 0f
        private var videoHeight = 0f
        private var contentBounds = ContentBounds.FULL

        private val layoutListener = View.OnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            if ((r - l) != (oldR - oldL) || (b - t) != (oldB - oldT)) {
                applyFitTransform()
            }
        }

        init {
            textureView.addOnLayoutChangeListener(layoutListener)
            container.setOnClickListener {
                player?.let { p ->
                    p.playWhenReady = !p.playWhenReady
                }
            }
        }

        fun bind(item: MediaEntity, autoPlay: Boolean) {
            release()
            videoWidth = 0f
            videoHeight = 0f

            val videoPath = item.localFilePath ?: return
            contentBounds = VideoBoundsDetector.getCached(videoPath) ?: ContentBounds.FULL

            thumbnailView.visibility = View.VISIBLE
            item.thumbnailPath?.let { path ->
                thumbnailView.load(File(path)) {
                    scale(Scale.FIT)
                }
            }

            // Detect any baked-in black pillarboxes/letterboxes asynchronously (cached after 1st run)
            if (VideoBoundsDetector.getCached(videoPath) == null) {
                boundsJob = scope.launch {
                    val detected = VideoBoundsDetector.detect(videoPath, item.thumbnailPath)
                    contentBounds = detected
                    applyFitTransform()
                }
            }

            player = ExoPlayer.Builder(itemView.context)
                .setLoadControl(createFastLocalLoadControl())
                .build()
                .apply {
                    setMediaItem(MediaItem.fromUri(Uri.fromFile(File(videoPath))))
                    repeatMode = Player.REPEAT_MODE_ONE
                    playWhenReady = autoPlay
                    setVideoTextureView(textureView)
                    addListener(object : Player.Listener {
                        override fun onVideoSizeChanged(videoSize: VideoSize) {
                            if (videoSize.width > 0 && videoSize.height > 0) {
                                videoWidth = videoSize.width * videoSize.pixelWidthHeightRatio
                                videoHeight = videoSize.height.toFloat()
                                applyFitTransform()
                            }
                        }

                        override fun onRenderedFirstFrame() {
                            thumbnailView.visibility = View.GONE
                            applyFitTransform()
                        }
                    })
                    prepare()
                }
        }

        /**
         * Scales the TextureView via Matrix so the true non-black video content fills
         * the MAXIMUM possible screen size without cutting off any edge of the content.
         * - Portrait content fills screen width/height cleanly.
         * - Horizontally long/wide content prioritizes full screen width with zero horizontal cropping.
         * - Videos with baked-in black sidebars (e.g. legacy 1280x720 pillarboxed files) expand
         *   the actual video content to full width with zero content loss.
         */
        private fun applyFitTransform() {
            val viewW = textureView.width.toFloat()
            val viewH = textureView.height.toFloat()
            if (viewW <= 0f || viewH <= 0f || videoWidth <= 0f || videoHeight <= 0f) return

            val contentW = videoWidth * contentBounds.widthFraction
            val contentH = videoHeight * contentBounds.heightFraction
            if (contentW <= 0f || contentH <= 0f) return

            val fitScale = min(viewW / contentW, viewH / contentH)
            val sx = (videoWidth * fitScale) / viewW
            val sy = (videoHeight * fitScale) / viewH

            val pivotX = contentBounds.centerX * viewW
            val pivotY = contentBounds.centerY * viewH

            val matrix = Matrix().apply {
                setScale(sx, sy, pivotX, pivotY)
                postTranslate(viewW * 0.5f - pivotX, viewH * 0.5f - pivotY)
            }
            textureView.setTransform(matrix)
        }

        fun play() {
            player?.playWhenReady = true
        }

        fun pause() {
            player?.playWhenReady = false
        }

        fun release() {
            boundsJob?.cancel()
            boundsJob = null
            player?.setVideoTextureView(null)
            player?.stop()
            player?.release()
            player = null
            textureView.setTransform(Matrix())
        }
    }

    class ImageSetViewHolder(
        container: View,
        private val viewPager: ViewPager2,
        private val counterPill: TextView
    ) : RecyclerView.ViewHolder(container) {
        private var audioPlayer: ExoPlayer? = null
        private var pageCallback: ViewPager2.OnPageChangeCallback? = null

        fun bind(item: MediaEntity, autoPlayAudio: Boolean) {
            release()
            val paths = item.imagePaths?.split(";")?.filter { it.isNotBlank() } ?: emptyList()
            viewPager.adapter = ImageAdapter(paths)

            pageCallback?.let { viewPager.unregisterOnPageChangeCallback(it) }
            if (paths.size > 1) {
                counterPill.visibility = View.VISIBLE
                counterPill.text = "1 / ${paths.size}"
                val cb = object : ViewPager2.OnPageChangeCallback() {
                    override fun onPageSelected(position: Int) {
                        counterPill.text = "${position + 1} / ${paths.size}"
                    }
                }
                pageCallback = cb
                viewPager.registerOnPageChangeCallback(cb)
            } else {
                counterPill.visibility = View.GONE
                pageCallback = null
            }

            if (item.audioFilePath != null) {
                audioPlayer = ExoPlayer.Builder(itemView.context)
                    .setLoadControl(createFastLocalLoadControl())
                    .build()
                    .apply {
                        setMediaItem(MediaItem.fromUri(Uri.fromFile(File(item.audioFilePath))))
                        repeatMode = Player.REPEAT_MODE_ONE
                        playWhenReady = autoPlayAudio
                        prepare()
                    }
            }
        }

        fun startAudio() {
            audioPlayer?.playWhenReady = true
        }

        fun stopAudio() {
            audioPlayer?.playWhenReady = false
        }

        fun release() {
            pageCallback?.let { viewPager.unregisterOnPageChangeCallback(it) }
            pageCallback = null
            audioPlayer?.stop()
            audioPlayer?.release()
            audioPlayer = null
        }
    }

    class ImageAdapter(private val paths: List<String>) : RecyclerView.Adapter<ImageAdapter.VH>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(
            ImageView(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                // Always fit to maximum screen bounds without cutting off any part of portrait or wide photos
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(Color.BLACK)
            }
        )

        override fun onBindViewHolder(holder: VH, position: Int) {
            val imageView = holder.itemView as ImageView
            val file = File(paths[position])
            imageView.load(file) {
                scale(Scale.FIT)
            }
        }

        override fun getItemCount() = paths.size
        class VH(v: View) : RecyclerView.ViewHolder(v)
    }
}
