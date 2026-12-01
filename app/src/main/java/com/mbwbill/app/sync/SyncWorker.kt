package com.mbwbill.app.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.gson.Gson
import com.mbwbill.app.data.AppDatabase
import com.mbwbill.app.data.Customer
import com.mbwbill.app.data.WarrantyCard
import com.mbwbill.app.util.CloudinaryUploader
import kotlinx.coroutines.tasks.await

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            // 👇 1. Check karo ki user Firebase me logged in hai ya nahi
            val auth = FirebaseAuth.getInstance()
            if (auth.currentUser == null) {
                auth.signInAnonymously().await() // Agar nahi hai to silently login karo
            }

            val db = AppDatabase.get(applicationContext)
            val customerDao = db.customerDao()
            val warrantyDao = db.warrantyDao()
            val firestore = FirebaseFirestore.getInstance()

            // 2. Sync Customers
            val unsyncedCustomers = customerDao.getUnsynced()
            for (c in unsyncedCustomers) {
                val billUrls = uploadImages(c.billImages)
                val warrantyUrls = uploadImages(c.warrantyImages)
                val data = hashMapOf(
                    "id" to c.id,
                    "name" to c.name,
                    "address" to c.address,
                    "mobile" to c.mobile,
                    "serialNo" to c.serialNo,
                    "dateOfSale" to c.dateOfSale,
                    "dateOfInvoice" to c.dateOfInvoice,
                    "billImages" to billUrls,
                    "warrantyImages" to warrantyUrls,
                    "createdAt" to c.createdAt
                )
                firestore.collection("customers").document(c.createdAt.toString()).set(data).await()
                customerDao.markSynced(c.id)
            }

            // 3. Sync Warranty Cards
            val unsyncedWarranty = warrantyDao.getUnsynced()
            for (w in unsyncedWarranty) {
                val data = hashMapOf(
                    "serialNo" to w.serialNo,
                    "mfgDate" to w.mfgDate,
                    "createdAt" to w.createdAt
                )
                firestore.collection("warranty_cards").document(w.serialNo).set(data).await()
                warrantyDao.markSynced(w.serialNo)
            }

            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            // 👇 Infinite loop rokne ke liye retry ki jagah failure use kiya
            Result.failure() 
        }
    }

    private fun uploadImages(json: String): List<String> {
        if (json.isBlank() || json == "[]") return emptyList()
        return try {
            val paths: Array<String> = Gson().fromJson(json, Array<String>::class.java)
            paths.mapNotNull { p ->
                CloudinaryUploader.upload(applicationContext, p)
            }
        } catch (e: Exception) { emptyList() }
    }
}
