package tn.enetcom.robopilot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** onMove : x (droite +) et y (haut +) dans [-1, 1]. */
@Composable
fun Joystick(onMove: (Offset) -> Unit) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    Canvas(
        Modifier.size(180.dp).pointerInput(Unit) {
            val radius = size.width / 2f
            detectDragGestures(
                onDrag = { change, _ ->
                    val v = (change.position - Offset(radius, radius)) / radius
                    val len = v.getDistance()
                    knob = if (len > 1f) v / len else v
                    onMove(Offset(knob.x, -knob.y))
                },
                onDragEnd = { knob = Offset.Zero; onMove(Offset.Zero) },
                onDragCancel = { knob = Offset.Zero; onMove(Offset.Zero) }
            )
        }
    ) {
        val r = size.minDimension / 2f
        drawCircle(Color.Gray.copy(alpha = 0.3f), radius = r)
        drawCircle(Color(0xFF1976D2), radius = 28.dp.toPx(), center = center + Offset(knob.x * (r - 28.dp.toPx()), knob.y * (r - 28.dp.toPx())))
    }
}