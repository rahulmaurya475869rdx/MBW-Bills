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
            // 👇 1. Auth Check
            setProgress(workDataOf("current" to 0, "total" to 0, "status" to "Authenticating..."))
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

            // Agar sync karne ke liye kuch nahi hai
            if (totalItems == 0) {
                setProgress(workDataOf("current" to 0, "total" to 0, "status" to "Everything is up to date!"))
                return Result.success()
            }

            var currentItem = 0
            setProgress(workDataOf("current" to currentItem, "total" to totalItems, "status" to "Syncing data..."))

            // 👇 2. Sync Customers
            for (c in unsyncedCustomers) {
                setProgress(workDataOf("current" to currentItem, "total" to totalItems, "status" to "Uploading images for ${c.name}..."))
                
                // Agar image fail hui to exception throw hoga (null return karega)
                val billUrls = uploadImages(c.billImages) 
                val warrantyUrls = uploadImages(c.warrantyImages)
                
                if (billUrls == null || warrantyUrls == null) {
                    throw Exception("Image upload failed. Check internet.")
                }

                setProgress(workDataOf("current" to currentItem, "total" to totalItems, "status" to "Saving ${c.name} to database..."))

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
                setProgress(workDataOf("current" to currentItem, "total" to totalItems, "status" to "Syncing data..."))
            }

            // 👇 3. Sync Warranty Cards
            for (w in unsyncedWarranty) {
                setProgress(workDataOf("current" to currentItem, "total" to totalItems, "status" to "Syncing Warranty Card..."))
                
                val data = hashMapOf(
                    "serialNo" to w.serialNo, "mfgDate" to w.mfgDate, "createdAt" to w.createdAt
                )
                firestore.collection("warranty_cards").document(w.serialNo).set(data).await()
                warrantyDao.markSynced(w.serialNo)

                currentItem++
                setProgress(workDataOf("current" to currentItem, "total" to totalItems, "status" to "Syncing data..."))
            }

            Result.success()
        } catch (e: IOException) {
            // Network issue
            if (runAttemptCount < 3) Result.retry() else Result.failure(workDataOf("error" to "Network error. Please check internet."))
        } catch (e: Exception) {
            e.printStackTrace()
            // 👇 Yahan hum exact error message bhej rahe hain UI ko
            Result.failure(workDataOf("error" to (e.message ?: "Unknown Sync Error")))
        }
    }

    // Returns null if any upload fails (which triggers a failure in doWork)
    private fun uploadImages(json: String): List<String>? {
        if (json.isBlank() || json == "[]") return emptyList()
        return try {
            val paths: Array<String> = Gson().fromJson(json, Array<String>::class.java)
            val uploadedUrls = mutableListOf<String>()
            for (p in paths) {
                val url = CloudinaryUploader.upload(applicationContext, p)
                if (url != null) uploadedUrls.add(url) else return null
            }
            uploadedUrls
        } catch (e: Exception) { null }
    }
}
