package com.mbwbill.app.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.*
import com.mbwbill.app.sync.SyncWorker
import com.mbwbill.app.util.StorageManager
import com.mbwbill.app.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    onScan: () -> Unit,
    onOpenHistory: () -> Unit, // Naya
    onOpenWarranty: () -> Unit // Naya
) {
    val context = LocalContext.current
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val warrantyCards by viewModel.warrantyCards.collectAsStateWithLifecycle()
    
    var syncing by remember { mutableStateOf(false) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            StorageManager.saveFolderUri(context, uri)
            Toast.makeText(context, "Folder Set! Data Restoring...", Toast.LENGTH_SHORT).show()
            viewModel.syncFromFolder {
                viewModel.backupData()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("MBW Bill", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { folderPickerLauncher.launch(null) }) {
                        Icon(Icons.Default.Settings, contentDescription = "Storage")
                    }
                    IconButton(
                        enabled = !syncing,
                        onClick = {
                            syncing = true
                            val req = OneTimeWorkRequestBuilder<SyncWorker>()
                                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                                .build()
                            WorkManager.getInstance(context).enqueue(req)
                            WorkManager.getInstance(context).getWorkInfoByIdLiveData(req.id).observeForever { info ->
                                if (info != null && info.state.isFinished) { syncing = false; viewModel.backupData() }
                            }
                        }
                    ) {
                        if (syncing) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Sync, contentDescription = "Sync")
                    }
                }
            )
        },
        bottomBar = {
            BottomAppBar(
                actions = {
                    // 1. Search/Scan Button
                    IconButton(onClick = onScan) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan Search", tint = MaterialTheme.colorScheme.primary)
                    }
                    // 2. Add New Detail Button
                    Button(
                        onClick = onAdd,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("Add New Detail", color = MaterialTheme.colorScheme.onPrimary)
                    }
                    // 3. History Button
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.Default.History, contentDescription = "History")
                    }
                    // 4. Warranty Cards Button
                    IconButton(onClick = onOpenWarranty) {
                        Icon(Icons.Default.AddCard, contentDescription = "Warranty Scan")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { 
                    viewModel.setQuery(it)
                    if (it.length > 3) viewModel.addToHistory(it) // Search history save karo
                },
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                placeholder = { Text("Naam, mobile ya serial no search karo") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    IconButton(onClick = onScan) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan Search")
                    }
                },
                singleLine = true
            )

            if (customers.isEmpty() && warrantyCards.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Koi data nahi hai.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // 👇 Warranty Cards Search Results
                    if (warrantyCards.isNotEmpty()) {
                        item { Text("Warranty Cards Found:", modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Bold) }
                        items(warrantyCards) { wc ->
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                            ) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Badge, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(wc.serialNo, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // 👇 Main Customers List
                    if (customers.isNotEmpty()) {
                        item { Text("Customers:", modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Bold) }
                        items(customers, key = { it.id }) { c ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                    .clickable { onOpen(c.id) }
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(c.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                                        if (!c.synced) Text("●", color = MaterialTheme.colorScheme.error, fontSize = 10.sp)
                                        else Text("✓", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
                                    }
                                    Text("📱 ${c.mobile}", fontSize = 14.sp)
                                    Text("🔢 ${c.serialNo}", fontSize = 14.sp)
                                    if (c.dateOfSale.isNotBlank()) Text("📅 ${c.dateOfSale}", fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
