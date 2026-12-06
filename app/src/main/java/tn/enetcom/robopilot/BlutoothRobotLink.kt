package tn.enetcom.robopilot

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.OutputStream
import java.util.UUID
import kotlin.math.*

@SuppressLint("MissingPermission")
class BluetoothRobotLink(
    private val scope: CoroutineScope,
    private val deviceName: String = "ROBOT"
) : RobotLink {
    private val _tel = MutableSharedFlow<Telemetry>(extraBufferCapacity = 64)
    override val telemetry = _tel.asSharedFlow()
    private val _conn = MutableStateFlow(false)
    override val connected = _conn.asStateFlow()

    private var socket: BluetoothSocket? = null
    private var out: OutputStream? = null
    private var x = 0f
    private var y = 0f
    private var lastNs = 0L

    @Suppress("DEPRECATION")
    override suspend fun connect(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val adapter = BluetoothAdapter.getDefaultAdapter() ?: error("Bluetooth indisponible")
            val dev = adapter.bondedDevices.firstOrNull { it.name == deviceName }
                ?: error("Appairez d'abord '$deviceName' dans les réglages Bluetooth")
            adapter.cancelDiscovery()
            val s = dev.createRfcommSocketToServiceRecord(UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"))
            s.connect()
            socket = s; out = s.outputStream
            _conn.value = true
            lastNs = System.nanoTime()
            scope.launch(Dispatchers.IO) { readLoop(s) }
            Unit
        }
    }

    private fun readLoop(s: BluetoothSocket) {
        try {
            s.inputStream.bufferedReader().forEachLine { line ->
                val p = line.trim().split(",")
                if (p.size == 5 && p[0] == "TEL") {
                    val d = p[1].toFloatOrNull(); val b = p[2].toFloatOrNull()
                    val h = p[3].toFloatOrNull(); val v = p[4].toFloatOrNull()
                    if (d != null && b != null && h != null && v != null) {
                        val now = System.nanoTime()
                        val dt = (now - lastNs) / 1e9f; lastNs = now
                        val a = Math.toRadians(h.toDouble())
                        x += v * dt * sin(a).toFloat(); y += v * dt * cos(a).toFloat()
                        _tel.tryEmit(Telemetry(d, b.toInt(), h, x, y))
                    }
                }
            }
        } catch (_: Exception) {
        } finally { _conn.value = false }
    }

    override fun drive(left: Int, right: Int) {
        scope.launch(Dispatchers.IO) {
            try { out?.write("CMD,$left,$right\n".toByteArray()); out?.flush() } catch (_: Exception) {}
        }
    }

    override fun disconnect() { runCatching { socket?.close() }; _conn.value = false }
}