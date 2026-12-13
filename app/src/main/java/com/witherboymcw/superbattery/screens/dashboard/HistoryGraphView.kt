package com.witherboymcw.superbattery.screens.dashboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.graphics.withClip
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.core.MetricColors
import com.witherboymcw.superbattery.screens.settings.SettingsHelper
import java.util.Locale
import kotlin.math.max

class HistoryGraphView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    data class Sample(var timestampMs: Long = 0L, var value: Float = 0f)

    // Primitive signatures avoid boxing every plotted Float and color on every tick.
    fun interface Transform { fun apply(value: Float): Float }
    fun interface ColorForValue { fun color(value: Float): Int }

    private val points = ArrayList<Sample>()
    private var transformedValues = FloatArray(0)
    private var sampleColors = IntArray(0)

    private var density = resources.displayMetrics.density

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = MetricColors.COLOR_GREEN
    }
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = MetricColors.COLOR_GREEN
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = 0x33888888
    }
    private val majorGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = 0x55888888
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = 0x66888888
    }
    private fun axisTextSizePx() =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics)

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = axisTextSizePx()
        color = 0xff888888.toInt()
    }
    private val plotBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.TRANSPARENT
    }

    private val renderPath = Path()
    private val fontMetrics = Paint.FontMetrics()
    private val axis = GraphAxisLabels()
    private var cachedLabelWidth = 0f
    private val timeLabels = Array(TIME_LABEL_COUNT) { "" }
    private val timeLabelWidths = FloatArray(TIME_LABEL_COUNT)
    private var waitingForSamplesText = ""
    private var waitingForSamplesTextWidth = 0f

    init {
        refreshTextMetrics()
    }

    private fun refreshTextMetrics() {
        val unit = context.getString(R.string.unit_seconds_suffix)
        for (i in timeLabels.indices) {
            timeLabels[i] = "${(i + 1) * MAJOR_TICK_SECONDS}$unit"
            timeLabelWidths[i] = textPaint.measureText(timeLabels[i])
        }
        waitingForSamplesText = context.getString(R.string.waiting_for_samples)
        waitingForSamplesTextWidth = textPaint.measureText(waitingForSamplesText)
        textPaint.getFontMetrics(fontMetrics)
        measureAxis()
    }

    private fun measureAxis() {
        var widest = 0f
        for (text in axis.labels) widest = max(widest, textPaint.measureText(text))
        cachedLabelWidth = widest
        updateAxisOffsets()
    }

    private var nowMs = SystemClock.elapsedRealtime()
    private var hasCustomColors = false

    fun setPlotBackgroundColor(color: Int) {
        if (plotBgPaint.color != color) {
            plotBgPaint.color = color
            invalidate()
        }
    }

    fun setHistory(
        samples: Collection<Sample>,
        minValue: Float,
        maxValue: Float,
        suffix: String = "",
        currentTimeMs: Long = SystemClock.elapsedRealtime(),
        decimalPlaces: Int = 0,
        locale: Locale = SettingsHelper.getAppLocale(context),
        valueTransform: Transform? = null,
        valueColor: ColorForValue? = null
    ) {
        selectGraphPoints(samples, points, currentTimeMs, width)
        if (points.size > transformedValues.size) {
            val capacity = max(points.size, transformedValues.size * 2)
            transformedValues = FloatArray(capacity)
            sampleColors = IntArray(capacity)
        }

        if (axis.update(minValue, maxValue, suffix, decimalPlaces, locale)) measureAxis()
        nowMs = currentTimeMs
        hasCustomColors = valueColor != null

        // Pre-compute transformed values and colors outside of onDraw
        val numPoints = points.size
        var idx = 0
        while (idx < numPoints) {
            val s = points[idx]
            val transformed = if (valueTransform == null) s.value else valueTransform.apply(s.value)
            transformedValues[idx] = transformed
            if (valueColor != null) {
                sampleColors[idx] = valueColor.color(transformed)
            }
            idx++
        }

        invalidate()
    }

    var onAxisOffsetsChanged: ((leftOffset: Float, rightOffset: Float, plotWidth: Float) -> Unit)? = null
    private var lastReportedLeft = -1f
    private var lastReportedRightOffset = -1f
    private var lastReportedPlotWidth = -1f

    var suppressMinYLabel: Boolean = false
    var hideYAxisLabels: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                updateAxisOffsets()
                invalidate()
            }
        }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateAxisOffsets()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        updateAxisOffsets()
    }

    private fun updateAxisOffsets() {
        val currentWidth = width
        if (currentWidth <= 0) return
        val labelWidth = if (hideYAxisLabels) 0f else cachedLabelWidth
        val left = paddingLeft + (if (hideYAxisLabels) 4f * density else labelWidth + 10f * density)
        val right = currentWidth - paddingRight - 4f
        if (right <= left) return

        val rightOffset = currentWidth - right
        val plotWidth = right - left
        if (left != lastReportedLeft || rightOffset != lastReportedRightOffset || plotWidth != lastReportedPlotWidth) {
            lastReportedPlotWidth = plotWidth
            lastReportedLeft = left
            lastReportedRightOffset = rightOffset
            onAxisOffsetsChanged?.invoke(left, rightOffset, plotWidth)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        density = resources.displayMetrics.density
        linePaint.strokeWidth = 1.5f * density
        gridPaint.strokeWidth = density
        majorGridPaint.strokeWidth = density
        tickPaint.strokeWidth = density
        textPaint.textSize = axisTextSizePx()
        refreshTextMetrics()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val labelWidth = if (hideYAxisLabels) 0f else cachedLabelWidth
        val left = paddingLeft + (if (hideYAxisLabels) 4f * density else labelWidth + 10f * density)
        val right = width - paddingRight - 4f
        val labelHeight = fontMetrics.descent - fontMetrics.ascent
        val strokeInset = linePaint.strokeWidth / 2f + 2f * density
        val top = paddingTop + labelHeight / 2f + strokeInset
        val bottom = height - paddingBottom - labelHeight * 0.75f - strokeInset - 4f * density
        if (right <= left || bottom <= top) return

        val plotWidth = right - left

        val secondsPerWindow = TIME_WINDOW_MS / 1_000L
        val windowStart = nowMs - TIME_WINDOW_MS
        val plotHeight = bottom - top

        drawGrid(canvas, left, top, right, bottom, density, secondsPerWindow, plotWidth)
        drawAxisLabels(canvas, left, top, bottom, density, secondsPerWindow, plotWidth)
        // Clip the crossing segment at the plot edge without clipping the newest dot.
        canvas.withClip(left, 0f, width.toFloat(), height.toFloat()) {
            drawLine(this, left, top, right, bottom, windowStart, plotWidth, plotHeight)
        }
    }

    private fun drawGrid(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        density: Float,
        secondsPerWindow: Long,
        plotWidth: Float
    ) {
        if (plotBgPaint.color != Color.TRANSPARENT) {
            canvas.drawRect(left, top, right, bottom, plotBgPaint)
        }

        // Y-axis grid lines
        for (i in 0..4) {
            val fraction = i / 4f
            val y = top + (bottom - top) * fraction
            canvas.drawLine(left, y, right, y, gridPaint)
        }

        // X-axis ruler ticks and grid lines
        var secondsAgo = 0L
        while (secondsAgo <= secondsPerWindow) {
            val x = right - (secondsAgo.toFloat() / secondsPerWindow) * plotWidth
            val isMajor = secondsAgo % MAJOR_TICK_SECONDS == 0L
            if (isMajor) {
                canvas.drawLine(x, top, x, bottom, majorGridPaint)
                canvas.drawLine(x, bottom, x, bottom + 7f * density, tickPaint)
            } else {
                canvas.drawLine(x, bottom, x, bottom + 3f * density, tickPaint)
            }
            secondsAgo++
        }
    }

    private fun drawAxisLabels(
        canvas: Canvas,
        left: Float,
        top: Float,
        bottom: Float,
        density: Float,
        secondsPerWindow: Long,
        plotWidth: Float
    ) {
        val labelX = left - 6f * density

        // Y-axis labels
        if (!hideYAxisLabels) {
            textPaint.textAlign = Paint.Align.RIGHT
            for (i in 1..3) {
                val fraction = i / 4f
                val y = top + (bottom - top) * fraction
                val baseline = y - (fontMetrics.ascent + fontMetrics.descent) / 2f
                canvas.drawText(axis.labels[i], labelX, baseline, textPaint)
            }
            val maxLabelBaseline = top - (fontMetrics.ascent + fontMetrics.descent) / 2f
            val minLabelBaseline = bottom - (fontMetrics.ascent + fontMetrics.descent) / 2f
            canvas.drawText(axis.labels[0], labelX, maxLabelBaseline, textPaint)
            if (!suppressMinYLabel) {
                canvas.drawText(axis.labels[4], labelX, minLabelBaseline, textPaint)
            }
            textPaint.textAlign = Paint.Align.LEFT
        }

        // X-axis time labels
        val timeLabelBaseline = height - paddingBottom - fontMetrics.descent
        for (i in timeLabels.indices) {
            val secondsAgo = (i + 1) * MAJOR_TICK_SECONDS
            val x = plotWidth * (1f - secondsAgo.toFloat() / secondsPerWindow)
            val offset = timeLabelOffset(x, plotWidth, timeLabelWidths[i])
            if (offset >= 0f) canvas.drawText(timeLabels[i], left + offset, timeLabelBaseline, textPaint)
        }
    }

    private fun drawLine(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        windowStart: Long,
        plotWidth: Float,
        plotHeight: Float
    ) {
        val startIndex = 0
        val endIndex = points.lastIndex
        val visibleCount = points.size

        if (visibleCount == 0) {
            val textX = left + (plotWidth - waitingForSamplesTextWidth) / 2f
            val textY = top + plotHeight / 2f - (fontMetrics.ascent + fontMetrics.descent) / 2f
            canvas.drawText(waitingForSamplesText, textX, textY, textPaint)
            return
        }

        val lowerBound = axis.lower
        val boundDiff = axis.upper - lowerBound

        if (visibleCount == 1) {
            val sample = points[startIndex]
            val transformedValue = transformedValues[startIndex]
            val x = left + ((sample.timestampMs - windowStart).toFloat() / TIME_WINDOW_MS) * plotWidth
            val norm = ((transformedValue - lowerBound) / boundDiff).coerceIn(0f, 1f)
            val y = bottom - norm * plotHeight
            pointPaint.color = if (hasCustomColors) sampleColors[startIndex] else linePaint.color
            canvas.drawCircle(x, y, linePaint.strokeWidth, pointPaint)
        } else {
            if (!hasCustomColors) {
                renderPath.reset()
                var i = startIndex
                while (i <= endIndex) {
                    val sample = points[i]
                    val transformedValue = transformedValues[i]
                    val x = left + ((sample.timestampMs - windowStart).toFloat() / TIME_WINDOW_MS) * plotWidth
                    val norm = ((transformedValue - lowerBound) / boundDiff).coerceIn(0f, 1f)
                    val y = bottom - norm * plotHeight
                    if (i == startIndex) {
                        renderPath.moveTo(x, y)
                    } else {
                        renderPath.lineTo(x, y)
                    }
                    i++
                }
                canvas.drawPath(renderPath, linePaint)
            } else {
                var i = startIndex + 1
                while (i <= endIndex) {
                    val prevS = points[i - 1]
                    val currS = points[i]
                    val prevTransformed = transformedValues[i - 1]
                    val currTransformed = transformedValues[i]
                    val prevX = left + ((prevS.timestampMs - windowStart).toFloat() / TIME_WINDOW_MS) * plotWidth
                    val prevY = bottom - (((prevTransformed - lowerBound) / boundDiff).coerceIn(0f, 1f)) * plotHeight
                    val currX = left + ((currS.timestampMs - windowStart).toFloat() / TIME_WINDOW_MS) * plotWidth
                    val currY = bottom - (((currTransformed - lowerBound) / boundDiff).coerceIn(0f, 1f)) * plotHeight

                    linePaint.color = sampleColors[i]
                    canvas.drawLine(prevX, prevY, currX, currY, linePaint)
                    i++
                }
            }

            // Single dot on newest sample
            val lastSample = points[endIndex]
            val lastTransformed = transformedValues[endIndex]
            val lastX = left + ((lastSample.timestampMs - windowStart).toFloat() / TIME_WINDOW_MS) * plotWidth
            val lastY = bottom - (((lastTransformed - lowerBound) / boundDiff).coerceIn(0f, 1f)) * plotHeight
            pointPaint.color = if (hasCustomColors) sampleColors[endIndex] else linePaint.color
            canvas.drawCircle(lastX, lastY, linePaint.strokeWidth * 1.5f, pointPaint)
        }
    }

    companion object {
        private const val TIME_WINDOW_MS = MetricHistoryManager.VISIBLE_WINDOW_MS
        private const val MAJOR_TICK_SECONDS = 20
        private const val TIME_LABEL_COUNT = (TIME_WINDOW_MS / 1_000 / MAJOR_TICK_SECONDS).toInt()
    }
}

// A label wider than the plot cannot be clamped into a valid range. Omit it.
internal fun timeLabelOffset(center: Float, plotWidth: Float, labelWidth: Float): Float =
    if (labelWidth > plotWidth) -1f else (center - labelWidth / 2f).coerceIn(0f, plotWidth - labelWidth)

internal class GraphAxisLabels {
    val labels = Array(5) { "" }
    var lower = 0f
        private set
    var upper = 100f
        private set
    private var suffix = ""
    private var decimals = 0
    private var locale: Locale? = null

    fun update(min: Float, max: Float, unit: String, precision: Int, language: Locale): Boolean {
        val top = maxOf(min + 1f, max)
        if (lower == min && upper == top && suffix == unit && decimals == precision && locale == language) return false
        lower = min
        upper = top
        suffix = unit
        decimals = precision
        locale = language
        val format = "%.${precision.coerceAtLeast(0)}f"
        for (i in labels.indices) {
            val value = if (i == labels.lastIndex) lower else upper - (upper - lower) * (i / 4f)
            labels[i] = String.format(language, format, value) + unit
        }
        return true
    }
}

// Compact only the drawing buffer. Keep both ends and the extrema of each dense
// pixel column in chronological order, leaving the full history available on resize.
internal fun selectGraphPoints(
    samples: Collection<HistoryGraphView.Sample>,
    output: MutableList<HistoryGraphView.Sample>,
    nowMs: Long,
    width: Int
) {
    output.clear()
    val ordered = if (samples is List<HistoryGraphView.Sample>) samples else samples.toList()
    val window = MetricHistoryManager.VISIBLE_WINDOW_MS
    val start = nowMs - window
    var first = 0
    while (first < ordered.size && ordered[first].timestampMs < start) first++
    if (first == ordered.size || ordered[first].timestampMs > nowMs) return

    // Keep the nearest offscreen point separate from the first visible pixel column.
    if (first > 0 && ordered[first].timestampMs > start) output.add(ordered[first - 1])
    if (width <= 0 || ordered.size - first <= width) {
        while (first < ordered.size && ordered[first].timestampMs <= nowMs) {
            output.add(ordered[first++])
        }
        return
    }
    while (first < ordered.size && ordered[first].timestampMs <= nowMs) {
        val column = (ordered[first].timestampMs - start) * width / window
        var low = first
        var high = first
        var next = first + 1
        while (next < ordered.size) {
            val point = ordered[next]
            if (point.timestampMs > nowMs || (point.timestampMs - start) * width / window != column) break
            if (point.value < ordered[low].value) low = next
            if (point.value > ordered[high].value) high = next
            next++
        }
        output.add(ordered[first])
        val earlier = minOf(low, high)
        val later = maxOf(low, high)
        if (earlier > first && earlier < next - 1) output.add(ordered[earlier])
        if (later > earlier && later < next - 1) output.add(ordered[later])
        if (next - 1 > first) output.add(ordered[next - 1])
        first = next
    }
}
