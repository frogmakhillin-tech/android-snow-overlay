package com.example.snowoverlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class SnowOverlayView(context: Context) : View(context) {

    enum class Mode { PASS_THROUGH, ERASE, EDIT_SHELVES }
    enum class ShelfShape { ROUNDED_RECT, RECT, OVAL }

    private data class Flake(
        var x: Float,
        var y: Float,
        val r: Float,
        val baseVy: Float,
        var phase: Float,
        val alpha: Int
    )

    private class Shelf(
        var left: Float,
        var top: Float,
        var width: Float,
        var height: Float,
        var shape: ShelfShape,
        val binSize: Float
    ) {
        var bins = FloatArray(max(1, (width / binSize).toInt() + 1))
        val right: Float get() = left + width
        val bottom: Float get() = top + height

        fun resize(newW: Float, newH: Float) {
            width = newW.coerceIn(70f, 500f)
            height = newH.coerceIn(50f, 400f)
            val newCount = max(1, (width / binSize).toInt() + 1)
            val newBins = FloatArray(newCount)
            for (i in 0 until min(bins.size, newCount)) {
                newBins[i] = bins[i]
            }
            bins = newBins
        }
    }

    var currentMode: Mode = Mode.PASS_THROUGH
        set(value) {
            field = value
            if (value != Mode.EDIT_SHELVES) selectedShelf = null
            invalidate()
        }

    var showShelves: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var flakeCount: Int = 180
        set(value) {
            field = value.coerceIn(30, 450)
            syncFlakes()
        }

    var speedMultiplier: Float = 1.2f
        set(value) {
            field = value.coerceIn(0.4f, 3.0f)
        }

    private val flakePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val pilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val shelfFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(55, 125, 211, 252)
        style = Paint.Style.FILL
    }

    private val shelfStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 186, 230, 253)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    private val selectedStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(255, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }

    private val flakes = mutableListOf<Flake>()
    private val shelves = mutableListOf<Shelf>()
    private val binSize = 8f
    private var groundBins = FloatArray(0)
    private val maxGroundSnow = 240f
    private val maxShelfSnow = 54f
    private val pilePath = Path()

    private var draggedShelf: Shelf? = null
    private var selectedShelf: Shelf? = null
    private var dragOffsetX = 0f
    private var dragOffsetY = 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val count = max(1, (w / binSize).toInt() + 1)
        groundBins = FloatArray(count)
        flakes.clear()
        syncFlakes(randomY = true)
    }

    private fun syncFlakes(randomY: Boolean = false) {
        if (width == 0 || height == 0) return
        while (flakes.size < flakeCount) {
            flakes.add(createFlake(randomY = randomY))
        }
        while (flakes.size > flakeCount) {
            flakes.removeAt(flakes.lastIndex)
        }
    }

    private fun createFlake(randomY: Boolean): Flake {
        val r = 3.5f + Random.nextFloat() * 5.5f
        return Flake(
            x = Random.nextFloat() * max(1, width),
            y = if (randomY) Random.nextFloat() * max(1, height) else -20f,
            r = r,
            baseVy = 2.6f + r * 0.5f,
            phase = Random.nextFloat() * 6.28f,
            alpha = 200 + Random.nextInt(56)
        )
    }

    fun clearShelves() {
        shelves.clear()
        selectedShelf = null
        invalidate()
    }

    fun autoPlaceShelves() {
        if (width == 0 || height == 0) return
        shelves.clear()
        val cols = 4
        val rows = 4
        val marginX = width * 0.08f
        val marginTop = height * 0.14f
        val usableW = width - marginX * 2f
        val usableH = height * 0.56f
        val cellW = usableW / cols
        val cellH = usableH / rows
        val shelfW = cellW * 0.72f
        val shelfH = cellH * 0.55f

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val left = marginX + c * cellW + (cellW - shelfW) / 2f
                val top = marginTop + r * cellH + (cellH - shelfH) / 2f
                shelves.add(Shelf(left, top, shelfW, shelfH, ShelfShape.ROUNDED_RECT, binSize))
            }
        }
        selectedShelf = shelves.firstOrNull()
        invalidate()
    }

    fun resizeSelectedShelf(dw: Float, dh: Float) {
        val target = selectedShelf ?: shelves.lastOrNull() ?: return
        target.resize(target.width + dw, target.height + dh)
        invalidate()
    }

    fun cycleSelectedShelfShape() {
        val target = selectedShelf ?: shelves.lastOrNull() ?: return
        val shapes = ShelfShape.entries
        target.shape = shapes[(target.shape.ordinal + 1) % shapes.size]
        invalidate()
    }

    private fun addSnowToBin(bins: FloatArray, idx: Int, amount: Float, maxVal: Float, isShelf: Boolean) {
        // Плавне сповільнення росту біля ліміту (без різкого плоского зрізу)
        val ratio = (bins[idx] / maxVal).coerceIn(0f, 1f)
        val growth = amount * (1f - ratio * 0.85f)
        bins[idx] = (bins[idx] + growth).coerceAtMost(maxVal)

        // Осипання на сусідні стовпчики для округлої гірки
        val maxSlope = if (isShelf) 2.8f else 3.5f
        if (idx > 0 && bins[idx] - bins[idx - 1] > maxSlope) {
            val diff = (bins[idx] - bins[idx - 1]) * 0.4f
            bins[idx] -= diff
            bins[idx - 1] = min(maxVal, bins[idx - 1] + diff)
        }
        if (idx < bins.size - 1 && bins[idx] - bins[idx + 1] > maxSlope) {
            val diff = (bins[idx] - bins[idx + 1]) * 0.4f
            bins[idx] -= diff
            bins[idx + 1] = min(maxVal, bins[idx + 1] + diff)
        }

        // На краях поличок сніг плавно спадає, щоб не було різкого обриву
        if (isShelf && bins.size >= 4) {
            bins[0] = min(bins[0], bins[1] * 0.45f)
            bins[bins.lastIndex] = min(bins[bins.lastIndex], bins[bins.lastIndex - 1] * 0.45f)
        }
    }

    private fun isKeyboardVisible(): Boolean {
        return rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        syncFlakes()
        val shelvesVisible = showShelves && !isKeyboardVisible()

        for (i in flakes.indices) {
            val f = flakes[i]
            f.phase += 0.04f
            f.x += sin(f.phase) * 0.85f
            f.y += f.baseVy * speedMultiplier

            if (f.x < 0) f.x += width
            if (f.x > width) f.x -= width

            var landed = false

            if (shelvesVisible) {
                for (s in shelves) {
                    if (f.x >= s.left && f.x <= s.right) {
                        val idx = min(s.bins.size - 1, max(0, ((f.x - s.left) / binSize).toInt()))
                        val surfaceY = s.top - s.bins[idx]
                        if (f.y >= surfaceY && f.y <= s.top + 12f) {
                            addSnowToBin(s.bins, idx, f.r * 1.15f, maxShelfSnow, isShelf = true)
                            landed = true
                            break
                        }
                    }
                }
            }

            if (!landed) {
                val binIdx = min(groundBins.size - 1, max(0, (f.x / binSize).toInt()))
                val groundY = height - groundBins[binIdx]
                if (f.y >= groundY) {
                    addSnowToBin(groundBins, binIdx, f.r * 1.25f, maxGroundSnow, isShelf = false)
                    landed = true
                }
            }

            if (landed || f.y > height + 20f) {
                flakes[i] = createFlake(randomY = false)
                continue
            }

            flakePaint.alpha = f.alpha
            canvas.drawCircle(f.x, f.y, f.r, flakePaint)
        }

        if (shelvesVisible) {
            for (s in shelves) {
                if (currentMode == Mode.EDIT_SHELVES) {
                    val rect = RectF(s.left, s.top, s.right, s.bottom)
                    val stroke = if (s === selectedShelf) selectedStrokePaint else shelfStrokePaint
                    when (s.shape) {
                        ShelfShape.ROUNDED_RECT -> {
                            canvas.drawRoundRect(rect, 20f, 20f, shelfFillPaint)
                            canvas.drawRoundRect(rect, 20f, 20f, stroke)
                        }
                        ShelfShape.RECT -> {
                            canvas.drawRect(rect, shelfFillPaint)
                            canvas.drawRect(rect, stroke)
                        }
                        ShelfShape.OVAL -> {
                            canvas.drawOval(rect, shelfFillPaint)
                            canvas.drawOval(rect, stroke)
                        }
                    }
                }
                drawSmoothPile(canvas, s.bins, s.left, s.top + 3f)
            }
        }

        drawSmoothPile(canvas, groundBins, 0f, height.toFloat())

        postInvalidateOnAnimation()
    }

    private fun drawSmoothPile(canvas: Canvas, bins: FloatArray, startX: Float, baseY: Float) {
        if (bins.size < 2) return
        pilePath.reset()
        pilePath.moveTo(startX, baseY)
        var prevX = startX
        var prevY = baseY - bins[0]
        pilePath.lineTo(prevX, prevY)

        for (i in 1 until bins.size) {
            val curX = startX + i * binSize
            val curY = baseY - bins[i]
            val midX = (prevX + curX) * 0.5f
            val midY = (prevY + curY) * 0.5f
            pilePath.quadTo(prevX, prevY, midX, midY)
            prevX = curX
            prevY = curY
        }
        pilePath.lineTo(prevX, prevY)
        pilePath.lineTo(startX + (bins.size - 1) * binSize, baseY)
        pilePath.close()
        canvas.drawPath(pilePath, pilePaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (currentMode) {
            Mode.ERASE -> {
                if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                    eraseSnowAt(event.x, event.y, radius = 85f)
                    return true
                }
            }
            Mode.EDIT_SHELVES -> {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        val hit = shelves.lastOrNull {
                            event.x in it.left..it.right && event.y in it.top..it.bottom
                        }
                        if (hit != null) {
                            selectedShelf = hit
                            draggedShelf = hit
                            dragOffsetX = event.x - hit.left
                            dragOffsetY = event.y - hit.top
                        } else {
                            val w = 180f
                            val h = 110f
                            val newShelf = Shelf(
                                left = (event.x - w / 2f).coerceIn(0f, max(0f, width - w)),
                                top = (event.y - h / 2f).coerceIn(0f, max(0f, height - h)),
                                width = w,
                                height = h,
                                shape = ShelfShape.ROUNDED_RECT,
                                binSize = binSize
                            )
                            shelves.add(newShelf)
                            selectedShelf = newShelf
                            draggedShelf = newShelf
                            dragOffsetX = w / 2f
                            dragOffsetY = h / 2f
                        }
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        draggedShelf?.let { s ->
                            s.left = (event.x - dragOffsetX).coerceIn(0f, max(0f, width - s.width))
                            s.top = (event.y - dragOffsetY).coerceIn(0f, max(0f, height - s.height))
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        draggedShelf = null
                        return true
                    }
                }
            }
            Mode.PASS_THROUGH -> Unit
        }
        return super.onTouchEvent(event)
    }

    private fun eraseSnowAt(x: Float, y: Float, radius: Float) {
        if (showShelves && !isKeyboardVisible()) {
            for (s in shelves) {
                if (x + radius < s.left || x - radius > s.right) continue
                if (y + radius < s.top - maxShelfSnow || y - radius > s.top + 30f) continue
                for (i in s.bins.indices) {
                    val bx = s.left + i * binSize
                    val by = s.top - s.bins[i] * 0.5f
                    val dist = hypot(bx - x, by - y)
                    if (dist < radius && s.bins[i] > 0f) {
                        val factor = 1f - dist / radius
                        s.bins[i] = max(0f, s.bins[i] - factor * 30f)
                    }
                }
            }
        }

        if (y + radius >= height - maxGroundSnow) {
            val start = max(0, ((x - radius) / binSize).toInt())
            val end = min(groundBins.size - 1, ((x + radius) / binSize).toInt())
            for (i in start..end) {
                val bx = i * binSize
                val by = height - groundBins[i] * 0.5f
                val dist = hypot(bx - x, by - y)
                if (dist < radius && groundBins[i] > 0f) {
                    val factor = 1f - dist / radius
                    groundBins[i] = max(0f, groundBins[i] - factor * 40f)
                }
            }
        }
    }
}
