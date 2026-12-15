package com.witherboymcw.superbattery.awareness

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.util.AttributeSet
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.doOnNextLayout
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.core.dp
import com.witherboymcw.superbattery.core.getDisplayRotationCompat
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.ui.SwipeBackFrameLayout
import java.util.WeakHashMap
import kotlin.math.abs

typealias CutoutInfo = NotchGeometry.CutoutInfo

/**
 * Unified notch interaction and avoidance facade for Super Battery.
 * Delegates geometry calculation to [NotchGeometry] and interactive overlay to [com.witherboymcw.superbattery.settings.NotchOverlayEditor].
 */
object NotchAwareness {

    const val KEY_NOTCH_CUSTOM_MODE = NotchGeometry.KEY_NOTCH_CUSTOM_MODE
    const val KEY_NOTCH_IS_CENTER = NotchGeometry.KEY_NOTCH_IS_CENTER
    const val KEY_NOTCH_RADIUS = NotchGeometry.KEY_NOTCH_RADIUS
    const val KEY_NOTCH_PILL_WIDTH = NotchGeometry.KEY_NOTCH_PILL_WIDTH

    const val MODE_SYSTEM = NotchGeometry.MODE_SYSTEM
    const val MODE_FORCE = NotchGeometry.MODE_FORCE
    const val MODE_IGNORE = NotchGeometry.MODE_IGNORE

    const val DEFAULT_NOTCH_RADIUS = NotchGeometry.DEFAULT_NOTCH_RADIUS
    const val MIN_NOTCH_RADIUS = NotchGeometry.MIN_NOTCH_RADIUS
    const val MAX_NOTCH_RADIUS = NotchGeometry.MAX_NOTCH_RADIUS

    const val DEFAULT_NOTCH_PILL_WIDTH = NotchGeometry.DEFAULT_NOTCH_PILL_WIDTH
    const val MIN_NOTCH_PILL_WIDTH = NotchGeometry.MIN_NOTCH_PILL_WIDTH
    const val MAX_NOTCH_PILL_WIDTH = NotchGeometry.MAX_NOTCH_PILL_WIDTH

    private val notchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.BLACK
    }
    private val sharedTempRect = RectF()

    fun getNotchRect(context: Context, hostView: View, tempRect: RectF = RectF()): RectF? {
        return NotchGeometry.getNotchRect(context, hostView, tempRect)
    }

    fun getCutoutInfo(context: Context, rootViewGroup: View): CutoutInfo {
        return NotchGeometry.getCutoutInfo(context, rootViewGroup, (context as? MainActivity)?.notchOverlayEditor?.liveCutoutOverride)
    }

    fun updateAllHeaders(activity: MainActivity) {
        if (activity.isFinishing || activity.isDestroyed) return
        updateHomeHeaderLayout(activity)
        updateSettingsHeaderLayout(activity)
        updateHotspotHeaderLayout(activity)
    }

    fun updateHomeHeaderLayout(activity: MainActivity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val root: View = activity.findViewById(R.id.main) ?: return
        val homeHeader = activity.findViewById<ViewGroup>(R.id.home_header_container) ?: return
        val leftControls: View = activity.findViewById(R.id.left_controls_container) ?: return
        val btnSettings: View = activity.findViewById(R.id.settings_button) ?: return
        val dashboardTitle = activity.findViewById<TextView>(R.id.dashboard_title) ?: return

        if (!dashboardTitle.isShown) return
        if ((homeHeader.width <= 0 || dashboardTitle.width <= 0)) {
            dashboardTitle.doOnNextLayout { if (it.width > 0) updateHomeHeaderLayout(activity) }
            return
        }

        val cutoutInfo = getCutoutInfo(activity, root)

        val shift = NotchGeometry.computeHeaderShift(
            headerType = NotchGeometry.HeaderType.HOME,
            totalWidth = homeHeader.width.toFloat(),
            cutoutInfo = cutoutInfo,
            leftControlsWidth = leftControls.width.toFloat(),
            settingsButtonWidth = btnSettings.width.toFloat(),
            gap = activity.dp(4f),
            titleWidth = dashboardTitle.width.toFloat(),
            defaultLeftControlsX = leftControls.left.toFloat(),
            defaultSettingsX = btnSettings.left.toFloat(),
            defaultTitleCenterX = dashboardTitle.left + dashboardTitle.width / 2f,
            margin = activity.dp(16f),
            clearance = activity.dp(12f),
        )

        leftControls.translationX = shift.leftControlsTranslationX
        btnSettings.translationX = shift.rightControlsTranslationX
        dashboardTitle.translationX = shift.titleTranslationX
    }

    fun updateSettingsHeaderLayout(activity: MainActivity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val root: View = activity.findViewById(R.id.main) ?: return
        val cardBack: View = activity.findViewById(R.id.card_settings_back)
            ?: activity.findViewById(R.id.settings_back_button) ?: return
        val tvSettingsTitle = activity.findViewById<TextView>(R.id.tv_settings_title) ?: return

        if (!tvSettingsTitle.isShown) return
        val parentView = cardBack.parent as? View ?: root
        if (parentView.width <= 0 || tvSettingsTitle.width <= 0) {
            tvSettingsTitle.doOnNextLayout { if (it.width > 0) updateSettingsHeaderLayout(activity) }
            return
        }

        val cutoutInfo = getCutoutInfo(activity, root)

        val shift = NotchGeometry.computeHeaderShift(
            headerType = NotchGeometry.HeaderType.SETTINGS,
            totalWidth = parentView.width.toFloat(),
            cutoutInfo = cutoutInfo,
            leftControlsWidth = cardBack.width.toFloat(),
            titleWidth = tvSettingsTitle.width.toFloat(),
            defaultBackLeft = cardBack.left.toFloat(),
            defaultTitleCenterX = tvSettingsTitle.left + tvSettingsTitle.width / 2f,
            margin = activity.dp(16f),
            clearance = activity.dp(12f),
        )

        cardBack.translationX = shift.leftControlsTranslationX
        tvSettingsTitle.translationX = shift.titleTranslationX
    }

    fun updateHotspotHeaderLayout(activity: MainActivity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val root: View = activity.findViewById(R.id.main) ?: return
        val cardBack: View = activity.findViewById(R.id.card_hotspot_back)
            ?: activity.findViewById(R.id.hotspot_back_button) ?: return
        val tvHotspotTitle = activity.findViewById<TextView>(R.id.tv_hotspot_title) ?: return

        if (!tvHotspotTitle.isShown) return
        val parentView = cardBack.parent as? View ?: root
        if (parentView.width <= 0 || tvHotspotTitle.width <= 0) {
            tvHotspotTitle.doOnNextLayout { if (it.width > 0) updateHotspotHeaderLayout(activity) }
            return
        }

        val cutoutInfo = getCutoutInfo(activity, root)

        val shift = NotchGeometry.computeHeaderShift(
            headerType = NotchGeometry.HeaderType.HOTSPOT,
            totalWidth = parentView.width.toFloat(),
            cutoutInfo = cutoutInfo,
            leftControlsWidth = cardBack.width.toFloat(),
            titleWidth = tvHotspotTitle.width.toFloat(),
            defaultBackLeft = cardBack.left.toFloat(),
            defaultTitleCenterX = tvHotspotTitle.left + tvHotspotTitle.width / 2f,
            margin = activity.dp(16f),
            clearance = activity.dp(12f),
        )

        cardBack.translationX = shift.rightControlsTranslationX
        tvHotspotTitle.translationX = shift.titleTranslationX
    }

    fun drawNotchOverlay(canvas: Canvas, hostView: View) {
        val context = hostView.context
        val rect = getNotchRect(context, hostView, sharedTempRect) ?: return

        if (AppPreferences.getNotchCustomMode(context, MODE_SYSTEM) == MODE_FORCE) {
            val cornerRadius = minOf(rect.width(), rect.height()) / 2f
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, notchPaint)
        }
    }
}

/**
 * Pure geometry engine and status calculations for display cutouts, simulated notch bounds,
 * and header layout avoidance shifts.
 */
object NotchGeometry {

    const val KEY_NOTCH_CUSTOM_MODE = AppPreferences.KEY_NOTCH_CUSTOM_MODE
    const val KEY_NOTCH_IS_CENTER = AppPreferences.KEY_NOTCH_IS_CENTER
    const val KEY_NOTCH_X = AppPreferences.KEY_NOTCH_X
    const val KEY_NOTCH_Y = AppPreferences.KEY_NOTCH_Y
    const val KEY_NOTCH_RADIUS = AppPreferences.KEY_NOTCH_RADIUS
    const val KEY_NOTCH_PILL_WIDTH = AppPreferences.KEY_NOTCH_PILL_WIDTH

    const val MODE_SYSTEM = 0
    const val MODE_FORCE = 1
    const val MODE_IGNORE = 2

    const val DEFAULT_NOTCH_RADIUS = 24f
    const val MIN_NOTCH_RADIUS = 8f
    const val MAX_NOTCH_RADIUS = 80f

    const val DEFAULT_NOTCH_PILL_WIDTH = 0f
    const val MIN_NOTCH_PILL_WIDTH = 0f
    const val MAX_NOTCH_PILL_WIDTH = 160f

    enum class CutoutPosition {
        NONE,
        CENTER,
        TOP_LEFT,
        TOP_RIGHT
    }

    data class CutoutInfo(
        val position: CutoutPosition,
        val rectLeft: Float = 0f,
        val rectRight: Float = 0f,
    )

    enum class HeaderType {
        HOME,
        SETTINGS,
        HOTSPOT
    }

    data class HeaderShiftResult(
        val leftControlsTranslationX: Float = 0f,
        val rightControlsTranslationX: Float = 0f,
        val titleTranslationX: Float = 0f,
    )

    data class HeaderMetrics(
        val headerType: HeaderType,
        val totalWidth: Float,
        val cutoutInfo: CutoutInfo,
        val leftControlsWidth: Float = 0f,
        val settingsButtonWidth: Float = 0f,
        val gap: Float = 0f,
        val titleWidth: Float = 0f,
        val defaultLeftControlsX: Float = 0f,
        val defaultSettingsX: Float = 0f,
        val defaultTitleCenterX: Float = 0f,
        val defaultBackLeft: Float = 0f,
        val margin: Float = 16f,
        val clearance: Float = 12f,
    )

    fun getNotchRect(context: Context, hostView: View, tempRect: RectF = RectF()): RectF? {
        val notchMode = AppPreferences.getNotchCustomMode(context, MODE_SYSTEM)
        if (notchMode == MODE_IGNORE) return null

        if (notchMode == MODE_FORCE) {
            val isCenter = AppPreferences.isNotchCenter(context)
            val cachedX = AppPreferences.getNotchX(context)
            val cachedY = AppPreferences.getNotchY(context)

            val displayMetrics = context.resources.displayMetrics
            val radiusDp = AppPreferences.getNotchRadius(context, DEFAULT_NOTCH_RADIUS)
            val pillWidthDp = AppPreferences.getNotchPillWidth(context, DEFAULT_NOTCH_PILL_WIDTH)

            val radiusPx = hostView.dp(radiusDp)
            val pillWidthPx = hostView.dp(pillWidthDp)

            val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val rotation = hostView.getDisplayRotationCompat()

            val hostWidth = hostView.width.toFloat().takeIf { it > 0f } ?: displayMetrics.widthPixels.toFloat()
            val hostHeight = hostView.height.toFloat().takeIf { it > 0f } ?: displayMetrics.heightPixels.toFloat()

            if (isLandscape || (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270)) {
                val cY = if (isCenter || cachedY < 0f) hostHeight / 2f else cachedY
                val isRight = rotation == Surface.ROTATION_270
                val cX = if (isRight) {
                    if (cachedX >= 0f && cachedX > hostWidth / 2f) cachedX else hostWidth - radiusPx
                } else {
                    if (cachedX in 0f..<(hostWidth / 2f)) cachedX else radiusPx
                }

                val halfH = radiusPx + pillWidthPx / 2f
                tempRect.set(cX - radiusPx, cY - halfH, cX + radiusPx, cY + halfH)
            } else {
                val cX = if (isCenter || cachedX < 0f) hostWidth / 2f else cachedX
                val cY = if (cachedY < 0f) radiusPx else cachedY

                val halfWidth = radiusPx + pillWidthPx / 2f

                tempRect.set(cX - halfWidth, cY - radiusPx, cX + halfWidth, cY + radiusPx)
            }
            return tempRect
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val rect = hostView.rootWindowInsets?.displayCutout?.boundingRects?.firstOrNull() ?: return null
        tempRect.set(rect)
        return tempRect
    }

    fun getCutoutInfo(context: Context, rootViewGroup: View, liveCutoutOverride: CutoutInfo? = null): CutoutInfo {
        val rotation = rootViewGroup.getDisplayRotationCompat()

        if ((context.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) || (rotation == Surface.ROTATION_180)) {
            return CutoutInfo(CutoutPosition.NONE)
        }

        liveCutoutOverride?.let { return it }

        val notchMode = AppPreferences.getNotchCustomMode(context, MODE_SYSTEM)

        if (notchMode == MODE_IGNORE) {
            return CutoutInfo(CutoutPosition.NONE)
        }

        val screenWidth = rootViewGroup.width.toFloat().takeIf { it > 0f }
            ?: context.resources.displayMetrics.widthPixels.toFloat()

        if (notchMode == MODE_FORCE) {
            val isCentered = AppPreferences.isNotchCenter(context)
            val nX = AppPreferences.getNotchX(context)
            val radiusDp = AppPreferences.getNotchRadius(context, DEFAULT_NOTCH_RADIUS)
            val pillWidthDp = AppPreferences.getNotchPillWidth(context, DEFAULT_NOTCH_PILL_WIDTH)

            val radiusPx = context.dp(radiusDp)
            val pillWidthPx = context.dp(pillWidthDp)
            val halfWidth = radiusPx + pillWidthPx / 2f

            val cX = if (isCentered || nX < 0f) screenWidth / 2f else nX
            val leftBound = cX - halfWidth
            val rightBound = cX + halfWidth

            val pos = when {
                isCentered -> CutoutPosition.CENTER
                cX < screenWidth * 0.35f -> CutoutPosition.TOP_LEFT
                cX > screenWidth * 0.65f -> CutoutPosition.TOP_RIGHT
                else -> CutoutPosition.CENTER
            }
            return CutoutInfo(pos, leftBound, rightBound)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val insets = rootViewGroup.rootWindowInsets
            val cutout = insets?.displayCutout
            val rects = cutout?.boundingRects
            if (!rects.isNullOrEmpty()) {
                val topCutout = rects.firstOrNull { it.top <= 200 } ?: rects.first()
                if (topCutout.width() > 0 && topCutout.bottom > 0) {
                    val cX = topCutout.centerX().toFloat()
                    val pos = when {
                        cX < screenWidth * 0.35f -> CutoutPosition.TOP_LEFT
                        cX > screenWidth * 0.65f -> CutoutPosition.TOP_RIGHT
                        else -> CutoutPosition.CENTER
                    }
                    return CutoutInfo(pos, topCutout.left.toFloat(), topCutout.right.toFloat())
                }
            }
        }

        return CutoutInfo(CutoutPosition.NONE)
    }

    fun computeHeaderShift(
        headerType: HeaderType,
        totalWidth: Float,
        cutoutInfo: CutoutInfo,
        leftControlsWidth: Float = 0f,
        settingsButtonWidth: Float = 0f,
        gap: Float = 0f,
        titleWidth: Float = 0f,
        defaultLeftControlsX: Float = 0f,
        defaultSettingsX: Float = 0f,
        defaultTitleCenterX: Float = 0f,
        defaultBackLeft: Float = 0f,
        margin: Float = 16f,
        clearance: Float = 12f,
    ): HeaderShiftResult {
        return computeHeaderShift(HeaderMetrics(
            headerType, totalWidth, cutoutInfo, leftControlsWidth, settingsButtonWidth, gap,
            titleWidth, defaultLeftControlsX, defaultSettingsX, defaultTitleCenterX, defaultBackLeft, margin, clearance,
        ),)
    }

    fun computeHeaderShift(metrics: HeaderMetrics): HeaderShiftResult {
        return when (metrics.headerType) {
            HeaderType.HOME -> computeHomeHeaderShift(metrics)
            HeaderType.SETTINGS -> computeSettingsHeaderShift(metrics)
            HeaderType.HOTSPOT -> computeHotspotHeaderShift(metrics)
        }
    }

    private fun centerTitle(leftBound: Float, rightBound: Float, titleWidth: Float): Float {
        return if ((leftBound + titleWidth) <= rightBound) {
            (leftBound + rightBound) / 2f
        } else {
            leftBound + titleWidth / 2f
        }
    }

    private fun computeHomeHeaderShift(m: HeaderMetrics): HeaderShiftResult {
        val w = m.totalWidth
        val cutoutLeft = m.cutoutInfo.rectLeft
        val cutoutRight = m.cutoutInfo.rectRight
        val groupWidth = m.leftControlsWidth + m.gap + m.settingsButtonWidth

        return when (m.cutoutInfo.position) {
            CutoutPosition.NONE -> {
                val groupTargetLeft = m.margin
                val leftControlsTransX = groupTargetLeft - m.defaultLeftControlsX
                val settingsTransX = (groupTargetLeft + m.leftControlsWidth + m.gap) - m.defaultSettingsX

                val controlsRight = groupTargetLeft + groupWidth
                val leftBoundary = controlsRight + m.clearance
                val rightBoundary = w - m.margin

                val targetTitleCenterX = centerTitle(leftBoundary, rightBoundary, m.titleWidth)
                HeaderShiftResult(
                    leftControlsTranslationX = leftControlsTransX,
                    rightControlsTranslationX = settingsTransX,
                    titleTranslationX = targetTitleCenterX - m.defaultTitleCenterX,
                )
            }
            CutoutPosition.CENTER -> {
                val maxGroupLeft = (cutoutLeft - groupWidth).coerceAtLeast(m.margin)
                val groupTargetLeft = ((cutoutLeft - m.clearance) - groupWidth).coerceIn(m.margin, maxGroupLeft)
                val leftControlsTransX = groupTargetLeft - m.defaultLeftControlsX
                val settingsTransX = (groupTargetLeft + m.leftControlsWidth + m.gap) - m.defaultSettingsX

                val targetTitleCenterX = w * 0.75f
                HeaderShiftResult(
                    leftControlsTranslationX = leftControlsTransX,
                    rightControlsTranslationX = settingsTransX,
                    titleTranslationX = targetTitleCenterX - m.defaultTitleCenterX,
                )
            }
            CutoutPosition.TOP_LEFT -> {
                val leftBoundary = (cutoutRight + m.margin).coerceAtLeast(0f)
                val rightBoundary = (w / 2f) - m.clearance
                val targetTitleCenterX = centerTitle(leftBoundary, rightBoundary, m.titleWidth)

                val groupTargetLeft = (w / 2f) + (((w / 2f) - groupWidth) / 2f)
                val minGroupLeft = (w / 2f) + m.gap
                val maxGroupLeft = (w - m.margin - groupWidth).coerceAtLeast(minGroupLeft)
                val clampedGroupLeft = groupTargetLeft.coerceIn(minGroupLeft, maxGroupLeft)

                val leftControlsTransX = clampedGroupLeft - m.defaultLeftControlsX
                val settingsTransX = (clampedGroupLeft + m.leftControlsWidth + m.gap) - m.defaultSettingsX

                HeaderShiftResult(
                    leftControlsTranslationX = leftControlsTransX,
                    rightControlsTranslationX = settingsTransX,
                    titleTranslationX = targetTitleCenterX - m.defaultTitleCenterX,
                )
            }
            CutoutPosition.TOP_RIGHT -> {
                val leftControlsTransX = m.margin - m.defaultLeftControlsX
                val settingsTransX = (m.margin + m.leftControlsWidth + m.gap) - m.defaultSettingsX

                val controlsRight = m.margin + groupWidth
                val leftBoundary = controlsRight + m.clearance
                val rightBoundary = (cutoutLeft - m.clearance).coerceAtMost(w)

                val targetTitleCenterX = centerTitle(leftBoundary, rightBoundary, m.titleWidth)
                HeaderShiftResult(
                    leftControlsTranslationX = leftControlsTransX,
                    rightControlsTranslationX = settingsTransX,
                    titleTranslationX = targetTitleCenterX - m.defaultTitleCenterX,
                )
            }
        }
    }

    private fun computeSettingsHeaderShift(m: HeaderMetrics): HeaderShiftResult {
        return when (m.cutoutInfo.position) {
            CutoutPosition.NONE, CutoutPosition.TOP_RIGHT -> {
                HeaderShiftResult(0f, 0f, 0f)
            }
            CutoutPosition.CENTER -> {
                val targetTitleCenterX = m.totalWidth * 0.75f
                HeaderShiftResult(
                    leftControlsTranslationX = 0f,
                    titleTranslationX = targetTitleCenterX - m.defaultTitleCenterX,
                )
            }
            CutoutPosition.TOP_LEFT -> {
                val targetBackLeft = (m.cutoutInfo.rectRight + m.margin).coerceAtLeast(m.margin)
                val backTransX = targetBackLeft - m.defaultBackLeft

                val shiftedBackRight = targetBackLeft + m.leftControlsWidth
                val leftBoundary = shiftedBackRight + m.clearance
                val rightBoundary = m.totalWidth - m.margin
                val targetTitleCenterX = centerTitle(leftBoundary, rightBoundary, m.titleWidth)
                HeaderShiftResult(
                    leftControlsTranslationX = backTransX,
                    titleTranslationX = targetTitleCenterX - m.defaultTitleCenterX,
                )
            }
        }
    }

    private fun computeHotspotHeaderShift(m: HeaderMetrics): HeaderShiftResult {
        return when (m.cutoutInfo.position) {
            CutoutPosition.NONE, CutoutPosition.TOP_LEFT -> {
                HeaderShiftResult(0f, 0f, 0f)
            }
            CutoutPosition.CENTER -> {
                val targetTitleCenterX = m.totalWidth * 0.25f
                HeaderShiftResult(
                    rightControlsTranslationX = 0f,
                    titleTranslationX = targetTitleCenterX - m.defaultTitleCenterX,
                )
            }
            CutoutPosition.TOP_RIGHT -> {
                val targetBackRight = (m.cutoutInfo.rectLeft - m.margin).coerceAtMost(m.totalWidth - m.margin)
                val targetBackLeft = targetBackRight - m.leftControlsWidth
                val backTransX = targetBackLeft - m.defaultBackLeft

                val leftBoundary = m.margin
                val rightBoundary = targetBackLeft - m.clearance
                val targetTitleCenterX = centerTitle(leftBoundary, rightBoundary, m.titleWidth)
                HeaderShiftResult(
                    rightControlsTranslationX = backTransX,
                    titleTranslationX = targetTitleCenterX - m.defaultTitleCenterX,
                )
            }
        }
    }
}

/**
 * Custom container layout that coordinates with [NotchAwareness] to shift scrollable content
 * around notch obstructions in landscape orientation, and draw radial cutout masks.
 */
class NotchAwareFrameLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : SwipeBackFrameLayout(context, attrs, defStyleAttr) {

    private val prefs = AppPreferences.getPreferences(context)

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == NotchGeometry.KEY_NOTCH_CUSTOM_MODE ||
            key == NotchGeometry.KEY_NOTCH_IS_CENTER ||
            key == NotchGeometry.KEY_NOTCH_X ||
            key == NotchGeometry.KEY_NOTCH_Y ||
            key == NotchGeometry.KEY_NOTCH_RADIUS ||
            key == NotchGeometry.KEY_NOTCH_PILL_WIDTH) {
            invalidate()
            requestLayout()
        }
    }

    private val scrollChangeListener = ViewTreeObserver.OnScrollChangedListener {
        updateChildOffsets()
    }

    private val attachedRecyclerViews = WeakHashMap<RecyclerView, RecyclerView.OnScrollListener>()

    private val tempNotchRect = RectF()
    private val tempRootLoc = IntArray(2)
    private val tempCardLoc = IntArray(2)

    init {
        clipChildren = false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        clipChildren = false
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        viewTreeObserver.addOnScrollChangedListener(scrollChangeListener)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        if (viewTreeObserver.isAlive) {
            viewTreeObserver.removeOnScrollChangedListener(scrollChangeListener)
        }
        attachedRecyclerViews.clear()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        updateChildOffsets()
    }

    fun updateChildOffsets() {
        val rotation = getDisplayRotationCompat()

        if (rotation == Surface.ROTATION_0 || rotation == Surface.ROTATION_180) {
            resetAllChildTranslations(this)
            return
        }

        val rect = NotchGeometry.getNotchRect(context, this, tempNotchRect)
        if (rect == null || height <= 0 || width <= 0) {
            resetAllChildTranslations(this)
            return
        }

        val isRight = rotation == Surface.ROTATION_270 || rect.centerX() > width / 2f
        if (isRight) {
            resetAllChildTranslations(this)
            return
        }

        val clearanceDp = dp(12f)
        val maxEdgeDistPx = dp(48f)
        val distLeft = rect.left
        if (distLeft > maxEdgeDistPx) {
            resetAllChildTranslations(this)
            return
        }

        val peakX = rect.right + clearanceDp
        val peakY = rect.centerY()
        val totalHeight = height.toFloat()

        getLocationOnScreen(tempRootLoc)

        val reductionPx = dp(56f).toInt()
        applyDetourToScrollChildren(this, peakX, peakY, totalHeight, tempRootLoc[1], reductionPx)
    }

    private val rvLayoutChangeListener = OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        updateChildOffsets()
    }

    private fun ensureRecyclerViewScrollListener(rv: RecyclerView) {
        if (!attachedRecyclerViews.containsKey(rv)) {
            val listener = object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    updateChildOffsets()
                }
            }
            rv.addOnScrollListener(listener)
            rv.addOnLayoutChangeListener(rvLayoutChangeListener)
            attachedRecyclerViews[rv] = listener
        }
    }

    private fun applyDetourToScrollChildren(
        viewGroup: ViewGroup,
        peakX: Float,
        peakY: Float,
        totalHeight: Float,
        rootScreenY: Int,
        reductionPx: Int,
    ) {
        val halfInfluenceHeight = totalHeight / 2f
        viewGroup.clipChildren = false
        for (i in 0 until viewGroup.childCount) {
            val child = viewGroup.getChildAt(i)
            when {
                child.id == R.id.settings_scroll_left && (child is ScrollView || child is NestedScrollView) -> {
                    child.clipChildren = false
                    child.elevation = dp(10f)
                    val scrollContent = child.getChildAt(0) as? ViewGroup ?: continue
                    scrollContent.clipChildren = false
                    for (j in 0 until scrollContent.childCount) {
                        val card = scrollContent.getChildAt(j)
                        val lp = card.layoutParams as? MarginLayoutParams
                        lp?.takeIf { it.rightMargin != reductionPx }?.let { params ->
                            params.rightMargin = reductionPx
                            card.layoutParams = params
                        }

                        card.getLocationOnScreen(tempCardLoc)
                        val cardCenterY = (tempCardLoc[1] - rootScreenY) + card.height / 2f

                        val t = (1f - abs(cardCenterY - peakY) / halfInfluenceHeight).coerceIn(0f, 1f)
                        val smoothT = t * t * (3f - 2f * t)
                        card.translationX = peakX * smoothT
                    }
                }
                child.id == R.id.hotspot_recycler_view && child is RecyclerView -> {
                    child.clipChildren = false
                    child.elevation = dp(10f)
                    ensureRecyclerViewScrollListener(child)
                    for (j in 0 until child.childCount) {
                        val card = child.getChildAt(j)
                        if (card.id == R.id.tv_hotspot_title) continue
                        val hotspotTitle: View? = card.findViewById(R.id.tv_hotspot_title)
                        if (hotspotTitle != null) continue
                        val lp = card.layoutParams as? MarginLayoutParams
                        lp?.takeIf { it.rightMargin != reductionPx }?.let { params ->
                            params.rightMargin = reductionPx
                            card.layoutParams = params
                        }

                        card.getLocationOnScreen(tempCardLoc)
                        val cardCenterY = (tempCardLoc[1] - rootScreenY) + card.height / 2f

                        val t = (1f - abs(cardCenterY - peakY) / halfInfluenceHeight).coerceIn(0f, 1f)
                        val smoothT = t * t * (3f - 2f * t)
                        card.translationX = peakX * smoothT
                    }
                }
                child is ViewGroup -> {
                    child.clipChildren = false
                    applyDetourToScrollChildren(child, peakX, peakY, totalHeight, rootScreenY, reductionPx)
                }
            }
        }
    }

    private fun resetAllChildTranslations(viewGroup: ViewGroup) {
        for (i in 0 until viewGroup.childCount) {
            when (val child = viewGroup.getChildAt(i)) {
                is ScrollView, is NestedScrollView -> {
                    val scrollContent = child.getChildAt(0) as? ViewGroup ?: continue
                    for (j in 0 until scrollContent.childCount) {
                        val card = scrollContent.getChildAt(j)
                        if (card.id == R.id.tv_settings_title || card.id == R.id.tv_hotspot_title) continue
                        card.translationX = 0f
                        val lp = card.layoutParams as? MarginLayoutParams
                        lp?.takeIf { it.rightMargin != 0 }?.let { params ->
                            params.rightMargin = 0
                            card.layoutParams = params
                        }
                    }
                }
                is RecyclerView -> {
                    for (j in 0 until child.childCount) {
                        val card = child.getChildAt(j)
                        if (card.id == R.id.tv_settings_title || card.id == R.id.tv_hotspot_title) continue
                        val hotspotTitle: View? = card.findViewById(R.id.tv_hotspot_title)
                        if (hotspotTitle != null) continue
                        card.translationX = 0f
                        val lp = card.layoutParams as? MarginLayoutParams
                        if (lp != null && lp.rightMargin != 0) {
                            lp.rightMargin = 0
                            card.layoutParams = lp
                        }
                    }
                }
                is ViewGroup -> {
                    resetAllChildTranslations(child)
                }
            }
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        updateChildOffsets()
        super.dispatchDraw(canvas)
        NotchAwareness.drawNotchOverlay(canvas, this)
    }
}
