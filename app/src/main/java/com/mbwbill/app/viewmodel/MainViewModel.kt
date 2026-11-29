package com.mbwbill.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mbwbill.app.data.AppDatabase
import com.mbwbill.app.data.Customer
import com.mbwbill.app.data.CustomerRepository
import com.mbwbill.app.util.StorageManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = CustomerRepository(AppDatabase.get(app).customerDao())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    val customers: StateFlow<List<Customer>> = _searchQuery
        .debounce(200)
        .flatMapLatest { repo.search(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setQuery(q: String) { _searchQuery.value = q }

    suspend fun getById(id: Long) = repo.getById(id)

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

    // 👇 Naya Function: Folder se JSON read karke Room DB me load karega
    fun syncFromFolder(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val backup = StorageManager.loadBackupJson(getApplication())
            if (!backup.isNullOrEmpty()) {
                for (c in backup) {
                    repo.insert(c) // REPLACE strategy use ho rahi hai
                }
            }
            onComplete()
        }
    }

    fun importDataFromFolder(onComplete: () -> Unit) {
        syncFromFolder(onComplete)
    }
}
