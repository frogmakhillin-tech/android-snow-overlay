package com.example.snowoverlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class SnowOverlayView(context: Context) : View(context) {

    enum class Mode { PASS_THROUGH, ERASE, EDIT_SHELVES }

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
        val width: Float,
        val height: Float,
        val binSize: Float
    ) {
        val bins = FloatArray(max(1, (width / binSize).toInt() + 1))
        val right: Float get() = left + width
        val bottom: Float get() = top + height
    }

    var currentMode: Mode = Mode.PASS_THROUGH
        set(value) {
            field = value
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

    private val flakes = mutableListOf<Flake>()
    private val shelves = mutableListOf<Shelf>()
    private val binSize = 8f
    private var groundBins = FloatArray(0)
    private val maxGroundSnow = 220f
    private val maxShelfSnow = 48f
    private val pilePath = Path()

    private var draggedShelf: Shelf? = null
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
        invalidate()
    }

    fun clearAllSnow() {
        groundBins.fill(0f)
        for (s in shelves) s.bins.fill(0f)
        invalidate()
    }

    private fun addSnowToBin(bins: FloatArray, idx: Int, amount: Float, maxVal: Float) {
        bins[idx] = min(maxVal, bins[idx] + amount)
        if (idx > 0 && bins[idx] - bins[idx - 1] > 4f) {
            val diff = (bins[idx] - bins[idx - 1]) * 0.35f
            bins[idx] -= diff
            bins[idx - 1] = min(maxVal, bins[idx - 1] + diff)
        }
        if (idx < bins.size - 1 && bins[idx] - bins[idx + 1] > 4f) {
            val diff = (bins[idx] - bins[idx + 1]) * 0.35f
            bins[idx] -= diff
            bins[idx + 1] = min(maxVal, bins[idx + 1] + diff)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        syncFlakes()

        for (i in flakes.indices) {
            val f = flakes[i]
            f.phase += 0.04f
            f.x += sin(f.phase) * 0.85f
            f.y += f.baseVy * speedMultiplier

            if (f.x < 0) f.x += width
            if (f.x > width) f.x -= width

            var landed = false

            // Перевірка поличок/квадратиків
            if (showShelves) {
                for (s in shelves) {
                    if (f.x >= s.left && f.x <= s.right) {
                        val idx = min(s.bins.size - 1, max(0, ((f.x - s.left) / binSize).toInt()))
                        val surfaceY = s.top - s.bins[idx]
                        if (f.y >= surfaceY && f.y <= s.top + 12f) {
                            addSnowToBin(s.bins, idx, f.r * 1.15f, maxShelfSnow)
                            landed = true
                            break
                        }
                    }
                }
            }

            // Перевірка низу екрана
            if (!landed) {
                val binIdx = min(groundBins.size - 1, max(0, (f.x / binSize).toInt()))
                val groundY = height - groundBins[binIdx]
                if (f.y >= groundY) {
                    addSnowToBin(groundBins, binIdx, f.r * 1.25f, maxGroundSnow)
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

        // Малюємо полички (видимі рамки тільки в режимі редагування) та сніг на них
        if (showShelves) {
            for (s in shelves) {
                if (currentMode == Mode.EDIT_SHELVES) {
                    val rect = RectF(s.left, s.top, s.right, s.bottom)
                    canvas.drawRoundRect(rect, 16f, 16f, shelfFillPaint)
                    canvas.drawRoundRect(rect, 16f, 16f, shelfStrokePaint)
                }
                drawPile(canvas, s.bins, s.left, s.top + 2f)
            }
        }

        // Малюємо сніговий замет внизу екрана
        drawPile(canvas, groundBins, 0f, height.toFloat())

        postInvalidateOnAnimation()
    }

    private fun drawPile(canvas: Canvas, bins: FloatArray, startX: Float, baseY: Float) {
        if (bins.isEmpty()) return
        pilePath.reset()
        pilePath.moveTo(startX, baseY)
        for (i in bins.indices) {
            pilePath.lineTo(startX + i * binSize, baseY - bins[i])
        }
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
                                binSize = binSize
                            )
                            shelves.add(newShelf)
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
        // Очищення на поличках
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

        // Очищення внизу екрана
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
