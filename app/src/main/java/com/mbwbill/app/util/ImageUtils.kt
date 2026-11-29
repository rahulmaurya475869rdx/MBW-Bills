package com.mbwbill.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ImageUtils {
    suspend fun compressAndSave(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        try {
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext ""
            val bitmap = BitmapFactory.decodeStream(input)
            input.close()
            if (bitmap == null) return@withContext ""

            // 👇 Size aur Text readability ka balance (1080p Max, 80% Quality)
            val maxWidth = 1080
            val maxHeight = 1920
            var width = bitmap.width
            var height = bitmap.height

            if (width > maxWidth || height > maxHeight) {
                val ratio = minOf(maxWidth.toFloat() / width, maxHeight.toFloat() / height)
                width = (width * ratio).toInt()
                height = (height * ratio).toInt()
            }

            val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
            val fileName = "img_${System.currentTimeMillis()}.jpg"
            val imagesFolder = StorageManager.getImagesFolder(context)
            
            if (imagesFolder != null) {
                val file = imagesFolder.createFile("image/jpeg", fileName)
                if (file != null) {
                    val outputStream = context.contentResolver.openOutputStream(file.uri)
                    if (outputStream != null) {
                        // 80% compression for good text readability
                        scaled.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
                        outputStream.close()
                        return@withContext file.uri.toString()
                    }
                }
            }
            
            // Fallback (Agar user ne folder delete kar diya ho)
            val fallbackDir = File(context.filesDir, "images").apply { mkdirs() }
            val fallbackFile = File(fallbackDir, fileName)
            FileOutputStream(fallbackFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }
            fallbackFile.absolutePath
            
        } catch (e: Exception) {
            e.printStackTrace()
            ""
        }
    }
}
