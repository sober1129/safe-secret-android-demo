package com.safesecret.nfcpocket

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.widget.LinearLayout
import kotlin.math.ceil

internal class WalletArtwork(context: Context, artworkRes: Int) : LinearLayout(context) {
    private val artwork = requireNotNull(context.getDrawable(artworkRes))
    private val scrim = Paint()

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        if (width == 0 || height == 0) return

        val scale = maxOf(width.toFloat() / artwork.intrinsicWidth,
            height.toFloat() / artwork.intrinsicHeight)
        val imageWidth = ceil(artwork.intrinsicWidth * scale).toInt()
        val imageHeight = ceil(artwork.intrinsicHeight * scale).toInt()
        // Keep the scene's subject near the right edge when a tall card needs a crop.
        val left = width - imageWidth
        val top = (height - imageHeight) / 2
        artwork.setBounds(left, top, left + imageWidth, top + imageHeight)

        scrim.shader = LinearGradient(
            0f, 0f, width.toFloat(), 0f,
            intArrayOf(0x980B1112.toInt(), 0x620B1112, 0x140B1112),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        artwork.draw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrim)
    }
}
