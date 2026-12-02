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

            if (totalItems == 0) {
                setProgress(workDataOf("current" to 0, "total" to 0, "status" to "Everything is up to date!"))
                return Result.success()
            }

            var currentItem = 0
            setProgress(workDataOf("current" to currentItem, "total" to totalItems, "status" to "Syncing data..."))

            for (c in unsyncedCustomers) {
                setProgress(workDataOf("current" to currentItem, "total" to totalItems, "status" to "Checking images for ${c.name}..."))
                
                // Agar images pehle se cloud pe hain (http se start hoti hain) toh upload skip karo
                val billUrls = processImages(c.billImages) 
                val warrantyUrls = processImages(c.warrantyImages)

                setProgress(workDataOf("current" to currentItem, "total" to totalItems, "status" to "Saving ${c.name}..."))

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
            // Network issue: 3 baar fail hone ke baad stop karega
            if (runAttemptCount < 3) Result.retry() 
            else Result.failure(workDataOf("error" to "Network error. Sync stopped after 3 retries."))
        } catch (e: Exception) {
            e.printStackTrace()
            // Baki koi bhi error aaye toh turant stop karega aur UI ko bata dega
            Result.failure(workDataOf("error" to (e.message ?: "Unknown Sync Error")))
        }
    }

    private fun processImages(json: String): List<String> {
        if (json.isBlank() || json == "[]") return emptyList()
        val paths: Array<String> = Gson().fromJson(json, Array<String>::class.java)
        val finalUrls = mutableListOf<String>()
        
        for (p in paths) {
            if (p.isBlank()) continue 
            
            // 👇 MAGIC FIX: Agar path pehle se http (Cloudinary URL) hai, toh upload mat karo, direct save karo
            if (p.startsWith("http")) {
                finalUrls.add(p)
            } else {
                // Agar local path hai toh upload karo
                val url = CloudinaryUploader.upload(applicationContext, p) 
                finalUrls.add(url)
            }
        }
        return finalUrls
    }
}
