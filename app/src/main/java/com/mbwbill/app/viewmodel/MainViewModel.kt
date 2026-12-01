package com.mbwbill.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.DocumentSnapshot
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
        // 👇 EXACT MATCH LOGIC (False positives fix)
        return repo.getAll().first().firstOrNull { c ->
            c.serialNo.split(",").map { it.trim() }.contains(serial)
        }
    }

    suspend fun saveWarrantySerial(serial: String, mfgDate: String): Boolean {
        return try {
            if (warrantyDao.getBySerial(serial) != null) return false
            warrantyDao.insert(WarrantyCard(serialNo = serial, mfgDate = mfgDate))
            backupData()
            true
        } catch (e: Exception) { false }
    }

    fun deleteWarranty(serialNo: String) {
        viewModelScope.launch {
            warrantyDao.deleteBySerial(serialNo)
            backupData()
            
            try {
                val auth = FirebaseAuth.getInstance()
                if (auth.currentUser == null) auth.signInAnonymously().await()
                FirebaseFirestore.getInstance().collection("warranty_cards").document(serialNo).delete().await()
            } catch (e: Exception) { e.printStackTrace() }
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

    fun deleteCustomer(id: Long, onDone: () -> Unit) {
        viewModelScope.launch { 
            val c = repo.getById(id)
            repo.deleteById(id) 
            backupData()
            
            if (c != null) {
                try {
                    val auth = FirebaseAuth.getInstance()
                    if (auth.currentUser == null) auth.signInAnonymously().await()
                    FirebaseFirestore.getInstance().collection("customers").document(c.createdAt.toString()).delete().await()
                } catch (e: Exception) { e.printStackTrace() }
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

    // 👇 FIX 1: Sirf tab sync karega jab DB khaali ho (Deleted data wapas nahi aayega)
    fun syncFromFolder(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val hasData = repo.getAll().first().isNotEmpty()
            if (!hasData) {
                val backup = StorageManager.loadBackupJson(getApplication())
                if (backup != null) {
                    for (c in backup.customers) { repo.insert(c) }
                    for (w in backup.warrantyCards) { warrantyDao.insert(w) }
                }
            }
            onComplete()
        }
    }

    // 👇 FIX 2: Pagination lagaya hai taaki bada data crash na kare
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

                // Fetch Customers in Chunks
                var lastDoc: DocumentSnapshot? = null
                var hasMore = true
                while (hasMore) {
                    var query = firestore.collection("customers").limit(50)
                    if (lastDoc != null) query = query.startAfter(lastDoc)
                    
                    val chunk = query.get().await()
                    if (chunk.isEmpty) break
                    
                    for (doc in chunk.documents) {
                        try {
                            val customer = Customer(
                                id = doc.getLong("id") ?: 0L,
                                name = doc.getString("name") ?: "",
                                address = doc.getString("address") ?: "",
                                mobile = doc.getString("mobile") ?: "",
                                serialNo = doc.getString("serialNo") ?: "",
                                dateOfSale = doc.getString("dateOfSale") ?: "",
                                dateOfInvoice = doc.getString("dateOfInvoice") ?: "",
                                billImages = gson.toJson(doc.get("billImages") as? List<String> ?: emptyList<String>()),
                                warrantyImages = gson.toJson(doc.get("warrantyImages") as? List<String> ?: emptyList<String>()),
                                synced = true,
                                createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                            )
                            repo.insert(customer)
                        } catch (e: Exception) { e.printStackTrace() }
                        current++
                        _restoreProgress.value = RestoreProgress(current, total)
                    }
                    lastDoc = chunk.documents.lastOrNull()
                    hasMore = chunk.size() == 50
                }

                // Fetch Warranties
                for (doc in wSnap.documents) {
                    try {
                        warrantyDao.insert(WarrantyCard(
                            serialNo = doc.getString("serialNo") ?: "",
                            mfgDate = doc.getString("mfgDate") ?: "",
                            createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                            synced = true
                        ))
                    } catch (e: Exception) { e.printStackTrace() }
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
