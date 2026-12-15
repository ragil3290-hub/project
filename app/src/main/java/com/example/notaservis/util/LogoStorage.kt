package com.example.notaservis.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object LogoStorage {
    private const val LOGO_FILENAME = "store_logo.png"
    private const val MAX_DIM_PX = 256

    suspend fun saveLogoFromUri(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: throw IllegalArgumentException("Gagal membaca file gambar logo.")

        val srcW = rawBitmap.width.coerceAtLeast(1)
        val srcH = rawBitmap.height.coerceAtLeast(1)
        val scale = min(1f, MAX_DIM_PX.toFloat() / max(srcW, srcH).toFloat())
        val targetW = max(1, (srcW * scale).roundToInt())
        val targetH = max(1, (srcH * scale).roundToInt())

        val scaledBitmap = if (targetW != srcW || targetH != srcH) {
            Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true)
        } else {
            rawBitmap
        }

        val outFile = File(context.filesDir, LOGO_FILENAME)
        FileOutputStream(outFile).use { out ->
            scaledBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        if (scaledBitmap !== rawBitmap) {
            scaledBitmap.recycle()
        }
        rawBitmap.recycle()

        outFile.absolutePath
    }

    fun loadLogoBitmap(logoPath: String?): Bitmap? {
        if (logoPath.isNullOrBlank()) return null
        val file = File(logoPath)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun deleteLogo(context: Context, logoPath: String?) {
        if (!logoPath.isNullOrBlank()) {
            runCatching { File(logoPath).delete() }
        }
        runCatching { File(context.filesDir, LOGO_FILENAME).delete() }
    }
}
