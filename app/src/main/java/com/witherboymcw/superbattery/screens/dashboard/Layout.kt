package com.witherboymcw.superbattery.screens.dashboard

import android.app.Activity
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.LinearLayout
import com.witherboymcw.superbattery.awareness.CornerAwareness
import com.witherboymcw.superbattery.awareness.FoldableAwareness
import com.witherboymcw.superbattery.ui.DrawerGestureHelper
import com.witherboymcw.superbattery.ui.Motion

class DashboardLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    enum class SwipeDirection {
        NONE,
        LEFT_TO_SETTINGS,
        RIGHT_TO_HOTSPOT,
        TOP_TO_STANDBY
    }

    interface DualSwipeListener {
        fun onSwipeStart(direction: SwipeDirection)
        fun onSwipeProgress(direction: SwipeDirection, delta: Float, targetVal: Float)
        fun onSwipeEnd(direction: SwipeDirection, shouldOpen: Boolean)
    }

    interface SwipeListener {
        fun onSwipeStart()
        fun onSwipeProgress(dx: Float, targetX: Float)
        fun onSwipeEnd(shouldOpen: Boolean)
    }

    var canSwipe: (() -> Boolean)? = null
    var swipeListener: SwipeListener? = null
    var dualSwipeListener: DualSwipeListener? = null
    var swipeSensitivity: Float = 1f

    private var startX = 0f
    private var startY = 0f
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var currentDirection = SwipeDirection.NONE
    private val gestureHelper = DrawerGestureHelper(context)

    private var isEdgeTouch = false
    private var systemGestureInsetLeft = 0
    private var systemGestureInsetRight = 0

    fun updateSystemGestureInsets(insets: androidx.core.view.WindowInsetsCompat) {
        val gestureInsets = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemGestures())
        systemGestureInsetLeft = gestureInsets.left
        systemGestureInsetRight = gestureInsets.right
    }

    private fun isNearEdge(x: Float): Boolean {
        val defaultMargin = 28f * resources.displayMetrics.density
        val leftMargin = if (systemGestureInsetLeft > 0) systemGestureInsetLeft.toFloat() else defaultMargin
        val rightMargin = if (systemGestureInsetRight > 0) systemGestureInsetRight.toFloat() else defaultMargin
        val screenW = width.toFloat().takeIf { it > 0 } ?: Motion.FALLBACK_WIDTH
        return x < leftMargin || x > (screenW - rightMargin)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (canSwipe?.invoke() == false) {
            return super.onInterceptTouchEvent(ev)
        }
        if (ev.action == MotionEvent.ACTION_DOWN) {
            gestureHelper.recycleVelocityTracker()
        }
        gestureHelper.addMovement(ev)

        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.rawX
                startY = ev.rawY
                dragStartX = ev.rawX
                dragStartY = ev.rawY
                currentDirection = SwipeDirection.NONE
                isEdgeTouch = isNearEdge(ev.rawX)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - startX
                val dy = ev.rawY - startY
                val effectiveDx = dx * swipeSensitivity
                val effectiveDy = dy * swipeSensitivity

                if (currentDirection == SwipeDirection.NONE) {
                    if (!gestureHelper.isTouchInInteractiveChild(this, ev.rawX, ev.rawY)) {
                        when {
                            !isEdgeTouch && gestureHelper.isHorizontalSwipe(dx, dy, swipeSensitivity) -> {
                                currentDirection = if (effectiveDx < 0) {
                                    SwipeDirection.LEFT_TO_SETTINGS
                                } else {
                                    SwipeDirection.RIGHT_TO_HOTSPOT
                                }
                                dragStartX = ev.rawX
                                parent?.requestDisallowInterceptTouchEvent(true)
                                dualSwipeListener?.onSwipeStart(currentDirection)
                                if (currentDirection == SwipeDirection.LEFT_TO_SETTINGS) {
                                    swipeListener?.onSwipeStart()
                                }
                            }
                            dy > 0 && gestureHelper.isVerticalSwipe(dx, dy, swipeSensitivity) -> {
                                currentDirection = SwipeDirection.TOP_TO_STANDBY
                                dragStartY = ev.rawY
                                parent?.requestDisallowInterceptTouchEvent(true)
                                dualSwipeListener?.onSwipeStart(currentDirection)
                            }
                        }
                    }
                }
            }
        }

        val result = currentDirection != SwipeDirection.NONE || super.onInterceptTouchEvent(ev)

        if (ev.action == MotionEvent.ACTION_UP || ev.action == MotionEvent.ACTION_CANCEL) {
            currentDirection = SwipeDirection.NONE
            gestureHelper.recycleVelocityTracker()
        }
        return result
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (canSwipe?.invoke() == false) {
            return super.onTouchEvent(ev)
        }
        if (ev.action == MotionEvent.ACTION_DOWN) {
            gestureHelper.recycleVelocityTracker()
        }
        gestureHelper.addMovement(ev)

        val screenWidth = width.toFloat().takeIf { it > 0 } ?: Motion.FALLBACK_WIDTH
        val screenHeight = height.toFloat().takeIf { it > 0 } ?: Motion.FALLBACK_WIDTH
        val handled = when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.rawX
                startY = ev.rawY
                dragStartX = ev.rawX
                dragStartY = ev.rawY
                currentDirection = SwipeDirection.NONE
                isEdgeTouch = isNearEdge(ev.rawX)
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - startX
                val dy = ev.rawY - startY
                val effectiveDx = dx * swipeSensitivity
                val effectiveDy = dy * swipeSensitivity

                if (currentDirection == SwipeDirection.NONE) {
                    if (!gestureHelper.isTouchInInteractiveChild(this, ev.rawX, ev.rawY)) {
                        when {
                            !isEdgeTouch && gestureHelper.isHorizontalSwipe(dx, dy, swipeSensitivity) -> {
                                currentDirection = if (effectiveDx < 0) {
                                    SwipeDirection.LEFT_TO_SETTINGS
                                } else {
                                    SwipeDirection.RIGHT_TO_HOTSPOT
                                }
                                dragStartX = ev.rawX
                                parent?.requestDisallowInterceptTouchEvent(true)
                                dualSwipeListener?.onSwipeStart(currentDirection)
                                if (currentDirection == SwipeDirection.LEFT_TO_SETTINGS) {
                                    swipeListener?.onSwipeStart()
                                }
                            }
                            dy > 0 && gestureHelper.isVerticalSwipe(dx, dy, swipeSensitivity) -> {
                                currentDirection = SwipeDirection.TOP_TO_STANDBY
                                dragStartY = ev.rawY
                                parent?.requestDisallowInterceptTouchEvent(true)
                                dualSwipeListener?.onSwipeStart(currentDirection)
                            }
                        }
                    }
                }

                when (currentDirection) {
                    SwipeDirection.LEFT_TO_SETTINGS -> {
                        val dragDx = (ev.rawX - dragStartX) * swipeSensitivity
                        val targetX = (screenWidth + dragDx).coerceIn(0f, screenWidth)
                        dualSwipeListener?.onSwipeProgress(currentDirection, dragDx, targetX)
                        swipeListener?.onSwipeProgress(dragDx, targetX)
                        true
                    }
                    SwipeDirection.RIGHT_TO_HOTSPOT -> {
                        val dragDx = (ev.rawX - dragStartX) * swipeSensitivity
                        val targetX = (-screenWidth + dragDx).coerceIn(-screenWidth, 0f)
                        dualSwipeListener?.onSwipeProgress(currentDirection, dragDx, targetX)
                        true
                    }
                    SwipeDirection.TOP_TO_STANDBY -> {
                        val dragDy = (ev.rawY - dragStartY) * swipeSensitivity
                        val targetY = (-screenHeight + dragDy).coerceIn(-screenHeight, 0f)
                        dualSwipeListener?.onSwipeProgress(currentDirection, dragDy, targetY)
                        true
                    }
                    SwipeDirection.NONE -> false
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                when {
                    currentDirection != SwipeDirection.NONE -> {
                        val activity = context as? Activity
                        val isMiniSquare = activity != null && FoldableAwareness.isMiniSquareMode(activity)
                        val threshold = gestureHelper.getSwipeThreshold(context, isMiniSquare)

                        when (currentDirection) {
                            SwipeDirection.LEFT_TO_SETTINGS -> {
                                val dragDx = (ev.rawX - dragStartX) * swipeSensitivity
                                val xVelocity = gestureHelper.computeXVelocity(1000)
                                val currentX = (screenWidth + dragDx).coerceIn(0f, screenWidth)
                                val isFling = ev.action == MotionEvent.ACTION_UP && gestureHelper.isFlingLeft(xVelocity)
                                val shouldOpen = isFling || currentX < screenWidth * (1f - threshold)
                                dualSwipeListener?.onSwipeEnd(currentDirection, shouldOpen)
                                swipeListener?.onSwipeEnd(shouldOpen)
                            }
                            SwipeDirection.RIGHT_TO_HOTSPOT -> {
                                val dragDx = (ev.rawX - dragStartX) * swipeSensitivity
                                val xVelocity = gestureHelper.computeXVelocity(1000)
                                val currentX = (-screenWidth + dragDx).coerceIn(-screenWidth, 0f)
                                val isFling = ev.action == MotionEvent.ACTION_UP && gestureHelper.isFlingRight(xVelocity)
                                val shouldOpen = isFling || currentX > -screenWidth * (1f - threshold)
                                dualSwipeListener?.onSwipeEnd(currentDirection, shouldOpen)
                            }
                            SwipeDirection.TOP_TO_STANDBY -> {
                                val dragDy = (ev.rawY - dragStartY) * swipeSensitivity
                                val yVelocity = gestureHelper.computeYVelocity(1000)
                                val currentY = (-screenHeight + dragDy).coerceIn(-screenHeight, 0f)
                                val isFling = ev.action == MotionEvent.ACTION_UP && gestureHelper.isFlingDown(yVelocity)
                                val shouldOpen = isFling || currentY > -screenHeight * (1f - threshold)
                                dualSwipeListener?.onSwipeEnd(currentDirection, shouldOpen)
                            }
                            SwipeDirection.NONE -> Unit
                        }

                        currentDirection = SwipeDirection.NONE
                        true
                    }
                    ev.action == MotionEvent.ACTION_UP -> {
                        performClick()
                        false
                    }
                    else -> false
                }
            }
            else -> false
        }

        if (ev.action == MotionEvent.ACTION_UP || ev.action == MotionEvent.ACTION_CANCEL) {
            gestureHelper.recycleVelocityTracker()
        }

        return handled || super.onTouchEvent(ev)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    fun applyAsymmetricCorners(insets: androidx.core.view.WindowInsetsCompat) {
        CornerAwareness.applyAsymmetricCorners(this, insets)
        updateSystemGestureInsets(insets)
    }
}
