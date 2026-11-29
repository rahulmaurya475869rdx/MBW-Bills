package com.mbwbill.app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mbwbill.app.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WarrantyScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan Warranty Serial") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
            // Reuse ScannerScreen logic but handle success differently
            ScannerScreen(
                onBack = onBack,
                onScanned = { serial ->
                    scope.launch {
                        val success = viewModel.saveWarrantySerial(serial)
                        if (success) {
                            Toast.makeText(context, "Warranty Card Saved: $serial", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Ye Serial pehle se save hai!", Toast.LENGTH_SHORT).show()
                        }
                        onBack()
                    }
                }
            )
        }
    }
}
