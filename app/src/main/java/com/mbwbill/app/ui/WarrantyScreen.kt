package com.mbwbill.app.ui

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.mbwbill.app.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@Composable
fun WarrantyScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Yahan hum ScannerScreen ko continuous mode me use kar rahe hain
    ScannerScreen(
        onBack = onBack,
        isContinuousMode = true,
        onScanned = { serial ->
            scope.launch {
                val success = viewModel.saveWarrantySerial(serial)
                if (success) {
                    Toast.makeText(context, "Saved: $serial", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Ye Serial pehle se save hai!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    )
}
