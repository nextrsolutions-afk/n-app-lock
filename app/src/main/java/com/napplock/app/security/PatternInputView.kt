package com.napplock.app.security

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Color
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.min

/**
 * Secure 3x3 swipe-pattern input. The selected node IDs are returned only to
 * the in-memory callback; this view never persists or logs the pattern.
 */
class PatternInputView(context: Context) : View(context) {
    private val selected = mutableListOf<Int>()
    private val path = Path()
    private var activeX: Float? = null
    private var activeY: Float? = null

    var onPatternComplete: ((List<Int>) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(139, 124, 255)
        style = Paint.Style.STROKE
        strokeWidth = 4f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val idlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(154, 166, 194)
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(99, 230, 190)
        style = Paint.Style.FILL
    }

    init {
        isClickable = true
        isFocusable = true
        setFilterTouchesWhenObscured(true)
        contentDescription = "Swipe across at least four dots in the three by three pattern grid"
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val desiredHeight = (220f * density).toInt()
        val height = resolveSize(desiredHeight, heightMeasureSpec)
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val spacing = gridSpacing()
        val centerX = width / 2f
        val centerY = height / 2f

        if (selected.isNotEmpty()) {
            val first = centerFor(selected.first(), centerX, centerY, spacing)
            path.reset()
            path.moveTo(first.first, first.second)
            selected.drop(1).forEach { node ->
                val point = centerFor(node, centerX, centerY, spacing)
                path.lineTo(point.first, point.second)
            }
            val x = activeX
            val y = activeY
            if (x != null && y != null) path.lineTo(x, y)
            canvas.drawPath(path, linePaint)
        }

        for (node in 1..9) {
            val point = centerFor(node, centerX, centerY, spacing)
            val chosen = node in selected
            canvas.drawCircle(
                point.first, point.second,
                if (chosen) 10f * density else 8f * density,
                if (chosen) selectedPaint else idlePaint
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                resetPattern()
                onPatternComplete?.invoke(emptyList())
                activeX = event.x
                activeY = event.y
                nearestNode(event.x, event.y)?.let(::appendNodeWithIntermediates)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                activeX = event.x
                activeY = event.y
                nearestNode(event.x, event.y)?.let(::appendNodeWithIntermediates)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                activeX = null
                activeY = null
                nearestNode(event.x, event.y)?.let(::appendNodeWithIntermediates)
                invalidate()
                onPatternComplete?.invoke(selected.toList())
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                resetPattern()
                onPatternComplete?.invoke(emptyList())
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    fun resetPattern() {
        selected.clear()
        path.reset()
        activeX = null
        activeY = null
        invalidate()
    }

    private fun gridSpacing(): Float = min(width.toFloat(), height.toFloat()).coerceAtLeast(1f) * 0.31f

    private fun centerFor(node: Int, centerX: Float, centerY: Float, spacing: Float): Pair<Float, Float> {
        val row = (node - 1) / 3
        val column = (node - 1) % 3
        return Pair(centerX + (column - 1) * spacing, centerY + (row - 1) * spacing)
    }

    private fun nearestNode(x: Float, y: Float): Int? {
        val spacing = gridSpacing()
        val centerX = width / 2f
        val centerY = height / 2f
        val radius = spacing * 0.34f
        var nearest: Int? = null
        var bestDistance = radius * radius
        for (node in 1..9) {
            val point = centerFor(node, centerX, centerY, spacing)
            val dx = x - point.first
            val dy = y - point.second
            val distance = dx * dx + dy * dy
            if (distance <= bestDistance) {
                nearest = node
                bestDistance = distance
            }
        }
        return nearest
    }

    private fun appendNodeWithIntermediates(node: Int) {
        if (node in selected) return
        val previous = selected.lastOrNull()
        if (previous != null) {
            val row1 = (previous - 1) / 3
            val col1 = (previous - 1) % 3
            val row2 = (node - 1) / 3
            val col2 = (node - 1) % 3
            val rowDelta = row2 - row1
            val colDelta = col2 - col1
            val divisor = gcd(abs(rowDelta), abs(colDelta))
            if (divisor > 1) {
                for (step in 1 until divisor) {
                    val row = row1 + rowDelta / divisor * step
                    val column = col1 + colDelta / divisor * step
                    val intermediate = row * 3 + column + 1
                    if (intermediate !in selected) selected.add(intermediate)
                }
            }
        }
        selected.add(node)
    }

    private fun gcd(a: Int, b: Int): Int =
        if (b == 0) a else gcd(b, a % b)
}
