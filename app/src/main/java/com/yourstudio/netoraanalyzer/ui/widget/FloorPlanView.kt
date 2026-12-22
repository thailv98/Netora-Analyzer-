package com.yourstudio.netoraanalyzer.ui.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.core.content.ContextCompat
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.model.HeatmapPoint
import com.yourstudio.netoraanalyzer.model.HeatmapProject
import kotlin.math.hypot
import kotlin.math.min

/** Zoomable floor plan with its heatmap. Reports taps in plan coordinates from 0 to 1. */
class FloorPlanView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onSpotTap: (x: Float, y: Float) -> Unit = { _, _ -> }
    var onPointTap: (HeatmapPoint) -> Unit = {}

    private var project: HeatmapProject? = null
    private var plan: Bitmap? = null
    private var heat: Bitmap? = null

    private val painter = HeatmapPainter(context)
    private val density = resources.displayMetrics.density
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3 * density
        color = ContextCompat.getColor(context, R.color.primary)
    }

    /** Where a measurement is running, if any. */
    private var marker: PointF? = null

    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private val area = RectF()

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            tap(e.x, e.y)
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            panX -= distanceX
            panY -= distanceY
            invalidateArea()
            return true
        }
    })

    private val scaling = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val before = zoom
            zoom = (zoom * detector.scaleFactor).coerceIn(1f, MAX_ZOOM)
            // Keeps the spot between the fingers in place.
            val factor = zoom / before
            val fromCenterX = detector.focusX - width / 2f
            val fromCenterY = detector.focusY - height / 2f
            panX = fromCenterX - (fromCenterX - panX) * factor
            panY = fromCenterY - (fromCenterY - panY) * factor
            invalidateArea()
            return true
        }
    })

    init {
        contentDescription = context.getString(R.string.heatmap_description)
    }

    fun show(project: HeatmapProject, plan: Bitmap?, heat: Bitmap?) {
        this.project = project
        this.plan = plan
        this.heat = heat
        invalidateArea()
    }

    fun setMarker(x: Float?, y: Float?) {
        marker = if (x != null && y != null) PointF(x, y) else null
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = invalidateArea()

    /** Fits the plan into the view, then applies zoom and pan without losing it off screen. */
    private fun invalidateArea() {
        val project = project ?: return
        if (width == 0 || height == 0) return
        val scale = min(width / project.planWidth.toFloat(), height / project.planHeight.toFloat()) * zoom
        val w = project.planWidth * scale
        val h = project.planHeight * scale
        val slackX = maxOf(0f, (w - width) / 2)
        val slackY = maxOf(0f, (h - height) / 2)
        panX = panX.coerceIn(-slackX, slackX)
        panY = panY.coerceIn(-slackY, slackY)
        val left = (width - w) / 2 + panX
        val top = (height - h) / 2 + panY
        area.set(left, top, left + w, top + h)
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility") // Taps go through performClick in tap().
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaling.onTouchEvent(event)
        if (!scaling.isInProgress) gestures.onTouchEvent(event)
        return true
    }

    private fun tap(x: Float, y: Float) {
        performClick()
        val points = project?.points ?: return
        val hit = points.minByOrNull { distanceTo(it, x, y) }
        if (hit != null && distanceTo(hit, x, y) <= TOUCH_RADIUS * density) {
            onPointTap(hit)
        } else if (area.contains(x, y)) {
            onSpotTap((x - area.left) / area.width(), (y - area.top) / area.height())
        }
    }

    private fun distanceTo(point: HeatmapPoint, x: Float, y: Float) =
        hypot(area.left + point.x * area.width() - x, area.top + point.y * area.height() - y)

    override fun onDraw(canvas: Canvas) {
        val project = project ?: return
        painter.drawMap(canvas, area, plan, heat)
        project.points.forEach {
            painter.drawPoint(
                canvas, area.left + it.x * area.width(), area.top + it.y * area.height(), POINT_RADIUS * density, it
            )
        }
        marker?.let {
            val x = area.left + it.x * area.width()
            val y = area.top + it.y * area.height()
            canvas.drawCircle(x, y, 18 * density, markerPaint)
            canvas.drawCircle(x, y, 3 * density, markerPaint)
        }
    }

    private companion object {
        const val MAX_ZOOM = 6f
        const val POINT_RADIUS = 14
        const val TOUCH_RADIUS = 20
    }
}
