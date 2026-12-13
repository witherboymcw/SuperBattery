package com.witherboymcw.superbattery.cards

import android.content.ClipboardManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import androidx.core.content.withStyledAttributes
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import com.witherboymcw.superbattery.R

data class StringField(
    val id: Int,
    val hint: String,
    val initialValue: String,
    val isSecret: Boolean = false,
    val validationError: ((String) -> String?)? = null
) {
    internal fun displayValue(value: String): String =
        if (isSecret && value.isNotEmpty()) "******" else value
}

class SimpleStringCard {

    companion object {
        fun bind(
            headerView: View?,
            dropdownView: View?,
            arrowView: ImageView?,
            subtitleView: TextView?,
            inputsContainer: LinearLayout?,
            savedInstanceStateKey: String? = null,
            savedInstanceState: Bundle? = null,
            fields: List<StringField>,
            onHeaderClick: (() -> Unit)? = null,
            onValuesChanged: (Map<Int, String>) -> Unit
        ) {
            SimpleOptionCard.setupExpandableHeader(
                headerView,
                dropdownView,
                arrowView,
                savedInstanceStateKey,
                savedInstanceState,
                onHeaderClick
            )

            inputsContainer?.removeAllViews()
            if (inputsContainer == null) return

            val context = inputsContainer.context
            fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
            val currentValues = fields.associate { it.id to it.initialValue }.toMutableMap()

            fun updateSubtitle() {
                val values = fields.map { it.displayValue(currentValues.getValue(it.id)) }
                    .filter { it.isNotBlank() }
                subtitleView?.text = if (values.isNotEmpty()) {
                    values.joinToString(", ")
                } else {
                    context.getString(R.string.status_not_set)
                }
            }

            fun updateValue(field: StringField, value: String) {
                if (currentValues[field.id] == value) return
                currentValues[field.id] = value
                updateSubtitle()
                onValuesChanged(currentValues.toMap())
            }

            var textColor = 0
            var hintColor = 0
            context.withStyledAttributes(attrs = R.styleable.StringCardColors) {
                textColor = getColor(R.styleable.StringCardColors_android_textColorPrimary, 0)
                hintColor = getColor(R.styleable.StringCardColors_android_textColorSecondary, 0)
            }
            for ((index, field) in fields.withIndex()) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(R.drawable.shape_edittext_bg)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        bottomMargin = if (index == fields.lastIndex) 0 else dp(12)
                    }
                }

                // Never put the real secret into an editable, selectable or saved view.
                val input = if (field.isSecret) TextView(context) else EditText(context)
                input.apply {
                    id = field.id
                    hint = field.hint
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    background = null
                    minHeight = dp(48)
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(10), dp(10), dp(10), dp(10))

                    setTextColor(textColor)
                    setHintTextColor(hintColor)
                    textSize = 14f
                    isSingleLine = true
                    // Values are already persisted via onValuesChanged.
                    isSaveEnabled = false
                }

                val clearButton = ImageButton(context).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
                    setImageResource(R.drawable.ic_delete)
                    setBackgroundResource(R.drawable.bg_header_icon_ripple)
                    scaleType = ImageView.ScaleType.CENTER
                    contentDescription = context.getString(R.string.clear_string_field, field.hint)
                }

                if (field.isSecret) {
                    input.setTextIsSelectable(false)
                    input.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO

                    fun renderSecret() {
                        val value = currentValues.getValue(field.id)
                        val isEmpty = value.isEmpty()
                        input.text = field.displayValue(value)
                        input.hint = context.getString(R.string.secret_string_paste_hint, field.hint)
                        input.contentDescription = if (isEmpty) null else "${field.hint}: ${input.text}"
                        input.isClickable = isEmpty
                        input.isLongClickable = isEmpty
                        input.isFocusable = isEmpty
                    }

                    fun showPasteMenu() {
                        if (currentValues.getValue(field.id).isNotEmpty()) return
                        PopupMenu(context, input).apply {
                            menu.add(android.R.string.paste)
                            setOnMenuItemClickListener {
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                val clip = clipboard?.primaryClip
                                if (clip != null && clip.itemCount > 0 && currentValues.getValue(field.id).isEmpty()) {
                                    val value = clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
                                    if (value.isNotEmpty()) {
                                        updateValue(field, value)
                                        renderSecret()
                                    }
                                }
                                true
                            }
                            show()
                        }
                    }

                    input.setOnClickListener { showPasteMenu() }
                    input.setOnLongClickListener {
                        showPasteMenu()
                        true
                    }
                    clearButton.setOnClickListener {
                        updateValue(field, "")
                        renderSecret()
                    }
                    renderSecret()
                } else {
                    input.setText(field.initialValue)
                    input.addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: Editable?) {
                            val value = s?.toString().orEmpty()
                            updateValue(field, value)
                            input.error = field.validationError?.invoke(value)
                        }
                    })
                    if (field.validationError != null) {
                        input.setOnFocusChangeListener { _, focused ->
                            if (!focused) input.error = field.validationError.invoke(input.text.toString())
                        }
                        if (field.initialValue.isNotBlank()) {
                            input.error = field.validationError.invoke(field.initialValue)
                        }
                    }
                    clearButton.setOnClickListener { input.text = "" }
                }

                row.addView(input)
                row.addView(clearButton)
                inputsContainer.addView(row)
            }

            updateSubtitle()
        }
    }
}
