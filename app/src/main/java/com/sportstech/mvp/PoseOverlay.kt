package com.sportstech.mvp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/** Dibuja esqueleto MediaPipe sobre PreviewView (FIT_CENTER, cámara frontal espejada). */
class PoseOverlay(context: Context): View(context) {
    private var points = emptyList<JointPoint>()
    private var imageWidth = 3
    private var imageHeight = 4
    private var mirror = false
    private val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(72, 241, 179); strokeWidth = 5f; style = Paint.Style.STROKE }
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 216, 92); style = Paint.Style.FILL }
    private val limbs = listOf(
        11 to 12, 11 to 23, 12 to 24, 23 to 24,
        11 to 13, 13 to 15, 12 to 14, 14 to 16,
        23 to 25, 25 to 27, 27 to 31, 24 to 26, 26 to 28, 28 to 32
    )

    fun show(p: List<JointPoint>, w: Int, h: Int, isFront: Boolean) {
        points = p; imageWidth = w.coerceAtLeast(1); imageHeight = h.coerceAtLeast(1); mirror = isFront
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (points.size < 33) return
        val scale = minOf(width.toFloat() / imageWidth, height.toFloat() / imageHeight)
        val shownW = imageWidth * scale; val shownH = imageHeight * scale
        val dx = (width - shownW) / 2f; val dy = (height - shownH) / 2f
        fun x(p: JointPoint) = dx + (if (mirror) 1f - p.x.toFloat() else p.x.toFloat()) * shownW
        fun y(p: JointPoint) = dy + p.y.toFloat() * shownH
        for ((i,j) in limbs) {
            val a = points[i]; val b = points[j]
            if (a.visibility >= 0.5 && b.visibility >= 0.5) canvas.drawLine(x(a),y(a),x(b),y(b),pathPaint)
        }
        for (index in listOf(11,12,23,24,25,26,27,28)) {
            val p = points[index]
            if (p.visibility >= 0.5) canvas.drawCircle(x(p),y(p),7f,pointPaint)
        }
    }
}
