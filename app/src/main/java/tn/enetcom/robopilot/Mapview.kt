package tn.enetcom.robopilot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate

@Composable
fun MapView(s: UiState, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFF101820))) {
        val sc = size.width / 400f               // arène 400 x 400 cm
        fun p(o: Offset) = Offset(size.width / 2 + o.x * sc, size.height / 2 - o.y * sc)

        for (i in 1..3) {                        // grille
            val k = size.width * i / 4f
            drawLine(Color(0x22FFFFFF), Offset(k, 0f), Offset(k, size.height))
            drawLine(Color(0x22FFFFFF), Offset(0f, k), Offset(size.width, k))
        }
        s.obstacles.forEach { drawCircle(Color(0xFFFF5252), 4f, p(it)) }
        if (s.trail.size > 1) {
            val path = Path().apply {
                moveTo(p(s.trail[0]).x, p(s.trail[0]).y)
                s.trail.drop(1).forEach { val q = p(it); lineTo(q.x, q.y) }
            }
            drawPath(path, Color(0xFF00E5FF), style = Stroke(3f))
        }
        val c = p(Offset(s.tel.x, s.tel.y))
        rotate(s.tel.headingDeg, pivot = c) {
            val tri = Path().apply {
                moveTo(c.x, c.y - 16f); lineTo(c.x - 10f, c.y + 12f); lineTo(c.x + 10f, c.y + 12f); close()
            }
            drawPath(tri, Color(0xFF76FF03))
        }
    }
}