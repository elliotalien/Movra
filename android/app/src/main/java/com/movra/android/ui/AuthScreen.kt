package com.movra.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.movra.android.domain.AuthUiState
import com.movra.android.domain.AuthViewModel

@Composable
fun AuthScreen(viewModel: AuthViewModel) {
    val state by viewModel.state.collectAsState()
    val error by viewModel.error.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Text(text = "MOVRA", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(24.dp))

        when (val s = state) {
            is AuthUiState.WaitingParameters -> {
                Text("Preparing secure connection…", style = MaterialTheme.typography.bodyLarge)
            }
            is AuthUiState.LoggingOut -> {
                Text("Signing out…", style = MaterialTheme.typography.bodyLarge)
            }
            is AuthUiState.EnterPhone -> {
                var phone by remember { mutableStateOf("") }
                Text("Enter your phone number with country code", style = MaterialTheme.typography.bodyLarge)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { viewModel.submitPhone(phone.trim()) },
                    enabled = phone.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Send code") }
            }
            is AuthUiState.EnterCode -> {
                var code by remember { mutableStateOf("") }
                Text(
                    if (s.phoneTail.isNotEmpty()) "Code sent to ••••${s.phoneTail}" else "Enter the code from Telegram",
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Code") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { viewModel.submitCode(code.trim()) },
                    enabled = code.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Confirm code") }
                if (s.timeoutSec > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "A new code can be requested after ${s.timeoutSec}s.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { viewModel.resendCode() }) { Text("Resend code") }
                TextButton(onClick = { viewModel.restartSignIn() }) { Text("Start over") }
            }
            is AuthUiState.EnterPassword -> {
                var password by remember { mutableStateOf("") }
                Text(
                    if (s.hint != null) "Two-step verification (hint: ${s.hint})" else "Two-step verification password",
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { viewModel.submitPassword(password) },
                    enabled = password.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Unlock") }
            }
            is AuthUiState.EnterEmail -> {
                var email by remember { mutableStateOf("") }
                Text("Confirm your email to continue", style = MaterialTheme.typography.bodyLarge)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email address") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { viewModel.submitEmail(email.trim()) },
                    enabled = email.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Send email code") }
            }
            is AuthUiState.EnterEmailCode -> {
                var code by remember { mutableStateOf("") }
                Text(
                    if (s.email.isNotEmpty()) "Code sent to ${s.email}" else "Enter the email code",
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Email code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { viewModel.submitEmailCode(code.trim()) },
                    enabled = code.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Confirm") }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { viewModel.resendEmailCode() }) { Text("Resend email code") }
                TextButton(onClick = { viewModel.restartSignIn() }) { Text("Start over") }
            }
            is AuthUiState.Registration -> {
                var first by remember { mutableStateOf("") }
                var last by remember { mutableStateOf("") }
                Text("Create your Telegram account", style = MaterialTheme.typography.bodyLarge)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = first,
                    onValueChange = { first = it },
                    label = { Text("First name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = last,
                    onValueChange = { last = it },
                    label = { Text("Last name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { viewModel.submitRegistration(first.trim(), last.trim()) },
                    enabled = first.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Create account") }
            }
            is AuthUiState.UnsupportedOtherDevice -> {
                val context = LocalContext.current
                Text(
                    "Confirm this sign-in on another device where you are already signed in to Telegram. " +
                        "Open the link below in Telegram to approve it — MOVRA will continue automatically.",
                    style = MaterialTheme.typography.bodyLarge
                )
                if (s.link.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(s.link, style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            try {
                                context.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(s.link)
                                    )
                                )
                            } catch (e: Exception) {
                                // No activity can handle the link; the text above remains copyable.
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Open confirmation link") }
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { viewModel.restartSignIn() }) { Text("Start over") }
            }
            is AuthUiState.Unsupported -> {
                Text(s.message, style = MaterialTheme.typography.bodyLarge)
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { viewModel.restartSignIn() }) { Text("Start over") }
            }
            is AuthUiState.Ready -> {
                Text("Signed in", style = MaterialTheme.typography.bodyLarge)
            }
            is AuthUiState.Fatal -> {
                Text(s.message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { viewModel.restartSignIn() }) { Text("Start over") }
            }
        }

        error?.let {
            Spacer(modifier = Modifier.height(16.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
