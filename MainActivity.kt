package com.example.runnerrush

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.MotionEvent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
        setContentView(RunnerGameView())
    }
}

private data class Thing(
    var lane: Int,
    var y: Float,
    val coin: Boolean,
    val kind: Int
)

private class RunnerGameView : View {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val things = mutableListOf<Thing>()
    private var lastFrame = 0L
    private var lastSpawn = 0f
    private var lane = 1
    private var playerY = 0f
    private var jumpTime = 0f
    private var slideTime = 0f
    private var score = 0
    private var coins = 0
    private var speed = 420f
    private var running = false
    private var gameOver = false
    private var started = false
    private var best = 0
    private var downX = 0f
    private var downY = 0f
    private var screenW = 0f
    private var screenH = 0f
    private var roadTop = 0f
    private var roadBottom = 0f
    private var playerRect = RectF()

    constructor(context: android.content.Context) : super(context) {
        isFocusable = true
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
    }

    private fun color(c: Int) { p.color = c; p.style = Paint.Style.FILL }
    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int, center: Boolean = false) {
        color(col)
        p.textSize = size
        p.typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        p.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        c.drawText(s, x, y, p)
        p.textAlign = Paint.Align.LEFT
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        screenW = width.toFloat()
        screenH = height.toFloat()
        if (screenW <= 0f || screenH <= 0f) return
        if (lastFrame == 0L) lastFrame = SystemClock.uptimeMillis()
        val now = SystemClock.uptimeMillis()
        val dt = min(0.04f, (now - lastFrame) / 1000f)
        lastFrame = now

        if (running && !gameOver) updateGame(dt)
        drawWorld(canvas)
        if (!started) drawStart(canvas)
        else if (gameOver) drawGameOver(canvas)
        else drawHud(canvas)

        postInvalidateOnAnimation()
    }

    private fun updateGame(dt: Float) {
        score += (dt * speed / 16f).toInt()
        speed = min(900f, speed + dt * 7f)
        lastSpawn += dt
        if (lastSpawn > max(0.48f, 1.12f - (speed - 420f) / 900f)) {
            lastSpawn = 0f
            val l = Random.nextInt(0, 3)
            val isCoin = Random.nextFloat() < 0.48f
            val kind = if (isCoin) 0 else Random.nextInt(1, 4)
            things.add(Thing(l, -80f, isCoin, kind))
            if (isCoin && Random.nextFloat() < 0.55f) {
                things.add(Thing((l + 1) % 3, -180f, true, 0))
            }
        }

        jumpTime = max(0f, jumpTime - dt)
        slideTime = max(0f, slideTime - dt)
        val iterator = things.iterator()
        while (iterator.hasNext()) {
            val t = iterator.next()
            t.y += speed * dt
            if (t.y > screenH + 100f) iterator.remove()
            else if (t.lane == lane && t.y > screenH * 0.72f && t.y < screenH * 0.88f) {
                if (t.coin) {
                    coins++
                    score += 25
                    iterator.remove()
                } else {
                    val avoided = (t.kind == 1 && jumpTime > 0.12f) ||
                            (t.kind == 2 && slideTime > 0.12f)
                    if (!avoided) {
                        gameOver = true
                        running = false
                        best = max(best, score)
                    } else {
                        iterator.remove()
                    }
                }
            }
        }
    }

    private fun drawWorld(c: Canvas) {
        // Sky
        color(Color.rgb(105, 190, 235))
        c.drawRect(0f, 0f, screenW, screenH, p)

        // Distant skyline
        color(Color.rgb(65, 111, 145))
        for (i in 0..8) {
            val x = i * screenW / 8f
            val h = screenH * (0.10f + (i % 3) * 0.025f)
            c.drawRect(x, screenH * 0.34f - h, x + screenW / 12f, screenH * 0.36f, p)
        }

        roadTop = screenH * 0.34f
        roadBottom = screenH * 1.03f
        val roadLeft = screenW * 0.10f
        val roadRight = screenW * 0.90f

        color(Color.rgb(48, 54, 64))
        c.drawRect(roadLeft, roadTop, roadRight, roadBottom, p)

        // Road edges and lane markings
        color(Color.rgb(235, 205, 105))
        c.drawRect(roadLeft, roadTop, roadLeft + 8f, roadBottom, p)
        c.drawRect(roadRight - 8f, roadTop, roadRight, roadBottom, p)

        val laneW = (roadRight - roadLeft) / 3f
        color(Color.rgb(220, 225, 230))
        for (i in 1..2) {
            val x = roadLeft + laneW * i
            var y = roadTop + ((SystemClock.uptimeMillis() / 5) % 110).toFloat()
            while (y < roadBottom) {
                c.drawRect(x - 3f, y, x + 3f, y + 48f, p)
                y += 110f
            }
        }

        // Sidewalk
        color(Color.rgb(55, 145, 82))
        c.drawRect(0f, roadTop, roadLeft, screenH, p)
        c.drawRect(roadRight, roadTop, screenW, screenH, p)

        val px = roadLeft + laneW * (lane + 0.5f)
        val baseY = screenH * 0.83f
        val jumpOffset = if (jumpTime > 0f) (jumpTime / 0.72f) * screenH * 0.20f else 0f
        val slide = slideTime > 0f
        val ph = if (slide) screenH * 0.055f else screenH * 0.12f
        val pw = screenW * 0.105f
        playerRect.set(px - pw / 2f, baseY - ph - jumpOffset, px + pw / 2f, baseY - jumpOffset)

        // Things
        for (t in things) {
            val x = roadLeft + laneW * (t.lane + 0.5f)
            val perspective = 0.45f + 0.75f * (t.y / screenH).coerceIn(0f, 1f)
            val w = screenW * 0.10f * perspective
            val h = screenH * 0.075f * perspective
            if (t.coin) {
                color(Color.rgb(255, 205, 35))
                c.drawCircle(x, t.y, w * 0.34f, p)
                color(Color.rgb(255, 242, 160))
                p.style = Paint.Style.STROKE
                p.strokeWidth = 4f
                c.drawCircle(x, t.y, w * 0.22f, p)
                p.style = Paint.Style.FILL
            } else {
                when (t.kind) {
                    1 -> { // low barrier: jump over
                        color(Color.rgb(230, 100, 45))
                        c.drawRoundRect(x - w, t.y - h * 0.35f, x + w, t.y + h * 0.35f, 10f, 10f, p)
                        color(Color.WHITE)
                        c.drawRect(x - w * 0.8f, t.y - 4f, x + w * 0.8f, t.y + 4f, p)
                    }
                    2 -> { // overhead gate: slide under
                        color(Color.rgb(55, 115, 190))
                        c.drawRoundRect(x - w, t.y - h, x + w, t.y - h * 0.15f, 8f, 8f, p)
                        color(Color.rgb(30, 55, 90))
                        c.drawRect(x - w * 0.85f, t.y - h * 0.15f, x - w * 0.65f, t.y + h * 0.35f, p)
                        c.drawRect(x + w * 0.65f, t.y - h * 0.15f, x + w * 0.85f, t.y + h * 0.35f, p)
                    }
                    else -> { // crate: change lane
                        color(Color.rgb(145, 88, 45))
                        c.drawRoundRect(x - w, t.y - h, x + w, t.y + h, 8f, 8f, p)
                        color(Color.rgb(215, 165, 100))
                        p.style = Paint.Style.STROKE
                        p.strokeWidth = 5f
                        c.drawLine(x - w * 0.7f, t.y - h * 0.7f, x + w * 0.7f, t.y + h * 0.7f, p)
                        c.drawLine(x + w * 0.7f, t.y - h * 0.7f, x - w * 0.7f, t.y + h * 0.7f, p)
                        p.style = Paint.Style.FILL
                    }
                }
            }
        }

        // Runner character (original simple stylized character)
        color(Color.rgb(28, 35, 55))
        c.drawRoundRect(playerRect, 18f, 18f, p)
        if (!slide) {
            color(Color.rgb(255, 205, 160))
            c.drawCircle(px, playerRect.top - screenH * 0.025f, screenW * 0.045f, p)
            color(Color.rgb(35, 170, 210))
            c.drawRoundRect(px - pw * 0.52f, playerRect.top + ph * 0.32f,
                px + pw * 0.52f, playerRect.bottom - ph * 0.12f, 12f, 12f, p)
            color(Color.rgb(245, 245, 245))
            c.drawRect(px - pw * 0.42f, playerRect.bottom - 7f, px - pw * 0.05f, playerRect.bottom + 10f, p)
            c.drawRect(px + pw * 0.05f, playerRect.bottom - 7f, px + pw * 0.42f, playerRect.bottom + 10f, p)
        } else {
            color(Color.rgb(35, 170, 210))
            c.drawRoundRect(playerRect.left - 8f, playerRect.top, playerRect.right + 8f, playerRect.bottom, 16f, 16f, p)
        }
    }

    private fun drawHud(c: Canvas) {
        text(c, "SCORE  $score", screenW * 0.06f, screenH * 0.07f, screenW * 0.047f, Color.WHITE)
        text(c, "COINS  $coins", screenW * 0.66f, screenH * 0.07f, screenW * 0.047f, Color.rgb(255, 224, 80))
        text(c, "Swipe  ←  →  |  ↑ Jump  |  ↓ Slide", screenW / 2f, screenH * 0.96f,
            screenW * 0.032f, Color.WHITE, true)
    }

    private fun drawStart(c: Canvas) {
        overlay(c)
        text(c, "RUNNER RUSH", screenW / 2f, screenH * 0.34f, screenW * 0.095f, Color.WHITE, true)
        text(c, "ENDLESS CITY RUN", screenW / 2f, screenH * 0.40f, screenW * 0.045f, Color.rgb(255, 220, 90), true)
        button(c, "TAP TO START", screenH * 0.56f)
        text(c, "Swipe left/right to change lanes", screenW / 2f, screenH * 0.68f, screenW * 0.038f, Color.WHITE, true)
        text(c, "Swipe up to jump • Swipe down to slide", screenW / 2f, screenH * 0.73f, screenW * 0.034f, Color.WHITE, true)
    }

    private fun drawGameOver(c: Canvas) {
        overlay(c)
        text(c, "GAME OVER", screenW / 2f, screenH * 0.36f, screenW * 0.10f, Color.WHITE, true)
        text(c, "Score: $score", screenW / 2f, screenH * 0.44f, screenW * 0.06f, Color.rgb(255, 220, 90), true)
        text(c, "Coins: $coins", screenW / 2f, screenH * 0.50f, screenW * 0.05f, Color.WHITE, true)
        button(c, "TAP TO PLAY AGAIN", screenH * 0.62f)
    }

    private fun overlay(c: Canvas) {
        color(Color.argb(185, 10, 18, 32))
        c.drawRect(0f, 0f, screenW, screenH, p)
    }

    private fun button(c: Canvas, label: String, y: Float) {
        color(Color.rgb(255, 190, 45))
        val r = RectF(screenW * 0.20f, y - screenH * 0.055f, screenW * 0.80f, y + screenH * 0.025f)
        c.drawRoundRect(r, 24f, 24f, p)
        text(c, label, screenW / 2f, y + screenH * 0.002f, screenW * 0.052f, Color.rgb(25, 35, 50), true)
    }

    private fun resetGame() {
        things.clear()
        lane = 1
        score = 0
        coins = 0
        speed = 420f
        lastSpawn = 0f
        jumpTime = 0f
        slideTime = 0f
        gameOver = false
        started = true
        running = true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (!started || gameOver) {
                    resetGame()
                    invalidate()
                    return true
                }
                if (kotlin.math.abs(dx) > kotlin.math.abs(dy) && kotlin.math.abs(dx) > 35f) {
                    lane = (lane + if (dx > 0) 1 else -1).coerceIn(0, 2)
                } else if (kotlin.math.abs(dy) > 35f) {
                    if (dy < 0) jumpTime = 0.72f else slideTime = 0.62f
                }
                invalidate()
                return true
            }
        }
        return true
    }
}
