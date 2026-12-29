package com.boat.dashcamcompanion.drive

import android.graphics.Bitmap
import android.location.Location
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Reads the GPS line the boAt dashcam burns into its video, e.g.
 *   "Dashcam F1 PRO 20/11/2026 01:41:20  020km/h E77.68319 N12.99266"
 * with on-device text recognition (ML Kit), about once per second, and feeds it to the app as a
 * GPS fix. In the video test this lets a recorded drive "drive" again: potholes are saved at their
 * real place, and a replay gives the advance warnings ("Pothole in 100 metres").
 */
class VideoGpsReader {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    @Volatile private var busy = false
    private var lastRunMs = 0L
    private var last: Location? = null
    @Volatile var fixes = 0; private set

    /** Give it road-strip frames; the text line is in the bottom part of the picture. */
    fun onFrame(strip: Bitmap) {
        val now = System.currentTimeMillis()
        if (busy || now - lastRunMs < 900) return
        lastRunMs = now; busy = true
        val y = (strip.height * 0.86f).toInt()
        val band = Bitmap.createBitmap(strip, 0, y, strip.width, strip.height - y)
        recognizer.process(InputImage.fromBitmap(band, 0))
            .addOnSuccessListener { r -> parse(r.text)?.let { LocationTracker.injectVideoFix(it) } }
            .addOnFailureListener { e -> Log.d(TAG, "OCR failed: ${e.message}") }
            .addOnCompleteListener { band.recycle(); busy = false }
    }

    private fun parse(text: String): Location? {
        val t = text.replace('\n', ' ').replace(',', '.')
        val lon = Regex("[E]\\s?(\\d{1,3}\\.\\d{3,})").find(t)?.groupValues?.get(1)?.toDoubleOrNull()
        val lat = Regex("[N]\\s?(\\d{1,2}\\.\\d{3,})").find(t)?.groupValues?.get(1)?.toDoubleOrNull()
        val kmh = Regex("(\\d{1,3})\\s?[kK][mM]/?[hH]").find(t)?.groupValues?.get(1)?.toFloatOrNull()
        if (lat == null || lon == null || lat !in 0.0..60.0 || lon !in 0.0..180.0) return null
        val loc = Location("video").apply {
            latitude = lat; longitude = lon; time = System.currentTimeMillis(); accuracy = 5f
            elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
            if (kmh != null) speed = kmh / 3.6f
        }
        last?.let { prev ->
            val d = prev.distanceTo(loc)
            if (d > 200f) return null                        // OCR mistake: no jumps of more than 200 m
            if (d > 2f) loc.bearing = prev.bearingTo(loc).let { if (it < 0) it + 360f else it }
            else if (prev.hasBearing()) loc.bearing = prev.bearing
        }
        last = loc; fixes++
        return loc
    }

    fun close() = recognizer.close()

    private companion object { const val TAG = "VideoGpsReader" }
}
