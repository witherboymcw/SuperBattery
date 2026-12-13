package com.witherboymcw.superbattery.screens.standby

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.core.MetricColors
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

class StandbyClockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private var showSeconds: Boolean = true
    private var animProgress: Float = 1.0f // 1.0 = showing seconds, 0.0 = hidden seconds
    private var secondsAnimator: ValueAnimator? = null

    private var batteryLabel = context.getString(R.string.placeholder_dash)
    private var ramLabel = batteryLabel
    private var temperatureLabel = context.getString(R.string.standby_temperature_unknown)
    private var batteryPct: Int = -1
    private var ramPct: Int = -1
    private var batteryTempC: Float = 0f
    private var skipWarning: Boolean = false

    private val density = resources.displayMetrics.density

    private val calendar = Calendar.getInstance()
    private val digitCache = Array(60) { it.toString().padStart(2, '0') }
    
    private var lastSize = 0f
    private var singleDigitWidthHhMm = 0f
    private var singleDigitWidthSs = 0f
    private var cachedFm: Paint.FontMetrics? = null
    private var cachedSsFm: Paint.FontMetrics? = null
    private var cachedLabelFm: Paint.FontMetrics? = null
    private var colonMeasuredWidth = 0f
    private var colonSlotWidth = 0f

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
        color = MetricColors.COLOR_GRAY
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
        color = MetricColors.COLOR_GRAY
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        fontFeatureSettings = "tnum"
    }

    private val outerArcRect = RectF()
    private val innerArcRect = RectF()

    init {
        isClickable = true
    }

    fun setSkipWarning(skip: Boolean) {
        if (skipWarning != skip) {
            skipWarning = skip
            invalidate()
        }
    }

    // The dashboard has already sampled the battery and RAM on its I/O dispatcher.
    internal fun updateMetrics(percent: Int?, ram: Int, temperature: Float) {
        val battery = percent?.coerceIn(0, 100) ?: -1
        val temp = temperature.takeIf { it.isFinite() } ?: 0f
        if (battery == batteryPct && ram == ramPct && temp == batteryTempC) return
        if (battery != batteryPct) {
            batteryPct = battery
            batteryLabel = if (battery < 0) context.getString(R.string.placeholder_dash)
                else context.getString(R.string.percent_format, battery)
        }
        if (ram != ramPct) {
            ramPct = ram
            ramLabel = context.getString(R.string.percent_format, ram)
        }
        if (temp.toInt() != batteryTempC.toInt() || (temp > 0f) != (batteryTempC > 0f)) {
            temperatureLabel = if (temp > 0f) context.getString(R.string.standby_temperature, temp.toInt())
                else context.getString(R.string.standby_temperature_unknown)
        }
        batteryTempC = temp
        invalidate()
    }

    private fun toggleSeconds() {
        showSeconds = !showSeconds
        secondsAnimator?.cancel()
        val target = if (showSeconds) 1.0f else 0.0f
        secondsAnimator = ValueAnimator.ofFloat(animProgress, target).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val progress: Float? = anim.animatedValue as? Float
                if (progress != null) animProgress = progress
                invalidate()
            }
            start()
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        toggleSeconds()
        return true
    }

    override fun onDetachedFromWindow() {
        secondsAnimator?.cancel()
        secondsAnimator = null
        animProgress = if (showSeconds) 1f else 0f
        super.onDetachedFromWindow()
    }

    private val batteryTier: Int
        get() {
            return when {
                skipWarning || batteryPct !in 0..50 -> 4
                batteryPct in 21..50 -> 2
                batteryPct in 11..20 -> 1
                else -> 0
            }
        }

    private val batteryColor: Int
        get() {
            return when (batteryTier) {
                4, 3 -> MetricColors.COLOR_GREEN
                2 -> MetricColors.COLOR_AMBER
                1 -> MetricColors.COLOR_ORANGE
                else -> MetricColors.COLOR_RED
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
                val digits = digitCache[i]
                maxHhMm = maxOf(maxHhMm, textHhMmPaint.measureText(digits, 1, 2))
                maxSs = maxOf(maxSs, textSsPaint.measureText(digits, 1, 2))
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
        val hour = calendar[Calendar.HOUR_OF_DAY]
        val minute = calendar[Calendar.MINUTE]
        val second = calendar[Calendar.SECOND]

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
        outerArcPaint.color = if (isTier0) MetricColors.COLOR_RED else MetricColors.COLOR_GREEN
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
            val dotX = cx + outerRadius * DOT_X[i]
            val dotY = cy + outerRadius * DOT_Y[i]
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
        innerArcPaint.color = MetricColors.COLOR_BLUE
        canvas.drawArc(innerArcRect, 240f, activeRamSweep, false, innerArcPaint)

        drawArcLabel(canvas, ramLabel, 300f, cx, cy, innerRadius)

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

        drawArcLabel(canvas, batteryLabel, arcGreenTxt, cx, cy, innerRadius)

        // 3C. Bottom-Right Orange Arc (Battery Temperature)
        val orangeSpan = endOrangeArc - startOrangeArc
        canvas.drawArc(innerArcRect, startOrangeArc, orangeSpan, false, innerTrackPaint)

        val activeTempRatio = (batteryTempC / 50f).coerceIn(0f, 1f)
        val activeOrangeSweep = orangeSpan * activeTempRatio
        val tempColor = if (batteryTempC >= 40f) MetricColors.COLOR_RED else MetricColors.COLOR_ORANGE
        innerArcPaint.color = tempColor
        canvas.drawArc(innerArcRect, startOrangeArc, activeOrangeSweep, false, innerArcPaint)

        drawArcLabel(canvas, temperatureLabel, arcOrangeTxt, cx, cy, innerRadius)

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
        private val DOT_X = FloatArray(12) { cos(Math.toRadians(it * 30.0 - 90)).toFloat() }
        private val DOT_Y = FloatArray(12) { sin(Math.toRadians(it * 30.0 - 90)).toFloat() }
        private val COLOR_TRACK_TIER_0 = Color.argb(76, 255, 179, 0)
        private val COLOR_TRACK_NORMAL = Color.argb(76, 128, 128, 128)
        private val COLOR_INNER_TRACK = Color.argb(128, 128, 128, 128)
    }
}
