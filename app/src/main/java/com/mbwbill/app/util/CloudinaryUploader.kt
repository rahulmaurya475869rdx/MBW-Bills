package com.mbwbill.app.util

import android.content.Context
import android.net.Uri
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

object CloudinaryUploader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // 👇 Ab ye null nahi bhejega, balki fail hone pe Error (Exception) throw karega
    fun upload(context: Context, uriString: String): String {
        val uri = Uri.parse(uriString)
        // Agar file delete ho gayi hai ya path galat hai
        val inputStream = context.contentResolver.openInputStream(uri) 
            ?: throw Exception("Image file not found or permission denied. Path: $uriString")

        val tempFile = File(context.cacheDir, "upload_${System.currentTimeMillis()}.jpg")
        tempFile.outputStream().use { output -> inputStream.copyTo(output) }
        inputStream.close()

        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addDataPart("upload_preset", Config.CLOUDINARY_UPLOAD_PRESET)
            .addDataPart("file", tempFile.name, tempFile.asRequestBody("image/*".toMediaType()))
            .build()

        val req = Request.Builder()
            .url("https://api.cloudinary.com/v1_1/${Config.CLOUDINARY_CLOUD_NAME}/image/upload")
            .post(body)
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val err = resp.body?.string() ?: "Unknown error"
                tempFile.delete()
                // Agar Cloudinary pe preset galat hai ya unsigned nahi hai
                throw Exception("Cloudinary Error ${resp.code}: $err")
            }
            val json = JSONObject(resp.body?.string() ?: "")
            tempFile.delete()
            val url = json.optString("secure_url")
            if (url.isBlank()) throw Exception("Cloudinary returned empty URL")
            return url
        }
    }
}
