package com.example.game

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager

class TiltSensorController(context: Context) : SensorEventListener {
    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    @Volatile
    private var rawX = 0f

    @Volatile
    private var rawY = 0f

    @Volatile
    private var zeroX = 0f

    @Volatile
    private var zeroY = 0f

    @Volatile
    private var smoothX = 0f

    @Volatile
    private var smoothY = 0f

    @Volatile
    private var active = false

    @Volatile
    private var hasSample = false

    @Volatile
    private var pendingAutoCalibrate = false

    val hasSensor: Boolean get() = accelerometer != null

    fun start() {
        if (active || accelerometer == null) return
        active = true
        sensorManager?.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        if (!active) return
        active = false
        hasSample = false
        sensorManager?.unregisterListener(this)
    }

    fun requestAutoCalibrate() {
        if (hasSample) {
            zeroX = rawX
            zeroY = rawY
            smoothX = rawX
            smoothY = rawY
            pendingAutoCalibrate = false
        } else {
            pendingAutoCalibrate = true
        }
    }

    fun calibrateNeutral() {
        if (hasSample) {
            zeroX = rawX
            zeroY = rawY
            smoothX = rawX
            smoothY = rawY
            pendingAutoCalibrate = false
        } else {
            pendingAutoCalibrate = true
        }
    }

    fun readTiltVector(): Vec2 {
        if (!hasSample || pendingAutoCalibrate) return Vec2(0f, 0f)
        val dx = (smoothX - zeroX) / 4.2f
        val dy = (smoothY - zeroY) / 4.2f
        // Small deadzone prevents drift when held flat
        val fx = if (kotlin.math.abs(dx) < 0.05f) 0f else dx.coerceIn(-1f, 1f)
        val fy = if (kotlin.math.abs(dy) < 0.05f) 0f else dy.coerceIn(-1f, 1f)
        return Vec2(fx, fy)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val ax = event.values[0]
        val ay = event.values[1]
        val rotation = currentDisplayRotation()

        // Map hardware accelerometer axes to screen-relative X (right) and Y (down)
        val mappedX: Float
        val mappedY: Float
        when (rotation) {
            Surface.ROTATION_90 -> {
                mappedX = ay
                mappedY = ax
            }
            Surface.ROTATION_180 -> {
                mappedX = ax
                mappedY = -ay
            }
            Surface.ROTATION_270 -> {
                mappedX = -ay
                mappedY = -ax
            }
            else -> {
                mappedX = -ax
                mappedY = ay
            }
        }

        rawX = mappedX
        rawY = mappedY
        if (!hasSample) {
            hasSample = true
            smoothX = mappedX
            smoothY = mappedY
            if (pendingAutoCalibrate) {
                zeroX = mappedX
                zeroY = mappedY
                pendingAutoCalibrate = false
            }
        } else {
            if (pendingAutoCalibrate) {
                zeroX = mappedX
                zeroY = mappedY
                smoothX = mappedX
                smoothY = mappedY
                pendingAutoCalibrate = false
            } else {
                val alpha = 0.25f
                smoothX += (mappedX - smoothX) * alpha
                smoothY += (mappedY - smoothY) * alpha
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun currentDisplayRotation(): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                appContext.display?.rotation ?: Surface.ROTATION_0
            } else {
                @Suppress("DEPRECATION")
                (appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
                    ?.defaultDisplay?.rotation ?: Surface.ROTATION_0
            }
        } catch (_: Exception) {
            Surface.ROTATION_0
        }
    }
}
