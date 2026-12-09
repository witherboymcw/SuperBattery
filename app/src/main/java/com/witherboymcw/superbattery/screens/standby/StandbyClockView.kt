package com.witherboymcw.superbattery.screens.standby

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.witherboymcw.superbattery.awareness.BatteryMath
import com.witherboymcw.superbattery.core.MetricColors
import com.witherboymcw.superbattery.monitors.BatteryMonitorSource
import com.witherboymcw.superbattery.screens.settings.SettingsHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

class StandbyClockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var showSeconds: Boolean = true
    private var animProgress: Float = 1.0f // 1.0 = showing seconds, 0.0 = hidden seconds
    private var secondsAnimator: ValueAnimator? = null

    private var batteryPct: Int = 50
    private var ramPct: Int = 0
    private var batteryTempC: Float = 0f
    private var skipWarning: Boolean = false

    private val density = resources.displayMetrics.density
    private val batteryMonitorSource = BatteryMonitorSource()

    private val calendar = Calendar.getInstance()
    private val digitCache = Array(60) { String.format(Locale.ROOT, "%02d", it) }
    
    private var lastSize = 0f
    private var singleDigitWidthHhMm = 0f
    private var singleDigitWidthSs = 0f
    private var cachedFm: Paint.FontMetrics? = null
    private var cachedSsFm: Paint.FontMetrics? = null
    private var cachedLabelFm: Paint.FontMetrics? = null
    private var colonMeasuredWidth = 0f
    private var colonSlotWidth = 0f
    private var viewScope: CoroutineScope? = null

    // Paints
    private val outerTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10f * density
        strokeCap = Paint.Cap.ROUND
    }

    private val outerArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10f * density
        strokeCap = Paint.Cap.ROUND
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val innerTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f * density
        strokeCap = Paint.Cap.ROUND
        color = COLOR_INNER_TRACK
    }

    private val innerArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f * density
        strokeCap = Paint.Cap.ROUND
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = COLOR_GRAY
        textAlign = Paint.Align.CENTER
        typeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(Typeface.DEFAULT, 600, false)
        } else {
            Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        fontFeatureSettings = "tnum"
    }

    private val textHhMmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        fontFeatureSettings = "tnum"
    }

    private val textColonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        fontFeatureSettings = "tnum"
    }

    private val textSsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = COLOR_GRAY
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        fontFeatureSettings = "tnum"
    }

    private val outerArcRect = RectF()
    private val innerArcRect = RectF()

    private val gestureDetector by lazy {
        GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                performClick()
                toggleSeconds()
                return true
            }
        }, Handler(Looper.getMainLooper()))
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            updateBatteryInfo()
            invalidate()
            val now = System.currentTimeMillis()
            val delay = 1000L - (now % 1000L)
            postDelayed(this, delay)
        }
    }

    fun setSkipWarning(skip: Boolean) {
        if (skipWarning != skip) {
            skipWarning = skip
            invalidate()
        }
    }

    fun updateMetrics() {
        try {
            val info = batteryMonitorSource.getBatteryInfo(context)
            val isUseSuperBattery = SettingsHelper.isUseSuperBatteryCounter(context)
            val pct = BatteryMath.getBatteryPercentage(
                isUseSuperBattery,
                info.level,
                info.scale,
                info.voltageMv
            )
            val newBatteryPct = pct.coerceIn(0, 100)
            val newTempC = info.temperatureC

            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            if (am != null) {
                val currentScope = viewScope
                if (currentScope != null && currentScope.coroutineContext[kotlinx.coroutines.Job]?.isActive == true) {
                    currentScope.launch {
                        try {
                            var total = 0L
                            var avail = 0L
                            withContext(Dispatchers.IO) {
                                val localMemoryInfo = android.app.ActivityManager.MemoryInfo()
                                am.getMemoryInfo(localMemoryInfo)
                                total = localMemoryInfo.totalMem
                                avail = localMemoryInfo.availMem
                            }
                            val used = total - avail
                            val newRamPct = if (total > 0) {
                                ((used.toDouble() / total.toDouble()) * 100).toInt().coerceIn(0, 100)
                            } else ramPct

                            if (newBatteryPct != batteryPct || newTempC != batteryTempC || newRamPct != ramPct) {
                                batteryPct = newBatteryPct
                                batteryTempC = newTempC
                                ramPct = newRamPct
                                invalidate()
                            }
                        } catch (_: Exception) {}
                    }
                }
            } else {
                if (newBatteryPct != batteryPct || newTempC != batteryTempC) {
                    batteryPct = newBatteryPct
                    batteryTempC = newTempC
                    invalidate()
                }
            }
        } catch (e: Exception) {
            // Guard against background context issues
        }
    }

    fun updateBatteryInfo() {
        updateMetrics()
    }

    private fun toggleSeconds() {
        showSeconds = !showSeconds
        secondsAnimator?.cancel()
        val target = if (showSeconds) 1.0f else 0.0f
        secondsAnimator = ValueAnimator.ofFloat(animProgress, target).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                animProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            performClick()
        }
        gestureDetector.onTouchEvent(event)
        return true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        updateBatteryInfo()
        removeCallbacks(tickRunnable)
        post(tickRunnable)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tickRunnable)
        secondsAnimator?.cancel()
        viewScope?.cancel()
        viewScope = null
        super.onDetachedFromWindow()
    }

    private val batteryTier: Int
        get() {
            if (skipWarning) return 4
            return when {
                batteryPct > 50 -> 4
                batteryPct in 21..50 -> 2
                batteryPct in 11..20 -> 1
                else -> 0
            }
        }

    private val batteryColor: Int
        get() {
            return when (batteryTier) {
                4, 3 -> COLOR_GREEN
                2 -> COLOR_YELLOW
                1 -> COLOR_ORANGE
                else -> COLOR_RED
            }
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val size = minOf(w, h)
        
        if (size != lastSize) {
            lastSize = size
            textHhMmPaint.textSize = size * 0.26f
            textColonPaint.textSize = size * 0.26f
            textSsPaint.textSize = size * 0.14f

            var maxHhMm = 0f
            var maxSs = 0f
            for (i in 0..9) {
                val str = digitCache[i].substring(1) // Single digit
                maxHhMm = maxOf(maxHhMm, textHhMmPaint.measureText(str))
                maxSs = maxOf(maxSs, textSsPaint.measureText(str))
            }
            singleDigitWidthHhMm = maxHhMm
            singleDigitWidthSs = maxSs
            
            val colonWidth = textColonPaint.measureText(":")
            colonMeasuredWidth = colonWidth
            colonSlotWidth = maxOf(colonWidth, size * 0.08f)
            
            cachedFm = textHhMmPaint.fontMetrics
            
            cachedSsFm = textSsPaint.fontMetrics
            
            labelPaint.textSize = size * 0.04f
            cachedLabelFm = labelPaint.fontMetrics
        }
        
        val cx = w / 2f
        val cy = h / 2f

        val stroke10 = 10f * density
        val outerRadius = (size / 2f) - stroke10
        val innerRadius = outerRadius - 20f * density

        calendar.timeInMillis = System.currentTimeMillis()
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val second = calendar.get(Calendar.SECOND)

        // ----------------------------------------------------
        // 1. Outer 60-Second Progress Ring
        // ----------------------------------------------------
        val isTier0 = batteryTier == 0
        outerTrackPaint.color = if (isTier0) COLOR_TRACK_TIER_0 else COLOR_TRACK_NORMAL
        canvas.drawCircle(cx, cy, outerRadius, outerTrackPaint)

        outerArcRect.set(cx - outerRadius, cy - outerRadius, cx + outerRadius, cy + outerRadius)
        val sweepSecond = 360f * (second / 60f)

        val activeAlpha = if (isTier0) {
            val millis = System.currentTimeMillis() % 1000L
            val sinVal = (sin((millis / 1000f) * 2 * Math.PI).toFloat() + 1f) / 2f
            0.4f + 0.6f * sinVal
        } else {
            1.0f
        }
        outerArcPaint.color = if (isTier0) MetricColors.COLOR_RED else COLOR_GREEN
        outerArcPaint.alpha = (activeAlpha * 255).toInt().coerceIn(0, 255)
        canvas.drawArc(outerArcRect, -90f, sweepSecond, false, outerArcPaint)

        if (isTier0) {
            postInvalidateOnAnimation()
        }

        // ----------------------------------------------------
        // 2. 12 Hour Tick Dots
        // ----------------------------------------------------
        val dotRadius = size * 0.01f
        for (i in 0 until 12) {
            val rad = Math.toRadians((i * 30.0) - 90.0)
            val dotX = cx + (outerRadius * cos(rad)).toFloat()
            val dotY = cy + (outerRadius * sin(rad)).toFloat()
            canvas.drawCircle(dotX, dotY, dotRadius, dotPaint)
        }

        // ----------------------------------------------------
        // 3. 3 Inner Gauge Arcs
        // ----------------------------------------------------
        innerArcRect.set(cx - innerRadius, cy - innerRadius, cx + innerRadius, cy + innerRadius)

        // 3A. Top Blue Arc (RAM Usage) - Angle: 240° -> 290°, span 50°
        canvas.drawArc(innerArcRect, 240f, 50f, false, innerTrackPaint)
        val activeRamRatio = (ramPct / 100f).coerceIn(0f, 1f)
        val activeRamSweep = 50f * activeRamRatio
        innerArcPaint.color = COLOR_BLUE
        canvas.drawArc(innerArcRect, 240f, activeRamSweep, false, innerArcPaint)

        drawArcLabel(canvas, "$ramPct%", 300f, cx, cy, innerRadius)

        // Animated angles for green & orange arcs based on animProgress
        val startGreenArc = 120f + 10f * animProgress
        val endGreenArc = 150f + 20f * animProgress
        val arcGreenTxt = 110f + 10f * animProgress

        val startOrangeArc = 60f - 10f * animProgress
        val endOrangeArc = 30f - 20f * animProgress
        val arcOrangeTxt = 70f - 10f * animProgress

        // 3B. Bottom-Left Battery Arc (Battery Percentage)
        val greenSpan = endGreenArc - startGreenArc
        canvas.drawArc(innerArcRect, startGreenArc, greenSpan, false, innerTrackPaint)

        val activeBatteryRatio = (batteryPct / 100f).coerceIn(0f, 1f)
        val activeGreenSweep = greenSpan * activeBatteryRatio
        innerArcPaint.color = batteryColor
        canvas.drawArc(innerArcRect, startGreenArc, activeGreenSweep, false, innerArcPaint)

        drawArcLabel(canvas, "$batteryPct%", arcGreenTxt, cx, cy, innerRadius)

        // 3C. Bottom-Right Orange Arc (Battery Temperature)
        val orangeSpan = endOrangeArc - startOrangeArc
        canvas.drawArc(innerArcRect, startOrangeArc, orangeSpan, false, innerTrackPaint)

        val activeTempRatio = (batteryTempC / 50f).coerceIn(0f, 1f)
        val activeOrangeSweep = orangeSpan * activeTempRatio
        val tempColor = if (batteryTempC >= 40f) COLOR_RED else COLOR_ORANGE
        innerArcPaint.color = tempColor
        canvas.drawArc(innerArcRect, startOrangeArc, activeOrangeSweep, false, innerArcPaint)

        val tempStr = if (batteryTempC > 0f) "${batteryTempC.toInt()}°C" else "--°C"
        drawArcLabel(canvas, tempStr, arcOrangeTxt, cx, cy, innerRadius)

        // ----------------------------------------------------
        // 4. Center Digital Clock
        // ----------------------------------------------------
        val hhStr = digitCache[hour]
        val mmStr = digitCache[minute]
        val ssStr = digitCache[second]

        // Group vertical positioning:
        // - HH:MM sits at cy - (0.05 * size) when seconds are shown, shifting down to cy when seconds are hidden.
        // - Seconds (SS) sit further down at cy + (0.18 * size) to provide clear spacing below HH:MM.
        val hhMmOffsetY = (1f - animProgress) * (size * 0.05f)
        val baseHhMmY = cy - (size * 0.05f) + hhMmOffsetY
        val baseSsY = cy + (size * 0.18f)

        // Center HH:mm horizontally with monospace digit slots
        val colonPadding = (colonSlotWidth - colonMeasuredWidth) / 2f

        val totalHhMmWidth = (singleDigitWidthHhMm * 4f) + colonSlotWidth
        val startX = cx - (totalHhMmWidth / 2f)

        val fontMetricsHh = cachedFm ?: textHhMmPaint.fontMetrics
        val hhMmBaselineY = baseHhMmY - (fontMetricsHh.descent + fontMetricsHh.ascent) / 2f

        textHhMmPaint.textAlign = Paint.Align.LEFT
        textColonPaint.textAlign = Paint.Align.LEFT

        // Draw HH digit by digit into fixed-width slots
        if (hhStr.length >= 2) {
            canvas.drawText(hhStr, 0, 1, startX, hhMmBaselineY, textHhMmPaint)
            canvas.drawText(hhStr, 1, 2, startX + singleDigitWidthHhMm, hhMmBaselineY, textHhMmPaint)
        } else {
            canvas.drawText(hhStr, startX, hhMmBaselineY, textHhMmPaint)
        }

        // Draw blinking colon centered in its fixed slot
        textColonPaint.alpha = if (second % 2 == 0) 255 else 0
        val colonX = startX + (singleDigitWidthHhMm * 2f) + colonPadding
        canvas.drawText(":", colonX, hhMmBaselineY, textColonPaint)

        // Draw MM digit by digit into fixed-width slots
        val mmStartX = startX + (singleDigitWidthHhMm * 2f) + colonSlotWidth
        if (mmStr.length >= 2) {
            canvas.drawText(mmStr, 0, 1, mmStartX, hhMmBaselineY, textHhMmPaint)
            canvas.drawText(mmStr, 1, 2, mmStartX + singleDigitWidthHhMm, hhMmBaselineY, textHhMmPaint)
        } else {
            canvas.drawText(mmStr, mmStartX, hhMmBaselineY, textHhMmPaint)
        }

        // Draw SS if visible or animating with monospace digit slots
        if (animProgress > 0f) {
            textSsPaint.alpha = (animProgress * 255).toInt().coerceIn(0, 255)
            val fontMetricsSs = cachedSsFm ?: textSsPaint.fontMetrics
            val ssBaselineY = baseSsY - (fontMetricsSs.descent + fontMetricsSs.ascent) / 2f

            val totalSsWidth = singleDigitWidthSs * 2f
            val ssStartX = cx - (totalSsWidth / 2f)

            textSsPaint.textAlign = Paint.Align.LEFT
            if (ssStr.length >= 2) {
                canvas.drawText(ssStr, 0, 1, ssStartX, ssBaselineY, textSsPaint)
                canvas.drawText(ssStr, 1, 2, ssStartX + singleDigitWidthSs, ssBaselineY, textSsPaint)
            } else {
                canvas.drawText(ssStr, ssStartX, ssBaselineY, textSsPaint)
            }
        }
    }

    private fun drawArcLabel(canvas: Canvas, text: String, angleDeg: Float, cx: Float, cy: Float, innerRadius: Float) {
        val rad = Math.toRadians(angleDeg.toDouble())
        val labelRadius = innerRadius - (14f * density)
        val lx = cx + (cos(rad) * labelRadius).toFloat()
        val ly = cy + (sin(rad) * labelRadius).toFloat()

        val fm = cachedLabelFm ?: labelPaint.fontMetrics
        val baselineY = ly - (fm.descent + fm.ascent) / 2f
        canvas.drawText(text, lx, baselineY, labelPaint)
    }

    companion object {
        private val COLOR_GRAY = Color.parseColor("#8E8E93")
        private val COLOR_BLUE = Color.parseColor("#007AFF")
        private val COLOR_GREEN = Color.parseColor("#34C759")
        private val COLOR_YELLOW = Color.parseColor("#FFD60A")
        private val COLOR_ORANGE = Color.parseColor("#FF9F0A")
        private val COLOR_RED = Color.parseColor("#FF3B30")
        private val COLOR_TRACK_TIER_0 = Color.argb(76, 255, 214, 10)
        private val COLOR_TRACK_NORMAL = Color.argb(76, 128, 128, 128)
        private val COLOR_INNER_TRACK = Color.argb(128, 128, 128, 128)
    }
}
