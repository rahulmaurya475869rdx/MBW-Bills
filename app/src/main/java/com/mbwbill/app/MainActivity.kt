package com.mbwbill.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mbwbill.app.ui.*
import com.mbwbill.app.util.StorageManager
import com.mbwbill.app.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppRoot() }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    var hasFolder by remember { mutableStateOf(StorageManager.getFolderUri(context) != null) }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            if (!hasFolder) {
                SetupScreen(onFolderSelected = { hasFolder = true })
            } else {
                MainAppNavigation()
            }
        }
    }
}

@Composable
fun MainAppNavigation() {
    val nav = rememberNavController()
    val vm: MainViewModel = viewModel()

    LaunchedEffect(Unit) {
        vm.syncFromFolder()
    }

    // 👇 Double back click par app white hone se bachane ka Safe Function
    val safePopBack: () -> Unit = {
        if (nav.previousBackStackEntry != null) {
            nav.popBackStack()
        }
    }

    NavHost(navController = nav, startDestination = "home") {
        composable("home") { entry ->
            val scannedResult by entry.savedStateHandle
                .getStateFlow("scanned_result", "")
                .collectAsState()

            LaunchedEffect(scannedResult) {
                if (scannedResult.isNotBlank()) {
                    vm.setQuery(scannedResult)
                    vm.addToHistory(scannedResult)
                    entry.savedStateHandle.remove<String>("scanned_result")
                }
            }

            HomeScreen(
                viewModel = vm,
                onAdd = { nav.navigate("edit/0") },
                onOpen = { id -> nav.navigate("detail/$id") },
                onScan = { nav.navigate("scanner") },
                onOpenHistory = { nav.navigate("history") },
                onOpenWarranty = { nav.navigate("warranty") },
                onOpenCustomersList = { nav.navigate("customers") },
                onOpenWarrantyList = { nav.navigate("warranties") }
            )
        }

        composable(
            "edit/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            val scannedIndex by entry.savedStateHandle.getStateFlow("scanned_index", -1).collectAsState()
            val scannedValue by entry.savedStateHandle.getStateFlow("scanned_value", "").collectAsState()

            AddEditScreen(
                customerId = id,
                viewModel = vm,
                onBack = safePopBack, // 👈 Safe function use kiya
                onScanSerial = { index ->
                    entry.savedStateHandle["pending_scan_index"] = index
                    nav.navigate("scanner")
                },
                scannedIndex = scannedIndex,
                scannedValue = scannedValue,
                onScannedConsumed = {
                    entry.savedStateHandle.remove<Int>("scanned_index")
                    entry.savedStateHandle.remove<String>("scanned_value")
                }
            )
        }

        composable(
            "detail/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            DetailScreen(
                customerId = id,
                viewModel = vm,
                onBack = safePopBack, // 👈 Safe function use kiya
                onEdit = { nav.navigate("edit/$id") }
            )
        }

        composable("scanner") {
            ScannerScreen(
                onBack = safePopBack, // 👈 Safe function use kiya
                onScanned = { result ->
                    val previousEntry = nav.previousBackStackEntry
                    
                    if (previousEntry?.savedStateHandle?.contains("pending_scan_index") == true) {
                        val pendingIndex = previousEntry.savedStateHandle.get<Int>("pending_scan_index") ?: 0
                        previousEntry.savedStateHandle["scanned_index"] = pendingIndex
                        previousEntry.savedStateHandle["scanned_value"] = result
                        previousEntry.savedStateHandle.remove<Int>("pending_scan_index")
                    } else {
                        previousEntry?.savedStateHandle?.set("scanned_result", result)
                    }
                    safePopBack() // 👈 Safe function use kiya
                }
            )
        }

        composable("history") {
            HistoryScreen(
                viewModel = vm,
                onBack = safePopBack, // 👈 Safe function use kiya
                onSearchItemClick = { query ->
                    vm.setQuery(query)
                    safePopBack()
                }
            )
        }

        composable("warranty") {
            WarrantyScreen(
                viewModel = vm,
                onBack = safePopBack // 👈 Safe function use kiya
            )
        }

        composable("customers") {
            CustomerListScreen(
                viewModel = vm,
                onBack = safePopBack, // 👈 Safe function use kiya
                onOpen = { id -> nav.navigate("detail/$id") }
            )
        }

        composable("warranties") {
            WarrantyListScreen(
                viewModel = vm,
                onBack = safePopBack // 👈 Safe function use kiya
            )
        }
    }
}
