package com.uservideo.widgetplayer.player

import android.graphics.Color
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import coil.load
import com.uservideo.widgetplayer.data.MediaEntity
import java.io.File

@OptIn(UnstableApi::class)
class MediaPagerAdapter(
    private val items: List<MediaEntity>,
    private val onDismissRequested: () -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val attachedVideoHolders = mutableSetOf<VideoViewHolder>()
    private val attachedImageHolders = mutableSetOf<ImageSetViewHolder>()

    companion object {
        private const val TYPE_VIDEO = 0
        private const val TYPE_IMAGE_SET = 1
    }

    override fun getItemViewType(position: Int) = if (items[position].type == "VIDEO") TYPE_VIDEO else TYPE_IMAGE_SET

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == TYPE_VIDEO) {
            val container = FrameLayout(parent.context).apply { layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }
            val thumb = ImageView(parent.context).apply { layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT); scaleType = ImageView.ScaleType.FIT_CENTER }
            val playerView = PlayerView(parent.context).apply { 
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                useController = false
                // Use FIT mode to avoid zooming/cropping, as requested
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
            container.addView(thumb); container.addView(playerView)
            VideoViewHolder(container, playerView, thumb)
        } else {
            val container = FrameLayout(parent.context).apply { layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }
            val viewPager = ViewPager2(parent.context).apply { 
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                orientation = ViewPager2.ORIENTATION_HORIZONTAL 
            }
            container.addView(viewPager)
            ImageSetViewHolder(container, viewPager)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = items[position]
        if (holder is VideoViewHolder) holder.bind(item) else if (holder is ImageSetViewHolder) holder.bind(item)
    }

    override fun onViewAttachedToWindow(holder: RecyclerView.ViewHolder) {
        if (holder is VideoViewHolder) attachedVideoHolders.add(holder)
        if (holder is ImageSetViewHolder) attachedImageHolders.add(holder)
    }

    override fun onViewDetachedFromWindow(holder: RecyclerView.ViewHolder) {
        if (holder is VideoViewHolder) { holder.pause(); attachedVideoHolders.remove(holder) }
        if (holder is ImageSetViewHolder) { holder.stopAudio(); attachedImageHolders.remove(holder) }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is VideoViewHolder) holder.release()
        if (holder is ImageSetViewHolder) holder.release()
    }

    override fun getItemCount() = items.size

    fun playPosition(position: Int) {
        attachedVideoHolders.forEach { if (it.bindingAdapterPosition == position) it.play() else it.pause() }
        attachedImageHolders.forEach { if (it.bindingAdapterPosition == position) it.startAudio() else it.stopAudio() }
    }

    fun releaseAll() {
        attachedVideoHolders.forEach { it.release() }; attachedVideoHolders.clear()
        attachedImageHolders.forEach { it.release() }; attachedImageHolders.clear()
    }

    class VideoViewHolder(container: View, private val playerView: PlayerView, private val thumbnailView: ImageView) : RecyclerView.ViewHolder(container) {
        private var player: ExoPlayer? = null
        fun bind(item: MediaEntity) {
            release()
            thumbnailView.visibility = View.VISIBLE
            item.thumbnailPath?.let { thumbnailView.load(File(it)) }
            player = ExoPlayer.Builder(itemView.context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(File(item.localFilePath!!))))
                repeatMode = Player.REPEAT_MODE_ONE
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_READY) thumbnailView.visibility = View.GONE }
                })
                prepare()
            }
            playerView.player = player
        }
        fun play() { player?.playWhenReady = true }
        fun pause() { player?.playWhenReady = false }
        fun release() { player?.stop(); player?.release(); player = null; playerView.player = null }
    }

    class ImageSetViewHolder(container: View, private val viewPager: ViewPager2) : RecyclerView.ViewHolder(container) {
        private var audioPlayer: ExoPlayer? = null
        fun bind(item: MediaEntity) {
            release()
            val paths = item.imagePaths?.split(";") ?: emptyList()
            viewPager.adapter = ImageAdapter(paths)
            
            if (item.audioFilePath != null) {
                audioPlayer = ExoPlayer.Builder(itemView.context).build().apply {
                    setMediaItem(MediaItem.fromUri(Uri.fromFile(File(item.audioFilePath))))
                    repeatMode = Player.REPEAT_MODE_ONE
                    prepare()
                }
            }
        }
        fun startAudio() { audioPlayer?.playWhenReady = true }
        fun stopAudio() { audioPlayer?.playWhenReady = false }
        fun release() { audioPlayer?.stop(); audioPlayer?.release(); audioPlayer = null }
    }

    class ImageAdapter(private val paths: List<String>) : RecyclerView.Adapter<ImageAdapter.VH>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(ImageView(parent.context).apply { 
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.BLACK)
        })
        override fun onBindViewHolder(holder: VH, position: Int) { (holder.itemView as ImageView).load(File(paths[position])) }
        override fun getItemCount() = paths.size
        class VH(v: View) : RecyclerView.ViewHolder(v)
    }
}
