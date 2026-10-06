package io.github.kingofflame.tapgo.automation.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.kingofflame.tapgo.R
import io.github.kingofflame.tapgo.automation.PickKind
import io.github.kingofflame.tapgo.automation.ScreenMetrics
import io.github.kingofflame.tapgo.core.engine.PixelGesture
import io.github.kingofflame.tapgo.core.engine.RunOutcome
import io.github.kingofflame.tapgo.core.engine.RunState
import io.github.kingofflame.tapgo.core.engine.ScreenSize
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.QuickTarget
import io.github.kingofflame.tapgo.core.model.Recording
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.model.newId
import kotlin.math.abs

/**
 * Floating controls and draggable targets, drawn as TYPE_ACCESSIBILITY_OVERLAY windows owned by the
 * accessibility service (no SYSTEM_ALERT_WINDOW permission needed). Contains no ads, ever.
 *
 * Targets store normalized positions as the source of truth, so rotation or display-size changes
 * simply re-project them onto the new screen size.
 */
internal class OverlayController(
    private val context: Context,
    private val listener: Listener,
) {
    interface Listener {
        fun onPlayPause()
        fun onStop()
        fun onClose()
        fun onSaveQuick(targets: List<QuickTarget>)
        fun onPickDone(points: List<NormalizedPoint>)
        fun onPickCancelled()
        fun onMessage(text: String)

        /** Quick mode: switch to the next tap interval preset. */
        fun onCycleInterval()

        /** Run mode: the user dragged workflow markers to new positions (not running). */
        fun onTargetsMoved(positions: Map<String, List<NormalizedPoint>>)

        /** Record mode: the user's touch was captured; perform it so the app underneath reacts. */
        fun onRecordedGesture(action: Action)

        /** Record mode: the user pressed ✓. */
        fun onSaveRecording(recording: Recording)
    }

    enum class Mode { Quick, Run, Pick, Record }

    private class Target(
        val id: String,
        val swipe: Boolean,
        val points: MutableList<NormalizedPoint>,
        var enabled: Boolean,
        /** Workflow step number shown on the marker (Run mode); null = numbered by position. */
        val label: String? = null,
        /** Scroll handles move together: the scroll keeps its direction and distance. */
        val scroll: Boolean = false,
        /** Multi-finger tap: every point is its own finger, numbered on the marker. */
        val multi: Boolean = false,
    )

    private class Handle(
        val target: Target,
        val pointIndex: Int,
        val view: TargetMarkerView,
        val params: WindowManager.LayoutParams,
    )

    private val wm: WindowManager = context.getSystemService(WindowManager::class.java)
    private val markerSize = context.dpInt(56)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var mode: Mode? = null
    private val targets = mutableListOf<Target>()
    private val handles = mutableListOf<Handle>()
    private var linesView: SwipeLinesView? = null
    private var linesParams: WindowManager.LayoutParams? = null
    private var controller: LinearLayout? = null
    private var controllerParams: WindowManager.LayoutParams? = null
    private var collapsed = false
    private var running = false
    private var paused = false
    private var statusLine = ""

    /** Run mode: markers are draggable only while the user is explicitly adjusting them. */
    private var adjusting = false

    /** Set when Play is pressed so markers stop catching touches before the first gesture lands. */
    private var lockedForRun = false

    /** Run mode: target id for each workflow step index (null for waits, loops and disabled steps). */
    private var stepTargetIds: List<String?> = emptyList()

    /** Target whose step is executing (or ran last) in the current run, highlighted on screen. */
    private var activeTargetId: String? = null

    /** Record mode: full-screen layer that catches the user's touches while Watch Me records. */
    private var captureView: View? = null
    private var captureParams: WindowManager.LayoutParams? = null
    private var recording: Recording? = null

    /**
     * Watch Me replays each captured touch through the accessibility API. Until the recording layer
     * is really hidden, that replay could land on the layer itself and be recorded again, so the
     * layer ignores touches while a replay is in flight and briefly afterwards.
     */
    private var replaying = false
    private var replayQuietUntil = 0L

    /** Where the replay in flight touches the screen; only touches there can be its echo. */
    private var replayPoints: List<Pair<Float, Float>> = emptyList()
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val restoreCaptureLayer = Runnable { restoreCapture() }

    /** Windows made invisible and pass-through while a gesture is in flight, with their original flags. */
    private val hiddenForGesture = mutableListOf<Triple<View, WindowManager.LayoutParams, Int>>()

    /** Chain progress, e.g. "Chain 2/3"; null when not running a chain. */
    private var chainLabel: String? = null
    private var chainActive = false
    private var chainPaused = false

    /** Where the user last dragged the controller, kept while a chain swaps workflows. */
    private var lastControllerX: Int? = null
    private var lastControllerY: Int? = null

    /** Shown on the speed button in Quick mode, e.g. "0.5s". */
    var intervalLabel: String = ""
        set(value) {
            field = value
            renderController()
        }

    val isShowing: Boolean get() = mode != null
    val currentMode: Mode? get() = mode

    // ---- sessions ------------------------------------------------------------------------------

    fun showQuick(initial: List<QuickTarget>) {
        dismiss()
        mode = Mode.Quick
        initial.ifEmpty { listOf(QuickTarget.TapTarget(point = NormalizedPoint.Center)) }.forEach {
            targets += when (it) {
                is QuickTarget.TapTarget -> Target(it.id, false, mutableListOf(it.point), it.enabled)
                is QuickTarget.SwipeTarget -> Target(it.id, true, mutableListOf(it.start, it.end), it.enabled)
            }
        }
        statusLine = context.getString(R.string.overlay_status_ready)
        attachAll()
    }

    fun showRun(workflow: Workflow) {
        dismiss()
        mode = Mode.Run
        stepTargetIds = workflow.steps.map { step ->
            step.id.takeIf { step.enabled && step.action.isGesture }
        }
        workflow.steps.forEachIndexed { index, step ->
            if (!step.enabled) return@forEachIndexed
            val n = (index + 1).toString()
            when (val a = step.action) {
                is Action.Tap -> targets += Target(step.id, false, mutableListOf(a.point), true, n)
                is Action.DoubleTap -> targets += Target(step.id, false, mutableListOf(a.point), true, n)
                is Action.LongPress -> targets += Target(step.id, false, mutableListOf(a.point), true, n)
                is Action.MultiTap -> targets += Target(step.id, false, a.points.toMutableList(), true, n, multi = true)
                is Action.Swipe -> targets += Target(step.id, true, mutableListOf(a.start, a.end), true, n)
                is Action.Scroll -> a.path().let { (start, end) ->
                    targets += Target(step.id, true, mutableListOf(start, end), true, n, scroll = true)
                }
                is Action.Wait, is Action.Loop -> Unit
            }
        }
        statusLine = context.getString(R.string.overlay_status_ready)
        attachAll()
    }

    fun showPick(kind: PickKind, points: List<NormalizedPoint>) {
        dismiss()
        mode = Mode.Pick
        val initial = when (kind) {
            PickKind.Point -> listOf(points.firstOrNull() ?: NormalizedPoint.Center)
            PickKind.Multi -> points.ifEmpty { listOf(NormalizedPoint(0.4f, 0.5f), NormalizedPoint(0.6f, 0.5f)) }
            PickKind.Swipe -> listOf(
                points.getOrNull(0) ?: NormalizedPoint(0.5f, 0.7f),
                points.getOrNull(1) ?: NormalizedPoint(0.5f, 0.3f),
            )
        }
        targets += Target(newId(), kind == PickKind.Swipe, initial.toMutableList(), true, multi = kind == PickKind.Multi)
        statusLine = context.getString(R.string.overlay_status_pick)
        attachAll()
    }

    /** Watch Me: records the user's own touches and replays each one straight away. */
    @SuppressLint("ClickableViewAccessibility")
    fun showRecord() {
        dismiss()
        mode = Mode.Record
        val rec = Recording()
        recording = rec
        statusLine = context.getString(R.string.overlay_status_recording, 0)
        val view = View(context).apply {
            contentDescription = context.getString(R.string.overlay_record_hint)
            setBackgroundColor(0x14FF5A1F) // faint tint so it's obvious recording is on
        }
        var downX = 0f
        var downY = 0f
        var downAt = 0L
        var moved = 0f
        var ignoring = false
        view.setOnTouchListener { _, e ->
            val size = screen()
            val diagonal = kotlin.math.hypot(size.widthPx.toFloat(), size.heightPx.toFloat()).coerceAtLeast(1f)
            if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                val echoWindow = replaying || SystemClock.uptimeMillis() < replayQuietUntil
                val slop = context.dp(32f)
                ignoring = echoWindow && replayPoints.any { (x, y) -> kotlin.math.hypot(e.rawX - x, e.rawY - y) < slop }
            }
            if (ignoring) {
                if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) ignoring = false
                return@setOnTouchListener true
            }
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    downAt = e.eventTime
                    moved = 0f
                }
                MotionEvent.ACTION_MOVE -> {
                    val d = kotlin.math.hypot(e.rawX - downX, e.rawY - downY) / diagonal * 1.41f
                    if (d > moved) moved = d
                }
                MotionEvent.ACTION_UP -> {
                    val action = rec.add(
                        size.toNormalized(downX, downY),
                        size.toNormalized(e.rawX, e.rawY),
                        downAt,
                        e.eventTime,
                        moved,
                    )
                    if (action == null) {
                        listener.onMessage(context.getString(R.string.overlay_record_full))
                    } else {
                        listener.onRecordedGesture(action)
                    }
                    statusLine = context.getString(R.string.overlay_status_recording, rec.gestureCount)
                    renderController()
                }
            }
            true
        }
        val params = baseParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, touchable = true)
        if (safeAdd(view, params)) {
            captureView = view
            captureParams = params
        }
        buildController()
        listener.onMessage(context.getString(R.string.overlay_record_hint))
    }

    /** The Watch Me recording in progress, if any (used by the ✓ button and instrumented tests). */
    fun currentRecording(): Recording? = recording

    fun currentQuickTargets(): List<QuickTarget> = targets.map {
        if (it.swipe) {
            QuickTarget.SwipeTarget(it.id, it.points[0], it.points[1], it.enabled)
        } else {
            QuickTarget.TapTarget(it.id, it.points[0], it.enabled)
        }
    }

    fun setRunState(state: RunState) {
        val wasRunning = running
        running = state is RunState.Active
        paused = (state as? RunState.Active)?.paused == true
        if (state is RunState.Active) {
            targetIdForStep(state.stepIndex)?.let { setActiveTarget(it) }
        } else {
            restoreAfterGesture()
            setActiveTarget(null)
        }
        statusLine = when (state) {
            RunState.Idle -> context.getString(R.string.overlay_status_ready)
            is RunState.Active -> if (state.paused) {
                context.getString(R.string.overlay_status_paused)
            } else {
                val active = targets.firstOrNull { it.id == activeTargetId }
                if (active == null) {
                    context.getString(R.string.overlay_status_running, state.gesturesPerformed)
                } else {
                    val (current, total) = when (mode) {
                        Mode.Run -> (active.label ?: "?") to stepTargetIds.size
                        else -> (targets.indexOf(active) + 1).toString() to targets.size
                    }
                    context.getString(R.string.overlay_status_running_step, current, total, state.gesturesPerformed)
                }
            }
            is RunState.Finished -> when (state.outcome) {
                RunOutcome.Completed -> context.getString(R.string.overlay_status_done)
                else -> context.getString(R.string.overlay_status_stopped)
            }
        }
        val wasLocked = lockedForRun
        if (!running) lockedForRun = false
        if (wasRunning != running || wasLocked != lockedForRun) updateHandleTouchability()
        renderController()
    }

    /**
     * Hides every TapGo window the gesture would pass through, so the target app receives an
     * un-obscured touch. Many apps (dating, reading, banking) drop touches that arrive under another
     * window, even a transparent one. A window only stops counting when it is both pass-through and
     * fully transparent. Returns true if anything was hidden; the caller must give the system a frame
     * to apply it before dispatching, then call [restoreAfterGesture].
     */
    fun hideFor(gesture: PixelGesture): Boolean {
        restoreAfterGesture()
        if (mode == null) return false
        // Each finger's path as a segment; a press is a zero-length segment.
        val segments: List<FloatArray> = when (gesture) {
            is PixelGesture.Press -> listOf(floatArrayOf(gesture.x, gesture.y, gesture.x, gesture.y))
            is PixelGesture.DoublePress -> listOf(floatArrayOf(gesture.x, gesture.y, gesture.x, gesture.y))
            is PixelGesture.MultiPress -> gesture.points.map { (x, y) -> floatArrayOf(x, y, x, y) }
            is PixelGesture.Stroke -> listOf(floatArrayOf(gesture.startX, gesture.startY, gesture.endX, gesture.endY))
        }
        fun hits(left: Float, top: Float, right: Float, bottom: Float) = segments.any { (x1, y1, x2, y2) ->
            segmentHitsRect(x1, y1, x2, y2, left, top, right, bottom)
        }
        linesView?.let { view -> linesParams?.let { hide(view, it) } }
        captureView?.let { view ->
            captureParams?.let {
                hide(view, it)
                replaying = true
                replayPoints = segments.map { (x1, y1) -> x1 to y1 }
                // Bring the recording layer back as soon as the replayed gesture has physically
                // ended, without waiting for Android's (sometimes slow) completion callback, so the
                // user's next touch is recorded.
                handler.removeCallbacks(restoreCaptureLayer)
                handler.postDelayed(restoreCaptureLayer, settleMsAfterHide() + gesture.totalDurationMs + 80L)
            }
        }
        handles.forEach { h ->
            val left = h.params.x.toFloat()
            val top = h.params.y.toFloat()
            if (hits(left, top, left + markerSize, top + markerSize)) hide(h.view, h.params)
        }
        val panel = controller
        val panelParams = controllerParams
        if (panel != null && panelParams != null) {
            val w = panel.width.toFloat()
            val h = panel.height.toFloat()
            // Gravity END: x is measured from the right edge.
            val left = screen().widthPx - panelParams.x - w
            val top = panelParams.y.toFloat()
            if (hits(left, top, left + w, top + h)) hide(panel, panelParams)
        }
        return hiddenForGesture.isNotEmpty()
    }

    /** Brings back the windows hidden by [hideFor]. Safe to call at any time. */
    fun restoreAfterGesture() {
        hiddenForGesture.forEach { (view, params, flags) ->
            params.alpha = 1f
            params.flags = flags
            safeUpdate(view, params)
        }
        hiddenForGesture.clear()
        endReplay()
    }

    /** Restores only the Watch Me layer (the replay itself keeps running to completion). */
    private fun restoreCapture() {
        val view = captureView ?: return
        val entry = hiddenForGesture.firstOrNull { it.first === view } ?: return
        entry.second.alpha = 1f
        entry.second.flags = entry.third
        safeUpdate(view, entry.second)
        hiddenForGesture.remove(entry)
        endReplay()
    }

    private fun endReplay() {
        handler.removeCallbacks(restoreCaptureLayer)
        if (replaying) {
            replaying = false
            replayQuietUntil = SystemClock.uptimeMillis() + REPLAY_QUIET_MS
        }
    }

    /**
     * How long to let the window changes from [hideFor] reach the input system before dispatching.
     * Hiding the full-screen recording layer needs a little longer on slow devices.
     */
    fun settleMsAfterHide(): Long = if (replaying) 150L else 48L

    private fun hide(view: View, params: WindowManager.LayoutParams) {
        if (!view.isAttachedToWindow) return
        hiddenForGesture += Triple(view, params, params.flags)
        params.alpha = 0f
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        safeUpdate(view, params)
    }

    private fun targetIdForStep(stepIndex: Int): String? {
        if (stepIndex < 0) return null
        return when (mode) {
            Mode.Run -> stepTargetIds.getOrNull(stepIndex)
            // Quick sessions are built as [gesture, wait] per target, in target order.
            Mode.Quick -> targets.getOrNull(stepIndex / 2)?.takeIf { it.enabled }?.id
            else -> null
        }
    }

    private fun setActiveTarget(id: String?) {
        if (activeTargetId == id) return
        activeTargetId = id
        handles.forEach { it.view.active = it.target.id == id }
        refreshLines()
    }

    /**
     * Shows chain progress above the step status and keeps Pause/Stop visible between the chain's
     * workflows. Null clears it.
     */
    fun setChainLabel(label: String?, active: Boolean = false, paused: Boolean = false) {
        chainLabel = label
        chainActive = label != null && active
        chainPaused = paused
        updateHandleTouchability()
        renderController()
    }

    /** A run or a chain is in progress (a chain stays busy during its delays between workflows). */
    private val busy: Boolean get() = running || chainActive
    private val showPaused: Boolean get() = if (chainActive) chainPaused else paused

    fun dismiss() {
        restoreAfterGesture()
        controllerParams?.let {
            lastControllerX = it.x
            lastControllerY = it.y
        }
        handles.forEach { safeRemove(it.view) }
        handles.clear()
        linesView?.let(::safeRemove)
        linesView = null
        controller?.let(::safeRemove)
        controller = null
        captureView?.let(::safeRemove)
        captureView = null
        captureParams = null
        recording = null
        targets.clear()
        stepTargetIds = emptyList()
        activeTargetId = null
        mode = null
        collapsed = false
        adjusting = false
        lockedForRun = false
        running = false
        paused = false
    }

    fun onConfigurationChanged() {
        if (mode == null) return
        val size = screen()
        handles.forEach { handle ->
            val p = handle.target.points[handle.pointIndex]
            handle.params.x = (size.toPixelX(p.x) - markerSize / 2f).toInt()
            handle.params.y = (size.toPixelY(p.y) - markerSize / 2f).toInt()
            safeUpdate(handle.view, handle.params)
        }
        refreshLines()
        renderController()
        controller?.let { view -> controllerParams?.let { clampController(it); safeUpdate(view, it) } }
    }

    // ---- window plumbing ----------------------------------------------------------------------

    private fun screen(): ScreenSize = ScreenMetrics.current(context)

    private fun baseParams(width: Int, height: Int, touchable: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                fitInsetsTypes = 0
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun safeAdd(view: View, params: WindowManager.LayoutParams): Boolean = try {
        wm.addView(view, params)
        true
    } catch (e: RuntimeException) {
        false
    }

    private fun safeUpdate(view: View, params: WindowManager.LayoutParams) {
        if (view.isAttachedToWindow) runCatching { wm.updateViewLayout(view, params) }
    }

    private fun safeRemove(view: View) {
        if (view.isAttachedToWindow) runCatching { wm.removeViewImmediate(view) }
    }

    private fun attachAll() {
        val lines = SwipeLinesView(context).apply { lineColor = context.getColor(R.color.overlay_swipe) }
        val lp = baseParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, touchable = false)
        if (safeAdd(lines, lp)) {
            linesView = lines
            linesParams = lp
        }
        targets.forEach(::attachHandles)
        refreshLines()
        buildController()
    }

    private fun handleTouchable(): Boolean = !lockedForRun && when (mode) {
        Mode.Quick -> !busy
        Mode.Pick -> true
        Mode.Run -> adjusting && !busy
        Mode.Record -> false
        null -> false
    }

    /**
     * Makes every marker pass touches through immediately. Call right before starting a run; the
     * window change is applied asynchronously, so the caller waits briefly before the first gesture.
     */
    fun lockMarkersForRun() {
        lockedForRun = true
        updateHandleTouchability()
    }

    /** Current marker positions keyed by target (workflow step) id. */
    fun currentPositions(): Map<String, List<NormalizedPoint>> = targets.associate { it.id to it.points.toList() }

    private fun attachHandles(target: Target) {
        val size = screen()
        val number = targets.indexOf(target) + 1
        val base = target.label ?: number.toString()
        target.points.forEachIndexed { index, point ->
            val label = when {
                // Pick mode numbers each finger; Run mode shows the step number on every finger.
                target.multi -> if (target.label == null) "${index + 1}" else base
                !target.swipe -> base
                index == 0 -> base
                else -> "$base›"
            }
            val accent = context.getColor(if (target.swipe) R.color.overlay_swipe else R.color.overlay_accent)
            val view = TargetMarkerView(context, label, accent).apply {
                markerEnabled = target.enabled
                active = target.id == activeTargetId
                passive = !handleTouchable()
                contentDescription = context.getString(R.string.overlay_target, number)
            }
            val params = baseParams(markerSize, markerSize, handleTouchable()).apply {
                x = (size.toPixelX(point.x) - markerSize / 2f).toInt()
                y = (size.toPixelY(point.y) - markerSize / 2f).toInt()
            }
            val handle = Handle(target, index, view, params)
            installDrag(handle)
            if (safeAdd(view, params)) handles += handle
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun installDrag(handle: Handle) {
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        handle.view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = handle.params.x
                    startY = handle.params.y
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) moved = true
                    if (moved) {
                        val size = screen()
                        val half = markerSize / 2
                        handle.params.x = (startX + dx.toInt()).coerceIn(-half, size.widthPx - 1 - half)
                        handle.params.y = (startY + dy.toInt()).coerceIn(-half, size.heightPx - 1 - half)
                        safeUpdate(v, handle.params)
                        val before = handle.target.points[handle.pointIndex]
                        commit(handle, size)
                        if (handle.target.scroll) moveScrollPartner(handle, before, size)
                        refreshLines()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        v.performClick()
                        if (mode == Mode.Quick) toggle(handle.target)
                    }
                }
            }
            true
        }
    }

    private fun commit(handle: Handle, size: ScreenSize) {
        val half = markerSize / 2f
        handle.target.points[handle.pointIndex] =
            size.toNormalized(handle.params.x + half, handle.params.y + half)
    }

    /** Run mode: unlock markers for dragging, or lock them again and report the new positions. */
    private fun setAdjusting(on: Boolean) {
        if (mode != Mode.Run || busy || adjusting == on) return
        adjusting = on
        statusLine = context.getString(if (on) R.string.overlay_status_adjust else R.string.overlay_status_ready)
        updateHandleTouchability()
        renderController()
        if (!on) listener.onTargetsMoved(currentPositions())
    }

    /** Keeps a scroll's two handles the same distance apart by moving the other one by the same delta. */
    private fun moveScrollPartner(handle: Handle, before: NormalizedPoint, size: ScreenSize) {
        val after = handle.target.points[handle.pointIndex]
        val dx = after.x - before.x
        val dy = after.y - before.y
        handles.filter { it.target === handle.target && it !== handle }.forEach { other ->
            val p = other.target.points[other.pointIndex]
            val moved = NormalizedPoint(p.x + dx, p.y + dy).clamped()
            other.target.points[other.pointIndex] = moved
            other.params.x = (size.toPixelX(moved.x) - markerSize / 2f).toInt()
            other.params.y = (size.toPixelY(moved.y) - markerSize / 2f).toInt()
            safeUpdate(other.view, other.params)
        }
    }

    private fun toggle(target: Target) {
        target.enabled = !target.enabled
        handles.filter { it.target === target }.forEach { it.view.markerEnabled = target.enabled }
        refreshLines()
    }

    private fun updateHandleTouchability() {
        val touchable = handleTouchable()
        handles.forEach { h ->
            h.params.flags = if (touchable) {
                h.params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            } else {
                h.params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            h.view.passive = !touchable
            safeUpdate(h.view, h.params)
        }
    }

    private fun refreshLines() {
        val size = screen()
        linesView?.lines = targets.filter { it.swipe }.map {
            SwipeLinesView.Line(
                size.toPixelX(it.points[0].x), size.toPixelY(it.points[0].y),
                size.toPixelX(it.points[1].x), size.toPixelY(it.points[1].y),
                it.enabled,
                active = it.id == activeTargetId,
            )
        }
    }

    private fun addTapTarget() {
        val offset = (targets.size % 6) * 0.04f
        val target = Target(newId(), false, mutableListOf(NormalizedPoint(0.5f + offset, 0.45f + offset).clamped()), true)
        targets += target
        attachHandles(target)
        renderController()
    }

    private fun addSwipeTarget() {
        val offset = (targets.size % 6) * 0.04f
        val target = Target(
            newId(), true,
            mutableListOf(NormalizedPoint(0.5f + offset, 0.7f).clamped(), NormalizedPoint(0.5f + offset, 0.3f).clamped()),
            true,
        )
        targets += target
        attachHandles(target)
        refreshLines()
        renderController()
    }

    private fun removeLastTarget() {
        val last = targets.lastOrNull() ?: return
        handles.filter { it.target === last }.forEach { safeRemove(it.view) }
        handles.removeAll { it.target === last }
        targets.remove(last)
        refreshLines()
        renderController()
    }

    // ---- controller -----------------------------------------------------------------------------

    private fun buildController() {
        val root = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            val pad = context.dpInt(6)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = context.dp(28f)
                setColor(context.getColor(R.color.overlay_surface))
            }
            elevation = context.dp(8f)
        }
        val params = baseParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            touchable = true,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = lastControllerX ?: context.dpInt(8)
            y = lastControllerY ?: (screen().heightPx * 0.18f).toInt()
        }
        if (safeAdd(root, params)) {
            controller = root
            controllerParams = params
            renderController()
        }
    }

    private fun renderController() {
        val root = controller ?: return
        val size = screen()
        root.orientation = if (size.widthPx > size.heightPx) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        root.removeAllViews()
        root.addView(dragHandle())
        if (!collapsed) root.addView(statusView())

        val stop = { iconButton(R.drawable.ic_overlay_stop, R.string.overlay_stop, danger = true) { listener.onStop() } }
        val playPause = {
            if (busy && !showPaused) {
                iconButton(R.drawable.ic_overlay_pause, R.string.overlay_pause) { listener.onPlayPause() }
            } else {
                iconButton(R.drawable.ic_overlay_play, R.string.overlay_play, primary = true) { listener.onPlayPause() }
            }
        }
        val collapse = {
            if (collapsed) {
                iconButton(R.drawable.ic_overlay_expand, R.string.overlay_expand) { collapsed = false; renderController() }
            } else {
                iconButton(R.drawable.ic_overlay_collapse, R.string.overlay_collapse) { collapsed = true; renderController() }
            }
        }
        val close = { iconButton(R.drawable.ic_overlay_close, R.string.overlay_close) { listener.onClose() } }

        when (mode) {
            Mode.Record -> {
                val rec = recording
                root.addView(iconButton(R.drawable.ic_overlay_check, R.string.overlay_record_save, primary = true) {
                    rec?.let(listener::onSaveRecording)
                })
                if (!collapsed && rec != null && rec.steps.isNotEmpty()) {
                    root.addView(iconButton(R.drawable.ic_overlay_remove, R.string.overlay_record_undo) {
                        rec.undo()
                        statusLine = context.getString(R.string.overlay_status_recording, rec.gestureCount)
                        renderController()
                    })
                }
                root.addView(collapse())
                root.addView(close())
            }
            Mode.Pick -> {
                root.addView(iconButton(R.drawable.ic_overlay_check, R.string.overlay_done, primary = true) {
                    listener.onPickDone(targets.firstOrNull()?.points?.toList().orEmpty())
                })
                root.addView(close())
            }
            Mode.Run -> if (collapsed) {
                if (busy) root.addView(stop())
                root.addView(collapse())
            } else if (adjusting) {
                root.addView(iconButton(R.drawable.ic_overlay_check, R.string.overlay_adjust_done, primary = true) {
                    setAdjusting(false)
                })
            } else {
                root.addView(playPause())
                root.addView(stop())
                if (!busy && targets.isNotEmpty()) {
                    root.addView(iconButton(R.drawable.ic_overlay_move, R.string.overlay_adjust) { setAdjusting(true) })
                }
                root.addView(collapse())
                root.addView(close())
            }
            Mode.Quick -> if (collapsed) {
                if (busy) root.addView(stop())
                root.addView(collapse())
            } else {
                root.addView(playPause())
                root.addView(stop())
                if (mode == Mode.Quick && !busy) {
                    root.addView(textButton(intervalLabel, context.getString(R.string.overlay_speed, intervalLabel)) {
                        listener.onCycleInterval()
                    })
                    root.addView(iconButton(R.drawable.ic_overlay_add_tap, R.string.overlay_add_tap) { addTapTarget() })
                    root.addView(iconButton(R.drawable.ic_overlay_add_swipe, R.string.overlay_add_swipe) { addSwipeTarget() })
                    if (targets.isNotEmpty()) {
                        root.addView(iconButton(R.drawable.ic_overlay_remove, R.string.overlay_remove_last) { removeLastTarget() })
                        root.addView(iconButton(R.drawable.ic_overlay_save, R.string.overlay_save) {
                            listener.onSaveQuick(currentQuickTargets())
                        })
                    }
                }
                root.addView(collapse())
                root.addView(close())
            }
            null -> Unit
        }
    }

    private fun statusView(): TextView = TextView(context).apply {
        text = chainLabel?.let { "$it\n$statusLine" } ?: statusLine
        setTextColor(context.getColor(R.color.overlay_on_surface))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        gravity = Gravity.CENTER
        maxLines = 4
        val pad = context.dpInt(4)
        setPadding(pad, pad, pad, pad)
        minWidth = context.dpInt(48)
        maxWidth = context.dpInt(84)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun dragHandle(): View = ImageView(context).apply {
        setImageResource(R.drawable.ic_overlay_drag)
        imageTintList = ColorStateList.valueOf(context.getColor(R.color.overlay_on_surface))
        alpha = 0.7f
        contentDescription = context.getString(R.string.overlay_drag)
        val s = context.dpInt(36)
        layoutParams = LinearLayout.LayoutParams(s, s)
        scaleType = ImageView.ScaleType.CENTER
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        setOnTouchListener { _, e ->
            val params = controllerParams ?: return@setOnTouchListener false
            val view = controller ?: return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = params.x
                    startY = params.y
                }
                MotionEvent.ACTION_MOVE -> {
                    // Gravity END: x grows leftwards.
                    params.x = startX - (e.rawX - downX).toInt()
                    params.y = startY + (e.rawY - downY).toInt()
                    clampController(params)
                    safeUpdate(view, params)
                }
            }
            true
        }
    }

    private fun clampController(params: WindowManager.LayoutParams) {
        val size = screen()
        val w = controller?.width?.takeIf { it > 0 } ?: context.dpInt(56)
        val h = controller?.height?.takeIf { it > 0 } ?: context.dpInt(56)
        params.x = params.x.coerceIn(0, (size.widthPx - w).coerceAtLeast(0))
        params.y = params.y.coerceIn(0, (size.heightPx - h).coerceAtLeast(0))
    }

    private fun textButton(label: String, description: String, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label
        contentDescription = description
        setTextColor(context.getColor(R.color.overlay_on_surface))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        gravity = Gravity.CENTER
        val s = context.dpInt(48)
        layoutParams = LinearLayout.LayoutParams(s, s).apply {
            val m = context.dpInt(2)
            setMargins(m, m, m, m)
        }
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setStroke(context.dpInt(2), context.getColor(R.color.overlay_accent))
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(android.graphics.Color.WHITE)
        }
        background = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), bg, mask)
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun iconButton(
        icon: Int,
        description: Int,
        primary: Boolean = false,
        danger: Boolean = false,
        onClick: () -> Unit,
    ): ImageButton = ImageButton(context).apply {
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(context.getColor(R.color.overlay_on_surface))
        contentDescription = context.getString(description)
        val s = context.dpInt(48)
        layoutParams = LinearLayout.LayoutParams(s, s).apply {
            val m = context.dpInt(2)
            setMargins(m, m, m, m)
        }
        val bg = GradientDrawable().apply {
            this.shape = GradientDrawable.OVAL
            setColor(
                when {
                    danger -> context.getColor(R.color.overlay_stop)
                    primary -> context.getColor(R.color.overlay_accent)
                    else -> android.graphics.Color.TRANSPARENT
                },
            )
        }
        val mask = GradientDrawable().apply {
            this.shape = GradientDrawable.OVAL
            setColor(android.graphics.Color.WHITE)
        }
        background = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), bg, mask)
        setOnClickListener { onClick() }
    }
}

/** Touches on the Watch Me layer are ignored this long after a replay finishes. */
private const val REPLAY_QUIET_MS = 150L

/** True if the segment (x1,y1)-(x2,y2) touches the rectangle, with a few pixels of slack. */
internal fun segmentHitsRect(
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    slack: Float = 4f,
): Boolean {
    val l = left - slack
    val t = top - slack
    val r = right + slack
    val b = bottom + slack
    val length = kotlin.math.hypot(x2 - x1, y2 - y1)
    val samples = (length / 4f).toInt().coerceAtLeast(1)
    for (i in 0..samples) {
        val f = i.toFloat() / samples
        val x = x1 + (x2 - x1) * f
        val y = y1 + (y2 - y1) * f
        if (x in l..r && y in t..b) return true
    }
    return false
}
