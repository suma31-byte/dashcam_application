package com.boat.dashcamcompanion.ui

import android.graphics.Paint
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boat.dashcamcompanion.detect.Detection
import com.boat.dashcamcompanion.detect.RoadBand
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Draws pothole boxes over the live video. Boxes arrive as fractions of the full frame, and the
 * video fills this area exactly (the player stretches the 16:9 stream to the 16:9 view), so a
 * fraction maps straight to a pixel position. A thin line marks the top of the zone the AI analyses.
 *
 * LAG COMPENSATION: a box is computed on a frame captured ~0.3-0.5 s earlier (one model check),
 * while the video keeps playing - so a plain box sits "behind" the pothole. Each box is matched
 * with the same pothole in the previous result; from how it moved/grew between the two results,
 * the box is moved forward to where the pothole is NOW and keeps moving smoothly until the next
 * result. (The saved photos use the analysed frame itself, so they were always exact.)
 */
@Composable
fun DetectionOverlay(detections: List<Detection>, modifier: Modifier = Modifier) {
    val labelPaint = remember {
        Paint().apply {
            color = android.graphics.Color.WHITE
            isAntiAlias = true
            isFakeBoldText = true
        }
    }
    val motion = remember { BoxMotion() }
    // Only clear potholes (score 0.50+) are drawn: unsure "maybe" boxes confused users.
    val clearOnly = remember(detections) { detections.filter { it.confidence >= ALERT_CONFIDENCE } }
    val moving = remember(clearOnly) { motion.update(clearOnly, SystemClock.uptimeMillis()) }
    var now by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { now = SystemClock.uptimeMillis() } }

    Canvas(modifier = modifier) {
        val zoneTop = size.height * RoadBand.top
        drawLine(
            color = Color.White.copy(alpha = 0.35f),
            start = Offset(0f, zoneTop),
            end = Offset(size.width, zoneTop),
            strokeWidth = 1.dp.toPx()
        )
        labelPaint.textSize = 12.sp.toPx()
        // time to project forward: processing lag of this result + time since it arrived (capped)
        val dt = (now - motion.arrivalMs + motion.lagMs).coerceIn(0L, 900L).toFloat()
        moving.forEach { m ->
            val d = m.box
            // left/top at most 0.995, so right/bottom always have room (a box projected past the
            // edge crashed the app: "Cannot coerce value to an empty range")
            val l = (d.left + m.vl * dt).coerceIn(0f, 0.995f)
            val t = (d.top + m.vt * dt).coerceIn(0f, 0.995f)
            val r = (d.right + m.vr * dt).coerceIn(l + 0.005f, 1f)
            val b = (d.bottom + m.vb * dt).coerceIn(t + 0.005f, 1f)
            val topLeft = Offset(l * size.width, t * size.height)
            val boxSize = Size((r - l) * size.width, (b - t) * size.height)
            // red = clear pothole (counted and alerted); weaker results are not drawn
            drawRect(Color(0xFFFF3B30), topLeft, boxSize, style = Stroke(width = 2.dp.toPx()))
            drawContext.canvas.nativeCanvas.drawText(
                "%.2f".format(d.confidence),
                topLeft.x + 3.dp.toPx(),
                (topLeft.y - 3.dp.toPx()).coerceAtLeast(labelPaint.textSize),
                labelPaint
            )
        }
    }
}

/** Score from which a result is a pothole: drawn, alerted and counted. */
const val ALERT_CONFIDENCE = 0.50f

/** One box with its estimated speed (fraction of the frame per millisecond) for each edge. */
private class MovingBox(val box: Detection, val vl: Float, val vt: Float, val vr: Float, val vb: Float)

/** Remembers the previous result to estimate how each pothole box moves between results. */
private class BoxMotion {
    private var prev: List<Detection> = emptyList()
    private var prevMs = 0L
    var arrivalMs = 0L; private set
    var lagMs = 0L; private set

    fun update(boxes: List<Detection>, nowMs: Long): List<MovingBox> {
        val gap = nowMs - prevMs
        val out = boxes.map { d ->
            val p = prev.maxByOrNull { overlap(it, d) }?.takeIf { overlap(it, d) > 0.05f || closeTo(it, d) }
            if (p == null || gap !in 80..1500) MovingBox(d, 0f, 0f, 0f, 0f)
            else {
                // limit to plausible movement (a box can't fly across the frame in a second)
                fun v(a: Float, b: Float) = ((b - a) / gap).coerceIn(-0.0012f, 0.0012f)
                MovingBox(d, v(p.left, d.left), v(p.top, d.top), v(p.right, d.right), v(p.bottom, d.bottom))
            }
        }
        // results come about one model check apart; that is also how late each result is
        if (boxes.isNotEmpty() && gap in 80..1500) lagMs = gap
        prev = boxes; prevMs = nowMs; arrivalMs = nowMs
        return out
    }

    private fun overlap(a: Detection, b: Detection): Float {
        val ix = max(0f, min(a.right, b.right) - max(a.left, b.left))
        val iy = max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))
        val inter = ix * iy
        val union = (a.right - a.left) * (a.bottom - a.top) + (b.right - b.left) * (b.bottom - b.top) - inter
        return if (union > 0f) inter / union else 0f
    }

    private fun closeTo(a: Detection, b: Detection): Boolean {
        val dx = abs((a.left + a.right) / 2 - (b.left + b.right) / 2)
        val dy = (b.top + b.bottom) / 2 - (a.top + a.bottom) / 2      // potholes move DOWN the frame
        return dx < 0.08f && dy in -0.02f..0.12f
    }
}
