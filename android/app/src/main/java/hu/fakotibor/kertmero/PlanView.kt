package hu.fakotibor.kertmero

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.View

/** A rajz kirajzolása vászonra; ezt használja a képernyő és a PDF is. */
object Painter {
    fun draw(canvas: Canvas, scene: Scene, width: Float, height: Float) {
        val scale = minOf(width / scene.w, height / scene.h).toFloat()
        if (scale <= 0) return
        canvas.save()
        canvas.translate((width - scene.w.toFloat() * scale) / 2, (height - scene.h.toFloat() * scale) / 2)
        fun x(v: Double) = ((v - scene.x) * scale).toFloat()
        fun y(v: Double) = ((v - scene.y) * scale).toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fun fillAndStroke(fill: Int?, stroke: Int?, w: Double, shape: () -> Unit) {
            if (fill != null) { paint.style = Paint.Style.FILL; paint.color = fill; shape() }
            if (stroke != null) { paint.style = Paint.Style.STROKE; paint.color = stroke; paint.strokeWidth = (w * scale).toFloat(); shape() }
        }
        for (i in scene.items) when (i) {
            is Item.Poly -> {
                val path = Path()
                i.pts.forEachIndexed { k, p -> if (k == 0) path.moveTo(x(p.first), y(p.second)) else path.lineTo(x(p.first), y(p.second)) }
                if (i.closed) path.close()
                fillAndStroke(i.fill, i.stroke, i.width) { canvas.drawPath(path, paint) }
            }
            is Item.Circle -> fillAndStroke(i.fill, i.stroke, i.width) {
                canvas.drawCircle(x(i.x), y(i.y), (i.r * scale).toFloat(), paint)
            }
            is Item.Label -> {
                paint.style = Paint.Style.FILL
                paint.color = i.color
                paint.textSize = (i.size * scale).toFloat()
                paint.typeface = if (i.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                paint.textAlign = if (i.center) Paint.Align.CENTER else Paint.Align.LEFT
                canvas.drawText(i.text, x(i.x), y(i.y), paint)
            }
        }
        canvas.restore()
    }
}

class PlanView(context: Context) : View(context) {
    var project: Project? = null
        set(value) { field = value; invalidate() }

    override fun onDraw(canvas: Canvas) {
        val scene = project?.let { Drawing.build(it, true) } ?: return
        canvas.drawColor(Drawing.WHITE)
        Painter.draw(canvas, scene, width.toFloat(), height.toFloat())
    }
}
