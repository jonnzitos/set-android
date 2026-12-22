package com.set.app.ui.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.set.app.domain.Fmt

/** Gráfico de barras minimalista para volume e calorias semanais. */
class BarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    data class Bar(val label: String, val value: Double)

    private var bars: List<Bar> = emptyList()
    private var emptyText = "Sem dados suficientes"
    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6C6C73")
        textSize = 9f * scaled
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 11f * scaled
        isFakeBoldText = true
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#33333A") }
    private val barHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    fun setBars(list: List<Bar>) {
        bars = list
        invalidate()
    }

    fun setEmptyText(text: String) {
        emptyText = text
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (bars.isEmpty() || bars.all { it.value <= 0.0 }) {
            canvas.drawText(emptyText, 0f, h / 2f, textPaint)
            return
        }

        val padTop = 18f * density
        val padBottom = 20f * density
        val chartH = h - padTop - padBottom
        if (chartH <= 0f) return

        val maxValue = bars.maxOf { it.value }.coerceAtLeast(0.0001)
        val slot = w / bars.size
        val barWidth = minOf(slot * 0.52f, 30f * density)
        val radius = 4f * density
        val lastIndex = bars.lastIndex

        bars.forEachIndexed { index, bar ->
            val centerX = slot * index + slot / 2f
            val left = centerX - barWidth / 2f
            val right = centerX + barWidth / 2f
            val barHeight = (bar.value / maxValue * chartH).toFloat().coerceAtLeast(if (bar.value > 0) 3f * density else 0f)
            val top = padTop + chartH - barHeight
            val paint = if (index == lastIndex) barHighlightPaint else barPaint
            if (barHeight > 0f) {
                canvas.drawRoundRect(left, top, right, padTop + chartH, radius, radius, paint)
            }
            val label = bar.label
            val textWidth = textPaint.measureText(label)
            val labelLeft = (centerX - textWidth / 2f).coerceIn(0f, w - textWidth)
            canvas.drawText(label, labelLeft, h - 4f * density, textPaint)
        }

        val peak = bars.maxOf { it.value }
        canvas.drawText(Fmt.kcal(peak), 0f, padTop - 5f * density, valuePaint)
    }
}
