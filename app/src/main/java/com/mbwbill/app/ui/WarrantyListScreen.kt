package com.mbwbill.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarMonth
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
    val allWarrantyCards by viewModel.warrantyCards.collectAsStateWithLifecycle()
    
    // 👇 State for Navigation Level
    var selectedYear by remember { mutableStateOf<String?>(null) }
    var selectedMonth by remember { mutableStateOf<String?>(null) }
    var selectedWarranty by remember { mutableStateOf<WarrantyCard?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // 👇 Back Button Handling
    BackHandler {
        if (selectedMonth != null) {
            selectedMonth = null
        } else if (selectedYear != null) {
            selectedYear = null
        } else {
            onBack()
        }
    }

    // 👇 Data Grouping Logic
    val groupedByYear = allWarrantyCards.groupBy { card ->
        if (card.mfgDate.contains("-")) card.mfgDate.substringBefore("-") else "Unknown"
    }.toSortedMap(compareByDescending { it })

    val monthsOrder = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        when {
                            selectedMonth != null -> "$selectedMonth $selectedYear"
                            selectedYear != null -> "Year: $selectedYear"
                            else -> "Warranty Cards"
                        }
                    ) 
                },
                navigationIcon = { 
                    IconButton(onClick = {
                        if (selectedMonth != null) selectedMonth = null
                        else if (selectedYear != null) selectedYear = null
                        else onBack()
                    }) { Icon(Icons.Default.ArrowBack, null) } 
                }
            )
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                // Level 1: Show Years
                selectedYear == null -> {
                    if (groupedByYear.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No warranty cards found.") }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(groupedByYear.keys.toList()) { year ->
                                val count = groupedByYear[year]?.size ?: 0
                                Card(
                                    modifier = Modifier.height(100.dp).clickable { selectedYear = year },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                                ) {
                                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                        Spacer(Modifier.height(8.dp))
                                        Text(year, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                        Text("$count Items", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                }
                            }
                        }
                    }
                }
                
                // Level 2: Show Months for selected Year
                selectedYear != null && selectedMonth == null -> {
                    val yearCards = groupedByYear[selectedYear] ?: emptyList()
                    val groupedByMonth = yearCards.groupBy { 
                        if (it.mfgDate.contains("-")) it.mfgDate.substringAfter("-") else "Unknown"
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val availableMonths = monthsOrder.filter { groupedByMonth.containsKey(it) } + if (groupedByMonth.containsKey("Unknown")) listOf("Unknown") else emptyList()
                        items(availableMonths) { month ->
                            val count = groupedByMonth[month]?.size ?: 0
                            Card(
                                modifier = Modifier.height(80.dp).clickable { selectedMonth = month },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                            ) {
                                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(month, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                    Text("$count Items", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                            }
                        }
                    }
                }
                
                // Level 3: Show Items for selected Month
                selectedYear != null && selectedMonth != null -> {
                    val monthCards = groupedByYear[selectedYear]?.filter { 
                        if (it.mfgDate.contains("-")) it.mfgDate.substringAfter("-") == selectedMonth else selectedMonth == "Unknown" 
                    } ?: emptyList()

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(monthCards, key = { it.serialNo }) { wc ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp)
                                    .clickable { selectedWarranty = wc; showDeleteConfirm = false },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(12.dp),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.height(4.dp))
                                        Text(wc.serialNo, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                                        if (wc.mfgDate.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text("Mfg: ${wc.mfgDate}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                    IconButton(
                                        onClick = { selectedWarranty = wc; showDeleteConfirm = true },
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
        }
    }

    // Dialogs (Detail and Delete) stay the same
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

    if (showDeleteConfirm && selectedWarranty != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Warranty?") },
            text = { Text("Are you sure you want to delete this serial number?") },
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
