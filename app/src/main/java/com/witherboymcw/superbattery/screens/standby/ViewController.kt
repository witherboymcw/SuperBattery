package com.witherboymcw.superbattery.screens.standby

import android.content.res.Configuration
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.awareness.FoldableAwareness
import com.witherboymcw.superbattery.core.MetricColors
import com.witherboymcw.superbattery.screens.dashboard.DashboardUiState
import com.witherboymcw.superbattery.ui.DrawerScreen
import com.witherboymcw.superbattery.ui.Motion
import com.witherboymcw.superbattery.ui.SwipeBackFrameLayout
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

internal class StandbyViewController : DrawerScreen(
    containerId = R.id.standby_container,
    slideDirection = SlideDirection.FROM_TOP,
) {
    private var virtualBox: View? = null
    private var clockView: ClockView? = null
    private var tvWeekday: TextView? = null
    private var tvSolarDate: TextView? = null
    private var tvLunarDate: TextView? = null
    private var indicator: IndicatorAnimator? = null
    private val sensors = SensorController { active -> indicator?.onSensorTrigger(active) }

    private var skipWarning: Boolean = false

    private var isResumed = false
    private val date = Calendar.getInstance()
    private var lastDateKey = -1
    private var latestMetrics: DashboardUiState? = null

    fun updateMetrics(state: DashboardUiState) {
        latestMetrics = state
        if (isOpen) showMetrics(state)
    }

    private fun showMetrics(state: DashboardUiState) {
        clockView?.updateMetrics(state.batteryPercent, state.ramPercent, state.temperatureC)
    }

    // Called by the activity's STARTED clock. There is no second timer to outlive a cancelled swipe.
    fun onClockTick(nowMs: Long) {
        if (!isOpen) return
        clockView?.invalidate()
        date.timeInMillis = nowMs
        val key = date[Calendar.YEAR] * 1000 + date[Calendar.DAY_OF_YEAR]
        if (key != lastDateKey) updateDateAndCalendar()
    }

    private fun setupContentViews(activity: ComponentActivity) {
        virtualBox = activity.findViewById(R.id.standby_virtual_box)
        clockView = activity.findViewById(R.id.standby_clock_view)
        tvWeekday = activity.findViewById(R.id.tv_standby_weekday)
        tvSolarDate = activity.findViewById(R.id.tv_standby_solar_date)
        tvLunarDate = activity.findViewById(R.id.tv_standby_lunar_date)
        indicator = activity.findViewById<View>(R.id.standby_home_indicator)?.let {
            IndicatorAnimator(activity, it) { isOpen }
        }

        tvLunarDate?.setOnClickListener {
            skipWarning = !skipWarning
            updateLunarTextColor()
        }

        (clockView?.parent as? View)?.let { constraintLayout ->
            ViewCompat.setOnApplyWindowInsetsListener(constraintLayout) { v, insets ->
                val statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
                val cutout = insets.displayCutout

                val safeLeft = cutout?.safeInsetLeft ?: 0
                val safeTop = maxOf(statusBars.top, cutout?.safeInsetTop ?: 0)
                val safeRight = cutout?.safeInsetRight ?: 0
                val safeBottom = cutout?.safeInsetBottom ?: 0

                val isMiniSquare = FoldableAwareness.isMiniSquareMode(activity)

                if (isMiniSquare) {
                    v.setPadding(safeLeft, safeTop, safeRight, safeBottom)
                } else {
                    v.setPadding(
                        maxOf(safeLeft, (24f * v.resources.displayMetrics.density).toInt()),
                        maxOf(safeTop, (32f * v.resources.displayMetrics.density).toInt()),
                        maxOf(safeRight, (24f * v.resources.displayMetrics.density).toInt()),
                        maxOf(safeBottom, (32f * v.resources.displayMetrics.density).toInt()),
                    )
                }

                insets
            }
        }
    }

    fun prepareForSwipe(activity: ComponentActivity) {
        onPreOpen(activity)
    }

    override fun onPreOpen(activity: ComponentActivity) {
        (activity as? MainActivity)?.systemBarController?.hideSystemBars()
        updateUiStateForMode(activity, isOpening = true)
        latestMetrics?.let(::showMetrics)
        updateDateAndCalendar()
    }

    override fun onPostOpen(activity: ComponentActivity) {
        (activity as? MainActivity)?.screenTracker?.updateDiscordScreenPresence()
        (activity as? MainActivity)?.systemBarController?.hideSystemBars()
        registerSensors(activity)
    }

    override fun onBackPreviewStarted(activity: ComponentActivity) {
        (activity as? MainActivity)?.screenTracker?.blockDiscordForInteractiveScreen()
    }

    override fun onBackPreviewProgressed(activity: ComponentActivity) {
        (activity as? MainActivity)?.screenTracker?.blockDiscordForInteractiveScreen()
    }

    override fun onBackPreviewCancelled(activity: ComponentActivity) {
        (activity as? MainActivity)?.screenTracker?.updateDiscordScreenPresence()
    }

    override fun onPreClose() {
        (activityRef as? MainActivity)?.screenTracker?.blockDiscordForInteractiveScreen()
        // Keep views visible during the slide-up exit animation
    }

    override fun onPostClose(activity: ComponentActivity) {
        stopIndicator()
        updateUiStateForMode(activity, isOpening = false)
        (activity as? MainActivity)?.systemBarController?.hideSystemBars()
    }

    fun bind(activity: ComponentActivity) {
        this.activityRef = activity
        activity.onBackPressedDispatcher.addCallback(activity, backCallback)

        val standbyContainer = activity.findViewById<View>(R.id.standby_container) ?: return
        standbyContainer.isClickable = true
        standbyContainer.isFocusable = true

        setupContentViews(activity)

        val swipeContainer = standbyContainer as? SwipeBackFrameLayout
        swipeContainer?.swipeDirection = SwipeBackFrameLayout.SWIPE_DIRECTION_UP

        swipeContainer?.swipeListener = object : SwipeBackFrameLayout.SwipeListener {
            override fun onSwipeProgress(translation: Float) {
                if (translation != 0f) (activity as? MainActivity)?.screenTracker?.blockDiscordForInteractiveScreen()
                swipeContainer.translationY = translation
            }

            override fun onSwipeEnd(shouldClose: Boolean) {
                if (shouldClose) {
                    closeScreen(activity)
                } else {
                    swipeContainer.animate()?.cancel()
                    val sizeVal = swipeContainer.height.toFloat().takeIf { it > 0 } ?: Motion.FALLBACK_WIDTH
                    val remainingDistance = abs(swipeContainer.translationY)

                    val ratio = (remainingDistance / sizeVal).coerceIn(0f, 1f)
                    val duration = (ratio * 250L).toLong().coerceIn(100L, 250L)

                    swipeContainer.animate()
                        .translationY(0f)
                        .setDuration(duration)
                        .setInterpolator(Motion.interpolator)
                        .withLayer()
                        .withEndAction { (activity as? MainActivity)?.screenTracker?.updateDiscordScreenPresence() }
                        .start()
                }
            }
        }
    }

    private fun updateUiStateForMode(activity: ComponentActivity, isOpening: Boolean) {
        val vb = virtualBox ?: activity.findViewById(R.id.standby_virtual_box)
        val dateContainer = activity.findViewById<LinearLayout>(R.id.standby_date_container)
        val isMiniSquare = FoldableAwareness.isMiniSquareMode(activity)

        if (!isOpening) {
            vb.visibility = View.GONE
            return
        }

        val swipeContainer = activity.findViewById(R.id.standby_container) as? SwipeBackFrameLayout
        swipeContainer?.swipeDirection = SwipeBackFrameLayout.SWIPE_DIRECTION_UP

        if (isMiniSquare) {
            // Mini Square Standby: Only the clock shows, calendar & bounce bar never show
            stopIndicator()

            vb.visibility = View.VISIBLE
            dateContainer?.visibility = View.GONE
            indicator?.hide()

            val clockView = clockView
            val parentLayout = clockView?.parent as? ConstraintLayout
            if (clockView != null && parentLayout != null) {
                val set = ConstraintSet()
                set.clone(parentLayout)
                set.clear(clockView.id)
                set.connect(clockView.id, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP)
                set.connect(clockView.id, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)
                set.connect(clockView.id, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
                set.connect(clockView.id, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
                set.setDimensionRatio(clockView.id, "1:1")
                set.applyTo(parentLayout)
            }
        } else {
            // Normal Standby (Portrait or Landscape)
            vb.visibility = View.VISIBLE
            dateContainer?.visibility = View.VISIBLE

            val isLandscape = activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val targetGravity = if (isLandscape) Gravity.END else Gravity.CENTER

            dateContainer?.gravity = targetGravity
            tvWeekday?.gravity = targetGravity
            tvSolarDate?.gravity = targetGravity
            tvLunarDate?.gravity = targetGravity
        }
    }

    private fun updateDateAndCalendar() {
        val act = activityRef ?: return
        val cal = date.apply {
            timeZone = TimeZone.getDefault()
            timeInMillis = System.currentTimeMillis()
        }
        lastDateKey = cal[Calendar.YEAR] * 1000 + cal[Calendar.DAY_OF_YEAR]
        val labels = CalendarFormatter.format(act, cal)
        tvWeekday?.text = labels.weekday
        tvSolarDate?.text = labels.solar
        tvLunarDate?.text = labels.lunar
        updateLunarTextColor()
    }

    private fun updateLunarTextColor() {
        val textColor = if (skipWarning) MetricColors.COLOR_GREEN else MetricColors.COLOR_AMBER
        tvLunarDate?.setTextColor(textColor)
        clockView?.setSkipWarning(skipWarning)
    }

    fun onResume(activity: ComponentActivity) {
        isResumed = true
        this.activityRef = activity
        if (isOpen) {
            updateDateAndCalendar()
            registerSensors(activity)
        }
    }

    fun onPause() {
        isResumed = false
        stopIndicator()
    }

    override fun unbind() {
        stopIndicator()
        activityRef?.let {
            updateUiStateForMode(it, isOpening = false)
        }
        virtualBox = null
        clockView = null
        tvWeekday = null
        tvSolarDate = null
        tvLunarDate = null
        indicator = null
        super.unbind()
    }

    private fun stopIndicator() {
        sensors.stop()
        indicator?.cancel()
    }

    private fun registerSensors(activity: ComponentActivity) {
        if (activity !== activityRef || !isOpen || !isResumed) return
        if (FoldableAwareness.isMiniSquareMode(activity)) {
            stopIndicator()
            return
        }
        sensors.start(activity)
    }
}
