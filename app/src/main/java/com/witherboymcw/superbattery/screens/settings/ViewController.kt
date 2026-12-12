package com.witherboymcw.superbattery.screens.settings

import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.CheckBox
import android.widget.RadioGroup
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
import com.witherboymcw.superbattery.settings.BackgroundUpdateInterval
import com.witherboymcw.superbattery.settings.HardwarePreferences
import com.witherboymcw.superbattery.settings.Notch
import com.witherboymcw.superbattery.settings.OptionCardSpec
import com.witherboymcw.superbattery.settings.Permissions
import com.witherboymcw.superbattery.settings.SettingsSection
import com.witherboymcw.superbattery.settings.SettingsCardLayouts
import com.witherboymcw.superbattery.settings.ThickChin
import com.witherboymcw.superbattery.ui.DrawerScreen
import com.witherboymcw.superbattery.ui.Motion
import com.witherboymcw.superbattery.ui.OledThemeAllInOne
import com.witherboymcw.superbattery.cards.OptionItem
import com.witherboymcw.superbattery.cards.OptionCardHeader
import com.witherboymcw.superbattery.ui.SettingsHost
import com.witherboymcw.superbattery.cards.SimpleOptionCard
import com.witherboymcw.superbattery.utils.DiscordWebhookHelper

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

    private var overvoltageSetup: OvervoltageSetupDialogs? = null

    override fun onPreClose() {
        overvoltageSetup?.dismiss()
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
        overvoltageSetup?.dismiss()
        overvoltageSetup = null
        notchCard?.unbind()
        notchCard = null
        thickChinCard?.flushCommit()
        thickChinCard = null
        super.unbind()
    }

    fun bind(activity: ComponentActivity, savedInstanceState: Bundle? = null) {
        overvoltageSetup?.dismiss()
        overvoltageSetup = null
        this.activityRef = activity
        activity.onBackPressedDispatcher.addCallback(activity, backCallback)

        SettingsCardLayouts.prepare(activity)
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

        // Setup single-choice cards data-driven
        com.witherboymcw.superbattery.settings.optionCards.forEach { spec ->
            bindOptionCard(activity, savedInstanceState, spec)
        }
        
        BackgroundUpdateInterval.bind(activity, savedInstanceState)

        // Setup Discord Ping Info String Card
        val isLandscapeTwoColumn = activity.findViewById<TextView>(R.id.settings_detail_title) != null
        val headerDiscordPingInfo = activity.findViewById<View>(R.id.header_discord_ping_info)
        if (headerDiscordPingInfo != null) {
            val dropdownDiscordPingInfo = activity.findViewById<View>(R.id.dropdown_discord_ping_info)
            val arrowDiscordPingInfo = activity.findViewById<ImageView>(R.id.arrow_discord_ping_info)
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
                    isSecret = false,
                    validationError = { value ->
                        if (DiscordWebhookHelper.isValidUserId(value)) null
                        else activity.getString(R.string.discord_user_id_required)
                    }
                ),
                StringField(
                    id = 3,
                    hint = activity.getString(R.string.discord_device_name_hint),
                    initialValue = AppPreferences.getDiscordDeviceName(activity),
                    validationError = { value ->
                        if (value.isNotBlank()) null
                        else activity.getString(R.string.discord_device_name_required)
                    }
                )
            )

            val summary = headerDiscordPingInfo.findViewById<TextView>(R.id.selected_discord_ping_info_text)
            fun updateDiscordStatus(values: Collection<String>) {
                summary.setText(
                    if (values.any { it.isBlank() }) R.string.discord_ping_info_setup
                    else R.string.discord_ping_info_saved
                )
            }

            updateDiscordStatus(discordFields.map { it.initialValue })
            SimpleStringCard.bind(
                headerView = headerDiscordPingInfo,
                dropdownView = dropdownDiscordPingInfo,
                arrowView = arrowDiscordPingInfo,
                subtitleView = null, // Keep the localized explanatory subtitle from the layout.
                inputsContainer = inputsDiscordPingInfo,
                savedInstanceStateKey = "discord_ping_info_dropdown_open",
                savedInstanceState = savedInstanceState,
                fields = discordFields,
                onHeaderClick = if (isLandscapeTwoColumn) { {} } else null,
                onValuesChanged = { values ->
                    values[1]?.let { AppPreferences.setDiscordWebhookUrl(activity, it) }
                    values[2]?.let { AppPreferences.setDiscordUserId(activity, it) }
                    values[3]?.let { AppPreferences.setDiscordDeviceName(activity, it) }
                    updateDiscordStatus(values.values)
                }
            )
        }

        // Setup Discord Warnings Checkbox Card
        val headerDiscordWarnings = activity.findViewById<View>(R.id.header_discord_warnings)
        if (headerDiscordWarnings != null) {
            val dropdownDiscordWarnings = activity.findViewById<View>(R.id.dropdown_discord_warnings)
            val arrowDiscordWarnings = activity.findViewById<ImageView>(R.id.arrow_discord_warnings)
            val summaryDiscordWarnings = activity.findViewById<TextView>(R.id.selected_discord_warnings_text)

            val cbLowBattery = activity.findViewById<android.widget.CheckBox>(R.id.cb_discord_notify_low_battery)
            val cbFullBattery = activity.findViewById<android.widget.CheckBox>(R.id.cb_discord_notify_full_battery)

            val cbOverheatedBattery = activity.findViewById<android.widget.CheckBox>(R.id.cb_discord_notify_overheated_battery)
            val cbOvervoltagedBattery = activity.findViewById<CheckBox>(R.id.cb_discord_notify_overvoltaged_battery)
            // The preference, not a transient checked state during the wizard, is authoritative.
            cbOvervoltagedBattery?.isSaveEnabled = false
            val setup = OvervoltageSetupDialogs(activity) { option ->
                AppPreferences.setBatteryType(activity, option.value)
                // Keep the separate Battery Type card in sync, even in the two-column layout.
                activity.findViewById<RadioGroup>(R.id.battery_type_radio_group)?.check(option.radioId)
                activity.findViewById<TextView>(R.id.selected_battery_type_text)?.setText(option.labelRes)
                AppPreferences.setDiscordNotifyOvervoltagedBatteryEnabled(activity, true)
                syncOvervoltageWarning(activity)
            }
            overvoltageSetup = setup

            val isLowBatt = AppPreferences.isDiscordNotifyLowBatteryEnabled(activity)
            val isFullBatt = AppPreferences.isDiscordNotifyFullBatteryEnabled(activity)

            val discordCheckboxItems = listOf(
                CheckboxItemSpec(
                    checkBox = cbLowBattery,
                    initialChecked = isLowBatt,
                    onCheckedChange = { isChecked ->
                        AppPreferences.setDiscordNotifyLowBatteryEnabled(activity, isChecked)
                    }
                ),
                CheckboxItemSpec(
                    checkBox = cbFullBattery,
                    initialChecked = isFullBatt,
                    onCheckedChange = { isChecked ->
                        AppPreferences.setDiscordNotifyFullBatteryEnabled(activity, isChecked)
                    }
                ),
                CheckboxItemSpec(
                    checkBox = cbOverheatedBattery,
                    initialChecked = AppPreferences.isDiscordNotifyOverheatedBatteryEnabled(activity),
                    onCheckedChange = { AppPreferences.setDiscordNotifyOverheatedBatteryEnabled(activity, it) }
                ),
                CheckboxItemSpec(
                    checkBox = cbOvervoltagedBattery,
                    initialChecked = AppPreferences.isDiscordNotifyOvervoltagedBatteryEnabled(activity),
                    onCheckedChange = { enabled ->
                        if (enabled && !AppPreferences.isKnownBatteryType(AppPreferences.getBatteryType(activity))) {
                            // Leave it off throughout the wizard, including Back and outside-tap cancellation.
                            AppPreferences.setDiscordNotifyOvervoltagedBatteryEnabled(activity, false)
                            syncOvervoltageWarning(activity)
                            setup.showBatteryTypePicker()
                        } else {
                            AppPreferences.setDiscordNotifyOvervoltagedBatteryEnabled(activity, enabled)
                            syncOvervoltageWarning(activity)
                        }
                    }
                )
            )

            SimpleCheckboxCard.bind(
                headerView = headerDiscordWarnings,
                dropdownView = dropdownDiscordWarnings,
                arrowView = arrowDiscordWarnings,
                summaryTextView = summaryDiscordWarnings,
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
                if (section == SettingsSection.BACKGROUND_UPDATE && !AppPreferences.isUseSuperBatteryCounter(activity)) {
                    return
                }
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
                if (section == SettingsSection.BACKGROUND_UPDATE && !AppPreferences.isUseSuperBatteryCounter(activity)) {
                    false
                } else {
                    savedInstanceState?.getBoolean(section.stateKey) == true
                }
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

    private fun syncOvervoltageWarning(activity: ComponentActivity) {
        val overvoltage = activity.findViewById<CheckBox>(R.id.cb_discord_notify_overvoltaged_battery)
        SimpleCheckboxCard.setCheckedWithoutListener(
            overvoltage,
            AppPreferences.isDiscordNotifyOvervoltagedBatteryEnabled(activity)
        )
        SimpleCheckboxCard.updateSummary(
            activity.findViewById<TextView>(R.id.selected_discord_warnings_text),
            listOf(
                activity.findViewById<CheckBox>(R.id.cb_discord_notify_low_battery),
                activity.findViewById<CheckBox>(R.id.cb_discord_notify_full_battery),
                activity.findViewById<CheckBox>(R.id.cb_discord_notify_overheated_battery),
                overvoltage
            )
        )
    }

    private fun <T> bindOptionCard(
        activity: ComponentActivity,
        savedInstanceState: Bundle?,
        spec: OptionCardSpec<T>
    ) {
        val headerView = activity.findViewById<View>(spec.section.headerId)
        val dropdownView = activity.findViewById<View>(spec.section.dropdownId)
        val arrowView = activity.findViewById<ImageView>(spec.section.arrowId)
        val selectedTextView = spec.section.summaryId?.let { activity.findViewById<TextView>(it) }
        val radioGroup = activity.findViewById<android.widget.RadioGroup>(spec.radioGroupId)

        val currentValue = spec.read(activity)
        val options = spec.options.map { option ->
            OptionItem(option.radioId, option.value, activity.getString(option.labelRes))
        }

        SimpleOptionCard.populateRows(radioGroup, options)
        SimpleOptionCard.bind(
            headerView = headerView,
            dropdownView = dropdownView,
            arrowView = arrowView,
            selectedTextView = selectedTextView,
            radioGroup = radioGroup,
            header = OptionCardHeader(
                emoji = spec.emoji,
                title = activity.getString(spec.section.titleRes),
                subtitle = activity.getString(spec.section.subtitleRes)
            ),
            savedInstanceStateKey = spec.section.stateKey,
            savedInstanceState = savedInstanceState,
            currentValue = currentValue,
            options = options
        ) { newValue ->
            val activeValue = spec.read(activity)
            if (activeValue != newValue) {
                spec.write(activity, newValue)
            }
            if (spec.section == SettingsSection.BATTERY_TYPE) {
                syncOvervoltageWarning(activity)
            }
        }
    }

    companion object {
        const val KEY_SETTINGS_OPEN = "key_settings_open"
        const val KEY_SETTINGS_SCROLL_Y = "key_settings_scroll_y"
        const val KEY_SETTINGS_SCROLL_RIGHT_Y = "key_settings_scroll_right_y"
    }
}
