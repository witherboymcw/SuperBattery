package com.witherboymcw.superbattery.screens.standby

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewPropertyAnimator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import com.witherboymcw.superbattery.awareness.FoldableAwareness
import kotlin.random.Random

internal class IndicatorAnimator(
    private val activity: Activity,
    private val indicator: View,
    private val isOpen: () -> Boolean,
) {
    private var sensorActive = false
    private var isCombinedTriggerActive: Boolean = false
    private var remainingExtraBounces: Int = -1

    private var isBouncing: Boolean = false
    private var bounceAnimator: Animator? = null
    private var fadeAnimator: ViewPropertyAnimator? = null
    private val handler = Handler(Looper.getMainLooper())
    private val bounceRunnable = Runnable { triggerBounceAnimation() }

    private var fadeOutCooldownUntil: Long = 0L
    private val cooldownEndRunnable = Runnable {
        updateCombinedSensorState()
    }

    init {
        indicator.visibility = View.INVISIBLE
        indicator.alpha = 0f
    }

    fun onSensorTrigger(active: Boolean) {
        sensorActive = active
        updateCombinedSensorState()
    }

    fun hide() {
        indicator.visibility = View.GONE
        indicator.alpha = 0f
    }

    private fun updateCombinedSensorState() {
        val newActive = sensorActive && SystemClock.elapsedRealtime() >= fadeOutCooldownUntil
        when {
            isCombinedTriggerActive != newActive -> isCombinedTriggerActive = newActive
            !newActive -> return
        }

        remainingExtraBounces = if (newActive) -1 else Random.nextInt(3, 5)
        if (newActive) fadeInIndicator()
        if (!isBouncing) {
            startBounceLoopIfNeeded()
        }
    }

    private fun fadeInIndicator() {
        if (FoldableAwareness.isMiniSquareMode(activity)) {
            hide()
            return
        }
        if (SystemClock.elapsedRealtime() < fadeOutCooldownUntil) return
        fadeAnimator?.cancel()
        indicator.animate()?.cancel()
        indicator.visibility = View.VISIBLE
        fadeAnimator = indicator.animate()
            .alpha(1f)
            .setDuration(300L)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    fadeAnimator = null
                }
            },)
        fadeAnimator?.start()
    }

    private fun fadeOutIndicator() {
        if (indicator.visibility != View.VISIBLE && indicator.alpha == 0f) return

        fadeOutCooldownUntil = SystemClock.elapsedRealtime() + 5000L
        handler.removeCallbacks(cooldownEndRunnable)
        handler.postDelayed(cooldownEndRunnable, 5000L)

        isCombinedTriggerActive = false
        remainingExtraBounces = 0

        fadeAnimator?.cancel()
        indicator.animate()?.cancel()
        fadeAnimator = indicator.animate()
            .alpha(0f)
            .setDuration(300L)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    indicator.visibility = View.INVISIBLE
                    indicator.translationY = 0f
                    fadeAnimator = null
                }
            },)
        fadeAnimator?.start()
    }

    private fun startBounceLoopIfNeeded() {
        handler.removeCallbacks(bounceRunnable)
        if (FoldableAwareness.isMiniSquareMode(activity)) {
            return
        }
        val shouldRun = isCombinedTriggerActive || remainingExtraBounces > 0
        if (!isBouncing && shouldRun && isOpen()) {
            triggerBounceAnimation()
        }
    }

    private fun triggerBounceAnimation() {
        if (FoldableAwareness.isMiniSquareMode(activity)) {
            hide()
            return
        }

        val active = isCombinedTriggerActive
        if (!isOpen() || (!active && remainingExtraBounces <= 0) || isBouncing) {
            if (!isOpen() || (!active && remainingExtraBounces <= 0)) {
                fadeOutIndicator()
            }
            return
        }

        if (!active) {
            remainingExtraBounces--
        }

        val density = indicator.resources.displayMetrics.density
        val bouncePx = 14f * density

        isBouncing = true
        bounceAnimator?.cancel()
        indicator.translationY = 0f

        val upAnim = ObjectAnimator.ofFloat(indicator, View.TRANSLATION_Y, 0f, -bouncePx).apply {
            duration = 350L
            interpolator = DecelerateInterpolator(1.5f)
        }
        val downAnim = ObjectAnimator.ofFloat(indicator, View.TRANSLATION_Y, -bouncePx, 0f).apply {
            duration = 350L
            interpolator = AccelerateInterpolator(1.5f)
        }

        val set = AnimatorSet()
        set.playSequentially(upAnim, downAnim)
        set.addListener(object : AnimatorListenerAdapter() {
            private var isCancelled = false

            override fun onAnimationCancel(animation: Animator) {
                isCancelled = true
                isBouncing = false
                indicator.translationY = 0f
            }

            override fun onAnimationEnd(animation: Animator) {
                bounceAnimator = null
                indicator.translationY = 0f
                if (isCancelled) return
                isBouncing = false

                val stillActive = isCombinedTriggerActive
                if (stillActive) remainingExtraBounces = -1
                if (stillActive || remainingExtraBounces > 0) {
                    handler.removeCallbacks(bounceRunnable)
                    handler.postDelayed(bounceRunnable, 1500L)
                } else {
                    fadeOutIndicator()
                }
            }
        },)

        bounceAnimator = set
        set.start()
    }

    fun cancel() {
        handler.removeCallbacks(bounceRunnable)
        handler.removeCallbacks(cooldownEndRunnable)

        bounceAnimator?.cancel()
        bounceAnimator = null
        isBouncing = false
        remainingExtraBounces = -1
        fadeOutCooldownUntil = 0L

        fadeAnimator?.cancel()
        fadeAnimator = null

        indicator.animate()?.cancel()
        indicator.alpha = 0f
        indicator.visibility = View.INVISIBLE
        indicator.translationY = 0f

        sensorActive = false
        isCombinedTriggerActive = false
    }
}
