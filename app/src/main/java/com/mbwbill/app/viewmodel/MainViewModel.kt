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
            } catch (e: Exception) { /* Ignore if offline */ }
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

    // 👇 Updated Delete Logic (Cloud se bhi delete karega)
    fun deleteCustomer(id: Long, onDone: () -> Unit) {
        viewModelScope.launch { 
            val c = repo.getById(id)
            repo.deleteById(id) 
            backupData()
            if (c != null) {
                try {
                    FirebaseFirestore.getInstance().collection("customers").document(c.createdAt.toString()).delete().await()
                } catch (e: Exception) { /* Ignore if offline */ }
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

    // 👇 RESTORE FROM CLOUD FUNCTION
    fun restoreFromCloud(onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            try {
                val firestore = FirebaseFirestore.getInstance()
                
                // Fetch Customers
                val customerSnap = firestore.collection("customers").get().await()
                val cloudCustomers = customerSnap.documents.mapNotNull { doc ->
                    try {
                        val c = doc.toObject(Customer::class.java)
                        c?.copy(synced = true) // Restore karte waqt synced=true kar do
                    } catch (e: Exception) { null }
                }
                for (c in cloudCustomers) { repo.insert(c) }

                // Fetch Warranty Cards
                val warrantySnap = firestore.collection("warranty_cards").get().await()
                val cloudWarranty = warrantySnap.documents.mapNotNull { doc ->
                    try {
                        val w = doc.toObject(WarrantyCard::class.java)
                        w?.copy(synced = true)
                    } catch (e: Exception) { null }
                }
                for (w in cloudWarranty) { warrantyDao.insert(w) }
                
                backupData()
                onResult(true, "Cloud Data Restored Successfully!")
            } catch (e: Exception) {
                e.printStackTrace()
                onResult(false, "Restore Failed: ${e.message}")
            }
        }
    }
}
