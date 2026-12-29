package com.boat.dashcamcompanion.detect

/**
 * Where a saved pothole came from ([PotholeEvent.captureSource]). The texts are stored in
 * potholes.json and shown in the report, so don't change them: old records would no longer match.
 */
object CaptureSource {
    const val LIVE_DASHCAM = "Drive Mode (live dashcam)"
    const val PC_STREAM = "Drive Mode (PC RTSP stream)"
    const val IMPORTED_VIDEO = "Imported video"
    /** Video Test screen (bench test on a recorded/uploaded video file), phone not actually driving. */
    const val VIDEO_TEST = "Video Test (bench test)"

    /**
     * True only for real drives. Tests and records of unknown origin are false, so a new test
     * source can never cause driving warnings by accident.
     */
    fun isLiveDrive(captureSource: String): Boolean = captureSource == LIVE_DASHCAM

    /**
     * Source for an RTSP address typed in by hand: live only if it points to the dashcam itself
     * ([cameraHosts]); anything else is a test stream, e.g. from a PC.
     */
    fun forManualUrl(url: String, cameraHosts: Collection<String>): String {
        val host = try { java.net.URI(url.trim()).host } catch (_: Exception) { null }
        return if (host != null && host in cameraHosts) LIVE_DASHCAM else PC_STREAM
    }
}
