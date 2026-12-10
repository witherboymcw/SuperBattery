package com.witherboymcw.superbattery.screens.settings

import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.ui.SwipeBackFrameLayout
import com.witherboymcw.superbattery.awareness.ChinAwareness
import com.witherboymcw.superbattery.awareness.NotchAwareness
import com.witherboymcw.superbattery.cards.CheckboxItemSpec
import com.witherboymcw.superbattery.cards.SimpleCheckboxCard
import com.witherboymcw.superbattery.cards.SimpleStringCard
import com.witherboymcw.superbattery.cards.StringField
import com.witherboymcw.superbattery.settings.AppPreferences
import com.witherboymcw.superbattery.settings.HardwarePreferences
import com.witherboymcw.superbattery.settings.Notch
import com.witherboymcw.superbattery.settings.OptionCardSpec
import com.witherboymcw.superbattery.settings.Permissions
import com.witherboymcw.superbattery.settings.SettingsSection
import com.witherboymcw.superbattery.settings.ThickChin
import com.witherboymcw.superbattery.ui.DrawerScreen
import com.witherboymcw.superbattery.ui.Motion
import com.witherboymcw.superbattery.ui.OledThemeAllInOne
import com.witherboymcw.superbattery.cards.OptionItem
import com.witherboymcw.superbattery.ui.SettingsHost
import com.witherboymcw.superbattery.cards.SimpleOptionCard

internal class SettingsViewController : DrawerScreen(
    containerId = R.id.settings_container,
    slideDirection = SlideDirection.FROM_RIGHT,
    actionButtonId = R.id.settings_button
) {
    var permissionsCard: Permissions? = null
        private set
    var thickChinCard: ThickChin? = null
        private set
    var notchCard: Notch? = null
        private set

    override fun onPreClose() {
        thickChinCard?.flushCommit()
    }

    override fun onPostOpen(activity: ComponentActivity) {
        (activity as? MainActivity)?.let {
            NotchAwareness.updateSettingsHeaderLayout(it)
            it.hideSystemBars()
        }
    }

    override fun onPostClose(activity: ComponentActivity) {
        (activity as? MainActivity)?.hideSystemBars()
    }

    fun flushThickChinCommit() {
        thickChinCard?.flushCommit()
    }

    override fun unbind() {
        notchCard?.unbind()
        notchCard = null
        thickChinCard?.flushCommit()
        thickChinCard = null
        super.unbind()
    }

    fun bind(activity: ComponentActivity, savedInstanceState: Bundle? = null) {
        this.activityRef = activity
        activity.onBackPressedDispatcher.addCallback(activity, backCallback)

        val settingsContainer = activity.findViewById<View>(R.id.settings_container)
        if (settingsContainer != null) {
            OledThemeAllInOne.applyThemeToAllCards(settingsContainer, activity)
        }

        val mainActivity = activity as? MainActivity
        mainActivity?.let { ChinAwareness.checkFoldableChinVisibility(it) }

        val swipeContainer = activity.findViewById<android.view.ViewGroup>(R.id.settings_container) ?: return
        swipeContainer.isClickable = true
        swipeContainer.isFocusable = true

        // Top-left back button
        activity.findViewById<View>(R.id.settings_back_button)?.setOnClickListener {
            closeScreen(activity)
        }

        // Swipe right callback from SwipeBackFrameLayout
        (swipeContainer as? SwipeBackFrameLayout)?.swipeListener = object : SwipeBackFrameLayout.SwipeListener {
            override fun onSwipeProgress(translationX: Float) {
                swipeContainer.translationX = translationX
                val widthVal = swipeContainer.width.toFloat().takeIf { it > 0 } ?: Motion.FALLBACK_WIDTH
                val progress = (1f - (translationX / widthVal)).coerceIn(0f, 1f)
                val settingsBtn = (activity as? SettingsHost)?.settingsActionButton ?: mainActivity?.dashboardViews?.btnSettings
                settingsBtn?.rotation = progress * 90f
            }

            override fun onSwipeEnd(shouldClose: Boolean) {
                if (shouldClose) {
                    closeScreen(activity)
                } else {
                    swipeContainer.animate()?.cancel()
                    val widthVal = swipeContainer.width.toFloat().takeIf { it > 0 } ?: Motion.FALLBACK_WIDTH
                    val remainingDistance = Math.abs(swipeContainer.translationX)
                    val ratio = (remainingDistance / widthVal).coerceIn(0f, 1f)
                    val duration = (ratio * 250L).toLong().coerceIn(100L, 250L)

                    swipeContainer.animate()
                        .translationX(0f)
                        .setDuration(duration)
                        .setInterpolator(Motion.interpolator)
                        .withLayer()
                        .start()
                    val settingsBtn = (activity as? SettingsHost)?.settingsActionButton ?: mainActivity?.dashboardViews?.btnSettings
                    settingsBtn?.animate()?.cancel()
                    settingsBtn?.animate()
                        ?.rotation(90f)
                        ?.setDuration(duration)
                        ?.setInterpolator(Motion.interpolator)
                        ?.start()
                }
            }
        }

        // Initialize remaining Component Cards
        if (mainActivity != null) {
            notchCard?.unbind()
            val pCard = Permissions(mainActivity).also { permissionsCard = it }
            val hwCard = HardwarePreferences(mainActivity)
            val chinCard = ThickChin(mainActivity).also { thickChinCard = it }
            val nCard = Notch(mainActivity).also { notchCard = it }

            // Bind each component card
            pCard.bind(savedInstanceState)
            hwCard.bind(savedInstanceState) {
                mainActivity.updateDashboard()
                mainActivity.refreshWidgets()
            }
            chinCard.bind(savedInstanceState)
            nCard.bind(savedInstanceState)
        }

        // Setup 7 simple option cards data-driven
        com.witherboymcw.superbattery.settings.optionCards.forEach { spec ->
            bindOptionCard(activity, savedInstanceState, spec)
        }
        
        // Setup Discord Ping Info String Card
        val isLandscapeTwoColumn = activity.findViewById<TextView>(R.id.settings_detail_title) != null
        val headerDiscordPingInfo = activity.findViewById<View>(R.id.header_discord_ping_info)
        if (headerDiscordPingInfo != null) {
            val dropdownDiscordPingInfo = activity.findViewById<View>(R.id.dropdown_discord_ping_info)
            val arrowDiscordPingInfo = activity.findViewById<ImageView>(R.id.arrow_discord_ping_info)
            val subtitleDiscordPingInfo = activity.findViewById<TextView>(R.id.selected_discord_ping_info_text)
            val inputsDiscordPingInfo = activity.findViewById<android.widget.LinearLayout>(R.id.discord_ping_info_inputs_container)

            val discordFields = listOf(
                StringField(
                    id = 1,
                    hint = activity.getString(R.string.discord_webhook_hint),
                    initialValue = AppPreferences.getDiscordWebhookUrl(activity),
                    isSecret = true
                ),
                StringField(
                    id = 2,
                    hint = activity.getString(R.string.discord_user_id_hint),
                    initialValue = AppPreferences.getDiscordUserId(activity),
                    isSecret = false
                )
            )

            SimpleStringCard.bind(
                headerView = headerDiscordPingInfo,
                dropdownView = dropdownDiscordPingInfo,
                arrowView = arrowDiscordPingInfo,
                subtitleView = subtitleDiscordPingInfo,
                inputsContainer = inputsDiscordPingInfo,
                savedInstanceStateKey = "discord_ping_info_dropdown_open",
                savedInstanceState = savedInstanceState,
                fields = discordFields,
                onHeaderClick = if (isLandscapeTwoColumn) { {} } else null,
                onValuesChanged = { values ->
                    values[1]?.let { com.witherboymcw.superbattery.settings.AppPreferences.setDiscordWebhookUrl(activity, it) }
                    values[2]?.let { com.witherboymcw.superbattery.settings.AppPreferences.setDiscordUserId(activity, it) }
                }
            )
        }

        // Setup Discord Warnings Checkbox Card
        val headerDiscordWarnings = activity.findViewById<View>(R.id.header_discord_warnings)
        if (headerDiscordWarnings != null) {
            val dropdownDiscordWarnings = activity.findViewById<View>(R.id.dropdown_discord_warnings)
            val arrowDiscordWarnings = activity.findViewById<ImageView>(R.id.arrow_discord_warnings)
            val subtitleDiscordWarnings = activity.findViewById<TextView>(R.id.selected_discord_warnings_text)

            val cbLowBattery = activity.findViewById<android.widget.CheckBox>(R.id.cb_discord_notify_low_battery)
            val cbOption2 = activity.findViewById<android.widget.CheckBox>(R.id.cb_discord_option_2)

            val isLowBatt = com.witherboymcw.superbattery.settings.AppPreferences.isDiscordNotifyLowBatteryEnabled(activity)
            val isOpt2 = com.witherboymcw.superbattery.settings.AppPreferences.isDiscordOption2Enabled(activity)

            val discordCheckboxItems = listOf(
                CheckboxItemSpec(
                    checkBox = cbLowBattery,
                    initialChecked = isLowBatt,
                    onCheckedChange = { isChecked ->
                        AppPreferences.setDiscordNotifyLowBatteryEnabled(activity, isChecked)
                    }
                ),
                CheckboxItemSpec(
                    checkBox = cbOption2,
                    initialChecked = isOpt2,
                    onCheckedChange = { isChecked ->
                        AppPreferences.setDiscordOption2Enabled(activity, isChecked)
                    }
                )
            )

            SimpleCheckboxCard.bind(
                headerView = headerDiscordWarnings,
                dropdownView = dropdownDiscordWarnings,
                arrowView = arrowDiscordWarnings,
                summaryTextView = subtitleDiscordWarnings,
                savedInstanceStateKey = "discord_warnings_dropdown_open",
                savedInstanceState = savedInstanceState,
                items = discordCheckboxItems,
                onHeaderClick = if (isLandscapeTwoColumn) { {} } else null
            )
        }

        // Setup scroll flush for ThickChin
        val settingsScrollView = activity.findViewById<android.widget.ScrollView>(R.id.settings_scroll_view)
        val settingsScrollLeft = activity.findViewById<android.widget.ScrollView>(R.id.settings_scroll_left)
        val settingsScrollRight = activity.findViewById<android.widget.ScrollView>(R.id.settings_scroll_right)

        fun setupScrollFlush(view: View?) {
            view ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                view.setOnScrollChangeListener { _, _, _, _, _ ->
                    thickChinCard?.flushCommit()
                }
            } else {
                view.viewTreeObserver?.addOnScrollChangedListener {
                    thickChinCard?.flushCommit()
                }
            }
        }

        setupScrollFlush(settingsScrollView)
        setupScrollFlush(settingsScrollLeft)
        setupScrollFlush(settingsScrollRight)

        // Landscape two-column settings setup
        val settingsDetailTitle = activity.findViewById<TextView>(R.id.settings_detail_title)

        if (settingsDetailTitle != null) {
            val sections = SettingsSection.entries

            fun selectSection(section: SettingsSection) {
                thickChinCard?.flushCommit()
                sections.forEach { s ->
                    activity.findViewById<View>(s.dropdownId)?.visibility = View.GONE
                    activity.findViewById<ImageView>(s.arrowId)?.rotation = 0f
                }
                activity.findViewById<View>(section.dropdownId)?.visibility = View.VISIBLE
                activity.findViewById<ImageView>(section.arrowId)?.rotation = 180f
                settingsDetailTitle.setText(section.titleRes)
            }

            sections.forEach { section ->
                activity.findViewById<View>(section.headerId)?.setOnClickListener {
                    selectSection(section)
                }
            }

            val restoredSection = sections.firstOrNull { section ->
                savedInstanceState?.getBoolean(section.stateKey) == true
            } ?: SettingsSection.LANGUAGE

            selectSection(restoredSection)
        }

        val savedScrollY = savedInstanceState?.getInt(KEY_SETTINGS_SCROLL_Y, -1) ?: -1
        if (savedScrollY >= 0) {
            val scrollView = activity.findViewById<android.widget.ScrollView>(R.id.settings_scroll_view)
                ?: activity.findViewById<android.widget.ScrollView>(R.id.settings_scroll_left)
            scrollView?.post {
                scrollView.scrollTo(0, savedScrollY)
            }
        }
        val savedRightScrollY = savedInstanceState?.getInt(KEY_SETTINGS_SCROLL_RIGHT_Y, -1) ?: -1
        if (savedRightScrollY >= 0) {
            val rightScrollView = activity.findViewById<android.widget.ScrollView>(R.id.settings_scroll_right)
            rightScrollView?.post {
                rightScrollView.scrollTo(0, savedRightScrollY)
            }
        }
    }

    fun updatePermissionStatuses() {
        permissionsCard?.updateStatuses()
    }

    private fun <T> bindOptionCard(
        activity: ComponentActivity,
        savedInstanceState: Bundle?,
        spec: OptionCardSpec<T>
    ) {
        val headerView = activity.findViewById<View>(spec.section.headerId)
        val dropdownView = activity.findViewById<View>(spec.section.dropdownId)
        val arrowView = activity.findViewById<ImageView>(spec.section.arrowId)
        val selectedTextView = activity.findViewById<TextView>(spec.selectedTextId)
        val radioGroup = activity.findViewById<android.widget.RadioGroup>(spec.radioGroupId)

        val currentValue = spec.read(activity)
        val options = spec.options.map { option ->
            OptionItem(option.radioId, option.value, activity.getString(option.labelRes))
        }

        SimpleOptionCard.bind(
            headerView = headerView,
            dropdownView = dropdownView,
            arrowView = arrowView,
            selectedTextView = selectedTextView,
            radioGroup = radioGroup,
            savedInstanceStateKey = spec.section.stateKey,
            savedInstanceState = savedInstanceState,
            currentValue = currentValue,
            options = options
        ) { newValue ->
            val activeValue = spec.read(activity)
            if (activeValue != newValue) {
                spec.write(activity, newValue)
            }
        }
    }

    companion object {
        const val KEY_SETTINGS_OPEN = "key_settings_open"
        const val KEY_SETTINGS_SCROLL_Y = "key_settings_scroll_y"
        const val KEY_SETTINGS_SCROLL_RIGHT_Y = "key_settings_scroll_right_y"
    }
}
