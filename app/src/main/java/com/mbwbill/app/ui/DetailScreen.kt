package com.mbwbill.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.google.gson.Gson
import com.mbwbill.app.data.Customer
import com.mbwbill.app.viewmodel.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    customerId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit
) {
    val context = LocalContext.current
    var customer by remember { mutableStateOf<Customer?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var fullScreenImage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(customerId) {
        customer = viewModel.getById(customerId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(customer?.name ?: "Customer") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) }
                },
                actions = {
                    IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, null) }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Default.Delete, null)
                    }
                }
            )
        }
    ) { padding ->
        customer?.let { c ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .padding(16.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                InfoRow("Name", c.name)
                InfoRow("Mobile", c.mobile)
                InfoRow("Address", c.address)
                InfoRow("Serial No", c.serialNo) 
                InfoRow("Date of Sale", c.dateOfSale)
                if (c.dateOfInvoice.isNotBlank()) InfoRow("Date of Invoice", c.dateOfInvoice)
                InfoRow("Sync Status", if (c.synced) "✅ Synced" else "⏳ Not synced")

                Spacer(Modifier.height(12.dp))
                ImageSection(
                    title = "Bill Images", 
                    json = c.billImages, 
                    onImageClick = { fullScreenImage = it }, 
                    onShareClick = { shareImage(context, it) }
                )
                Spacer(Modifier.height(12.dp))
                ImageSection(
                    title = "Warranty Cards", 
                    json = c.warrantyImages, 
                    onImageClick = { fullScreenImage = it }, 
                    onShareClick = { shareImage(context, it) }
                )
            }

            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text("Delete?") },
                    text = { Text("This customer's data will be deleted from both the app and the cloud.") },
                    confirmButton = {
                        TextButton(onClick = {
                            viewModel.deleteCustomer(customerId) {
                                confirmDelete = false
                                onBack()
                            }
                        }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
                    }
                )
            }
        } ?: Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    }

    if (fullScreenImage != null) {
        var scale by remember { mutableStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        Dialog(onDismissRequest = { fullScreenImage = null }) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AsyncImage(
                    model = fullScreenImage!!,
                    contentDescription = "Full Screen Image",
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                // Image Center Lock Logic
                                val maxX = (size.width * (scale - 1)) / 2
                                val maxY = (size.height * (scale - 1)) / 2
                                offset = Offset(
                                    x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                                )
                            }
                        }
                        .graphicsLayer(
                            scaleX = scale, scaleY = scale,
                            translationX = offset.x, translationY = offset.y
                        ),
                    contentScale = ContentScale.Fit
                )
                Row(modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                    IconButton(
                        onClick = { shareImage(context, fullScreenImage!!) },
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), shape = CircleShape)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White)
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = { fullScreenImage = null },
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), shape = CircleShape)
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    if (value.isBlank()) return
    Row(modifier = Modifier.padding(vertical = 4.dp)) {
        Text("$label: ", fontSize = 14.sp, modifier = Modifier.width(120.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 14.sp)
    }
}

@Composable
private fun ImageSection(title: String, json: String, onImageClick: (String) -> Unit, onShareClick: (String) -> Unit) {
    val paths = try {
        Gson().fromJson(json, Array<String>::class.java).toList()
    } catch (e: Exception) { emptyList() }

    if (paths.isEmpty()) return
    Text(title, fontSize = 15.sp, modifier = Modifier.padding(bottom = 6.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(paths) { p ->
            Box {
                AsyncImage(
                    model = p,
                    contentDescription = null,
                    modifier = Modifier.size(110.dp).clickable { onImageClick(p) } 
                )
                // Thumbnail Share Button
                IconButton(
                    onClick = { onShareClick(p) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(28.dp)
                        .background(Color.Black.copy(alpha=0.5f), shape = CircleShape)
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

// 👇 NAYA SHARE FUNCTION: Internet image ko download karke bhejega
fun shareImage(context: Context, pathOrUrl: String) {
    val scope = CoroutineScope(Dispatchers.Main)
    
    if (pathOrUrl.startsWith("http")) {
        Toast.makeText(context, "Downloading image to share...", Toast.LENGTH_SHORT).show()
    }

    scope.launch {
        try {
            val uri = if (pathOrUrl.startsWith("http")) {
                // Agar internet (Cloudinary) ka link hai, toh pehle download karo
                withContext(Dispatchers.IO) {
                    val tempFile = File(context.cacheDir, "share_${System.currentTimeMillis()}.jpg")
                    val connection = URL(pathOrUrl).openConnection()
                    connection.connect()
                    
                    connection.getInputStream().use { input ->
                        tempFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
                }
            } else {
                // Agar local phone ki file hai
                if (pathOrUrl.startsWith("content://")) {
                    Uri.parse(pathOrUrl)
                } else {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(pathOrUrl))
                }
            }

            // Share Intent (Image file ke roop mein bhejne ke liye)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Image"))
            
        } catch (e: Exception) {
            Toast.makeText(context, "Share failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
