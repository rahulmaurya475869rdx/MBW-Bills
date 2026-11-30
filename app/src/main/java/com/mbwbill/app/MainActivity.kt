package com.mbwbill.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.google.firebase.auth.FirebaseAuth
import com.mbwbill.app.ui.*
import com.mbwbill.app.util.StorageManager
import com.mbwbill.app.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // 👇 Status Bar aur Navigation Bar ko dark mode ke hisaab se set karo
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        
        setContent { AppRoot() }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("login_prefs", Context.MODE_PRIVATE) }
    
    var isLoggedIn by remember { mutableStateOf(prefs.contains("user_id")) }
    var hasFolder by remember { mutableStateOf(StorageManager.getFolderUri(context) != null) }

    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn && FirebaseAuth.getInstance().currentUser == null) {
            FirebaseAuth.getInstance().signInAnonymously()
        }
    }

    // 👇 Yahan hum custom Dark Theme define kar rahe hain
    val darkColors = darkColorScheme(
        primary = Color(0xFFD0BCFF), // Light Purple (Buttons/Text ke liye)
        onPrimary = Color(0xFF381E72),
        primaryContainer = Color(0xFF4F378B), // Cards ke liye
        onPrimaryContainer = Color(0xFFEADDFF),
        secondaryContainer = Color(0xFF49454F), // Warranty Cards ke liye
        onSecondaryContainer = Color(0xFFE6E1E5),
        background = Color(0xFF141218), // App ka pura background dark
        surface = Color(0xFF1D1B20), // Dialogs/Cards ka background
        onSurface = Color(0xFFE6E1E5) // Normal Text (White)
    )

    MaterialTheme(colorScheme = darkColors) {
        Surface(modifier = Modifier.fillMaxSize()) {
            if (!isLoggedIn) {
                LoginScreen(onLoginSuccess = { isLoggedIn = true })
            } else if (!hasFolder) {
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

    val safePopBack: () -> Unit = {
        if (nav.previousBackStackEntry != null) {
            nav.popBackStack()
        }
    }

    NavHost(navController = nav, startDestination = "home") {
        composable("home") { entry ->
            val scannedResult by entry.savedStateHandle.getStateFlow("scanned_result", "").collectAsState()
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
                onBack = safePopBack,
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
                onBack = safePopBack,
                onEdit = { nav.navigate("edit/$id") }
            )
        }

        composable("scanner") {
            ScannerScreen(
                onBack = safePopBack,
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
                    safePopBack()
                }
            )
        }

        composable("history") {
            HistoryScreen(
                viewModel = vm,
                onBack = safePopBack,
                onSearchItemClick = { query ->
                    vm.setQuery(query)
                    safePopBack()
                }
            )
        }

        composable("warranty") {
            WarrantyScreen(
                viewModel = vm,
                onBack = safePopBack
            )
        }

        composable("customers") {
            CustomerListScreen(
                viewModel = vm,
                onBack = safePopBack,
                onOpen = { id -> nav.navigate("detail/$id") }
            )
        }

        composable("warranties") {
            WarrantyListScreen(
                viewModel = vm,
                onBack = safePopBack
            )
        }
    }
}
