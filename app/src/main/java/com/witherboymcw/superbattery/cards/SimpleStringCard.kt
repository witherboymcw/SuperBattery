package com.witherboymcw.superbattery.cards

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.witherboymcw.superbattery.R

data class StringField(
    val id: Int,
    val hint: String,
    val initialValue: String
)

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
            val currentValues = mutableMapOf<Int, String>()

            val updateSubtitle = {
                val values = currentValues.values.filter { it.isNotBlank() }
                subtitleView?.text = if (values.isNotEmpty()) {
                    values.joinToString(", ")
                } else {
                    context.getString(R.string.status_not_set)
                }
            }

            for (field in fields) {
                currentValues[field.id] = field.initialValue

                val editText = EditText(context).apply {
                    id = field.id
                    hint = field.hint
                    setText(field.initialValue)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        val bottomMargin = if (field == fields.last()) 0 else (12 * context.resources.displayMetrics.density).toInt()
                        setMargins(0, 0, 0, bottomMargin)
                    }
                    setBackgroundResource(R.drawable.shape_edittext_bg)

                    val pad = (10 * context.resources.displayMetrics.density).toInt()
                    setPadding(pad, pad, pad, pad)

                    val typedArrayPrimary = context.obtainStyledAttributes(intArrayOf(android.R.attr.textColorPrimary))
                    setTextColor(typedArrayPrimary.getColor(0, 0))
                    typedArrayPrimary.recycle()

                    val typedArraySecondary = context.obtainStyledAttributes(intArrayOf(android.R.attr.textColorSecondary))
                    setHintTextColor(typedArraySecondary.getColor(0, 0))
                    typedArraySecondary.recycle()

                    textSize = 14f
                    isSingleLine = true
                }

                editText.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: Editable?) {
                        val newValue = s?.toString() ?: ""
                        if (currentValues[field.id] != newValue) {
                            currentValues[field.id] = newValue
                            updateSubtitle()
                            onValuesChanged(currentValues.toMap())
                        }
                    }
                })

                inputsContainer.addView(editText)
            }

            updateSubtitle()
        }
    }
}
