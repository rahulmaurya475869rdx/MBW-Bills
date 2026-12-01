// HomeScreen.kt ke andar sirf top wale hisse mein change hai, baaki same rahega.
// Isko dhyan se replace karna.

// 👇 1. State add karo
var showRestoreConfirm by remember { mutableStateOf(false) } 

// 👇 2. IconButton ke onClick mein change karo:
IconButton(
    enabled = !restoring,
    onClick = { showRestoreConfirm = true } // Direct restore nahi, dialog khulega
) {
    if (restoring) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
    else Icon(Icons.Default.CloudDownload, contentDescription = "Restore Cloud")
}

// 👇 3. Screen ke sabse niche (Scaffold ke baad) ye AlertDialog add karo:

if (showRestoreConfirm) {
    AlertDialog(
        onDismissRequest = { showRestoreConfirm = false },
        title = { Text("Restore from Cloud?") },
        text = { Text("This will download all data from cloud. Existing local data will be merged/overwritten. Are you sure?") },
        confirmButton = {
            Button(onClick = {
                showRestoreConfirm = false
                restoring = true
                viewModel.restoreFromCloud { success, msg ->
                    restoring = false
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            }) { Text("Yes, Restore") }
        },
        dismissButton = {
            TextButton(onClick = { showRestoreConfirm = false }) { Text("Cancel") }
        }
    )
}
