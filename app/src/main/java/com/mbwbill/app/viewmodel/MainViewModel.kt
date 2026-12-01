package com.mbwbill.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.gson.Gson
import com.mbwbill.app.data.*
import com.mbwbill.app.util.StorageManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class RestoreProgress(val current: Int, val total: Int)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    private val repo = CustomerRepository(db.customerDao())
    private val warrantyDao = db.warrantyDao()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    val customers: StateFlow<List<Customer>> = _searchQuery
        .debounce(200)
        .flatMapLatest { repo.search(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val warrantyCards: StateFlow<List<WarrantyCard>> = _searchQuery
        .debounce(200)
        .flatMapLatest { warrantyDao.search(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val prefs = app.getSharedPreferences("search_prefs", Application.MODE_PRIVATE)
    private val _history = MutableStateFlow<List<String>>(emptyList())
    val history: StateFlow<List<String>> = _history

    private val _restoreProgress = MutableStateFlow<RestoreProgress?>(null)
    val restoreProgress: StateFlow<RestoreProgress?> = _restoreProgress

    init {
        loadHistory()
    }

    fun setQuery(q: String) { _searchQuery.value = q }

    fun addToHistory(query: String) {
        if (query.isBlank()) return
        val current = _history.value.toMutableList()
        current.remove(query)
        current.add(0, query)
        if (current.size > 20) current.removeAt(20)
        _history.value = current
        prefs.edit().putStringSet("history", current.toSet()).apply()
    }

    private fun loadHistory() {
        val set = prefs.getStringSet("history", emptySet()) ?: emptySet()
        _history.value = set.toList()
    }

    fun clearHistory() {
        _history.value = emptyList()
        prefs.edit().remove("history").apply()
    }

    suspend fun findCustomerBySerial(serial: String): Customer? {
        return repo.getBySerial(serial)
    }

    suspend fun saveWarrantySerial(serial: String, mfgDate: String): Boolean {
        return try {
            if (warrantyDao.getBySerial(serial) != null) return false
            warrantyDao.insert(WarrantyCard(serialNo = serial, mfgDate = mfgDate))
            backupData()
            true
        } catch (e: Exception) { false }
    }

    // 👇 FIXED: Firebase Auth check ke sath Cloud se delete
    fun deleteWarranty(serialNo: String) {
        viewModelScope.launch {
            // 1. Pehle local database se delete karo
            warrantyDao.deleteBySerial(serialNo)
            backupData()
            
            // 2. Phir Cloud se delete karne ki koshish karo
            try {
                val auth = FirebaseAuth.getInstance()
                if (auth.currentUser == null) {
                    auth.signInAnonymously().await() // Agar logged out hai to login karo
                }
                FirebaseFirestore.getInstance().collection("warranty_cards").document(serialNo).delete().await()
            } catch (e: Exception) {
                e.printStackTrace() // Agar net nahi hai to ignore karo, local se to delete ho hi gaya
            }
        }
    }

    fun save(c: Customer, onDone: () -> Unit) {
        viewModelScope.launch {
            try {
                if (c.id == 0L) repo.insert(c) else repo.update(c)
                backupData() 
                onDone()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    suspend fun getById(id: Long) = repo.getById(id)

    // 👇 FIXED: Customer delete karne ka logic
    fun deleteCustomer(id: Long, onDone: () -> Unit) {
        viewModelScope.launch { 
            val c = repo.getById(id)
            
            // 1. Local se delete karo
            repo.deleteById(id) 
            backupData()
            
            // 2. Cloud se delete karo
            if (c != null) {
                try {
                    val auth = FirebaseAuth.getInstance()
                    if (auth.currentUser == null) {
                        auth.signInAnonymously().await()
                    }
                    FirebaseFirestore.getInstance().collection("customers").document(c.createdAt.toString()).delete().await()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            onDone()
        }
    }

    fun backupData() {
        viewModelScope.launch {
            val allCustomers = repo.getAll().first()
            val allWarranty = warrantyDao.getAll().first()
            StorageManager.saveBackupJson(getApplication(), BackupData(allCustomers, allWarranty))
        }
    }

    fun syncFromFolder(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val backup = StorageManager.loadBackupJson(getApplication())
            if (backup != null) {
                for (c in backup.customers) { repo.insert(c) }
                for (w in backup.warrantyCards) { warrantyDao.insert(w) }
            }
            onComplete()
        }
    }

    fun restoreFromCloud(onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            try {
                _restoreProgress.value = RestoreProgress(0, 0)
                val firestore = FirebaseFirestore.getInstance()
                val gson = Gson()
                
                val cSnap = firestore.collection("customers").get().await()
                val wSnap = firestore.collection("warranty_cards").get().await()
                val total = cSnap.size() + wSnap.size()
                
                var current = 0
                _restoreProgress.value = RestoreProgress(current, total)

                for (doc in cSnap.documents) {
                    try {
                        val id = doc.getLong("id") ?: 0L
                        val name = doc.getString("name") ?: ""
                        val address = doc.getString("address") ?: ""
                        val mobile = doc.getString("mobile") ?: ""
                        val serialNo = doc.getString("serialNo") ?: ""
                        val dateOfSale = doc.getString("dateOfSale") ?: ""
                        val dateOfInvoice = doc.getString("dateOfInvoice") ?: ""
                        val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()

                        @Suppress("UNCHECKED_CAST")
                        val billImagesList = doc.get("billImages") as? List<String> ?: emptyList()
                        val billImagesJson = gson.toJson(billImagesList)

                        @Suppress("UNCHECKED_CAST")
                        val warrantyImagesList = doc.get("warrantyImages") as? List<String> ?: emptyList()
                        val warrantyImagesJson = gson.toJson(warrantyImagesList)

                        val customer = Customer(
                            id = id,
                            name = name,
                            address = address,
                            mobile = mobile,
                            serialNo = serialNo,
                            dateOfSale = dateOfSale,
                            dateOfInvoice = dateOfInvoice,
                            billImages = billImagesJson,
                            warrantyImages = warrantyImagesJson,
                            synced = true,
                            createdAt = createdAt
                        )
                        repo.insert(customer)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    current++
                    _restoreProgress.value = RestoreProgress(current, total)
                }

                for (doc in wSnap.documents) {
                    try {
                        val serialNo = doc.getString("serialNo") ?: ""
                        val mfgDate = doc.getString("mfgDate") ?: ""
                        val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                        
                        val warranty = WarrantyCard(
                            serialNo = serialNo,
                            mfgDate = mfgDate,
                            createdAt = createdAt,
                            synced = true
                        )
                        warrantyDao.insert(warranty)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    current++
                    _restoreProgress.value = RestoreProgress(current, total)
                }

                backupData()
                _restoreProgress.value = null
                onResult(true, "Cloud Data Restored Successfully!")
            } catch (e: Exception) {
                _restoreProgress.value = null
                onResult(false, "Restore Failed: ${e.message}")
            }
        }
    }
}
