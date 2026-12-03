package com.uservideo.widgetplayer.player

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.CountDownTimer
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import com.uservideo.widgetplayer.R
import java.util.Locale

class AccessDeniedActivity : AppCompatActivity() {

    private var timer: CountDownTimer? = null
    private lateinit var timerTv: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val endTime = intent.getLongExtra("end_time", 0L)
        val collectionName = intent.getStringExtra("collection_name") ?: "Unknown"
        val millisLeft = endTime - System.currentTimeMillis()

        val displayFont = ResourcesCompat.getFont(this, R.font.space_grotesk)
        val bodyFont = ResourcesCompat.getFont(this, R.font.inter)
        val monoFont = ResourcesCompat.getFont(this, R.font.jetbrains_mono)

        val root = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#0A0A0A"))
        }
        setContentView(root)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        val titleTv = TextView(this).apply {
            text = "Focus Mode Active"
            setTextColor(Color.parseColor("#FAFAFA"))
            textSize = 24f
            letterSpacing = -0.02f
            typeface = displayFont
            setPadding(0, 0, 0, 8)
            gravity = Gravity.CENTER
        }

        val colTv = TextView(this).apply {
            text = collectionName.uppercase(Locale.getDefault())
            setTextColor(Color.parseColor("#9E9E9E"))
            textSize = 11f
            letterSpacing = 0.08f
            typeface = monoFont
            setPadding(0, 0, 0, 32)
            gravity = Gravity.CENTER
        }

        timerTv = TextView(this).apply {
            setTextColor(Color.parseColor("#FAFAFA"))
            textSize = 48f
            typeface = monoFont ?: android.graphics.Typeface.MONOSPACE
            setPadding(0, 0, 0, 48)
            gravity = Gravity.CENTER
        }

        val messageTv = TextView(this).apply {
            text = "This app is restricted right now.\nTap anywhere to return home."
            setTextColor(Color.parseColor("#9E9E9E"))
            textSize = 14f
            typeface = bodyFont
            gravity = Gravity.CENTER
            setPadding(64, 0, 64, 0)
        }

        container.addView(titleTv)
        container.addView(colTv)
        container.addView(timerTv)
        container.addView(messageTv)

        root.addView(
            container,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        startCountdown(millisLeft)
        root.setOnClickListener { returnToHome() }
    }

    private fun startCountdown(millis: Long) {
        timer?.cancel()
        timer = object : CountDownTimer(millis, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val totalSecs = millisUntilFinished / 1000
                val mins = totalSecs / 60
                val secs = totalSecs % 60
                timerTv.text = String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
            }
            override fun onFinish() { finish() }
        }.start()
    }

    private fun returnToHome() {
        val startMain = Intent(Intent.ACTION_MAIN)
        startMain.addCategory(Intent.CATEGORY_HOME)
        startMain.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        startActivity(startMain)
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        @Suppress("DEPRECATION")
        super.onBackPressed()
        returnToHome()
    }

    override fun onDestroy() {
        super.onDestroy()
        timer?.cancel()
    }
}
