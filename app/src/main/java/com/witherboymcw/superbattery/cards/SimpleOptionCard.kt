package com.witherboymcw.superbattery.cards

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.core.view.isNotEmpty
import android.widget.ImageView
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import com.witherboymcw.superbattery.R

data class OptionItem<T>(
    val id: Int,
    val value: T,
    val displayText: String,
    val summaryText: String,
)

/** Mandatory heading metadata for a single-choice settings card. */
data class OptionCardHeader(val emoji: String, val title: String, val subtitle: String) {
    init {
        require(emoji.isNotBlank() && title.isNotBlank() && subtitle.isNotBlank()) {
            "Option cards require an emoji, title and subtitle"
        }
    }

    // Existing localized title resources include their emoji for XML previews and
    // landscape detail headings. Do not duplicate an already-present prefix.
    val displayTitle: String
        get() = "$emoji ${title.removePrefix("$emoji ")}"
}

class SimpleOptionCard {

    companion object {
        /** The option list defines both displayed rows and selection values. */
        fun <T> populateRows(group: RadioGroup?, options: List<OptionItem<T>>) {
            if (group == null || group.isNotEmpty()) return
            group.isSaveEnabled = false
            val inflater = LayoutInflater.from(group.context)
            options.forEach { option ->
                val row: RadioButton = inflater.inflate(R.layout.card_simple_option_row, group, false) as? RadioButton
                    ?: return@forEach
                row.id = option.id
                row.text = option.displayText
                group.addView(row)
            }
        }

        fun setupExpandableHeader(
            headerView: View?,
            dropdownView: View?,
            arrowView: ImageView?,
            savedInstanceStateKey: String? = null,
            savedInstanceState: Bundle? = null,
            onHeaderClick: (() -> Unit)? = null,
        ) {
            headerView?.setOnClickListener {
                if (onHeaderClick != null) {
                    onHeaderClick()
                } else {
                    val isExpanded = dropdownView?.visibility == View.VISIBLE
                    dropdownView?.visibility = if (isExpanded) View.GONE else View.VISIBLE
                    arrowView?.animate()?.rotation(if (isExpanded) 0f else 180f)?.setDuration(200L)?.start()
                }
            }

            if (savedInstanceStateKey != null && savedInstanceState?.getBoolean(savedInstanceStateKey) == true) {
                dropdownView?.visibility = View.VISIBLE
                arrowView?.rotation = 180f
            }
        }

        fun <T> bind(
            headerView: View?,
            dropdownView: View?,
            arrowView: ImageView?,
            selectedTextView: TextView?,
            radioGroup: RadioGroup?,
            header: OptionCardHeader,
            savedInstanceStateKey: String? = null,
            savedInstanceState: Bundle? = null,
            currentValue: T,
            options: List<OptionItem<T>>,
            onHeaderClick: (() -> Unit)? = null,
            onSelectionChanged: (T) -> Unit,
        ) {
            headerView?.let { view ->
                requireNotNull(view.findViewById<TextView>(R.id.settings_card_title)).text = header.displayTitle
                requireNotNull(view.findViewById<TextView>(R.id.settings_card_subtitle)).text = header.subtitle
            }
            setupExpandableHeader(headerView, dropdownView, arrowView, savedInstanceStateKey, savedInstanceState, onHeaderClick)

            radioGroup?.setOnCheckedChangeListener(null)

            val initialOption = options.firstOrNull { it.value == currentValue } ?: options.firstOrNull()
            if (initialOption != null && radioGroup != null) {
                radioGroup.check(initialOption.id)
                selectedTextView?.text = initialOption.summaryText
            }

            radioGroup?.setOnCheckedChangeListener { _, checkedId ->
                val selectedOption = options.firstOrNull { it.id == checkedId } ?: return@setOnCheckedChangeListener
                selectedTextView?.text = selectedOption.summaryText
                onSelectionChanged(selectedOption.value)
            }
        }
    }
}
