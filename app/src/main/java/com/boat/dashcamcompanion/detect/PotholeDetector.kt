package com.boat.dashcamcompanion.detect

import android.graphics.Bitmap

/** Finds potholes in the road strip of one video frame. Implementations run off the main thread. */
interface PotholeDetector {
    /** [roadStrip] is the bottom strip of the frame (see [RoadBand]); boxes are fractions of it. */
    fun detect(roadStrip: Bitmap): List<Detection>

    fun close() {}
}
