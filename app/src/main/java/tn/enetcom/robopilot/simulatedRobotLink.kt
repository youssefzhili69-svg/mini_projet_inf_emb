package tn.enetcom.robopilot

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*

class SimulatedRobotLink(private val scope: CoroutineScope) : RobotLink {
    private val _tel = MutableSharedFlow<Telemetry>(extraBufferCapacity = 64)
    override val telemetry = _tel.asSharedFlow()
    private val _conn = MutableStateFlow(false)
    override val connected = _conn.asStateFlow()

    @Volatile private var l = 0
    @Volatile private var r = 0
    private var x = 0f
    private var y = 0f
    private var h = 0f
    private var batt = 100f
    private var job: Job? = null

    // obstacles cachés (x, y, rayon) en cm ; arène 400x400 cm
    private val obstacles = listOf(Triple(60f, 80f, 25f), Triple(-90f, -40f, 30f), Triple(100f, -100f, 20f))

    private fun blocked(px: Float, py: Float) =
        abs(px) > 195f || abs(py) > 195f || obstacles.any { (ox, oy, rad) -> hypot(px - ox, py - oy) < rad }

    private fun ray(px: Float, py: Float, hDeg: Float): Float {
        val a = Math.toRadians(hDeg.toDouble())
        val dx = sin(a).toFloat(); val dy = cos(a).toFloat()
        var d = 0f
        while (d < 200f) {
            if (blocked(px + dx * d, py + dy * d)) return d
            d += 2f
        }
        return 200f
    }

    override suspend fun connect(): Result<Unit> {
        _conn.value = true
        job = scope.launch {
            val dt = 0.05f
            while (isActive) {
                val v = (l + r) / 200f * 60f           // cm/s
                val w = (l - r) / 200f * 180f          // deg/s (horaire > 0)
                h = ((h + w * dt) % 360f + 360f) % 360f
                val rad = Math.toRadians(h.toDouble())
                val nx = x + v * dt * sin(rad).toFloat()
                val ny = y + v * dt * cos(rad).toFloat()
                if (!blocked(nx, ny)) { x = nx; y = ny }
                batt = max(0f, batt - 0.01f * (abs(l) + abs(r)) / 200f)
                _tel.tryEmit(Telemetry(ray(x, y, h), batt.toInt(), h, x, y))
                delay(50)
            }
        }
        return Result.success(Unit)
    }

    override fun drive(left: Int, right: Int) { l = left; r = right }
    override fun disconnect() { job?.cancel(); _conn.value = false }
}