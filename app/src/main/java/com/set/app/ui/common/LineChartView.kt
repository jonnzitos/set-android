package com.set.app.ui.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.set.app.domain.Fmt

/** Gráfico de linha minimalista, desenhado à mão para evitar dependências. */
class LineChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    data class Point(val label: String, val value: Double)

    private var points: List<Point> = emptyList()
    private var emptyText = "Sem dados suficientes"
    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6C6C73")
        textSize = 10f * scaled
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 11f * scaled
        isFakeBoldText = true
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1FFFFFFF")
        strokeWidth = density
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    fun setPoints(list: List<Point>) {
        points = list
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

        if (points.isEmpty()) {
            canvas.drawText(emptyText, 0f, h / 2f, textPaint)
            return
        }

        val padLeft = 4f * density
        val padRight = 4f * density
        val padTop = 18f * density
        val padBottom = 20f * density
        val chartW = w - padLeft - padRight
        val chartH = h - padTop - padBottom
        if (chartW <= 0f || chartH <= 0f) return

        val values = points.map { it.value }
        val rawMin = values.minOrNull() ?: 0.0
        val rawMax = values.maxOrNull() ?: 0.0
        val spread = maxOf(rawMax - rawMin, maxOf(rawMax * 0.06, 1.0))
        val minV = rawMin - spread * 0.25
        val maxV = rawMax + spread * 0.25
        val range = (maxV - minV).coerceAtLeast(0.0001)

        for (i in 0..2) {
            val y = padTop + chartH * i / 2f
            canvas.drawLine(padLeft, y, w - padRight, y, gridPaint)
        }

        val stepX = if (points.size > 1) chartW / (points.size - 1) else 0f
        fun xAt(index: Int): Float =
            if (points.size == 1) padLeft + chartW / 2f else padLeft + stepX * index

        fun yAt(value: Double): Float {
            val ratio = ((value - minV) / range).toFloat().coerceIn(0f, 1f)
            return padTop + chartH - ratio * chartH
        }

        val line = Path()
        points.forEachIndexed { index, point ->
            val x = xAt(index)
            val y = yAt(point.value)
            if (index == 0) line.moveTo(x, y) else line.lineTo(x, y)
        }

        if (points.size > 1) {
            val area = Path(line)
            area.lineTo(xAt(points.size - 1), padTop + chartH)
            area.lineTo(xAt(0), padTop + chartH)
            area.close()
            fillPaint.shader = LinearGradient(
                0f, padTop, 0f, padTop + chartH,
                0x33FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP
            )
            canvas.drawPath(area, fillPaint)
            fillPaint.shader = null
            canvas.drawPath(line, linePaint)
        }

        points.forEachIndexed { index, point ->
            canvas.drawCircle(xAt(index), yAt(point.value), 3f * density, dotPaint)
        }

        canvas.drawText(Fmt.weight(rawMax), padLeft, padTop - 5f * density, valuePaint)

        val indices = when {
            points.size <= 4 -> points.indices.toList()
            else -> listOf(0, points.size / 2, points.size - 1)
        }.distinct()
        indices.forEach { index ->
            val label = points[index].label
            val textWidth = textPaint.measureText(label)
            val left = (xAt(index) - textWidth / 2f).coerceIn(0f, w - textWidth)
            canvas.drawText(label, left, h - 4f * density, textPaint)
        }
    }
}
