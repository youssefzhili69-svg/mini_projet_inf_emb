package tn.enetcom.robopilot

import android.content.Context
import android.hardware.*
import kotlin.math.abs

/** Téléphone tenu à plat, orientation portrait verrouillée. Si les sens sont inversés, change les signes. */
class TiltController(ctx: Context) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    @Volatile var fwd = 0f
    @Volatile var turn = 0f

    fun start() { sm.registerListener(this, sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), SensorManager.SENSOR_DELAY_GAME) }
    fun stop() { sm.unregisterListener(this); fwd = 0f; turn = 0f }

    private fun f(v: Float) = if (abs(v) < 1.5f) 0f else v.coerceIn(-6f, 6f) / 6f * 100f
    override fun onSensorChanged(e: SensorEvent) { fwd = f(-e.values[1]); turn = f(-e.values[0]) }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
}