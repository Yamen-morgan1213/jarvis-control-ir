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
 * Features video-style Prev / Pause / Replay / Next controls + 1-tap IT REACTED! Auto-Save.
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
    private var replayBtn: TextView? = null
    private var nextBtn: TextView? = null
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

    private fun makeSmallBtn(label: String, marginEndDp: Int = 6, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(10), dp(8), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#262D3D"))
                cornerRadius = dp(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (marginEndDp > 0) marginEnd = dp(marginEndDp)
            }
            setOnClickListener { onClick() }
        }
    }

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
            textSize = 23f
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
            text = "IT REACTED! · AUTO-SAVE"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(17), dp(16), dp(17))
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
        backBtn = makeSmallBtn("◀ Prev", 6) { sweepController.stepBackAndFire() }
        pauseBtn = makeSmallBtn("Pause", 6) { }
        replayBtn = makeSmallBtn("↻", 6) { sweepController.replayCurrent() }
        nextBtn = makeSmallBtn("Next ▶", 0) { sweepController.stepForwardAndFire() }
        secondaryRow.addView(backBtn)
        secondaryRow.addView(pauseBtn)
        secondaryRow.addView(replayBtn)
        secondaryRow.addView(nextBtn)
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

        val catTitle = if (state.isAllCategoriesMode) {
            "ALL · ${state.activeCategory.displayName.uppercase()}"
        } else {
            state.category.displayName.uppercase()
        }

        when (state.phase) {
            SweepPhase.RUNNING, SweepPhase.PAUSED -> {
                titleView?.text = "JARVIS IR SWEEP · $catTitle (${state.currentIndex + 1}/${state.totalCodesets})"
                brandView?.text = cs?.brand ?: "Scanning..."
                subtitleView?.text = if (state.phase == SweepPhase.PAUSED) {
                    "Paused · Use ◀ Prev / ↻ / Next ▶ or Auto-Save"
                } else {
                    "${cs?.variantLabel ?: ""} · ${cs?.protocolLabel ?: "IR"}"
                }
                primaryBtn?.text = "IT REACTED! · AUTO-SAVE"
                primaryBtn?.background = GradientDrawable().apply {
                    setColor(Color.parseColor("#10B981"))
                    cornerRadius = dp(20).toFloat()
                }
                primaryBtn?.setOnClickListener { sweepController.lockAndSave() }
                backBtn?.visibility = View.VISIBLE
                replayBtn?.visibility = View.VISIBLE
                nextBtn?.visibility = View.VISIBLE
                pauseBtn?.visibility = View.VISIBLE
                pauseBtn?.text = if (state.phase == SweepPhase.PAUSED) "▶ Play" else "⏸ Pause"
                pauseBtn?.setOnClickListener {
                    if (state.phase == SweepPhase.PAUSED) sweepController.resume() else sweepController.pause()
                }
            }

            SweepPhase.VERIFYING -> {
                titleView?.text = "CANDIDATE MATCHED · ${cs?.brand ?: ""}"
                brandView?.text = "${cs?.brand ?: ""} (${cs?.protocolLabel ?: ""})"
                subtitleView?.text = "Tap Save to lock full control for Jarvis!"
                primaryBtn?.text = "SAVE & UNLOCK FULL CONTROL"
                primaryBtn?.background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1677FF"))
                    cornerRadius = dp(20).toFloat()
                }
                primaryBtn?.setOnClickListener { sweepController.lockAndSave() }
                pauseBtn?.text = "Next ▶"
                pauseBtn?.setOnClickListener { sweepController.stepForwardAndFire() }
            }

            SweepPhase.LOCKED -> {
                titleView?.text = "AUTO-SAVED TO JARVIS MCP"
                brandView?.text = state.lockedRemote?.name ?: cs?.brand ?: "Saved!"
                subtitleView?.text = "Full IR control unlocked for Gemini & app."
                primaryBtn?.text = "Done"
                primaryBtn?.background = GradientDrawable().apply {
                    setColor(Color.parseColor("#10B981"))
                    cornerRadius = dp(20).toFloat()
                }
                primaryBtn?.setOnClickListener { dismissInternal() }
                backBtn?.visibility = View.GONE
                pauseBtn?.visibility = View.GONE
                replayBtn?.visibility = View.GONE
                nextBtn?.visibility = View.GONE
                mainHandler.postDelayed({ dismissInternal() }, 2400L)
            }

            else -> dismissInternal()
        }
    }

    private fun dismissInternal() {
        rootView?.let { v ->
            try {
                windowManager.removeView(v)
            } catch (_: Throwable) {
            }
        }
        rootView = null
    }
}
