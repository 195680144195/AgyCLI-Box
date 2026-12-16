package com.msls1441.agyclibox.terminal

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.OverScroller
import com.msls1441.agyclibox.model.TerminalAppearance
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Custom Android container wrapping Termux's final [TerminalView] with rock-solid touchscreen
 * vertical drag/fling scrolling inside Jetpack Compose [androidx.compose.ui.viewinterop.AndroidView].
 *
 * Key guarantees:
 * 1. Calls `parent?.requestDisallowInterceptTouchEvent(true)` on ACTION_DOWN/MOVE so Compose
 *    containers never steal vertical scroll or pinch gestures.
 * 2. Intercepts single-finger vertical drag & pixel-domain [OverScroller] fling in BOTH
 *    [TouchScrollMode.AUTO] and [TouchScrollMode.WHEEL_LOCK] for crisp, jitter-free scrolling
 *    across both normal scrollback and TUI/alternate screens (`agy`, `less`, `tmux`, `vim`).
 * 3. Uses Scheme-B [TerminalFontManager] (`UbuntuMono-Regular.ttf` 1:2 + explicit AOSP CJK fallback,
 *    or user-downloaded/imported fonts) to prevent OEM system theme fonts from squishing terminal text.
 * 4. Supports pinch-to-zoom font size adjustment and sticky extra-key modifiers.
 */
/**
 * Snapshot of the terminal cursor's vertical position inside the viewport,
 * used by [TerminalTabScreen] to pan upward only as far as needed to keep the cursor above the IME.
 */
data class CursorViewportMetrics(
    val cursorBottomPx: Int = 0,
    val lineHeightPx: Int = 24,
    val viewportHeightPx: Int = 0,
)

class AgyTerminalView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    val terminalView: TerminalView = TerminalView(context, attrs).apply {
        layoutParams = LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        isVerticalScrollBarEnabled = true
        isScrollbarFadingEnabled = true
        isFocusable = true
        isFocusableInTouchMode = true
        keepScreenOn = true
    }

    var appearance: TerminalAppearance = TerminalAppearance()
        private set

    var touchScrollMode: TouchScrollMode = TouchScrollMode.AUTO

    var isCtrlActive: Boolean = false
    var isAltActive: Boolean = false
    var isShiftActive: Boolean = false

    var onFontSizeChanged: ((Int) -> Unit)? = null
    var onModifierConsumed: (() -> Unit)? = null
    var onCopyModeChanged: ((Boolean) -> Unit)? = null
    var onCursorMetricsChanged: ((CursorViewportMetrics) -> Unit)? = null

    private var lastReportedCursorMetrics: CursorViewportMetrics? = null

    private val scroller = OverScroller(context)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private val maxFlingVelocity = ViewConfiguration.get(context).scaledMaximumFlingVelocity

    private var velocityTracker: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var lastTouchY = 0f
    private var scrollRemainderPx = 0f
    private var isVerticalDragging = false
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var multiTouchActive = false

    private var appearanceInitialized = false
    private var lastBackgroundArgb: Int? = null

    private val flingRunnable = object : Runnable {
        private var lastFlingYPx = 0
        private var flingLineHeightPx = 18f
        private var flingRemainderPx = 0f

        fun start(initialY: Int, lineHeightPx: Float) {
            lastFlingYPx = initialY
            flingLineHeightPx = lineHeightPx.coerceAtLeast(16f)
            flingRemainderPx = 0f
            removeCallbacks(this)
            postOnAnimation(this)
        }

        override fun run() {
            if (scroller.isFinished || !scroller.computeScrollOffset()) return
            val currY = scroller.currY
            val deltaPx = (currY - lastFlingYPx).toFloat()
            lastFlingYPx = currY
            if (deltaPx != 0f) {
                val (deltaRows, nextRem) = TerminalScrollPhysics.pixelsToRows(
                    deltaPx = deltaPx,
                    remainderPx = flingRemainderPx,
                    lineHeightPx = flingLineHeightPx,
                    speedMultiplier = 1.0f,
                )
                flingRemainderPx = nextRem
                if (deltaRows != 0) {
                    scrollByLines(deltaRows)
                }
            }
            if (!scroller.isFinished) {
                postOnAnimation(this)
            }
        }
    }

    private val viewClient = object : TerminalViewClient {
        override fun onScale(scale: Float): Float {
            // Termux TerminalView already accumulates mScaleFactor *= detector.scaleFactor before
            // invoking onScale(mScaleFactor). Returning 1.0f resets its accumulator; returning scale keeps it.
            if (scale < 0.9f || scale > 1.1f) {
                val delta = if (scale > 1f) 1 else -1
                val updated = (appearance.fontSizeSp + delta)
                    .coerceIn(appearance.minFontSizeSp, appearance.maxFontSizeSp)
                if (updated != appearance.fontSizeSp) {
                    appearance = appearance.copy(fontSizeSp = updated)
                    applyFontSizeSp(updated)
                    onFontSizeChanged?.invoke(updated)
                }
                return 1.0f
            }
            return scale
        }

        override fun onSingleTapUp(e: MotionEvent) {
            if (terminalView.mEmulator == null) return

            if (touchScrollMode == TouchScrollMode.WHEEL_LOCK) {
                return
            }

            // Always allow touchscreen taps to open the soft keyboard even when a TUI app
            // (such as codex, claude, tmux, or vim) enables terminal mouse tracking.
            if (!e.isFromSource(InputDevice.SOURCE_MOUSE)) {
                requestTerminalFocusAndKeyboard()
            }
        }

        override fun shouldBackButtonBeMappedToEscape(): Boolean = false

        override fun shouldEnforceCharBasedInput(): Boolean = true

        override fun shouldUseCtrlSpaceWorkaround(): Boolean = false

        override fun isTerminalViewSelected(): Boolean = true

        override fun copyModeChanged(copyMode: Boolean) {
            requestParentsDisallowIntercept(copyMode)
            onCopyModeChanged?.invoke(copyMode)
        }

        override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession): Boolean {
            if ((isCtrlActive || isAltActive || isShiftActive) && !isModifierKeyCode(keyCode)) {
                // Defer clearing sticky modifiers until after TerminalView finishes handleKeyCode().
                post {
                    if (isCtrlActive || isAltActive || isShiftActive) {
                        isCtrlActive = false
                        isAltActive = false
                        isShiftActive = false
                        onModifierConsumed?.invoke()
                    }
                }
            }
            return false
        }

        override fun onKeyUp(keyCode: Int, e: KeyEvent): Boolean = false

        override fun onLongPress(event: MotionEvent): Boolean {
            // In WHEEL_LOCK mode, suppress long-press text selection so vertical drag remains locked.
            return touchScrollMode == TouchScrollMode.WHEEL_LOCK
        }

        override fun readControlKey(): Boolean = isCtrlActive

        override fun readAltKey(): Boolean = isAltActive

        override fun readShiftKey(): Boolean = isShiftActive

        override fun readFnKey(): Boolean = false

        override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession): Boolean {
            if (isCtrlActive || isAltActive || isShiftActive) {
                isCtrlActive = false
                isAltActive = false
                isShiftActive = false
                onModifierConsumed?.invoke()
            }
            return false
        }

        override fun onEmulatorSet() {
            val emulator = terminalView.mEmulator ?: return
            TerminalColorSchemes.applyToEmulator(emulator, appearance.colorScheme)
            terminalView.setTerminalCursorBlinkerRate(500)
            terminalView.setTerminalCursorBlinkerState(appearance.cursorBlink, true)
            terminalView.invalidate()
            reportCursorMetrics()
        }

        override fun logError(tag: String?, message: String?) = Unit
        override fun logWarn(tag: String?, message: String?) = Unit
        override fun logInfo(tag: String?, message: String?) = Unit
        override fun logDebug(tag: String?, message: String?) = Unit
        override fun logVerbose(tag: String?, message: String?) = Unit
        override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) = Unit
        override fun logStackTrace(tag: String?, e: Exception?) = Unit
    }

    init {
        addView(terminalView)
        terminalView.setTerminalViewClient(viewClient)
        scroller.setFriction(ViewConfiguration.getScrollFriction() * 1.45f)
        applyAppearance(appearance)
        if (terminalView.mRenderer != null) {
            terminalView.setTypeface(loadTerminalTypeface(context, appearance.fontId))
        }
        terminalView.setTerminalCursorBlinkerRate(500)
        setupTouchInterception()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchInterception() {
        terminalView.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    multiTouchActive = false
                    requestParentsDisallowIntercept(true)
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    multiTouchActive = true
                    isVerticalDragging = false
                    resetTouchVelocity()
                    requestParentsDisallowIntercept(true)
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_MOVE -> {
                    requestParentsDisallowIntercept(true)
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL,
                -> {
                    val wasMultiTouch = multiTouchActive
                    multiTouchActive = false
                    requestParentsDisallowIntercept(false)
                    view.parent?.requestDisallowInterceptTouchEvent(false)
                    if (wasMultiTouch) {
                        resetTouchVelocity()
                        return@setOnTouchListener false
                    }
                }
            }

            if (!multiTouchActive &&
                event.pointerCount == 1 &&
                !terminalView.isSelectingText() &&
                !event.isFromSource(InputDevice.SOURCE_MOUSE)
            ) {
                return@setOnTouchListener handleSingleFingerScrollTouch(event)
            }

            // Multi-touch pinch-to-zoom, active text selection, or mouse events pass to TerminalView.
            false
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                requestParentsDisallowIntercept(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                requestParentsDisallowIntercept(false)
            }
        }
        return false
    }

    private fun handleSingleFingerScrollTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                scroller.abortAnimation()
                removeCallbacks(flingRunnable)
                activePointerId = event.getPointerId(0)
                downX = event.x
                downY = event.y
                lastTouchY = event.y
                scrollRemainderPx = 0f
                isVerticalDragging = false
                if (velocityTracker == null) {
                    velocityTracker = VelocityTracker.obtain()
                } else {
                    velocityTracker?.clear()
                }
                velocityTracker?.addMovement(event)
                return touchScrollMode == TouchScrollMode.WHEEL_LOCK
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                isVerticalDragging = false
                resetTouchVelocity()
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                if (velocityTracker == null) {
                    velocityTracker = VelocityTracker.obtain()
                }
                velocityTracker?.addMovement(event)

                if (!isVerticalDragging) {
                    val deltaY = abs(event.y - downY)
                    val deltaX = abs(event.x - downX)
                    if (touchScrollMode == TouchScrollMode.WHEEL_LOCK) {
                        if (deltaY > touchSlop || deltaX > touchSlop) {
                            isVerticalDragging = true
                            lastTouchY = event.y
                            scrollRemainderPx = 0f
                        }
                    } else if (deltaY > touchSlop && deltaY >= deltaX * 0.7f) {
                        isVerticalDragging = true
                        lastTouchY = event.y
                        scrollRemainderPx = 0f
                        // Cancel Termux GestureDetector so it won't fire long-press or its internal fling
                        val cancelEvent = MotionEvent.obtain(event).apply {
                            action = MotionEvent.ACTION_CANCEL
                        }
                        terminalView.onTouchEvent(cancelEvent)
                        cancelEvent.recycle()
                    }
                }

                if (isVerticalDragging) {
                    val dy = lastTouchY - event.y
                    lastTouchY = event.y
                    val lineHeightPx = estimatedLineHeightPx().coerceAtLeast(16f)
                    val emulator = terminalView.mEmulator
                    val isTuiMode = emulator?.isMouseTrackingActive() == true ||
                        emulator?.isAlternateBufferActive() == true
                    val sensitivity = if (isTuiMode) {
                        0.75f * appearance.touchScrollSpeed
                    } else {
                        appearance.touchScrollSpeed
                    }
                    val (deltaRows, nextRem) = TerminalScrollPhysics.pixelsToRows(
                        deltaPx = dy,
                        remainderPx = scrollRemainderPx,
                        lineHeightPx = lineHeightPx,
                        speedMultiplier = sensitivity,
                    )
                    scrollRemainderPx = nextRem
                    if (deltaRows != 0) {
                        scrollByLines(deltaRows, event)
                    }
                    return true
                }
                return touchScrollMode == TouchScrollMode.WHEEL_LOCK
            }

            MotionEvent.ACTION_UP -> {
                val tracker = velocityTracker
                val wasDragging = isVerticalDragging
                if (wasDragging && tracker != null) {
                    tracker.addMovement(event)
                    tracker.computeCurrentVelocity(1000, maxFlingVelocity.toFloat())
                    val vy = tracker.getYVelocity(activePointerId)
                    if (abs(vy) > minFlingVelocity) {
                        val lineHeightPx = estimatedLineHeightPx().coerceAtLeast(16f)
                        val emulator = terminalView.mEmulator
                        val isTuiMode = emulator?.isMouseTrackingActive() == true ||
                            emulator?.isAlternateBufferActive() == true
                        val flingVelocityY = TerminalScrollPhysics.clampFlingVelocityPxPerSec(
                            velocityYPxPerSec = -vy,
                            lineHeightPx = lineHeightPx,
                            isTuiMode = isTuiMode,
                            speedMultiplier = appearance.touchScrollSpeed,
                        )
                        if (isTuiMode) {
                            val bound = (18f * lineHeightPx).roundToInt()
                            scroller.fling(0, 0, 0, flingVelocityY, 0, 0, -bound, bound)
                        } else {
                            val maxTranscript = emulator?.screen?.activeTranscriptRows ?: 0
                            val topRow = terminalView.topRow
                            val minY = ((-maxTranscript - topRow) * lineHeightPx).roundToInt().coerceAtMost(0)
                            val maxY = ((0 - topRow) * lineHeightPx).roundToInt().coerceAtLeast(0)
                            scroller.fling(0, 0, 0, flingVelocityY, 0, 0, minY, maxY)
                        }
                        flingRunnable.start(0, lineHeightPx)
                    }
                }
                resetTouchVelocity()
                return if (wasDragging) true else touchScrollMode == TouchScrollMode.WHEEL_LOCK
            }

            MotionEvent.ACTION_CANCEL -> {
                resetTouchVelocity()
                return false
            }

            else -> return false
        }
    }

    private fun resetTouchVelocity() {
        velocityTracker?.recycle()
        velocityTracker = null
        activePointerId = MotionEvent.INVALID_POINTER_ID
        isVerticalDragging = false
        scrollRemainderPx = 0f
    }

    private fun requestParentsDisallowIntercept(disallow: Boolean) {
        var current = parent
        while (current != null) {
            current.requestDisallowInterceptTouchEvent(disallow)
            current = current.parent
        }
    }

    fun attachSession(session: TerminalSession?) {
        if (session == null) return
        if (terminalView.currentSession === session) return
        scroller.abortAnimation()
        removeCallbacks(flingRunnable)
        terminalView.attachSession(session)
        terminalView.mEmulator?.let {
            TerminalColorSchemes.applyToEmulator(it, appearance.colorScheme)
            terminalView.setTerminalCursorBlinkerState(appearance.cursorBlink, true)
            terminalView.onScreenUpdated()
            reportCursorMetrics()
        }
    }

    fun notifyScreenUpdated() {
        terminalView.onScreenUpdated()
        reportCursorMetrics()
    }

    fun reportCursorMetrics() {
        val emulator = terminalView.mEmulator ?: return
        val rows = emulator.mRows
        val viewHeight = terminalView.height.takeIf { it > 0 } ?: height
        if (rows <= 0 || viewHeight <= 0) return
        val lineHeightPx = estimatedLineHeightPx()
        val visibleRow = (emulator.cursorRow - terminalView.topRow).coerceIn(0, (rows - 1).coerceAtLeast(0))
        val cursorBottomPx = ((visibleRow + 1) * lineHeightPx).roundToInt().coerceIn(0, viewHeight)
        val metrics = CursorViewportMetrics(
            cursorBottomPx = cursorBottomPx,
            lineHeightPx = lineHeightPx.roundToInt().coerceAtLeast(16),
            viewportHeightPx = viewHeight,
        )
        if (metrics != lastReportedCursorMetrics) {
            lastReportedCursorMetrics = metrics
            onCursorMetricsChanged?.invoke(metrics)
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) {
            post { reportCursorMetrics() }
        }
    }

    fun applyAppearance(newAppearance: TerminalAppearance) {
        val fontSizeChanged = !appearanceInitialized || newAppearance.fontSizeSp != appearance.fontSizeSp
        val fontChanged = !appearanceInitialized ||
            newAppearance.fontId != appearance.fontId ||
            newAppearance.customFontName != appearance.customFontName
        val schemeChanged = !appearanceInitialized || newAppearance.colorScheme != appearance.colorScheme
        val blinkChanged = !appearanceInitialized || newAppearance.cursorBlink != appearance.cursorBlink
        if (appearanceInitialized && !fontSizeChanged && !fontChanged && !schemeChanged && !blinkChanged) {
            appearance = newAppearance
            return
        }

        appearance = newAppearance
        appearanceInitialized = true

        if (fontSizeChanged || terminalView.mRenderer == null) {
            applyFontSizeSp(newAppearance.fontSizeSp)
        } else if (fontChanged) {
            terminalView.setTypeface(loadTerminalTypeface(context, newAppearance.fontId))
        }
        val palette = if (schemeChanged) {
            TerminalColorSchemes.applyToEmulator(terminalView.mEmulator, newAppearance.colorScheme)
        } else {
            TerminalColorSchemes.paletteFor(newAppearance.colorScheme)
        }
        if (lastBackgroundArgb != palette.backgroundArgb) {
            lastBackgroundArgb = palette.backgroundArgb
            setBackgroundColor(palette.backgroundArgb)
            terminalView.setBackgroundColor(palette.backgroundArgb)
        }

        if (blinkChanged) {
            terminalView.setTerminalCursorBlinkerState(newAppearance.cursorBlink, true)
        }
        terminalView.invalidate()
    }

    private fun applyFontSizeSp(fontSizeSp: Int) {
        val px = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            fontSizeSp.toFloat(),
            resources.displayMetrics,
        ).roundToInt().coerceAtLeast(12)
        terminalView.setTextSize(px)
        if (terminalView.mRenderer != null) {
            terminalView.setTypeface(loadTerminalTypeface(context, appearance.fontId))
        }
    }

    private fun estimatedLineHeightPx(): Float {
        val emulator = terminalView.mEmulator
        val rows = emulator?.mRows ?: 0
        if (rows > 0 && terminalView.height > 0) {
            return (terminalView.height.toFloat() / rows).coerceAtLeast(16f)
        }
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            appearance.fontSizeSp.toFloat() * 1.25f,
            resources.displayMetrics,
        ).coerceAtLeast(18f)
    }

    /**
     * Scrolls by [deltaRows] (negative = up into history / wheel up, positive = down / wheel down).
     * Normal scrollback updates `topRow` in O(1) with a single `invalidate()`; TUI/mouse modes
     * cap events per call to avoid flooding the PTY.
     */
    fun scrollByLines(deltaRows: Int, sourceEvent: MotionEvent? = null) {
        val emulator = terminalView.mEmulator ?: return
        if (deltaRows == 0) return

        if (!emulator.isMouseTrackingActive() && !emulator.isAlternateBufferActive()) {
            val maxTranscript = emulator.screen.activeTranscriptRows
            val nextTop = (terminalView.topRow + deltaRows).coerceIn(-maxTranscript, 0)
            if (nextTop != terminalView.topRow) {
                terminalView.topRow = nextTop
                terminalView.invalidate()
                reportCursorMetrics()
            }
            return
        }

        val up = deltaRows < 0
        val count = abs(deltaRows).coerceAtMost(8)
        for (i in 0 until count) {
            if (emulator.isMouseTrackingActive()) {
                val button = if (up) {
                    TerminalEmulator.MOUSE_WHEELUP_BUTTON
                } else {
                    TerminalEmulator.MOUSE_WHEELDOWN_BUTTON
                }
                val colAndRow = if (sourceEvent != null) {
                    terminalView.getColumnAndRow(sourceEvent, false)
                } else {
                    intArrayOf(emulator.mColumns / 2, emulator.mRows / 2)
                }
                emulator.sendMouseEvent(
                    button,
                    (colAndRow[0] + 1).coerceIn(1, emulator.mColumns.coerceAtLeast(1)),
                    (colAndRow[1] + 1).coerceIn(1, emulator.mRows.coerceAtLeast(1)),
                    true,
                )
            } else {
                terminalView.handleKeyCode(
                    if (up) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN,
                    0,
                )
            }
        }
    }

    /**
     * Pages up (-1) or down (+1). Sends PageUp/PageDown sequence in TUI/alt-screen, or scrolls
     * the transcript buffer by one viewport page in normal shell.
     */
    fun scrollByPages(pages: Int) {
        val emulator = terminalView.mEmulator ?: return
        if (pages == 0) return
        val up = pages < 0
        if (emulator.isMouseTrackingActive() || emulator.isAlternateBufferActive()) {
            val sequence = if (up) "\u001B[5~" else "\u001B[6~"
            val repeat = abs(pages).coerceAtMost(5)
            repeat(repeat) {
                terminalView.currentSession?.write(sequence)
            }
        } else {
            val pageRows = (emulator.mRows - 2).coerceAtLeast(5)
            scrollByLines(pages * pageRows)
        }
    }

    fun scrollToBottom() {
        terminalView.topRow = 0
        terminalView.invalidate()
        reportCursorMetrics()
    }

    fun requestTerminalFocusAndKeyboard() {
        terminalView.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(terminalView, InputMethodManager.SHOW_IMPLICIT)
    }

    fun hideSoftKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(terminalView.windowToken, 0)
    }

    fun pasteFromClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = clipboard.primaryClip ?: return
        if (clip.itemCount == 0) return
        val text = clip.getItemAt(0).coerceToText(context)?.toString() ?: return
        if (text.isNotEmpty()) {
            terminalView.mEmulator?.paste(text) ?: terminalView.currentSession?.write(text)
        }
    }

    fun copyTextToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("AgyCLI Terminal", text))
    }

    private fun isModifierKeyCode(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_CTRL_LEFT ||
            keyCode == KeyEvent.KEYCODE_CTRL_RIGHT ||
            keyCode == KeyEvent.KEYCODE_ALT_LEFT ||
            keyCode == KeyEvent.KEYCODE_ALT_RIGHT ||
            keyCode == KeyEvent.KEYCODE_SHIFT_LEFT ||
            keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT ||
            keyCode == KeyEvent.KEYCODE_META_LEFT ||
            keyCode == KeyEvent.KEYCODE_META_RIGHT ||
            keyCode == KeyEvent.KEYCODE_FUNCTION

    override fun onDetachedFromWindow() {
        scroller.abortAnimation()
        removeCallbacks(flingRunnable)
        resetTouchVelocity()
        // Prevent Termux TerminalView cursor blinker runnable & selection PopupWindows from leaking this View/Activity.
        runCatching { terminalView.setTerminalCursorBlinkerState(false, true) }
        runCatching { terminalView.stopTextSelectionMode() }
        super.onDetachedFromWindow()
    }

    companion object {
        fun loadTerminalTypeface(
            context: Context,
            fontId: String = TerminalFontManager.ID_BUILTIN_DEFAULT,
        ): Typeface = TerminalFontManager.loadTerminalTypeface(context, fontId)
    }
}
