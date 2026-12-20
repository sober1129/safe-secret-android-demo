package com.safesecret.nfcpocket

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.widget.LinearLayout

internal class WalletArtwork(context: Context, accent: Int) : LinearLayout(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        alpha = 70
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density * 0.65f
    }
    private val contour = Path()

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        val scale = resources.displayMetrics.density
        val centerX = width - 23 * scale
        val centerY = height * 0.59f
        contour.reset()
        for (band in 0..19) {
            val step = band * 5.4f * scale
            val x = 20 * scale + step * 1.19f
            val y = 14 * scale + step
            contour.moveTo(centerX - x, centerY + y * 0.25f)
            contour.cubicTo(centerX - x * 1.32f, centerY - y * 0.58f,
                centerX - x * 0.05f, centerY - y * 1.37f, centerX + x * 0.65f, centerY - y)
            contour.cubicTo(centerX + x * 1.26f, centerY - y * 0.64f,
                centerX + x * 1.31f, centerY + y * 0.66f, centerX + x * 0.41f, centerY + y)
            contour.cubicTo(centerX - x * 0.13f, centerY + y * 1.22f,
                centerX - x * 0.78f, centerY + y * 0.76f, centerX - x, centerY + y * 0.25f)
            contour.close()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawPath(contour, paint)
    }
}
