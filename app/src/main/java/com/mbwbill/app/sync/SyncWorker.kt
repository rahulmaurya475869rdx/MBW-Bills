package com.mbwbill.app.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.gson.Gson
import com.mbwbill.app.data.AppDatabase
import com.mbwbill.app.util.CloudinaryUploader
import kotlinx.coroutines.tasks.await
import java.io.IOException

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val auth = FirebaseAuth.getInstance()
            if (auth.currentUser == null) {
                auth.signInAnonymously().await()
            }

            val db = AppDatabase.get(applicationContext)
            val customerDao = db.customerDao()
            val warrantyDao = db.warrantyDao()
            val firestore = FirebaseFirestore.getInstance()

            val unsyncedCustomers = customerDao.getUnsynced()
            val unsyncedWarranty = warrantyDao.getUnsynced()
            val totalItems = unsyncedCustomers.size + unsyncedWarranty.size

            var currentItem = 0
            setProgress(workDataOf("current" to currentItem, "total" to totalItems))

            for (c in unsyncedCustomers) {
                // 👇 Agar image upload fail hui to sync skip karo, data loss na ho
                val billUrls = uploadImages(c.billImages) 
                val warrantyUrls = uploadImages(c.warrantyImages)
                
                if (billUrls == null || warrantyUrls == null) {
                    return Result.retry() // Image upload fail, retry later
                }

                val data = hashMapOf(
                    "id" to c.id, "name" to c.name, "address" to c.address,
                    "mobile" to c.mobile, "serialNo" to c.serialNo,
                    "dateOfSale" to c.dateOfSale, "dateOfInvoice" to c.dateOfInvoice,
                    "billImages" to billUrls, "warrantyImages" to warrantyUrls,
                    "createdAt" to c.createdAt
                )
                firestore.collection("customers").document(c.createdAt.toString()).set(data).await()
                customerDao.markSynced(c.id)

                currentItem++
                setProgress(workDataOf("current" to currentItem, "total" to totalItems))
            }

            for (w in unsyncedWarranty) {
                val data = hashMapOf(
                    "serialNo" to w.serialNo, "mfgDate" to w.mfgDate, "createdAt" to w.createdAt
                )
                firestore.collection("warranty_cards").document(w.serialNo).set(data).await()
                warrantyDao.markSynced(w.serialNo)

                currentItem++
                setProgress(workDataOf("current" to currentItem, "total" to totalItems))
            }

            Result.success()
        } catch (e: IOException) {
            // 👇 Network issue pe Retry karega, fail nahi hoga
            Result.retry()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure(workDataOf("error" to e.message))
        }
    }

    // Returns null if any upload fails
    private fun uploadImages(json: String): List<String>? {
        if (json.isBlank() || json == "[]") return emptyList()
        return try {
            val paths: Array<String> = Gson().fromJson(json, Array<String>::class.java)
            val uploadedUrls = mutableListOf<String>()
            for (p in paths) {
                val url = CloudinaryUploader.upload(applicationContext, p)
                if (url != null) uploadedUrls.add(url) else return null // Fail hone pe null
            }
            uploadedUrls
        } catch (e: Exception) { null }
    }
}
