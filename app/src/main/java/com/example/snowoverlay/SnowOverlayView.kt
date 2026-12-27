package com.example.snowoverlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class SnowOverlayView(context: Context) : View(context) {

    private data class Flake(
        var x: Float,
        var y: Float,
        val r: Float,
        val vy: Float,
        var phase: Float,
        val alpha: Int
    )

    private val flakePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val pilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 240, 248, 255)
        style = Paint.Style.FILL
    }

    private val flakes = mutableListOf<Flake>()
    private val binSize = 8f
    private var groundBins = FloatArray(0)
    private val maxGroundSnow = 180f
    private val pilePath = Path()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val count = max(1, (w / binSize).toInt() + 1)
        groundBins = FloatArray(count)
        flakes.clear()
        repeat(120) {
            flakes.add(createFlake(randomY = true))
        }
    }

    private fun createFlake(randomY: Boolean): Flake {
        val r = 3f + Random.nextFloat() * 5f
        return Flake(
            x = Random.nextFloat() * max(1, width),
            y = if (randomY) Random.nextFloat() * max(1, height) else -20f,
            r = r,
            vy = 2.5f + r * 0.45f,
            phase = Random.nextFloat() * 6.28f,
            alpha = 140 + Random.nextInt(115)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        for (i in flakes.indices) {
            val f = flakes[i]
            f.phase += 0.04f
            f.x += sin(f.phase) * 0.8f
            f.y += f.vy

            if (f.x < 0) f.x += width
            if (f.x > width) f.x -= width

            val binIdx = min(groundBins.size - 1, max(0, (f.x / binSize).toInt()))
            val groundY = height - groundBins[binIdx]

            if (f.y >= groundY) {
                groundBins[binIdx] = min(maxGroundSnow, groundBins[binIdx] + f.r * 0.5f)
                flakes[i] = createFlake(randomY = false)
                continue
            }

            flakePaint.alpha = f.alpha
            canvas.drawCircle(f.x, f.y, f.r, flakePaint)
        }

        // Малюємо сніговий замет внизу екрана
        pilePath.reset()
        pilePath.moveTo(0f, height.toFloat())
        for (i in groundBins.indices) {
            pilePath.lineTo(i * binSize, height - groundBins[i])
        }
        pilePath.lineTo(width.toFloat(), height.toFloat())
        pilePath.close()
        canvas.drawPath(pilePath, pilePaint)

        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
            eraseSnowAt(event.x, event.y, radius = 70f)
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun eraseSnowAt(x: Float, y: Float, radius: Float) {
        if (y + radius < height - maxGroundSnow) return
        val start = max(0, ((x - radius) / binSize).toInt())
        val end = min(groundBins.size - 1, ((x + radius) / binSize).toInt())
        for (i in start..end) {
            val bx = i * binSize
            val by = height - groundBins[i] * 0.5f
            val dist = hypot(bx - x, by - y)
            if (dist < radius && groundBins[i] > 0f) {
                val factor = 1f - dist / radius
                groundBins[i] = max(0f, groundBins[i] - factor * 35f)
            }
        }
    }
}
