package tn.enetcom.robopilot

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface { Screen() } } }
    }
}

private fun mix(fwd: Float, turn: Float) = (fwd + turn).roundToInt() to (fwd - turn).roundToInt()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Screen(vm: RobotViewModel = viewModel()) {
    val ctx = LocalContext.current
    val s by vm.ui.collectAsState()
    var joy by remember { mutableStateOf(Offset.Zero) }
    var txt by remember { mutableStateOf("") }
    val tilt = remember { TiltController(ctx) }

    val btPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.connect(false)
    }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { vm.onVoice(it) }
    }

    DisposableEffect(s.mode) {
        if (s.mode == Mode.TILT) tilt.start()
        onDispose { tilt.stop() }
    }
    // heartbeat 10 Hz des entrées manuelles
    LaunchedEffect(s.mode) {
        while (true) {
            when (s.mode) {
                Mode.JOYSTICK -> mix(joy.y * 100f, joy.x * 100f).let { vm.manual(it.first, it.second) }
                Mode.TILT -> mix(tilt.fwd, tilt.turn).let { vm.manual(it.first, it.second) }
                Mode.VOICE -> {}
            }
            delay(100)
        }
    }

    Column(Modifier.padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("RoboPilot", style = MaterialTheme.typography.headlineSmall)
        Text("${s.status}  |  Batt ${s.tel.battery}%  |  Dist ${s.tel.distCm.toInt()} cm  |  Cap ${s.tel.headingDeg.toInt()}°")
        if (s.safety) Text("ANTI-COLLISION ACTIVE", color = Color.Red)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.connect(true) }) { Text("Simulateur") }
            Button(onClick = {
                if (Build.VERSION.SDK_INT >= 31 &&
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                ) btPerm.launch(Manifest.permission.BLUETOOTH_CONNECT) else vm.connect(false)
            }) { Text("Bluetooth") }
            OutlinedButton(onClick = { vm.disconnect() }) { Text("Déco") }
        }

        MapView(s)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Mode.values().forEach { m ->
                FilterChip(selected = s.mode == m, onClick = { vm.setMode(m) }, label = { Text(m.label) })
            }
        }

        when (s.mode) {
            Mode.JOYSTICK -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Joystick { joy = it } }
            Mode.TILT -> Text("Tiens le téléphone à plat : incline vers l'avant pour avancer, sur les côtés pour tourner.")
            Mode.VOICE -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    try {
                        speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR"))
                    } catch (_: Exception) { vm.onVoice("erreur micro") }
                }) { Text("Parler (avance / recule / gauche / droite / stop)") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(txt, { txt = it }, Modifier.weight(1f), label = { Text("Commande texte") })
                    Button(onClick = { vm.onVoice(txt); txt = "" }) { Text("OK") }
                }
                Text(s.lastVoice)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.toggleRecord() }, enabled = !s.replaying) {
                Text(if (s.recording) "Arrêter l'enreg." else "Enregistrer")
            }
            Button(onClick = { vm.replay() }, enabled = !s.recording && !s.replaying) {
                Text(if (s.replaying) "Rejeu…" else "Rejouer")
            }
        }

        Button(
            onClick = { vm.emergencyStop() },
            colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) { Text("STOP D'URGENCE") }
    }
}