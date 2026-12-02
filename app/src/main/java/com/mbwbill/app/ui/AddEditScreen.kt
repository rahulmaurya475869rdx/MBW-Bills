package com.mbwbill.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.google.gson.Gson
import com.mbwbill.app.data.Customer
import com.mbwbill.app.util.ImageUtils
import com.mbwbill.app.viewmodel.MainViewModel
import com.yalantis.ucrop.UCrop
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditScreen(
    customerId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onScanSerial: (Int) -> Unit,
    scannedIndex: Int,
    scannedValue: String,
    onScannedConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    var name by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var mobile by rememberSaveable { mutableStateOf("") }

    var originalCreatedAt by rememberSaveable { mutableLongStateOf(0L) }
    var isDataLoaded by rememberSaveable { mutableStateOf(false) }

    val listSaverInstance = listSaver<List<String>, String>(
        save = { it },
        restore = { it }
    )
    var serialList by rememberSaveable(stateSaver = listSaverInstance) {
        mutableStateOf(listOf(""))
    }

    var dateOfSale by rememberSaveable { mutableStateOf("") }
    var dateOfInvoice by rememberSaveable { mutableStateOf("") }
    
    var showDateOfSalePicker by remember { mutableStateOf(false) }
    var showDateOfInvoicePicker by remember { mutableStateOf(false) }

    var billImages by rememberSaveable(stateSaver = listSaverInstance) { mutableStateOf(emptyList()) }
    var warrantyImages by rememberSaveable(stateSaver = listSaverInstance) { mutableStateOf(emptyList()) }

    var fullScreenImage by remember { mutableStateOf<String?>(null) }

    var showDuplicateDialog by remember { mutableStateOf(false) }
    var existingCustomer by remember { mutableStateOf<Customer?>(null) }

    LaunchedEffect(scannedIndex, scannedValue) {
        if (scannedValue.isNotBlank() && scannedIndex >= 0) {
            val newList = serialList.toMutableList()
            while (newList.size <= scannedIndex) {
                newList.add("")
            }
            newList[scannedIndex] = scannedValue
            serialList = newList
            onScannedConsumed()
        }
    }

    LaunchedEffect(customerId) {
        if (customerId > 0 && !isDataLoaded) {
            viewModel.getById(customerId)?.let { c ->
                originalCreatedAt = c.createdAt
                name = c.name; address = c.address; mobile = c.mobile
                serialList = c.serialNo.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("") }
                dateOfSale = c.dateOfSale; dateOfInvoice = c.dateOfInvoice
                billImages = parseList(c.billImages)
                warrantyImages = parseList(c.warrantyImages)
                isDataLoaded = true
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (customerId == 0L) "New Customer" else "Edit Customer") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(12.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            OutlinedTextField(value = name, onValueChange = { name = it },
                label = { Text("Customer Name *") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = address, onValueChange = { address = it },
                label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = mobile, onValueChange = { mobile = it },
                label = { Text("Mobile Number (Optional)") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))

            Text("Serial No (Max 5)", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            serialList.forEachIndexed { index, serial ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    OutlinedTextField(
                        value = serial,
                        onValueChange = { newVal ->
                            serialList = serialList.toMutableList().also { it[index] = newVal }
                        },
                        label = { Text(if (index == 0) "Serial No 1 *" else "Serial No ${index + 1}") },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onScanSerial(index) }) {
                        Icon(imageVector = Icons.Default.QrCodeScanner, contentDescription = "Scan")
                    }

                    if (serialList.size > 1) {
                        IconButton(onClick = {
                            serialList = serialList.toMutableList().also { it.removeAt(index) }
                        }) {
                            Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            if (serialList.size < 5) {
                TextButton(onClick = { serialList = serialList + "" }) {
                    Text("+ Add Another Serial No", fontSize = 14.sp)
                }
            }

            Spacer(Modifier.height(8.dp))
            
            // 👇 FIXED DATE OF SALE PICKER
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = dateOfSale,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Date of Sale (YYYY/MM/DD) *") },
                    trailingIcon = { Icon(Icons.Default.DateRange, contentDescription = "Pick Date") },
                    modifier = Modifier.fillMaxWidth()
                )
                // Ye invisible box click catch karega
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable { showDateOfSalePicker = true }
                )
            }
            
            Spacer(Modifier.height(8.dp))
            
            // 👇 FIXED DATE OF INVOICE PICKER
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = dateOfInvoice,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Date of Invoice (optional)") },
                    trailingIcon = { Icon(Icons.Default.DateRange, contentDescription = "Pick Date") },
                    modifier = Modifier.fillMaxWidth()
                )
                // Ye invisible box click catch karega
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable { showDateOfInvoicePicker = true }
                )
            }
            
            Spacer(Modifier.height(16.dp))

            ImageListSection(
                label = "Bill Images",
                images = billImages,
                onAdd = { billImages = billImages + it },
                onRemove = { i -> billImages = billImages.toMutableList().also { it.removeAt(i) } },
                onImageClick = { fullScreenImage = it },
                onShareClick = { shareImage(context, it) }
            )
            Spacer(Modifier.height(12.dp))

            ImageListSection(
                label = "Warranty Card Images",
                images = warrantyImages,
                onAdd = { warrantyImages = warrantyImages + it },
                onRemove = { i -> warrantyImages = warrantyImages.toMutableList().also { it.removeAt(i) } },
                onImageClick = { fullScreenImage = it },
                onShareClick = { shareImage(context, it) }
            )
            Spacer(Modifier.height(20.dp))

            Button(
                onClick = {
                    val finalSerial = serialList.filter { it.isNotBlank() }.joinToString(", ")
                    if (name.isBlank() || finalSerial.isBlank() || dateOfSale.isBlank()) {
                        Toast.makeText(context, "Name, Serial Number and Date of Sale are required!", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    
                    scope.launch {
                        val firstSerial = serialList.firstOrNull { it.isNotBlank() } ?: ""
                        val existing = viewModel.findCustomerBySerial(firstSerial)
                        
                        if (existing != null && existing.id != customerId) {
                            existingCustomer = existing
                            showDuplicateDialog = true
                        } else {
                            val c = Customer(
                                id = customerId,
                                name = name.trim(),
                                address = address.trim(),
                                mobile = mobile.trim(),
                                serialNo = finalSerial,
                                dateOfSale = dateOfSale.trim(),
                                dateOfInvoice = dateOfInvoice.trim(),
                                billImages = Gson().toJson(billImages),
                                warrantyImages = Gson().toJson(warrantyImages),
                                synced = false,
                                createdAt = if (customerId > 0) originalCreatedAt else System.currentTimeMillis()
                            )
                            viewModel.save(c) {
                                Toast.makeText(context, "Saved Successfully", Toast.LENGTH_SHORT).show()
                                onBack()
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Save", fontSize = 16.sp) }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showDateOfSalePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDateOfSalePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        dateOfSale = formatDateToYYYYMMDD(it)
                    }
                    showDateOfSalePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDateOfSalePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDateOfInvoicePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDateOfInvoicePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        dateOfInvoice = formatDateToYYYYMMDD(it)
                    }
                    showDateOfInvoicePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDateOfInvoicePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDuplicateDialog && existingCustomer != null) {
        AlertDialog(
            onDismissRequest = { showDuplicateDialog = false },
            title = { Text("Serial No. Already Exists!") },
            text = { 
                Text("This serial number is already saved under '${existingCustomer?.name}'. Do you want to overwrite it?") 
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDuplicateDialog = false
                        val finalSerial = serialList.filter { it.isNotBlank() }.joinToString(", ")
                        
                        val c = Customer(
                            id = existingCustomer!!.id, 
                            name = name.trim(), 
                            address = address.trim(), 
                            mobile = mobile.trim(),
                            serialNo = finalSerial, 
                            dateOfSale = dateOfSale.trim(), 
                            dateOfInvoice = dateOfInvoice.trim(),
                            billImages = Gson().toJson(billImages), 
                            warrantyImages = Gson().toJson(warrantyImages),
                            synced = false, 
                            createdAt = existingCustomer!!.createdAt
                        )
                        viewModel.save(c) {
                            Toast.makeText(context, "Overwritten Successfully", Toast.LENGTH_SHORT).show()
                            onBack()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Yes, Overwrite") }
            },
            dismissButton = {
                TextButton(onClick = { showDuplicateDialog = false }) { Text("No, Cancel") }
            }
        )
    }

    if (fullScreenImage != null) {
        var scale by remember { mutableStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        Dialog(onDismissRequest = { fullScreenImage = null }) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AsyncImage(
                    model = fullScreenImage!!,
                    contentDescription = "Full Screen",
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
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
                    IconButton(onClick = { shareImage(context, fullScreenImage!!) }) {
                        Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White)
                    }
                    IconButton(onClick = { fullScreenImage = null }) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
fun ImageListSection(
    label: String,
    images: List<String>,
    onAdd: (String) -> Unit,
    onRemove: (Int) -> Unit,
    onImageClick: (String) -> Unit,
    onShareClick: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    var showSourceDialog by rememberSaveable { mutableStateOf(false) }
    var tempCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    val tempCameraUri = tempCameraUriString?.let { Uri.parse(it) }

    val cropLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val outUri = UCrop.getOutput(result.data!!)
            if (outUri != null) {
                scope.launch {
                    val path = ImageUtils.compressAndSave(context, outUri)
                    if (path.isNotEmpty()) onAdd(path) else {
                        Toast.makeText(context, "Image process failed", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) startCrop(context, uri, cropLauncher)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && tempCameraUri != null) {
            startCrop(context, tempCameraUri, cropLauncher)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            try {
                val tempFile = File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg")
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
                tempCameraUriString = uri.toString()
                cameraLauncher.launch(uri)
            } catch (e: Exception) {
                Toast.makeText(context, "Camera error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), fontSize = 14.sp)
            Button(onClick = { showSourceDialog = true }) { Text("+ Add") }
        }
        if (images.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(images) { i, path ->
                    Box {
                        AsyncImage(
                            model = path,
                            contentDescription = "Image",
                            modifier = Modifier.size(90.dp).clickable { onImageClick(path) }
                        )
                        IconButton(
                            onClick = { onRemove(i) },
                            modifier = Modifier.size(24.dp).align(Alignment.TopEnd)
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                        }
                        IconButton(
                            onClick = { onShareClick(path) },
                            modifier = Modifier.align(Alignment.BottomEnd).size(24.dp).background(Color.Black.copy(alpha=0.5f), shape = androidx.compose.foundation.shape.CircleShape)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
    }

    if (showSourceDialog) {
        AlertDialog(
            onDismissRequest = { showSourceDialog = false },
            title = { Text("Select Image Source") },
            text = { Text("Take a photo or select from gallery") },
            confirmButton = {
                TextButton(onClick = {
                    showSourceDialog = false
                    val permissionCheckResult = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                    if (permissionCheckResult == PackageManager.PERMISSION_GRANTED) {
                        val tempFile = File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg")
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
                        tempCameraUriString = uri.toString()
                        cameraLauncher.launch(uri)
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }) { Text("Camera") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showSourceDialog = false
                    pickLauncher.launch("image/*")
                }) { Text("Gallery") }
            }
        )
    }
}

private fun startCrop(context: Context, sourceUri: Uri, cropLauncher: androidx.activity.result.ActivityResultLauncher<Intent>) {
    try {
        val destFile = File(context.cacheDir, "crop_${System.currentTimeMillis()}.jpg")
        val destUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)

        val intent = UCrop.of(sourceUri, destUri)
            .withMaxResultSize(1600, 2000)
            .withOptions(UCrop.Options().apply {
                setFreeStyleCropEnabled(true)
                setCompressionFormat(android.graphics.Bitmap.CompressFormat.JPEG)
                setCompressionQuality(85)
            })
            .getIntent(context)

        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        cropLauncher.launch(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Crop error: ${e.message}", Toast.LENGTH_LONG).show()
    }
}

private fun parseList(json: String): List<String> {
    return try {
        Gson().fromJson(json, Array<String>::class.java).toList()
    } catch (e: Exception) { emptyList() }
}

private fun formatDateToYYYYMMDD(millis: Long): String {
    val formatter = SimpleDateFormat("yyyy/MM/dd", Locale.getDefault())
    return formatter.format(Date(millis))
}
