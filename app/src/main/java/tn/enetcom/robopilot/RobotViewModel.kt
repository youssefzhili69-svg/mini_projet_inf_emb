package tn.enetcom.robopilot

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*

enum class Mode(val label: String) { JOYSTICK("Joystick"), TILT("Inclinaison"), VOICE("Voix") }

data class UiState(
    val connected: Boolean = false,
    val tel: Telemetry = Telemetry(),
    val trail: List<Offset> = emptyList(),
    val obstacles: List<Offset> = emptyList(),
    val mode: Mode = Mode.JOYSTICK,
    val status: String = "Déconnecté",
    val safety: Boolean = false,
    val recording: Boolean = false,
    val replaying: Boolean = false,
    val lastVoice: String = ""
)

class RobotViewModel : ViewModel() {
    private val _ui = MutableStateFlow(UiState())
    val ui = _ui.asStateFlow()

    private var link: RobotLink? = null
    private var cmdL = 0
    private var cmdR = 0
    private var lastInput = 0L
    private var telJob: Job? = null
    private var watchdog: Job? = null
    private var voiceJob: Job? = null
    private var replayJob: Job? = null
    private val record = mutableListOf<Triple<Long, Int, Int>>()
    private var recStart = 0L

    fun setMode(m: Mode) = _ui.update { it.copy(mode = m) }

    fun connect(sim: Boolean) {
        viewModelScope.launch {
            disconnect()
            val l: RobotLink = if (sim) SimulatedRobotLink(viewModelScope) else BluetoothRobotLink(viewModelScope)
            _ui.update { it.copy(status = "Connexion…") }
            l.connect().onSuccess {
                link = l
                _ui.update {
                    it.copy(connected = true, status = if (sim) "Simulateur" else "Bluetooth OK",
                        trail = emptyList(), obstacles = emptyList())
                }
                telJob = launch { l.telemetry.collect { t -> onTelemetry(t) } }
                watchdog = launch { safetyLoop() }
            }.onFailure { e -> _ui.update { it.copy(status = "Erreur : ${e.message}") } }
        }
    }

    fun disconnect() {
        telJob?.cancel(); watchdog?.cancel(); link?.disconnect(); link = null
        cmdL = 0; cmdR = 0
        _ui.update { it.copy(connected = false, status = "Déconnecté") }
    }

    private fun onTelemetry(t: Telemetry) = _ui.update { s ->
        val pos = Offset(t.x, t.y)
        val trail = if (s.trail.isEmpty() || (s.trail.last() - pos).getDistance() > 3f)
            (s.trail + pos).takeLast(1500) else s.trail
        val obs = if (t.distCm < 190f) {
            val a = Math.toRadians(t.headingDeg.toDouble())
            val p = Offset(t.x + t.distCm * sin(a).toFloat(), t.y + t.distCm * cos(a).toFloat())
            if (s.obstacles.none { (it - p).getDistance() < 4f }) (s.obstacles + p).takeLast(800) else s.obstacles
        } else s.obstacles
        s.copy(tel = t, trail = trail, obstacles = obs)
    }

    // 10 Hz : watchdog + anti-collision, puis envoi au robot
    private suspend fun safetyLoop() {
        while (true) {
            var l = cmdL; var r = cmdR
            if (System.currentTimeMillis() - lastInput > 500) { l = 0; r = 0 }
            val danger = _ui.value.tel.distCm < 25f && (l + r) > 0
            if (danger) { l = 0; r = 0 }
            if (_ui.value.safety != danger) _ui.update { it.copy(safety = danger) }
            link?.drive(l, r)
            delay(100)
        }
    }

    private fun drive(l: Int, r: Int) {
        val nl = l.coerceIn(-100, 100); val nr = r.coerceIn(-100, 100)
        if (_ui.value.recording && (nl != cmdL || nr != cmdR))
            record += Triple(System.currentTimeMillis() - recStart, nl, nr)
        cmdL = nl; cmdR = nr; lastInput = System.currentTimeMillis()
    }

    /** Entrée manuelle (joystick / tilt), ignorée pendant voix ou rejeu. */
    fun manual(l: Int, r: Int) {
        if (_ui.value.replaying || voiceJob?.isActive == true) return
        drive(l, r)
    }

    fun emergencyStop() { voiceJob?.cancel(); replayJob?.cancel(); drive(0, 0) }

    fun onVoice(text: String) {
        val t = text.lowercase()
        val (l, r) = when {
            "stop" in t || "arrête" in t || "arrete" in t || "arrêt" in t -> 0 to 0
            "avance" in t || "avant" in t -> 60 to 60
            "recul" in t || "arrière" in t -> -60 to -60
            "gauche" in t -> -50 to 50
            "droite" in t -> 50 to -50
            else -> null
        } ?: run { _ui.update { it.copy(lastVoice = "Non compris : $text") }; return }
        _ui.update { it.copy(lastVoice = "« $text »") }
        voiceJob?.cancel()
        voiceJob = viewModelScope.launch {
            repeat(10) { drive(l, r); delay(100) }   // 1 s
            drive(0, 0)
        }
    }

    fun toggleRecord() {
        if (!_ui.value.recording) {
            record.clear(); recStart = System.currentTimeMillis()
            record += Triple(0L, 0, 0)
            _ui.update { it.copy(recording = true) }
        } else {
            record += Triple(System.currentTimeMillis() - recStart, 0, 0)
            _ui.update { it.copy(recording = false) }
        }
    }

    fun replay() {
        if (record.size < 2 || _ui.value.replaying || _ui.value.recording) return
        replayJob = viewModelScope.launch {
            _ui.update { it.copy(replaying = true) }
            val rec = record.toList(); val start = System.currentTimeMillis(); var i = 0
            try {
                while (i < rec.size) {
                    val el = System.currentTimeMillis() - start
                    while (i < rec.size && rec[i].first <= el) { drive(rec[i].second, rec[i].third); i++ }
                    if (i < rec.size) { drive(cmdL, cmdR); delay(50) }
                }
            } finally {
                _ui.update { it.copy(replaying = false) }
                drive(0, 0)
            }
        }
    }

    override fun onCleared() { disconnect() }
}