package com.mbwbill.app.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import java.security.MessageDigest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(onLoginSuccess: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("login_prefs", Context.MODE_PRIVATE) }
    
    // Agar pehle se user_id saved hai to prefill karega, warna blank
    var userId by remember { mutableStateOf(prefs.getString("user_id", "") ?: "") }
    var password by remember { mutableStateOf("") } // Password prefill NAHI hoga
    var isLoading by remember { mutableStateOf(false) }

    // Default fallback credentials (First time login ke liye)
    val defaultUserId = "20216"
    val defaultPasswordHash = hashPassword("maurya@20216")

    Scaffold { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(24.dp).fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("MBW Bill Login", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(32.dp))

            OutlinedTextField(
                value = userId,
                onValueChange = { userId = it },
                label = { Text("User ID") },
                placeholder = { Text("Enter User ID") },
                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                placeholder = { Text("Enter Password") },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(32.dp))

            Button(
                onClick = {
                    val inputHash = hashPassword(password)
                    val savedUserId = prefs.getString("user_id", defaultUserId) ?: defaultUserId
                    val savedPasswordHash = prefs.getString("user_pass_hash", defaultPasswordHash) ?: defaultPasswordHash

                    if (userId == savedUserId && inputHash == savedPasswordHash) {
                        isLoading = true
                        
                        // Save user ID and Hash (Secure)
                        prefs.edit()
                            .putString("user_id", userId)
                            .putString("user_pass_hash", inputHash)
                            .apply()
                        
                        FirebaseAuth.getInstance().signInAnonymously()
                            .addOnCompleteListener { task ->
                                isLoading = false
                                if (!task.isSuccessful) {
                                    Toast.makeText(context, "Offline Mode: Cloud sync will resume later.", Toast.LENGTH_LONG).show()
                                }
                                onLoginSuccess()
                            }
                    } else {
                        Toast.makeText(context, "Incorrect User ID or Password!", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                enabled = !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                } else {
                    Text("Login", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// 👇 SHA-256 Hashing function (Password ko secure banane ke liye)
fun hashPassword(password: String): String {
    val bytes = password.toByteArray()
    val md = MessageDigest.getInstance("SHA-256")
    val digest = md.digest(bytes)
    return digest.fold("") { str, it -> str + "%02x".format(it) }
}
