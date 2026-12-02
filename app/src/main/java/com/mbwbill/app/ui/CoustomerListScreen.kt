package com.mbwbill.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Person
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
import com.mbwbill.app.data.Customer
import com.mbwbill.app.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerListScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit
) {
    val allCustomers by viewModel.customers.collectAsStateWithLifecycle()

    // 👇 State for Navigation Level
    var selectedYear by remember { mutableStateOf<String?>(null) }
    var selectedMonth by remember { mutableStateOf<String?>(null) }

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

    // 👇 Data Grouping Logic (Assuming dateOfSale format is YYYY/MM/DD)
    val groupedByYear = allCustomers.groupBy { c ->
        if (c.dateOfSale.contains("/")) c.dateOfSale.substringBefore("/") else "Unknown"
    }.toSortedMap(compareByDescending { it })

    val monthNames = mapOf(
        "01" to "Jan", "02" to "Feb", "03" to "Mar", "04" to "Apr", 
        "05" to "May", "06" to "Jun", "07" to "Jul", "08" to "Aug", 
        "09" to "Sep", "10" to "Oct", "11" to "Nov", "12" to "Dec", "Unknown" to "Unknown"
    )
    val monthsOrder = listOf("01", "02", "03", "04", "05", "06", "07", "08", "09", "10", "11", "12")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        when {
                            selectedMonth != null -> "${monthNames[selectedMonth]} $selectedYear"
                            selectedYear != null -> "Year: $selectedYear"
                            else -> "All Customers"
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
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No customers found.") }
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
                    val yearCustomers = groupedByYear[selectedYear] ?: emptyList()
                    val groupedByMonth = yearCustomers.groupBy { c ->
                        if (c.dateOfSale.contains("/")) c.dateOfSale.split("/").getOrNull(1) ?: "Unknown" else "Unknown"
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
                                    Text(monthNames[month] ?: month, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                    Text("$count Items", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                            }
                        }
                    }
                }

                // Level 3: Show Items for selected Month
                selectedYear != null && selectedMonth != null -> {
                    val monthCustomers = groupedByYear[selectedYear]?.filter { c ->
                        val m = if (c.dateOfSale.contains("/")) c.dateOfSale.split("/").getOrNull(1) ?: "Unknown" else "Unknown"
                        m == selectedMonth
                    } ?: emptyList()

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(monthCustomers, key = { it.id }) { c ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .clickable { onOpen(c.id) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(12.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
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
    }
}
