package com.example.depthclock

import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

class DepthWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = DepthEngine()

    inner class DepthEngine : Engine(), SensorEventListener {
        private val handler = Handler(Looper.getMainLooper())
        private val sensorManager by lazy { getSystemService(SENSOR_SERVICE) as SensorManager }
        private val rotationSensor by lazy { sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
        private var visible = false
        private var frameScheduled = false
        private var tiltX = 0f
        private var tiltY = 0f
        private var targetX = 0f
        private var targetY = 0f
        private var base: Bitmap? = null
        private var foreground: Bitmap? = null
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        private val timeFormat = SimpleDateFormat("h:mm", Locale.getDefault())
        private val dateFormat = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault())
        private val tick = object : Runnable {
            override fun run() {
                frameScheduled = false
                drawFrame()
                if (visible) scheduleFrame()
            }
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            loadLayers()
            setTouchEventsEnabled(false)
        }

        private fun loadLayers() {
            val dir = File(filesDir, "depth")
            base = BitmapFactory.decodeFile(File(dir, "base.jpg").absolutePath)
            foreground = BitmapFactory.decodeFile(File(dir, "foreground.png").absolutePath)
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            if (visible) {
                loadLayers()
                rotationSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
                scheduleFrame()
            } else {
                sensorManager.unregisterListener(this)
                handler.removeCallbacks(tick)
                frameScheduled = false
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            sensorManager.unregisterListener(this)
            handler.removeCallbacks(tick)
            frameScheduled = false
            super.onSurfaceDestroyed(holder)
        }

        private fun scheduleFrame() {
            if (!frameScheduled) {
                frameScheduled = true
                handler.postDelayed(tick, 33L)
            }
        }

        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                val matrix = FloatArray(9)
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                targetX = (-matrix[7] * 1.8f).coerceIn(-1f, 1f)
                targetY = (matrix[6] * 1.8f).coerceIn(-1f, 1f)
                scheduleFrame()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

        private fun drawFrame() {
            val holder = surfaceHolder
            val canvas = try { holder.lockCanvas() } catch (_: Exception) { null } ?: return
            try {
                val w = canvas.width.toFloat()
                val h = canvas.height.toFloat()
                tiltX += (targetX - tiltX) * 0.14f
                tiltY += (targetY - tiltY) * 0.14f
                canvas.drawColor(Color.BLACK)

                val bg = base
                if (bg != null) {
                    drawCover(canvas, bg, w, h, tiltX * 18f, tiltY * 18f, 1.10f)
                    drawClock(canvas, w, h)
                    foreground?.let { drawCover(canvas, it, w, h, tiltX * 4f, tiltY * 4f, 1.10f) }
                } else {
                    clockPaint.color = Color.WHITE
                    clockPaint.textSize = 42f
                    canvas.drawText("Open Depth Clock", w / 2f, h / 2f, clockPaint)
                    clockPaint.textSize = 18f
                    canvas.drawText("Choose a photo in the app", w / 2f, h / 2f + 36f, clockPaint)
                }
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }

        private fun drawCover(canvas: Canvas, bitmap: Bitmap, w: Float, h: Float,
                              dx: Float, dy: Float, zoom: Float) {
            val scale = max(w / bitmap.width, h / bitmap.height) * zoom
            val bw = bitmap.width * scale
            val bh = bitmap.height * scale
            val left = (w - bw) / 2f + dx
            val top = (h - bh) / 2f + dy
            paint.alpha = 255
            canvas.drawBitmap(bitmap, null, RectF(left, top, left + bw, top + bh), paint)
        }

        private fun drawClock(canvas: Canvas, w: Float, h: Float) {
            val prefs = getSharedPreferences("depth_clock", MODE_PRIVATE)
            val style = prefs.getString("style", "glass") ?: "glass"
            val scale = prefs.getFloat("parallax", 1f)
            val centerX = w * 0.5f + tiltX * 3f * scale
            val centerY = h * 0.205f + tiltY * 3f * scale
            val text = timeFormat.format(Date())
            clockPaint.textSize = w * 0.205f
            clockPaint.strokeWidth = max(2f, w * 0.003f)
            clockPaint.style = Paint.Style.FILL

            if (style == "glass") {
                clockPaint.setShadowLayer(8f, 0f, 3f, 0x66000000)
                clockPaint.color = 0x99EAF4FF.toInt()
                canvas.drawText(text, centerX, centerY, clockPaint)
                clockPaint.clearShadowLayer()
                clockPaint.style = Paint.Style.STROKE
                clockPaint.strokeWidth = max(1f, w * 0.002f)
                clockPaint.color = 0x99FFFFFF.toInt()
                canvas.drawText(text, centerX, centerY, clockPaint)
                clockPaint.style = Paint.Style.FILL
            } else {
                clockPaint.setShadowLayer(2f, 2f, 3f, 0xB0000000.toInt())
                clockPaint.color = 0xFFE8E8E8.toInt()
                canvas.drawText(text, centerX, centerY, clockPaint)
                clockPaint.clearShadowLayer()
                clockPaint.style = Paint.Style.STROKE
                clockPaint.strokeWidth = max(1f, w * 0.0015f)
                clockPaint.color = 0x99FFFFFF.toInt()
                canvas.drawText(text, centerX - 1f, centerY - 1f, clockPaint)
                clockPaint.style = Paint.Style.FILL
            }
            clockPaint.textSize = w * 0.031f
            clockPaint.color = 0xEEFFFFFF.toInt()
            canvas.drawText(dateFormat.format(Date()).uppercase(Locale.getDefault()),
                centerX, centerY + w * 0.065f, clockPaint)
        }

        override fun onDestroy() {
            sensorManager.unregisterListener(this)
            handler.removeCallbacks(tick)
            base?.recycle()
            foreground?.recycle()
            super.onDestroy()
        }
    }
}
