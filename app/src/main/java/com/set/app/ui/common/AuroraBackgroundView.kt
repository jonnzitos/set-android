package com.set.app.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * Fundo ambiente monocromático: preto profundo com clarões suaves em branco
 * (luz atravessando vidro fumê) que servem de "luz" para os cartões de vidro.
 *
 * O gradiente é rasterizado uma única vez em um bitmap reduzido, então não há
 * custo de desenhar vários gradientes radiais a cada rolagem das telas.
 */
class AuroraBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val drawRect = Rect()
    private var cache: Bitmap? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        cache?.recycle()
        cache = buildCache(w, h)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (cache == null && width > 0 && height > 0) {
            cache = buildCache(width, height)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cache?.recycle()
        cache = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bitmap = cache ?: return
        drawRect.set(0, 0, width, height)
        canvas.drawBitmap(bitmap, null, drawRect, bitmapPaint)
    }

    private fun buildCache(w: Int, h: Int): Bitmap {
        val scale = 0.25f
        val bw = (w * scale).toInt().coerceAtLeast(1)
        val bh = (h * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val width = bw.toFloat()
        val height = bh.toFloat()

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        // Base preta profunda: quase preto no topo, preto absoluto no restante.
        paint.shader = LinearGradient(
            0f, 0f, 0f, height,
            intArrayOf(
                Color.parseColor("#080808"),
                Color.parseColor("#020202"),
                Color.parseColor("#000000")
            ),
            floatArrayOf(0f, 0.35f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, paint)

        // Clarões em branco translúcido, achatados na vertical para parecerem
        // reflexos de luz desfocados, concentrados no topo da tela.
        data class Glow(
            val fx: Float,
            val fy: Float,
            val radius: Float,
            val aspectY: Float,
            val color: Int
        )

        val glows = listOf(
            // Clarão principal no topo, à direita (luz mais forte da referência).
            Glow(0.78f, 0.09f, 0.62f, 0.55f, Color.parseColor("#26FFFFFF")),
            // Transição suave para o centro-esquerda.
            Glow(0.34f, 0.12f, 0.52f, 0.50f, Color.parseColor("#14FFFFFF")),
            // Continuidade diagonal abaixo do clarão principal.
            Glow(0.66f, 0.24f, 0.46f, 0.45f, Color.parseColor("#0FFFFFFF")),
            // Halo discreto na lateral direita.
            Glow(0.96f, 0.42f, 0.48f, 0.60f, Color.parseColor("#0AFFFFFF")),
            // Restolho de luz no canto inferior esquerdo, quase imperceptível.
            Glow(0.10f, 0.72f, 0.46f, 0.60f, Color.parseColor("#07FFFFFF"))
        )
        glows.forEach { glow ->
            drawGlow(canvas, width, height, paint, glow.fx, glow.fy, glow.radius, glow.aspectY, glow.color)
        }
        paint.shader = null
        return bitmap
    }

    private fun drawGlow(
        canvas: Canvas,
        width: Float,
        height: Float,
        paint: Paint,
        fx: Float,
        fy: Float,
        radiusFraction: Float,
        aspectY: Float,
        color: Int
    ) {
        val cx = width * fx
        val cy = height * fy
        val radius = width * radiusFraction
        val transparent = Color.argb(0, Color.red(color), Color.green(color), Color.blue(color))
        paint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(color, transparent),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        // Achata o clarão na vertical ao redor do próprio centro.
        canvas.save()
        canvas.scale(1f, aspectY, cx, cy)
        val top = cy - cy / aspectY
        val bottom = cy + (height - cy) / aspectY
        canvas.drawRect(0f, top, width, bottom, paint)
        canvas.restore()
    }
}
