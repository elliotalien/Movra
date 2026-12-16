package com.movra.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.movra.android.domain.AuthUiState
import com.movra.android.domain.AuthViewModel
import com.movra.android.ui.components.MovraButton
import com.movra.android.ui.components.MovraIcon
import com.movra.android.ui.components.MovraSpinner
import com.movra.android.ui.components.MovraWordmark

@Composable
fun AuthScreen(viewModel: AuthViewModel) {
    val state by viewModel.state.collectAsState()
    val error by viewModel.error.collectAsState()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current

    fun submit(action: () -> Unit) {
        focusManager.clearFocus()
        keyboard?.hide()
        action()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 20.dp, bottom = 32.dp)
        ) {
            MovraWordmark()
            Spacer(modifier = Modifier.height(64.dp))

            when (val s = state) {
                is AuthUiState.WaitingParameters -> AuthBusy("Preparing a secure connection…")
                is AuthUiState.LoggingOut -> AuthBusy("Signing out…")
                is AuthUiState.Ready -> AuthBusy("Signed in.")

                is AuthUiState.EnterPhone -> {
                    var phone by remember { mutableStateOf("") }
                    val canSubmit = phone.isNotBlank()
                    val send = { if (canSubmit) submit { viewModel.submitPhone(phone.trim()) } }
                    AuthIntro("Enter your phone number with the country code. Telegram will send you a confirmation code.")
                    Spacer(modifier = Modifier.height(28.dp))
                    AuthField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = "Phone number",
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Done,
                        onDone = send,
                    )
                    AuthError(error)
                    Spacer(modifier = Modifier.height(14.dp))
                    MovraButton(
                        text = "Send code",
                        onClick = send,
                        enabled = canSubmit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is AuthUiState.EnterCode -> {
                    var code by remember { mutableStateOf("") }
                    val canSubmit = code.isNotBlank()
                    val confirm = { if (canSubmit) submit { viewModel.submitCode(code.trim()) } }
                    AuthIntro(
                        if (s.phoneTail.isNotEmpty()) "Enter the code sent to ••••${s.phoneTail}."
                        else "Enter the code from Telegram."
                    )
                    Spacer(modifier = Modifier.height(28.dp))
                    AuthField(
                        value = code,
                        onValueChange = { code = it },
                        label = "Code",
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done,
                        onDone = confirm,
                    )
                    AuthError(error)
                    Spacer(modifier = Modifier.height(14.dp))
                    MovraButton(
                        text = "Confirm",
                        onClick = confirm,
                        enabled = canSubmit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AuthLinks {
                        AuthLink("Resend code") { submit { viewModel.resendCode() } }
                        AuthLink("Start over") { submit { viewModel.restartSignIn() } }
                    }
                    if (s.timeoutSec > 0) {
                        Text(
                            text = "A new code can be requested after ${s.timeoutSec}s.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                is AuthUiState.EnterPassword -> {
                    var password by remember { mutableStateOf("") }
                    val canSubmit = password.isNotEmpty()
                    val unlock = { if (canSubmit) submit { viewModel.submitPassword(password) } }
                    AuthIntro("Two-step verification is on. Enter your Telegram password to continue.")
                    if (!s.hint.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MovraIcon(MovraIcon.Lock, contentDescription = null, size = 18.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Hint: ${s.hint}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(28.dp))
                    AuthField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Password",
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                        onDone = unlock,
                        isPassword = true,
                    )
                    AuthError(error)
                    Spacer(modifier = Modifier.height(14.dp))
                    MovraButton(
                        text = "Unlock",
                        onClick = unlock,
                        enabled = canSubmit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AuthLinks { AuthLink("Start over") { submit { viewModel.restartSignIn() } } }
                }

                is AuthUiState.EnterEmail -> {
                    var email by remember { mutableStateOf("") }
                    val canSubmit = email.isNotBlank()
                    val send = { if (canSubmit) submit { viewModel.submitEmail(email.trim()) } }
                    AuthIntro("Confirm the email address linked to your Telegram account.")
                    Spacer(modifier = Modifier.height(28.dp))
                    AuthField(
                        value = email,
                        onValueChange = { email = it },
                        label = "Email address",
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                        onDone = send,
                    )
                    AuthError(error)
                    Spacer(modifier = Modifier.height(14.dp))
                    MovraButton(
                        text = "Send code",
                        onClick = send,
                        enabled = canSubmit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AuthLinks { AuthLink("Start over") { submit { viewModel.restartSignIn() } } }
                }

                is AuthUiState.EnterEmailCode -> {
                    var code by remember { mutableStateOf("") }
                    val canSubmit = code.isNotBlank()
                    val confirm = { if (canSubmit) submit { viewModel.submitEmailCode(code.trim()) } }
                    AuthIntro(
                        if (s.email.isNotBlank()) "Enter the code sent to ${s.email}."
                        else "Enter the code sent to your email."
                    )
                    Spacer(modifier = Modifier.height(28.dp))
                    AuthField(
                        value = code,
                        onValueChange = { code = it },
                        label = "Email code",
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done,
                        onDone = confirm,
                    )
                    AuthError(error)
                    Spacer(modifier = Modifier.height(14.dp))
                    MovraButton(
                        text = "Confirm",
                        onClick = confirm,
                        enabled = canSubmit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AuthLinks {
                        AuthLink("Resend email code") { submit { viewModel.resendEmailCode() } }
                        AuthLink("Start over") { submit { viewModel.restartSignIn() } }
                    }
                }

                is AuthUiState.Registration -> {
                    var first by remember { mutableStateOf("") }
                    var last by remember { mutableStateOf("") }
                    val canSubmit = first.isNotBlank()
                    val create = {
                        if (canSubmit) submit { viewModel.submitRegistration(first.trim(), last.trim()) }
                    }
                    AuthIntro("Create your Telegram account. This name is shown to people you message.")
                    Spacer(modifier = Modifier.height(28.dp))
                    AuthField(
                        value = first,
                        onValueChange = { first = it },
                        label = "First name",
                        imeAction = ImeAction.Next,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    AuthField(
                        value = last,
                        onValueChange = { last = it },
                        label = "Last name (optional)",
                        imeAction = ImeAction.Done,
                        onDone = create,
                    )
                    AuthError(error)
                    Spacer(modifier = Modifier.height(14.dp))
                    MovraButton(
                        text = "Create account",
                        onClick = create,
                        enabled = canSubmit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AuthLinks { AuthLink("Start over") { submit { viewModel.restartSignIn() } } }
                }

                is AuthUiState.UnsupportedOtherDevice -> {
                    AuthIntro(
                        "Approve this sign-in on a device where Telegram is already open. " +
                            "MOVRA continues automatically after you approve it."
                    )
                    if (s.link.isNotBlank()) {
                        Spacer(modifier = Modifier.height(20.dp))
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ) {
                            Text(
                                text = s.link,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        MovraButton(
                            text = "Open confirmation link",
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
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    AuthError(error)
                    Spacer(modifier = Modifier.height(8.dp))
                    AuthLinks { AuthLink("Start over") { submit { viewModel.restartSignIn() } } }
                }

                is AuthUiState.Unsupported -> {
                    AuthIntro(s.message)
                    AuthError(error)
                    Spacer(modifier = Modifier.height(8.dp))
                    AuthLinks { AuthLink("Start over") { submit { viewModel.restartSignIn() } } }
                }

                is AuthUiState.Fatal -> {
                    AuthIntro("MOVRA could not start. Check your connection and Telegram API setup, then try again.")
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ) {
                        Text(
                            text = s.message,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    AuthLinks { AuthLink("Start over") { submit { viewModel.restartSignIn() } } }
                }
            }
        }
    }
}

@Composable
private fun AuthIntro(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.widthIn(max = 400.dp),
    )
}

@Composable
private fun AuthBusy(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MovraSpinner(color = MaterialTheme.colorScheme.tertiary, size = 20.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
    isPassword: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        textStyle = MaterialTheme.typography.bodyLarge,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            focusedBorderColor = MaterialTheme.colorScheme.tertiary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
            focusedLabelColor = MaterialTheme.colorScheme.tertiary,
            unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            cursorColor = MaterialTheme.colorScheme.tertiary,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun AuthError(error: String?) {
    if (error == null) return
    Spacer(modifier = Modifier.height(14.dp))
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MovraIcon(MovraIcon.Alert, contentDescription = null, size = 18.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Text(text = error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AuthLinks(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

@Composable
private fun AuthLink(label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
    }
}
