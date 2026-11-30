package com.mbwbill.app.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mbwbill.app.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WarrantyScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 👇 rememberSaveable ka use kiya taaki process kill par bhi year yaad rahe
    var selectedYear by rememberSaveable { mutableStateOf("") }
    var scannedSerial by remember { mutableStateOf<String?>(null) }
    var showMonthDialog by remember { mutableStateOf(false) }

    if (selectedYear.isEmpty()) {
        // Step 1: Year Selection (Sirf tab dikhega jab year select nahi hoga)
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Select Mfg Year") },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Kripya Manufacturing Year select karein", fontSize = 16.sp)
                Spacer(Modifier.height(24.dp))
                val years = listOf("2022", "2023", "2024", "2025", "2026")
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(years) { year ->
                        Card(
                            modifier = Modifier.height(80.dp).clickable { selectedYear = year },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(year, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                }
            }
        }
    } else {
        // Step 2: Scanner aur Month Dialog
        Box(Modifier.fillMaxSize()) {
            ScannerScreen(
                onBack = onBack,
                isContinuousMode = true,
                isExternalPaused = showMonthDialog, // Dialog khula ho to camera pause rahe
                onScanned = { serial ->
                    scannedSerial = serial
                    showMonthDialog = true // Scan hote hi Month dialog kholo
                }
            )

            // Month Selection Dialog
            if (showMonthDialog && scannedSerial != null) {
                val months = listOf("01-Jan", "02-Feb", "03-Mar", "04-Apr", "05-May", "06-Jun", "07-Jul", "08-Aug", "09-Sep", "10-Oct", "11-Nov", "12-Dec")
                AlertDialog(
                    onDismissRequest = { showMonthDialog = false },
                    title = { Text("Select Month ($selectedYear)") },
                    text = {
                        LazyVerticalGrid(columns = GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(months) { month ->
                                OutlinedButton(
                                    onClick = {
                                        val mfgDate = "$selectedYear-${month.substring(3)}"
                                        scope.launch {
                                            val success = viewModel.saveWarrantySerial(scannedSerial!!, mfgDate)
                                            if (success) {
                                                Toast.makeText(context, "Saved: $scannedSerial ($mfgDate)", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, "Ye Serial pehle se save hai!", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        showMonthDialog = false
                                        // 👇 Year reset NAHI kar rahe, taaki agla scan isi year me ho
                                    },
                                    modifier = Modifier.fillMaxWidth().height(40.dp),
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text(month.substring(3), fontSize = 13.sp)
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showMonthDialog = false }) { Text("Cancel") }
                    }
                )
            }
        }
    }
}
