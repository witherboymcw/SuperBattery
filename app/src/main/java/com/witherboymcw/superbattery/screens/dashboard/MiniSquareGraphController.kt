package com.witherboymcw.superbattery.screens.dashboard

import android.app.Activity
import android.graphics.Color
import android.view.View
import androidx.core.view.isVisible
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.ui.MetricGraphBinder
import com.witherboymcw.superbattery.ui.OledThemeAllInOne

class MiniSquareGraphController(
    private val activity: Activity,
    private val dashboardViews: DashboardViews,
) {
    private var selectedMiniSquareGraph = 0

    fun bindGraphHeaderOffsets(isMiniSquare: Boolean) {
        if (isMiniSquare) return

        MetricGraphBinder.bindHeaderOffsets(
            dashboardViews.voltageGraph,
            dashboardViews.headerVoltageGraph,
            dashboardViews.tvVoltagePower,
        )
        MetricGraphBinder.bindHeaderOffsets(
            dashboardViews.ramGraph,
            dashboardViews.headerRamGraph,
            dashboardViews.tvRamCurrent,
        )
        MetricGraphBinder.bindHeaderOffsets(
            dashboardViews.tempGraph,
            dashboardViews.headerTemperatureGraph,
            dashboardViews.tvTemperatureStatus,
        )
    }

    fun setupMiniSquareGraphSwitching() {
        if (dashboardViews.cardVoltageSummary == null) return

        val cards = listOf(
            dashboardViews.cardVoltageSummary,
            dashboardViews.cardRamSummary,
            dashboardViews.cardTempSummary,
        )
        cards.forEachIndexed { index, card ->
            card?.setOnClickListener {
                selectedMiniSquareGraph = index
                updateMiniSquareGraphVisibility()
            }
        }
        updateMiniSquareGraphVisibility()
    }

    fun updateMiniSquareGraphVisibility() {
        if (dashboardViews.cardVoltageSummary == null) return

        val primaryColor = MaterialColors.getColor(
            activity,
            androidx.appcompat.R.attr.colorPrimary,
            Color.BLUE,
        )
        val outlineColor = MaterialColors.getColor(
            activity,
            com.google.android.material.R.attr.colorOutline,
            Color.GRAY,
        )
        val isOled = OledThemeAllInOne.isOledThemeActive(activity)
        val defaultStrokeWidth =
            if (isOled) (1 * activity.resources.displayMetrics.density).toInt() else 0
        val activeStrokeWidth = (2 * activity.resources.displayMetrics.density).toInt()

        val configs = listOf(
            Triple(dashboardViews.voltageGraph, dashboardViews.cardVoltageSummary, 0),
            Triple(dashboardViews.ramGraph, dashboardViews.cardRamSummary, 1),
            Triple(dashboardViews.tempGraph, dashboardViews.cardTempSummary, 2),
        )
        configs.forEach { (graph, card, index) ->
            graph?.isVisible = selectedMiniSquareGraph == index
            val color = if (selectedMiniSquareGraph == index) primaryColor else outlineColor
            val stroke = if (selectedMiniSquareGraph == index) activeStrokeWidth else defaultStrokeWidth
            if (card != null) {
                setSummaryCardHighlight(card, color, stroke)
            }
        }
    }

    private fun setSummaryCardHighlight(
        card: MaterialCardView?,
        color: Int,
        strokeWidthPx: Int,
    ) {
        card?.let {
            it.strokeColor = color
            it.strokeWidth = strokeWidthPx
        }
    }

    fun applyGraphBackgrounds(theme: String) {
        val isOled = theme == OledThemeAllInOne.OPTION_OLED
        OledThemeAllInOne.applyGraphTheme(
            activity,
            dashboardViews.voltageGraph,
            dashboardViews.ramGraph,
            dashboardViews.tempGraph,
            isOled = isOled,
        )
        OledThemeAllInOne.applyThemeToAllCards(
            activity.findViewById<View>(R.id.main),
            activity,
            isOled = isOled,
        )
        OledThemeAllInOne.applySolidCardTheme(
            activity.findViewById(R.id.card_settings_back),
            activity,
        )
        OledThemeAllInOne.applySolidCardTheme(
            activity.findViewById(R.id.card_hotspot_back),
            activity,
        )
        updateMiniSquareGraphVisibility()
    }
}
