package com.set.app.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.set.app.R
import com.set.app.domain.Fmt
import kotlin.math.roundToInt

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

fun View.dp(value: Int): Int = context.dp(value)

fun EditText.textValue(): String = text?.toString()?.trim().orEmpty()

fun EditText.doubleOrNull(): Double? = textValue().replace(",", ".").toDoubleOrNull()

fun EditText.intOrNull(): Int? = doubleOrNull()?.toInt()

fun EditText.setWeightValue(value: Double) {
    setText(if (value > 0.0) Fmt.weight(value) else "")
}

fun View.showIf(condition: Boolean) {
    visibility = if (condition) View.VISIBLE else View.GONE
}

fun View.hideKeyboard() {
    val manager = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    manager?.hideSoftInputFromWindow(windowToken, 0)
    clearFocus()
}

fun EditText.onValueChanged(action: (String) -> Unit) {
    addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: android.text.Editable?) {
            action(s?.toString().orEmpty())
        }
    })
}

/**
 * Cria chips de seleção única em um LinearLayout horizontal.
 * O estado selecionado é refletido pelo fundo e pela cor do texto.
 */
fun LinearLayout.bindChips(options: List<String>, selected: String?, onSelect: (String) -> Unit) {
    removeAllViews()
    val colors = ContextCompat.getColorStateList(context, R.color.chip_text)
    options.forEach { option ->
        val chip = TextView(context).apply {
            text = option
            setBackgroundResource(R.drawable.bg_chip)
            if (colors != null) setTextColor(colors)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(context.dp(14), context.dp(9), context.dp(14), context.dp(9))
            isSelected = option == selected
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.marginEnd = context.dp(8) }
            setOnClickListener { onSelect(option) }
        }
        addView(chip)
    }
}
