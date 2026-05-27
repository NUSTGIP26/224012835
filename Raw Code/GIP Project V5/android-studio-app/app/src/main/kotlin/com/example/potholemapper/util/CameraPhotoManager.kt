package com.example.potholemapper.util

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CameraPhotoManager {
    fun createPendingPhotoFile(context: Context): File {
        val pendingDir = File(context.cacheDir, "pending_captures").apply { mkdirs() }
        return File(pendingDir, "capture_${timestamp()}.jpg")
    }

    fun promoteCapturedPhoto(context: Context, sourceFile: File, reportId: String): File {
        val imageDir = File(context.filesDir, "pothole_images").apply { mkdirs() }
        val destination = File(imageDir, "pothole_$reportId.jpg")
        sourceFile.copyTo(destination, overwrite = true)
        sourceFile.delete()
        return destination
    }

    private fun timestamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
}
