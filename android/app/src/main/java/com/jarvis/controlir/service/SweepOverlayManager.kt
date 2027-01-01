package com.jarvis.controlir.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.jarvis.controlir.ir.SweepController
import com.jarvis.controlir.ir.SweepPhase
import com.jarvis.controlir.ir.SweepState

/**
 * Sleek native ColorOS 16 floating overlay displayed when Gemini triggers an
 * "I Don't Know the Brand" auto-sweep remotely while the user is in another app.
 * Displays the live brand pulsing + a giant unmistakable "IT REACTED!" button + 1-tap Lock & Save!
 */
class SweepOverlayManager(
    private val context: Context,
    private val sweepController: SweepController
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var rootView: LinearLayout? = null
    private var titleView: TextView? = null
    private var brandView: TextView? = null
    private var subtitleView: TextView? = null
    private var progressBar: ProgressBar? = null
    private var primaryBtn: TextView? = null
    private var backBtn: TextView? = null
    private var pauseBtn: TextView? = null
    private var closeBtn: TextView? = null

    fun canShowOverlay(): Boolean = Settings.canDrawOverlays(context)

    fun update(state: SweepState) {
        mainHandler.post {
            if (!state.triggeredByMcp || state.phase == SweepPhase.IDLE || state.phase == SweepPhase.STOPPED) {
                dismissInternal()
                return@post
            }
            if (!canShowOverlay()) return@post
            ensureCreated()
            render(state)
        }
    }

    fun dismiss() {
        mainHandler.post { dismissInternal() }
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        v.toFloat(),
        context.resources.displayMetrics
    ).toInt()

    private fun ensureCreated() {
        if (rootView != null) return

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F8141720"))
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), Color.parseColor("#30FFFFFF"))
            }
            elevation = dp(14).toFloat()
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        titleView = TextView(context).apply {
            text = "JARVIS IR SWEEP"
            setTextColor(Color.parseColor("#60A5FA"))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        closeBtn = TextView(context).apply {
            text = "Stop"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 13f
            setPadding(dp(10), dp(4), dp(4), dp(4))
            setOnClickListener { sweepController.stop() }
        }
        headerRow.addView(titleView)
        headerRow.addView(closeBtn)
        card.addView(headerRow)

        brandView = TextView(context).apply {
            text = "Scanning..."
            setTextColor(Color.WHITE)
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(8), 0, dp(2))
        }
        card.addView(brandView)

        subtitleView = TextView(context).apply {
            text = "Point Oppo Reno 16 at the device"
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 13f
            setPadding(0, 0, 0, dp(10))
        }
        card.addView(subtitleView)

        progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(6)
            ).apply { bottomMargin = dp(14) }
        }
        card.addView(progressBar)

        primaryBtn = TextView(context).apply {
            text = "IT REACTED!"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(18), dp(16), dp(18))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#10B981"))
                cornerRadius = dp(20).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        card.addView(primaryBtn)

        val secondaryRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        backBtn = TextView(context).apply {
            text = "← Back 1"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#262D3D"))
                cornerRadius = dp(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener { sweepController.stepBackAndFire() }
        }
        pauseBtn = TextView(context).apply {
            text = "Pause"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#262D3D"))
                cornerRadius = dp(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        secondaryRow.addView(backBtn)
        secondaryRow.addView(pauseBtn)
        card.addView(secondaryRow)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(48)
            horizontalMargin = 0.04f
        }

        try {
            windowManager.addView(card, params)
            rootView = card
        } catch (_: Throwable) {
            rootView = null
        }
    }

    private fun render(state: SweepState) {
        val cs = state.currentCodeset
        val pct = if (state.totalCodesets > 0) {
            (((state.currentIndex + 1) * 100) / state.totalCodesets).coerceIn(0, 100)
        } else 0
        progressBar?.progress = pct

        when (state.phase) {
            SweepPhase.RUNNING, SweepPhase.PAUSED -> {
                val catHeader = if (state.isAllCategoriesMode) {
                    "ALL IR · ${state.activeCategory.shortName.uppercase()}"
                } else {
                    state.category.displayName.uppercase()
                }
                titleView?.text = "JARVIS IR SWEEP · $catHeader (${state.currentIndex + 1}/${state.totalCodesets})"
                brandView?.text = cs?.brand ?: "Scanning..."
                subtitleView?.text = if (state.phase == SweepPhase.PAUSED) {
                    "Paused on ${cs?.variantLabel ?: ""} — tap IT REACTED! or Resume"
                } else {
                    "Pulsing ${cs?.protocolLabel ?: ""} · Point phone at device"
                }
                primaryBtn?.text = "IT REACTED!"
                (primaryBtn?.background as? GradientDrawable)?.setColor(Color.parseColor("#10B981"))
                primaryBtn?.setOnClickListener { sweepController.markReacted() }
                backBtn?.visibility = View.VISIBLE
                pauseBtn?.text = if (state.phase == SweepPhase.PAUSED) "Resume" else "Pause"
                pauseBtn?.setOnClickListener {
                    if (state.phase == SweepPhase.PAUSED) sweepController.resume() else sweepController.pause()
                }
            }

            SweepPhase.VERIFYING -> {
                titleView?.text = "VERIFY MATCH · ${state.activeCategory.shortName.uppercase()} · ${cs?.brand ?: ""}"
                brandView?.text = "${cs?.brand ?: ""} Locked Candidate"
                val testKey = state.activeCategory.verifyButtons.getOrNull(1) ?: state.activeCategory.sweepTestButton
                subtitleView?.text = "Tap 'Save & Unlock' now or test $testKey to confirm"
                primaryBtn?.text = "SAVE & UNLOCK FULL REMOTE"
                (primaryBtn?.background as? GradientDrawable)?.setColor(Color.parseColor("#1677FF"))
                primaryBtn?.setOnClickListener {
                    sweepController.lockAndSave(state.suggestedRemoteName, state.suggestedRoom)
                }
                backBtn?.visibility = View.VISIBLE
                backBtn?.text = "Test $testKey"
                backBtn?.setOnClickListener { sweepController.fireVerifyButton(testKey) }
                pauseBtn?.text = "Try Next"
                pauseBtn?.setOnClickListener { sweepController.rejectAndContinue() }
            }

            SweepPhase.LOCKED -> {
                titleView?.text = "PAIRED & SAVED!"
                brandView?.text = state.lockedRemote?.name ?: cs?.brand ?: "Saved"
                subtitleView?.text = "Full control unlocked in app & for Jarvis!"
                primaryBtn?.text = "DONE"
                (primaryBtn?.background as? GradientDrawable)?.setColor(Color.parseColor("#10B981"))
                primaryBtn?.setOnClickListener { sweepController.resetToIdle() }
                backBtn?.visibility = View.GONE
                pauseBtn?.text = "Close"
                pauseBtn?.setOnClickListener { sweepController.resetToIdle() }
            }

            else -> dismissInternal()
        }
    }

    private fun dismissInternal() {
        rootView?.let { v ->
            try {
                windowManager.removeView(v)
            } catch (_: Throwable) {
                // ignore
            }
        }
        rootView = null
    }
}
