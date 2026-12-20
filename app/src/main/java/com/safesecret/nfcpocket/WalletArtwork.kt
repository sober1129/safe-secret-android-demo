package com.safesecret.nfcpocket

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.widget.LinearLayout

internal class WalletArtwork(context: Context) : LinearLayout(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x28FFFFFF
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density
    }
    private val path = Path()

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val width = width.toFloat()
        val height = height.toFloat()
        for (line in 0..7) {
            val offset = line * width * 0.055f
            path.reset()
            path.moveTo(width * 0.55f + offset, -height * 0.12f)
            path.cubicTo(
                width * 0.45f + offset, height * 0.48f,
                width * 1.03f + offset, height * 0.27f,
                width * 0.69f + offset, height * 1.15f,
            )
            canvas.drawPath(path, paint)
        }
    }
}
