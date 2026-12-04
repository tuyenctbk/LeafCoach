package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

object ImageUtils {

    fun createCameraPhotoUri(context: Context): Uri {
        val dir = File(context.cacheDir, "triage_photos").apply { mkdirs() }
        val file = File(dir, "leaf_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun copyToAppStorage(context: Context, sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val bitmap = decodeScaledBitmap(context, sourceUri, maxDimension = 1080) ?: return@withContext null
            val dir = File(context.filesDir, "plant_photos").apply { mkdirs() }
            val outFile = File(dir, "plant_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 86, stream)
            }
            bitmap.recycle()
            Uri.fromFile(outFile).toString()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun decodeScaledBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1024
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOptions)
            }
            val rawWidth = boundsOptions.outWidth
            val rawHeight = boundsOptions.outHeight
            if (rawWidth <= 0 || rawHeight <= 0) return@withContext null

            var sampleSize = 1
            val longest = max(rawWidth, rawHeight)
            while (longest / sampleSize > maxDimension * 2) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOptions)
            } ?: return@withContext null

            val scale = maxDimension.toFloat() / max(decoded.width, decoded.height).toFloat()
            if (scale < 1f) {
                val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                if (scaled != decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        } catch (_: Exception) {
            null
        }
    }
}
