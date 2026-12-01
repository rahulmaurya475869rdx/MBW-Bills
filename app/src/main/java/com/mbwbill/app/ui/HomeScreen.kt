package com.mbwbill.app.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.*
import com.mbwbill.app.data.WarrantyCard
import com.mbwbill.app.sync.SyncWorker
import com.mbwbill.app.util.StorageManager
import com.mbwbill.app.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    onScan: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenWarranty: () -> Unit,
    onOpenCustomersList: () -> Unit,
    onOpenWarrantyList: () -> Unit
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val warrantyCards by viewModel.warrantyCards.collectAsStateWithLifecycle()
    
    var syncing by remember { mutableStateOf(false) }
    var syncCurrent by remember { mutableIntStateOf(0) }
    var syncTotal by remember { mutableIntStateOf(0) }
    var syncStatus by remember { mutableStateOf("Connecting to Cloud...") }
    var syncRequestId by remember { mutableStateOf<java.util.UUID?>(null) }
    
    val restoreProgress by viewModel.restoreProgress.collectAsStateWithLifecycle()
    var restoring by remember { mutableStateOf(false) }
    
    var selectedWarranty by remember { mutableStateOf<WarrantyCard?>(null) }
    var showRestoreConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(syncRequestId) {
        syncRequestId?.let { id ->
            WorkManager.getInstance(context).getWorkInfoByIdFlow(id).collect { info ->
                if (info != null) {
                    syncCurrent = info.progress.getInt("current", 0)
                    syncTotal = info.progress.getInt("total", 0)
                    syncStatus = info.progress.getString("status") ?: "Syncing..."
                    
                    if (info.state.isFinished) {
                        syncing = false
                        if (info.state == WorkInfo.State.SUCCEEDED) {
                            snackbarHostState.showSnackbar("Sync Completed Successfully!")
                            viewModel.backupData()
                        } else {
                            // 👇 Agar fail hua toh exact error message dikhayega
                            val errorMsg = info.outputData.getString("error") ?: "Sync Failed! Check internet."
                            snackbarHostState.showSnackbar(errorMsg)
                        }
                    }
                }
            }
        }
    }

    BackHandler(enabled = query.isNotBlank()) {
        viewModel.setQuery("")
        keyboardController?.hide()
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            StorageManager.saveFolderUri(context, uri)
            Toast.makeText(context, "Folder Set! Data Restoring...", Toast.LENGTH_SHORT).show()
            viewModel.syncFromFolder { viewModel.backupData() }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("MBW Bill", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(
                        enabled = !restoring && !syncing,
                        onClick = { showRestoreConfirm = true }
                    ) {
                        if (restoring) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.CloudDownload, contentDescription = "Restore Cloud")
                    }

                    IconButton(onClick = { folderPickerLauncher.launch(null) }) {
                        Icon(Icons.Default.Settings, contentDescription = "Storage")
                    }
                    
                    IconButton(
                        enabled = !syncing && !restoring,
                        onClick = {
                            syncing = true
                            syncCurrent = 0
                            syncTotal = 1 // Fake 1 taaki UI turant "0 / 1" dikhaye aur 0/0 na lage
                            syncStatus = "Starting Sync..."
                            val req = OneTimeWorkRequestBuilder<SyncWorker>()
                                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                                .build()
                            WorkManager.getInstance(context).enqueue(req)
                            syncRequestId = req.id
                        }
                    ) {
                        if (syncing) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Sync, contentDescription = "Sync")
                    }
                }
            )
        },
        bottomBar = {
            BottomAppBar(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onScan) { Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan") }
                    Button(
                        onClick = onAdd,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        shape = RoundedCornerShape(24.dp)
                    ) { Text("Add New Detail", fontWeight = FontWeight.Bold) }
                    IconButton(onClick = onOpenHistory) { Icon(Icons.Default.History, contentDescription = "History") }
                    IconButton(onClick = onOpenWarranty) { Icon(Icons.Default.AddCard, contentDescription = "Warranty") }
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.setQuery(it) },
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                placeholder = { Text("Search by name, mobile or serial no") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) { Icon(Icons.Default.Clear, contentDescription = "Clear") }
                    } else {
                        IconButton(onClick = onScan) { Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan") }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    viewModel.addToHistory(query)
                    keyboardController?.hide()
                })
            )

            // 👇 SYNC PROGRESS CARD
            if (syncing || restoring) {
                val current = if (syncing) syncCurrent else restoreProgress?.current ?: 0
                val total = if (syncing) syncTotal else restoreProgress?.total ?: 0
                val progress = if (total > 0) current.toFloat() / total.toFloat() else 0f
                
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (syncing) syncStatus else "Downloading from Cloud...",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "$current / $total",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${(progress * 100).toInt()}% completed",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }
            }

            if (query.isBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CategoryCard("Customers", customers.size, Icons.Default.Person, Modifier.weight(1f), onOpenCustomersList)
                    CategoryCard("Warranty Cards", warrantyCards.size, Icons.Default.Badge, Modifier.weight(1f), onOpenWarrantyList)
                }
            } else {
                if (customers.isEmpty() && warrantyCards.isEmpty()) {
                    // 👇 Yahan No Records Found ka text aayega (jab tu bolega tab add karenge)
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                         Text("Searching...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (warrantyCards.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Text("Warranty Cards", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(vertical = 4.dp))
                            }
                            items(warrantyCards, key = { it.serialNo }) { wc ->
                                Card(
                                    modifier = Modifier.fillMaxWidth().height(120.dp).clickable { selectedWarranty = wc },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                                ) {
                                    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(Icons.Default.Badge, null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                        Spacer(Modifier.height(4.dp))
                                        Text(wc.serialNo, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                                        if (wc.mfgDate.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text("Mfg: ${wc.mfgDate}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                        }

                        if (customers.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Text("Customers", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(vertical = 4.dp))
                            }
                            items(customers, key = { it.id }) { c ->
                                Card(
                                    modifier = Modifier.fillMaxWidth().height(110.dp).clickable { onOpen(c.id) },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(c.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Spacer(Modifier.height(4.dp))
                                        Text("📱 ${c.mobile}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            
            if (query.isBlank()) {
                Spacer(Modifier.weight(1f))
            }
            Text(
                text = "Designed & Developed by Rahul Maurya",
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                textAlign = TextAlign.Center,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
        }
    }

    if (selectedWarranty != null) {
        AlertDialog(
            onDismissRequest = { selectedWarranty = null },
            icon = { Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(48.dp)) },
            title = { Text("Warranty Serial No.") },
            text = { 
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(selectedWarranty!!.serialNo, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    if (selectedWarranty!!.mfgDate.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Mfg Date: ${selectedWarranty!!.mfgDate}", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Saved on: ${java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(selectedWarranty!!.createdAt))}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { Button(onClick = { selectedWarranty = null }) { Text("Close") } }
        )
    }

    if (showRestoreConfirm) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirm = false },
            title = { Text("Restore from Cloud?") },
            text = { Text("This will download all data from the cloud. Existing local data might get overwritten. Are you sure?") },
            confirmButton = {
                Button(onClick = {
                    showRestoreConfirm = false
                    restoring = true
                    viewModel.restoreFromCloud { success, msg ->
                        restoring = false
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                }) { Text("Yes, Restore") }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun CategoryCard(title: String, count: Int, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.height(140.dp).clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.height(8.dp))
            Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text("$count Items", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}
