package com.set.app.ui.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.set.app.domain.Fmt

/** Gráfico de linha em vidro: curva suave em gradiente branco→cinza e brilho no último ponto. */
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
        color = Color.parseColor("#24FFFFFF")
        strokeWidth = 1f * density
        pathEffect = DashPathEffect(floatArrayOf(3f * density, 5f * density), 0f)
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D4D4D8")
    }
    private val lastDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
    }
    private val lastGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#40FFFFFF")
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val linePath = Path()
    private val areaPath = Path()
    private var fillShader: LinearGradient? = null
    private var lineShader: LinearGradient? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val padLeft = 4f * density
        val padRight = 8f * density
        val padTop = 20f * density
        val baseline = h - 22f * density
        if (baseline <= padTop) return
        fillShader = LinearGradient(
            0f, padTop, 0f, baseline,
            Color.parseColor("#38FFFFFF"), Color.parseColor("#00FFFFFF"), Shader.TileMode.CLAMP
        )
        lineShader = LinearGradient(
            padLeft, 0f, w - padRight, 0f,
            Color.WHITE, Color.parseColor("#9B9BA1"), Shader.TileMode.CLAMP
        )
    }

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
        val padRight = 8f * density
        val padTop = 20f * density
        val padBottom = 22f * density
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

        val coords = points.mapIndexed { index, point -> xAt(index) to yAt(point.value) }
        val baseline = padTop + chartH

        if (points.size > 1) {
            linePath.reset()
            linePath.moveTo(coords[0].first, coords[0].second)
            for (i in 1 until coords.size) {
                val (px, py) = coords[i - 1]
                val (cx, cy) = coords[i]
                val midX = (px + cx) / 2f
                linePath.cubicTo(midX, py, midX, cy, cx, cy)
            }

            areaPath.reset()
            areaPath.addPath(linePath)
            areaPath.lineTo(coords.last().first, baseline)
            areaPath.lineTo(coords.first().first, baseline)
            areaPath.close()

            fillPaint.shader = fillShader
            canvas.drawPath(areaPath, fillPaint)
            fillPaint.shader = null

            linePaint.shader = lineShader
            canvas.drawPath(linePath, linePaint)
            linePaint.shader = null
        }

        // Pontos intermediários discretos.
        coords.forEachIndexed { index, (x, y) ->
            if (index != coords.lastIndex || points.size == 1) {
                canvas.drawCircle(x, y, 2.6f * density, dotPaint)
            }
        }

        // Último ponto com brilho.
        val (lastX, lastY) = coords.last()
        canvas.drawCircle(lastX, lastY, 9f * density, lastGlowPaint)
        canvas.drawCircle(lastX, lastY, 4.2f * density, lastDotPaint)
        canvas.drawCircle(lastX, lastY, 2f * density, dotPaint)

        canvas.drawText(Fmt.weight(rawMax), padLeft, padTop - 6f * density, valuePaint)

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
