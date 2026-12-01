package com.mbwbill.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestore
import com.mbwbill.app.data.*
import com.mbwbill.app.util.StorageManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

// 👇 Data class Progress bar track karne ke liye
data class RestoreProgress(val current: Int, val total: Int)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    private val repo = CustomerRepository(db.customerDao())
    private val warrantyDao = db.warrantyDao()

    // 👇 Search Query
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    // 👇 Customers List (Search ke hisaab se)
    val customers: StateFlow<List<Customer>> = _searchQuery
        .debounce(200)
        .flatMapLatest { repo.search(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // 👇 Warranty Cards List (Search ke hisaab se)
    val warrantyCards: StateFlow<List<WarrantyCard>> = _searchQuery
        .debounce(200)
        .flatMapLatest { warrantyDao.search(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // 👇 Search History
    private val prefs = app.getSharedPreferences("search_prefs", Application.MODE_PRIVATE)
    private val _history = MutableStateFlow<List<String>>(emptyList())
    val history: StateFlow<List<String>> = _history

    // 👇 Cloud Restore Progress State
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

    fun deleteWarranty(serialNo: String) {
        viewModelScope.launch {
            warrantyDao.deleteBySerial(serialNo)
            backupData()
            // 👇 Cloud se bhi delete karo
            try {
                FirebaseFirestore.getInstance().collection("warranty_cards").document(serialNo).delete().await()
            } catch (e: Exception) { /* Offline ignore */ }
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
                    FirebaseFirestore.getInstance().collection("customers").document(c.createdAt.toString()).delete().await()
                } catch (e: Exception) { /* Offline ignore */ }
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
                _restoreProgress.value = RestoreProgress(0, 0) // Start Loading
                val firestore = FirebaseFirestore.getInstance()
                
                val cSnap = firestore.collection("customers").get().await()
                val wSnap = firestore.collection("warranty_cards").get().await()
                val total = cSnap.size() + wSnap.size()
                
                var current = 0
                _restoreProgress.value = RestoreProgress(current, total)

                for (doc in cSnap.documents) {
                    val c = doc.toObject(Customer::class.java)
                    if (c != null) repo.insert(c.copy(synced = true))
                    current++
                    _restoreProgress.value = RestoreProgress(current, total)
                }

                for (doc in wSnap.documents) {
                    val w = doc.toObject(WarrantyCard::class.java)
                    if (w != null) warrantyDao.insert(w.copy(synced = true))
                    current++
                    _restoreProgress.value = RestoreProgress(current, total)
                }

                backupData()
                _restoreProgress.value = null // Hide Progress
                onResult(true, "Cloud Data Restored Successfully!")
            } catch (e: Exception) {
                _restoreProgress.value = null
                onResult(false, "Restore Failed: ${e.message}")
            }
        }
    }
}
