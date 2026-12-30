package org.lineageos.pcsmartpointer.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.hypot
import org.lineageos.pcsmartpointer.R
import org.lineageos.pcsmartpointer.Target
import org.lineageos.pcsmartpointer.TargetKind

/**
 * The frozen screen: the screenshot, dimmed except for what is picked, the thing under the pointer
 * outlined. A click picks or unpicks what is under it, a drag picks the area dragged over, a click on
 * nothing closes. Everything is kept in screen pixels and drawn shifted by where this view is on the
 * screen, so it lines up even if a bar stays over part of the window.
 *
 * With [isSingleRegion] (the area tool) there are no things to pick: a new drag replaces the area, a click
 * inside it does nothing, and the pointer is a crosshair.
 */
class SelectionView(
    context: Context,
    private val screenshot: Bitmap?,
    private val listener: Listener,
    private val isSingleRegion: Boolean = false,
) : View(context) {

    interface Listener {
        fun onSelectionChanged(selection: List<Target>)

        fun onEmptyClick()

        fun onTooMany()
    }

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val corner = 6 * density
    private val outset = 2 * density
    private val minRegion = 12 * density

    private val dimColor = context.getColor(R.color.dim)
    private val hoverPaint = buildStroke(context.getColor(R.color.hover), 2 * density)
    private val selectionPaint = buildStroke(context.getColor(R.color.selection), 3 * density)
    private val regionFill = Paint().apply { color = context.getColor(R.color.selection); alpha = 40 }
    private val crosshair: PointerIcon? =
        PointerIcon.getSystemIcon(context, PointerIcon.TYPE_CROSSHAIR).takeIf { isSingleRegion }

    private val origin = IntArray(2)
    private var targets: List<Target> = emptyList()
    private val selected = mutableListOf<Target>()
    private var hovered: Target? = null

    private var downX = 0f
    private var downY = 0f
    private var isDragging = false
    private var region: RectF? = null

    fun setTargets(list: List<Target>) {
        targets = list.filter(Target::isPlaced)
        invalidate()
    }

    /**
     * Picks what is at the pointer's place when the pointer was opened, if nothing is picked yet, and
     * outlines it at once. A thing that fills most of the screen (a page or a list with a description, under
     * a pointer resting on empty space) is only outlined: picked, it would cut the dim out of the whole
     * screen and its outline would sit on the screen edge, so the screen looked neither dimmed nor picked.
     */
    fun preselectAt(x: Float, y: Float) {
        if (selected.isNotEmpty()) return
        val target = findTargetAt(x, y) ?: return
        hovered = target
        if (target.area > findScreenArea() * MAX_PRESELECT_SHARE) return invalidate()
        toggle(target)
    }

    private fun findScreenArea(): Float {
        val shot = screenshot ?: return width.toFloat() * height.toFloat()
        return shot.width.toFloat() * shot.height.toFloat()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        getLocationOnScreen(origin)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(-origin[0].toFloat(), -origin[1].toFloat())
        screenshot?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        drawDim(canvas)
        hovered?.takeIf { it !in selected }?.let { drawOutline(canvas, it.bounds, hoverPaint) }
        selected.forEach { drawOutline(canvas, it.bounds, selectionPaint) }
        region?.let {
            canvas.drawRoundRect(it, corner, corner, regionFill)
            drawOutline(canvas, it, selectionPaint)
        }
        canvas.restore()
    }

    private fun drawDim(canvas: Canvas) {
        canvas.save()
        (selected.map { it.bounds } + listOfNotNull(region)).forEach { canvas.clipOutRect(it) }
        canvas.drawColor(dimColor)
        canvas.restore()
    }

    private fun drawOutline(canvas: Canvas, bounds: RectF, paint: Paint) {
        val box = RectF(bounds).apply { inset(-outset, -outset) }
        canvas.drawRoundRect(box, corner, corner, paint)
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val target = findTargetAt(toScreenX(event), toScreenY(event))
        if (target != hovered) {
            hovered = target
            invalidate()
        }
        return true
    }

    override fun onResolvePointerIcon(event: MotionEvent, pointerIndex: Int): PointerIcon? =
        crosshair ?: super.onResolvePointerIcon(event, pointerIndex)

    override fun onTouchEvent(event: MotionEvent): Boolean {
        TOUCH_HANDLERS[event.actionMasked]?.invoke(this, toScreenX(event), toScreenY(event))
        return true
    }

    private fun onDown(x: Float, y: Float) {
        downX = x
        downY = y
        isDragging = false
        region = null
    }

    private fun onMove(x: Float, y: Float) {
        isDragging = isDragging || hypot(x - downX, y - downY) > touchSlop
        if (!isDragging) return
        region = RectF(minOf(downX, x), minOf(downY, y), maxOf(downX, x), maxOf(downY, y))
        invalidate()
    }

    private fun onUp(x: Float, y: Float) {
        val dragged = region.takeIf { isDragging }
        onCancel(x, y)
        if (dragged != null) return finishRegion(dragged)
        if (isSingleRegion && selected.any { it.hasPoint(x, y) }) return
        findTargetAt(x, y)?.let(::toggle) ?: listener.onEmptyClick()
    }

    @Suppress("UNUSED_PARAMETER")
    private fun onCancel(x: Float, y: Float) {
        isDragging = false
        region = null
        invalidate()
    }

    private fun finishRegion(box: RectF) {
        if (box.width() < minRegion || box.height() < minRegion) return
        if (isSingleRegion) selected.clear()
        toggle(Target(TargetKind.REGION, box))
    }

    private fun toggle(target: Target) {
        if (selected.remove(target)) return notifyChanged()
        if (selected.size >= MAX_SELECTION) return listener.onTooMany()
        selected += target
        notifyChanged()
    }

    private fun notifyChanged() {
        invalidate()
        listener.onSelectionChanged(selected.toList())
    }

    /** The smallest thing under the point: the word's view rather than the list holding it. */
    private fun findTargetAt(x: Float, y: Float): Target? =
        targets.filter { it.hasPoint(x, y) }.minByOrNull { it.area }

    private fun toScreenX(event: MotionEvent): Float = event.x + origin[0]

    private fun toScreenY(event: MotionEvent): Float = event.y + origin[1]

    private fun buildStroke(color: Int, width: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = width
        }

    companion object {
        /** As on a Googlebook. */
        const val MAX_SELECTION = 10

        /** The largest share of the screen picked by itself on open. */
        private const val MAX_PRESELECT_SHARE = 0.5f

        private val TOUCH_HANDLERS: Map<Int, (SelectionView, Float, Float) -> Unit> = mapOf(
            MotionEvent.ACTION_DOWN to SelectionView::onDown,
            MotionEvent.ACTION_MOVE to SelectionView::onMove,
            MotionEvent.ACTION_UP to SelectionView::onUp,
            MotionEvent.ACTION_CANCEL to SelectionView::onCancel,
        )
    }
}
