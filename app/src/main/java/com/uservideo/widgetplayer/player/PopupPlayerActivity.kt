package com.uservideo.widgetplayer.player

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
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

        // Edge-to-edge full-screen playback so media fills the display cleanly
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        val collectionId = intent.getLongExtra(EXTRA_COLLECTION_ID, -1L)

        val root = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.BLACK)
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
                showError(root, "Collection '${collection?.name ?: ""}' is empty.")
                return@launch
            }

            // Full-screen swipeable media pager with 1-page preloading for instant swipes
            pager = ViewPager2(this@PopupPlayerActivity).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                orientation = ViewPager2.ORIENTATION_VERTICAL
                offscreenPageLimit = 1

                adapter = MediaPagerAdapter(
                    items = items,
                    scope = lifecycleScope,
                    onDismissRequested = { finish() }
                ).also {
                    this@PopupPlayerActivity.adapter = it
                }

                registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                    override fun onPageSelected(position: Int) {
                        this@PopupPlayerActivity.adapter?.playPosition(position)
                    }
                })
            }
            root.addView(pager)
            pager.post { adapter?.playPosition(pager.currentItem) }

            // Subtle top-start monochrome close button (48dp touch target)
            val closeSize = dp(44)
            val closeBtn = TextView(this@PopupPlayerActivity).apply {
                text = "✕"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                gravity = Gravity.CENTER
                contentDescription = "Close player"
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#990A0A0A"))
                    setStroke(dp(1), Color.parseColor("#44FFFFFF"))
                }
                setOnClickListener { finish() }
            }
            val closeParams = FrameLayout.LayoutParams(closeSize, closeSize).apply {
                gravity = Gravity.TOP or Gravity.START
                marginStart = dp(16)
                topMargin = dp(16)
            }
            root.addView(closeBtn, closeParams)

            // Monochrome Focus Timer pill at top-end
            timerTv = TextView(this@PopupPlayerActivity).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.MONOSPACE
                gravity = Gravity.CENTER
                visibility = View.GONE
                setPadding(dp(14), dp(8), dp(14), dp(8))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(20).toFloat()
                    setColor(Color.parseColor("#AA0A0A0A"))
                    setStroke(dp(1), Color.parseColor("#44FFFFFF"))
                }
            }
            val timerParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                marginEnd = dp(16)
                topMargin = dp(16)
            }
            root.addView(timerTv, timerParams)

            // Respect status bar inset for floating controls while media stays edge-to-edge
            ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
                val topInset = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
                closeParams.topMargin = topInset + dp(12)
                closeBtn.layoutParams = closeParams
                timerParams.topMargin = topInset + dp(12)
                timerTv?.layoutParams = timerParams
                insets
            }
            ViewCompat.requestApplyInsets(root)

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
        timerTv?.text = String.format(Locale.getDefault(), "FOCUS %02d:%02d", mins, secs)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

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
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(dp(32), dp(32), dp(32), dp(32))
            setOnClickListener { finish() }
        }
        container.addView(
            tv,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    companion object {
        const val EXTRA_COLLECTION_ID = "extra_collection_id"
    }
}
