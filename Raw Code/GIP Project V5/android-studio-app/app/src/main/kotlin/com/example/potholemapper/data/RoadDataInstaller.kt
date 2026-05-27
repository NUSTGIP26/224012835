package com.example.potholemapper.data

import android.content.Context
import java.io.File

object RoadDataInstaller {
    private const val ASSET_DIR = "road_data"

    fun ensureInstalled(context: Context): File {
        val targetDir = File(context.filesDir, ASSET_DIR).apply { mkdirs() }
        val assetManager = context.assets
        val assetNames = assetManager.list(ASSET_DIR).orEmpty()
        assetNames.forEach { assetName ->
            val destination = File(targetDir, assetName)
            if (!destination.exists() || destination.length() == 0L) {
                assetManager.open("$ASSET_DIR/$assetName").use { input ->
                    destination.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
        return targetDir
    }
}