package com.uservideo.widgetplayer.player

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.viewpager2.widget.ViewPager2
import com.uservideo.widgetplayer.data.AppDatabase
import com.uservideo.widgetplayer.service.AppRestrictionService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale

class PopupPlayerActivity : AppCompatActivity() {

    private var adapter: MediaPagerAdapter? = null
    private lateinit var pager: ViewPager2
    private var timerTv: TextView? = null
    private var timerJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val collectionId = intent.getLongExtra(EXTRA_COLLECTION_ID, -1L)
        
        val root = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#BB000000"))
            setOnClickListener { finish() }
        }
        setContentView(root)

        if (collectionId < 0) {
            showError(root, "Widget not configured.")
            return
        }

        val db = AppDatabase.get(this)
        lifecycleScope.launch {
            val collection = db.collectionDao().getById(collectionId)
            
            // Trigger App Restriction if enabled
            if (collection?.isRestrictionEnabled == true) {
                val serviceIntent = Intent(this@PopupPlayerActivity, AppRestrictionService::class.java).apply {
                    putExtra("collection_id", collection.id)
                    putExtra("duration_mins", collection.restrictionDurationMinutes)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
            }

            val items = db.mediaDao().getForCollectionOnce(collectionId).let {
                if (collection?.isRandomOrder == true) it.shuffled() else it
            }

            if (items.isEmpty()) {
                showError(root, "Collection '${collection?.name}' is empty.")
                return@launch
            }

            val card = FrameLayout(this@PopupPlayerActivity).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (resources.displayMetrics.heightPixels * 0.95).toInt()
                ).apply {
                    gravity = Gravity.CENTER
                }
                setOnClickListener { /* prevent closing */ }
            }
            root.addView(card)

            pager = ViewPager2(this@PopupPlayerActivity).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                orientation = ViewPager2.ORIENTATION_VERTICAL
                
                adapter = MediaPagerAdapter(items, onDismissRequested = { finish() }).also {
                    this@PopupPlayerActivity.adapter = it
                }
                
                registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                    override fun onPageSelected(position: Int) {
                        this@PopupPlayerActivity.adapter?.playPosition(position)
                    }
                })
            }
            card.addView(pager)

            // Add Overlay Timer
            timerTv = TextView(this@PopupPlayerActivity).apply {
                setTextColor(Color.WHITE)
                textSize = 14f
                setBackgroundColor(Color.parseColor("#80000000"))
                setPadding(24, 12, 24, 12)
                gravity = Gravity.CENTER
            }
            val timerParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                topMargin = 40
                rightMargin = 40
            }
            card.addView(timerTv, timerParams)

            observeFocusMode()
        }
    }

    private fun observeFocusMode() {
        timerJob = lifecycleScope.launch {
            AppRestrictionService.focusState.collectLatest { state ->
                if (state != null) {
                    timerTv?.visibility = View.VISIBLE
                    updateTimerText(state.remainingMillis)
                } else {
                    timerTv?.visibility = View.GONE
                }
            }
        }
    }

    private fun updateTimerText(millis: Long) {
        val totalSecs = (millis / 1000).coerceAtLeast(0)
        val mins = totalSecs / 60
        val secs = totalSecs % 60
        timerTv?.text = String.format(Locale.getDefault(), "Focus: %02d:%02d", mins, secs)
    }

    override fun onPause() {
        super.onPause()
        adapter?.playPosition(-1)
    }

    override fun onDestroy() {
        super.onDestroy()
        adapter?.releaseAll()
        timerJob?.cancel()
    }

    private fun showError(container: ViewGroup, message: String) {
        val tv = TextView(this).apply {
            text = message
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(64, 64, 64, 64)
            setOnClickListener { finish() }
        }
        container.addView(tv, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
    }

    companion object {
        const val EXTRA_COLLECTION_ID = "extra_collection_id"
    }
}
