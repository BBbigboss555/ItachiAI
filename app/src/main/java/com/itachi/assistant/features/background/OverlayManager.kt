package com.itachi.assistant.features.background

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import com.itachi.assistant.MainActivity
import com.itachi.assistant.core.common.AssistantState
import com.itachi.assistant.core.common.AssistantStateHolder
import com.itachi.assistant.core.permissions.PermissionManager
import com.itachi.assistant.data.preferences.ItachiPreferences
import com.itachi.assistant.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Movable Sharingan-inspired floating overlay assistant bubble.
 * - Respects SYSTEM_ALERT_WINDOW strictly.
 * - Displays actual live AssistantState (Idle, Listening, Processing, Speaking, Paused, Error).
 * - Tap opens ITACHI voice conversation; drag repositions with edge snapping; close badge hides it.
 */
@Singleton
class OverlayManager @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val appScope: CoroutineScope,
    private val stateHolder: AssistantStateHolder,
    private val permissionManager: PermissionManager,
    private val preferences: ItachiPreferences
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager: WindowManager? =
        context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

    private var containerView: FrameLayout? = null
    private var bubbleView: SharinganOverlayView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var stateObserverJob: Job? = null

    fun show(): Boolean {
        if (!permissionManager.hasOverlay()) {
            stateHolder.setOverlayVisible(false)
            return false
        }
        val wm = windowManager ?: return false

        mainHandler.post {
            if (containerView != null) {
                stateHolder.setOverlayVisible(true)
                return@post
            }

            try {
                val density = context.resources.displayMetrics.density
                val bubbleSizePx = (64 * density).toInt()
                val closeSizePx = (20 * density).toInt()
                val containerSizePx = bubbleSizePx + (10 * density).toInt()

                val root = FrameLayout(context)

                val orb = SharinganOverlayView(context).apply {
                    contentDescription = "ITACHI AI floating assistant bubble"
                }
                val orbParams = FrameLayout.LayoutParams(bubbleSizePx, bubbleSizePx).apply {
                    gravity = Gravity.BOTTOM or Gravity.START
                }
                root.addView(orb, orbParams)

                // Subtle close/hide chip in top-right corner of the bubble container.
                val closeChip = TextView(context).apply {
                    text = "×"
                    textSize = 12f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(Color.argb(230, 20, 20, 26))
                        setStroke((1 * density).toInt(), Color.rgb(220, 20, 60))
                    }
                    setOnClickListener {
                        appScope.launch { preferences.setOverlayBubbleEnabled(false) }
                        hide()
                    }
                }
                val closeParams = FrameLayout.LayoutParams(closeSizePx, closeSizePx).apply {
                    gravity = Gravity.TOP or Gravity.END
                }
                root.addView(closeChip, closeParams)

                val params = WindowManager.LayoutParams(
                    containerSizePx,
                    containerSizePx,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    x = (24 * density).toInt()
                    y = (220 * density).toInt()
                }

                attachDragAndTapListener(orb, root, params, wm)
                wm.addView(root, params)

                containerView = root
                bubbleView = orb
                layoutParams = params
                stateHolder.setOverlayVisible(true)
                observeAssistantState()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to display floating overlay", e)
                stateHolder.setOverlayVisible(false)
            }
        }
        return true
    }

    fun hide() {
        stateObserverJob?.cancel()
        stateObserverJob = null

        mainHandler.post {
            val view = containerView
            containerView = null
            bubbleView?.stopAnimation()
            bubbleView = null
            layoutParams = null
            if (view != null) {
                runCatching { windowManager?.removeView(view) }
                    .onFailure { Log.w(TAG, "Error removing overlay view", it) }
            }
            stateHolder.setOverlayVisible(false)
        }
    }

    private fun observeAssistantState() {
        stateObserverJob?.cancel()
        stateObserverJob = appScope.launch {
            stateHolder.snapshot.collectLatest { snap ->
                mainHandler.post {
                    bubbleView?.updateState(snap.state, snap.audioLevel)
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragAndTapListener(
        touchTarget: View,
        root: View,
        params: WindowManager.LayoutParams,
        wm: WindowManager
    ) {
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        touchTarget.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        moved = true
                    }
                    if (moved) {
                        params.x = initialX + dx.toInt()
                        params.y = initialY + dy.toInt()
                        runCatching { wm.updateViewLayout(root, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        openAssistantVoice()
                    } else {
                        // Snap horizontally to nearest screen edge so bubble never obscures apps.
                        val displayMetrics = context.resources.displayMetrics
                        val screenWidth = displayMetrics.widthPixels
                        val mid = params.x + (root.width / 2)
                        params.x = if (mid < screenWidth / 2) 12 else (screenWidth - root.width - 12).coerceAtLeast(12)
                        params.y = params.y.coerceIn(64, (displayMetrics.heightPixels - root.height - 64).coerceAtLeast(64))
                        runCatching { wm.updateViewLayout(root, params) }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun openAssistantVoice() {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_VOICE_CONVERSATION, true)
        }
        context.startActivity(intent)
    }

    companion object {
        private const val TAG = "OverlayManager"
    }
}

/**
 * Lightweight animated Canvas view drawing a dark Sharingan-inspired orb
 * that reflects real assistant states without consuming excessive GPU/battery.
 */
private class SharinganOverlayView(context: Context) : View(context) {

    private var state: AssistantState = AssistantState.IDLE
    private var audioLevel: Float = 0f
    private var rotationAngle: Float = 0f

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 6000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val speedFactor = when (state) {
                AssistantState.PROCESSING -> 4.0f
                AssistantState.LISTENING -> 2.4f
                AssistantState.SPEAKING -> 1.8f
                AssistantState.PAUSED -> 0.1f
                else -> 0.6f
            }
            rotationAngle = ((rotationAngle + speedFactor) % 360f)
            invalidate()
        }
    }

    init {
        animator.start()
    }

    fun updateState(newState: AssistantState, newAudioLevel: Float) {
        state = newState
        audioLevel = newAudioLevel.coerceIn(0f, 1f)
        invalidate()
    }

    fun stopAnimation() {
        animator.cancel()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxRadius = (minOf(width, height) / 2f) * 0.92f

        val accentColor = when (state) {
            AssistantState.LISTENING -> Color.rgb(255, 42, 66)
            AssistantState.PROCESSING -> Color.rgb(255, 100, 50)
            AssistantState.SPEAKING -> Color.rgb(220, 20, 60)
            AssistantState.BACKGROUND_ACTIVE -> Color.rgb(16, 185, 129)
            AssistantState.PAUSED -> Color.rgb(120, 124, 138)
            AssistantState.ERROR -> Color.rgb(245, 158, 11)
            AssistantState.IDLE -> Color.rgb(185, 28, 48)
        }

        // Glow backdrop
        bgPaint.shader = RadialGradient(
            cx,
            cy,
            maxRadius,
            intArrayOf(accentColor, Color.rgb(10, 10, 14)),
            floatArrayOf(0.15f, 1f),
            Shader.TileMode.CLAMP
        )
        val pulseBoost = if (state == AssistantState.LISTENING || state == AssistantState.SPEAKING) {
            audioLevel * maxRadius * 0.08f
        } else {
            0f
        }
        canvas.drawCircle(cx, cy, (maxRadius * 0.9f) + pulseBoost, bgPaint)

        // Dark outer obsidian shell
        fillPaint.color = Color.argb(215, 8, 8, 12)
        canvas.drawCircle(cx, cy, maxRadius * 0.78f, fillPaint)

        // Iris
        fillPaint.color = if (state == AssistantState.PAUSED) Color.rgb(75, 78, 88) else Color.rgb(175, 12, 34)
        canvas.drawCircle(cx, cy, maxRadius * 0.54f, fillPaint)

        // Outer neon ring
        ringPaint.color = accentColor
        ringPaint.strokeWidth = maxRadius * 0.08f
        canvas.drawCircle(cx, cy, maxRadius * 0.80f, ringPaint)

        // Inner tactical ring
        ringPaint.color = Color.rgb(12, 12, 16)
        ringPaint.strokeWidth = maxRadius * 0.06f
        canvas.drawCircle(cx, cy, maxRadius * 0.34f, ringPaint)

        // Rotating 3-tomoe Sharingan dots
        fillPaint.color = Color.rgb(10, 10, 12)
        val tomoeOrbit = maxRadius * 0.34f
        val tomoeRadius = maxRadius * 0.085f
        for (i in 0 until 3) {
            val angleRad = Math.toRadians((rotationAngle + i * 120f).toDouble())
            val tx = cx + (tomoeOrbit * cos(angleRad)).toFloat()
            val ty = cy + (tomoeOrbit * sin(angleRad)).toFloat()
            canvas.drawCircle(tx, ty, tomoeRadius, fillPaint)
        }

        // Pupil
        fillPaint.color = Color.rgb(10, 10, 12)
        canvas.drawCircle(cx, cy, maxRadius * 0.16f, fillPaint)
    }
}
