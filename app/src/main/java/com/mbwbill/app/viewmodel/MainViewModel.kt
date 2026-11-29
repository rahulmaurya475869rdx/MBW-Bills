package com.mbwbill.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mbwbill.app.data.*
import com.mbwbill.app.util.StorageManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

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

    // 👇 Search History Logic (SharedPreferences)
    private val prefs = app.getSharedPreferences("search_prefs", Application.MODE_PRIVATE)
    private val _history = MutableStateFlow<List<String>>(emptyList())
    val history: StateFlow<List<String>> = _history

    init {
        loadHistory()
    }

    fun setQuery(q: String) { 
        _searchQuery.value = q 
    }

    fun addToHistory(query: String) {
        if (query.isBlank()) return
        val current = _history.value.toMutableList()
        current.remove(query) // Remove if exists to push to top
        current.add(0, query)
        if (current.size > 20) current.removeAt(20) // Max 20 items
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

    // 👇 Save logic with duplicate check
    suspend fun findCustomerBySerial(serial: String): Customer? {
        return repo.getBySerial(serial)
    }

    suspend fun saveWarrantySerial(serial: String): Boolean {
        return try {
            if (warrantyDao.getBySerial(serial) != null) return false // Already exists
            warrantyDao.insert(WarrantyCard(serial))
            true
        } catch (e: Exception) { false }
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

    fun delete(id: Long) {
        viewModelScope.launch { 
            repo.deleteById(id) 
            backupData()
        }
    }

    fun backupData() {
        viewModelScope.launch {
            val allCustomers = repo.getAll().first()
            StorageManager.saveBackupJson(getApplication(), allCustomers)
        }
    }

    fun syncFromFolder(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val backup = StorageManager.loadBackupJson(getApplication())
            if (!backup.isNullOrEmpty()) {
                for (c in backup) { repo.insert(c) }
            }
            onComplete()
        }
    }
}
