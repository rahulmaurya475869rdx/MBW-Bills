// AddEditScreen.kt me ye imports add karein
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

// AddEditScreen ke andar, Scaffold se pehle ye state add karein:
// 👇 YE STATE ADD KAREIN
var showDuplicateDialog by remember { mutableStateOf(false) }
var existingCustomer by remember { mutableStateOf<Customer?>(null) }
val scope = rememberCoroutineScope()

// ... (Baaki states)

// Save Button ke onClick me logic change karein:
Button(
    onClick = {
        val finalSerial = serialList.filter { it.isNotBlank() }.joinToString(", ")
        if (name.isBlank() || mobile.isBlank() || finalSerial.isBlank()) {
            Toast.makeText(context, "Naam, Mobile aur Serial No bharna zaroori hai!", Toast.LENGTH_SHORT).show()
            return@Button
        }
        
        // 👇 Duplicate Check Logic
        scope.launch {
            val firstSerial = serialList.firstOrNull { it.isNotBlank() } ?: ""
            val existing = viewModel.findCustomerBySerial(firstSerial)
            
            if (existing != null && existing.id != customerId) {
                // Agar pehle se hai aur naya customer hai, to dialog dikhao
                existingCustomer = existing
                showDuplicateDialog = true
            } else {
                // Nahi hai to direct save karo
                val c = Customer(
                    id = customerId, name = name.trim(), address = address.trim(), mobile = mobile.trim(),
                    serialNo = finalSerial, dateOfSale = dateOfSale.trim(), dateOfInvoice = dateOfInvoice.trim(),
                    billImages = Gson().toJson(billImages), warrantyImages = Gson().toJson(warrantyImages),
                    synced = false, createdAt = if (customerId > 0) originalCreatedAt else System.currentTimeMillis()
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

// 👇 YE DIALOG CODE Scaffold ke bahar (sabse niche) add karein:
if (showDuplicateDialog && existingCustomer != null) {
    AlertDialog(
        onDismissRequest = { showDuplicateDialog = false },
        title = { Text("Serial No. Already Exists!") },
        text = { 
            Text("Ye serial number '${existingCustomer?.name}' ke naam se pehle se save hai. Kya aap isko overwrite karna chahte hain?") 
        },
        confirmButton = {
            Button(
                onClick = {
                    showDuplicateDialog = false
                    val finalSerial = serialList.filter { it.isNotBlank() }.joinToString(", ")
                    // Purane wale ki ID use karke update karo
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
