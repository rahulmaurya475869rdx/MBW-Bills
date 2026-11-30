package com.mbwbill.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mbwbill.app.data.WarrantyCard
import com.mbwbill.app.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WarrantyListScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val warrantyCards by viewModel.warrantyCards.collectAsStateWithLifecycle()
    var selectedWarranty by remember { mutableStateOf<WarrantyCard?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Warranty Cards") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } }
            )
        }
    ) { padding ->
        if (warrantyCards.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Koi warranty card nahi hai.")
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(padding).fillMaxSize()
            ) {
                items(warrantyCards, key = { it.serialNo }) { wc ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp) // 👈 Compact height
                            .clickable { 
                                selectedWarranty = wc 
                                showDeleteConfirm = false
                            },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    wc.serialNo, 
                                    fontWeight = FontWeight.Bold, 
                                    textAlign = TextAlign.Center, 
                                    maxLines = 2, 
                                    overflow = TextOverflow.Ellipsis, 
                                    fontSize = 13.sp
                                )
                                // 👇 Manufacturing Date Show
                                if (wc.mfgDate.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        "Mfg: ${wc.mfgDate}", 
                                        fontSize = 11.sp, 
                                        color = MaterialTheme.colorScheme.onSecondaryContainer, 
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            
                            // Delete Button
                            IconButton(
                                onClick = { 
                                    selectedWarranty = wc
                                    showDeleteConfirm = true 
                                },
                                modifier = Modifier.align(Alignment.TopEnd).size(28.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Info Popup
    if (selectedWarranty != null && !showDeleteConfirm) {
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

    // Delete Confirm Popup
    if (showDeleteConfirm && selectedWarranty != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Warranty?") },
            text = { Text("Kya aap sach me is serial number ko delete karna chahte hain?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteWarranty(selectedWarranty!!.serialNo)
                        showDeleteConfirm = false
                        selectedWarranty = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
