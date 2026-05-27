package com.example.potholemapper

import android.app.Application
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.osmdroid.config.Configuration
import java.io.File

class PotholeApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(this))
        }

        val osmdroidBase = File(filesDir, "osmdroid").apply { mkdirs() }
        val osmdroidCache = File(cacheDir, "osmdroid_tiles").apply { mkdirs() }

        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = osmdroidBase
            osmdroidTileCache = osmdroidCache
            load(this@PotholeApplication, getSharedPreferences("osmdroid", MODE_PRIVATE))
        }
    }
}
