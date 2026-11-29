package com.example.conversionengine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import java.io.File
import java.io.FileOutputStream

interface ConversionEngine {
    val type: ConversionEngineType
    fun validate(sourceDir: File, config: ConversionConfig): List<String>
    fun convert(sourceDir: File, outputDir: File, config: ConversionConfig): ConversionOutput
}

object IconAssetInjector {
    fun applyCustomIconIfConfigured(context: Context, outputDir: File, iconUriString: String?) {
        if (iconUriString.isNullOrBlank()) return
        val uri = runCatching { Uri.parse(iconUriString) }.getOrNull() ?: return
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return
                val resDir = File(outputDir, "app/src/main/res")
                val sizes = mapOf(
                    "mipmap-mdpi" to 48,
                    "mipmap-hdpi" to 72,
                    "mipmap-xhdpi" to 96,
                    "mipmap-xxhdpi" to 144,
                    "mipmap-xxxhdpi" to 192
                )
                sizes.forEach { (dirName, px) ->
                    val folder = File(resDir, dirName).apply { mkdirs() }
                    val scaled = Bitmap.createScaledBitmap(bmp, px, px, true)
                    FileOutputStream(File(folder, "ic_launcher.png")).use { out ->
                        scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    FileOutputStream(File(folder, "ic_launcher_round.png")).use { out ->
                        scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }
                // Remove adaptive XML so custom raster PNG is used uniformly
                File(resDir, "mipmap-anydpi-v26").deleteRecursively()
            }
        }
    }
}
