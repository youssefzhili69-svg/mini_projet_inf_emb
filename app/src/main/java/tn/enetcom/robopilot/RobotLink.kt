package tn.enetcom.robopilot

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

data class Telemetry(
    val distCm: Float = 200f,
    val battery: Int = 100,
    val headingDeg: Float = 0f,
    val x: Float = 0f,
    val y: Float = 0f
)

interface RobotLink {
    val telemetry: SharedFlow<Telemetry>
    val connected: StateFlow<Boolean>
    suspend fun connect(): Result<Unit>
    fun drive(left: Int, right: Int)
    fun disconnect()
}