package com.findly.app.features.discovery

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.cos
import kotlin.math.sin

data class BreadcrumbPoint(
    val stepIndex: Int,
    val xMeters: Float,
    val yMeters: Float,
    val rssiDbm: Float
)

data class BreadcrumbSummary(
    val points: List<BreadcrumbPoint> = emptyList(),
    val warmestPoint: BreadcrumbPoint? = null,
    val stepsSinceWarmest: Int = 0
)

/**
 * Tracks a relative 2D breadcrumb trail during an active Find Nearby session using
 * Android's step detector + heading azimuth + filtered BLE RSSI.
 */
class BreadcrumbTrailTracker(
    context: Context,
    private val azimuthProvider: () -> Float,
    private val rssiProvider: () -> Float?
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val stepSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)

    private val _summary = MutableStateFlow(BreadcrumbSummary())
    val summary: StateFlow<BreadcrumbSummary> = _summary.asStateFlow()

    private val points = mutableListOf<BreadcrumbPoint>()
    private var curX = 0f
    private var curY = 0f
    private var stepCount = 0

    fun start() {
        reset()
        stepSensor?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    fun recordSampleIfMoved(forceStep: Boolean = false) {
        val rssi = rssiProvider() ?: return
        if (forceStep || points.isEmpty()) {
            stepCount++
            val rad = Math.toRadians(azimuthProvider().toDouble())
            curX += (0.65f * sin(rad)).toFloat()
            curY += (0.65f * cos(rad)).toFloat()
            points += BreadcrumbPoint(stepCount, curX, curY, rssi)
            if (points.size > 60) points.removeAt(0)
            val warmest = points.maxByOrNull { it.rssiDbm }
            val stepsAgo = warmest?.let { (stepCount - it.stepIndex).coerceAtLeast(0) } ?: 0
            _summary.value = BreadcrumbSummary(
                points = points.toList(),
                warmestPoint = warmest,
                stepsSinceWarmest = stepsAgo
            )
        }
    }

    fun reset() {
        points.clear()
        curX = 0f
        curY = 0f
        stepCount = 0
        _summary.value = BreadcrumbSummary()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_STEP_DETECTOR) {
            recordSampleIfMoved(forceStep = true)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
