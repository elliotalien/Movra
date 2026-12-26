package com.movra.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import android.content.Context
import android.telephony.TelephonyManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.util.Locale
import com.movra.android.domain.AuthUiState
import com.movra.android.domain.AuthViewModel
import com.movra.android.ui.components.MovraButton
import com.movra.android.ui.components.MovraIcon
import com.movra.android.ui.components.MovraSpinner
import com.movra.android.ui.components.MovraWordmark

private val XBlack = Color(0xFF000000)
private val XSurface = Color(0xFF16181C)
private val XDivider = Color(0xFF2F3336)
private val XTextPrimary = Color(0xFFE7E9EA)
private val XTextSecondary = Color(0xFF71767B)
private val XBlue = Color(0xFF1D9BF0)
private val XFieldShape = RoundedCornerShape(8.dp)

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
            .background(XBlack),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .align(Alignment.TopCenter)
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 20.dp, bottom = 32.dp)
        ) {
            MovraWordmark()
            Spacer(modifier = Modifier.height(48.dp))

            AnimatedContent(
                targetState = state,
                contentKey = { it::class },
                transitionSpec = {
                    val forward = authStepOrder(targetState) >= authStepOrder(initialState)
                    val enterOffset: (Int) -> Int = { width -> if (forward) width / 8 else -width / 8 }
                    val exitOffset: (Int) -> Int = { width -> if (forward) -width / 8 else width / 8 }
                    (fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                            initialOffsetX = enterOffset,
                        ))
                        .togetherWith(
                            fadeOut(tween(durationMillis = 150, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(
                                    animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                                    targetOffsetX = exitOffset,
                                )
                        )
                        .using(SizeTransform(clip = false))
                },
                label = "authStep",
                modifier = Modifier.fillMaxWidth(),
            ) { s ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    when (s) {
                        is AuthUiState.WaitingParameters -> AuthBusy("Preparing a secure connection…")
                        is AuthUiState.LoggingOut -> AuthBusy("Signing out…")
                        is AuthUiState.Ready -> AuthBusy("Signed in.")

                        is AuthUiState.EnterPhone -> {
                            val defaultCountry = remember(context) {
                                val iso = detectCountryIso(context)
                                CountryCodes.firstOrNull { it.iso.equals(iso, ignoreCase = true) }
                                    ?: CountryCodes.first { it.iso == "IN" }
                            }
                            var selectedCountry by remember { mutableStateOf(defaultCountry) }
                            var showCountryPicker by remember { mutableStateOf(false) }
                            var phone by remember { mutableStateOf("") }
                            val trimmed = phone.trim()
                            val canSubmit = trimmed.any { it.isDigit() }
                            val send = {
                                if (canSubmit) {
                                    val fullNumber = if (trimmed.startsWith("+")) {
                                        trimmed
                                    } else {
                                        val digits = trimmed.filter { it.isDigit() }
                                        "${selectedCountry.dialCode}$digits"
                                    }
                                    submit { viewModel.submitPhone(fullNumber) }
                                }
                            }
                            if (showCountryPicker) {
                                CountryCodeDialog(
                                    selected = selectedCountry,
                                    onSelect = {
                                        selectedCountry = it
                                        showCountryPicker = false
                                    },
                                    onDismiss = { showCountryPicker = false },
                                )
                            }
                            AuthStepHeader(
                                title = "Sign in",
                                intro = "Select your country code and enter your phone number. Telegram will send you a confirmation code.",
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .heightIn(min = 56.dp)
                                        .clip(XFieldShape)
                                        .background(XSurface)
                                        .border(1.dp, XDivider, XFieldShape)
                                        .clickable(role = Role.Button, onClickLabel = "Select country code") {
                                            showCountryPicker = true
                                        }
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = isoToFlag(selectedCountry.iso),
                                            fontSize = 18.sp,
                                        )
                                        Text(
                                            text = selectedCountry.dialCode,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontFeatureSettings = "tnum",
                                            ),
                                            fontWeight = FontWeight.Medium,
                                            color = XTextPrimary,
                                            maxLines = 1,
                                        )
                                        MovraIcon(
                                            icon = MovraIcon.ChevronRight,
                                            contentDescription = null,
                                            size = 13.dp,
                                            tint = XTextSecondary,
                                            modifier = Modifier.rotate(90f),
                                        )
                                    }
                                }
                                AuthField(
                                    value = phone,
                                    onValueChange = { phone = it },
                                    label = "Phone number",
                                    keyboardType = KeyboardType.Phone,
                                    imeAction = ImeAction.Done,
                                    onDone = send,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            AuthError(error)
                            Spacer(modifier = Modifier.height(20.dp))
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
                            AuthStepHeader(
                                title = "Verification code",
                                intro = if (s.phoneTail.isNotEmpty()) "Enter the code sent to ••••${s.phoneTail}."
                                else "Enter the code from Telegram.",
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            AuthField(
                                value = code,
                                onValueChange = { code = it },
                                label = "Code",
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Done,
                                onDone = confirm,
                            )
                            AuthError(error)
                            Spacer(modifier = Modifier.height(20.dp))
                            MovraButton(
                                text = "Confirm",
                                onClick = confirm,
                                enabled = canSubmit,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            AuthLinks {
                                AuthLink("Resend code", accent = true) { submit { viewModel.resendCode() } }
                                AuthLink("Start over") { submit { viewModel.restartSignIn() } }
                            }
                            if (s.timeoutSec > 0) {
                                Text(
                                    text = "A new code can be requested after ${s.timeoutSec}s.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = XTextSecondary,
                                )
                            }
                        }

                        is AuthUiState.EnterPassword -> {
                            var password by remember { mutableStateOf("") }
                            val canSubmit = password.isNotEmpty()
                            val unlock = { if (canSubmit) submit { viewModel.submitPassword(password) } }
                            AuthStepHeader(
                                title = "Two-step password",
                                intro = "Two-step verification is on. Enter your Telegram password to continue.",
                            )
                            if (!s.hint.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Surface(
                                    shape = XFieldShape,
                                    color = XSurface,
                                    contentColor = XTextSecondary,
                                    border = BorderStroke(0.5.dp, XDivider),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        MovraIcon(MovraIcon.Lock, contentDescription = null, size = 18.dp, tint = XTextSecondary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Hint: ${s.hint}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = XTextSecondary,
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(24.dp))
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
                            Spacer(modifier = Modifier.height(20.dp))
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
                            AuthStepHeader(
                                title = "Confirm email",
                                intro = "Confirm the email address linked to your Telegram account.",
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            AuthField(
                                value = email,
                                onValueChange = { email = it },
                                label = "Email address",
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Done,
                                onDone = send,
                            )
                            AuthError(error)
                            Spacer(modifier = Modifier.height(20.dp))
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
                            AuthStepHeader(
                                title = "Email verification",
                                intro = if (s.email.isNotBlank()) "Enter the code sent to ${s.email}."
                                else "Enter the code sent to your email.",
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            AuthField(
                                value = code,
                                onValueChange = { code = it },
                                label = "Email code",
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Done,
                                onDone = confirm,
                            )
                            AuthError(error)
                            Spacer(modifier = Modifier.height(20.dp))
                            MovraButton(
                                text = "Confirm",
                                onClick = confirm,
                                enabled = canSubmit,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            AuthLinks {
                                AuthLink("Resend email code", accent = true) { submit { viewModel.resendEmailCode() } }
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
                            AuthStepHeader(
                                title = "Create account",
                                intro = "Create your Telegram account. This name is shown to people you message.",
                            )
                            Spacer(modifier = Modifier.height(24.dp))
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
                            Spacer(modifier = Modifier.height(20.dp))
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
                            AuthStepHeader(
                                title = "Confirm on another device",
                                intro = "Approve this sign-in on a device where Telegram is already open. " +
                                    "MOVRA continues automatically after you approve it.",
                            )
                            if (s.link.isNotBlank()) {
                                Spacer(modifier = Modifier.height(20.dp))
                                Surface(
                                    shape = XFieldShape,
                                    color = XSurface,
                                    contentColor = XTextSecondary,
                                    border = BorderStroke(0.5.dp, XDivider),
                                ) {
                                    Text(
                                        text = s.link,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = XTextPrimary,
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
                            AuthStepHeader(
                                title = "Can't sign in here",
                                intro = s.message,
                            )
                            AuthError(error)
                            Spacer(modifier = Modifier.height(8.dp))
                            AuthLinks { AuthLink("Start over") { submit { viewModel.restartSignIn() } } }
                        }

                        is AuthUiState.Fatal -> {
                            AuthStepHeader(
                                title = "Couldn't start",
                                intro = "MOVRA could not start. Check your connection and Telegram API setup, then try again.",
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Surface(
                                shape = XFieldShape,
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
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
    }
}

private fun authStepOrder(state: AuthUiState): Int = when (state) {
    is AuthUiState.WaitingParameters -> 0
    is AuthUiState.EnterPhone -> 1
    is AuthUiState.EnterEmail -> 2
    is AuthUiState.EnterEmailCode -> 3
    is AuthUiState.EnterCode -> 4
    is AuthUiState.Registration -> 5
    is AuthUiState.EnterPassword -> 6
    is AuthUiState.UnsupportedOtherDevice -> 7
    is AuthUiState.Unsupported -> 8
    is AuthUiState.Fatal -> 9
    is AuthUiState.Ready -> 10
    is AuthUiState.LoggingOut -> 11
}

@Composable
private fun AuthStepHeader(
    title: String,
    intro: String,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = XTextPrimary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        AuthIntro(intro)
    }
}

@Composable
private fun AuthIntro(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = XTextSecondary,
        modifier = Modifier.widthIn(max = 400.dp),
    )
}

@Composable
private fun AuthBusy(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MovraSpinner(color = XBlue, size = 20.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = XTextSecondary,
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
        shape = XFieldShape,
        textStyle = MaterialTheme.typography.bodyLarge,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = XTextPrimary,
            unfocusedTextColor = XTextPrimary,
            disabledTextColor = XTextSecondary,
            focusedBorderColor = XBlue,
            unfocusedBorderColor = XDivider,
            disabledBorderColor = XDivider.copy(alpha = 0.5f),
            focusedLabelColor = XBlue,
            unfocusedLabelColor = XTextSecondary,
            disabledLabelColor = XTextSecondary,
            cursorColor = XBlue,
            focusedContainerColor = XBlack,
            unfocusedContainerColor = XBlack,
            disabledContainerColor = XBlack,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun AuthError(error: String?) {
    if (error == null) return
    Spacer(modifier = Modifier.height(14.dp))
    Surface(
        shape = XFieldShape,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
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
private fun AuthLink(label: String, accent: Boolean = false, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        colors = ButtonDefaults.textButtonColors(
            contentColor = if (accent) XBlue else XTextSecondary,
        ),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
    }
}

private data class CountryCode(
    val name: String,
    val iso: String,
    val dialCode: String,
)

private val CountryCodes = listOf(
    CountryCode("India", "IN", "+91"),
    CountryCode("United States", "US", "+1"),
    CountryCode("United Kingdom", "GB", "+44"),
    CountryCode("Canada", "CA", "+1"),
    CountryCode("Australia", "AU", "+61"),
    CountryCode("Germany", "DE", "+49"),
    CountryCode("France", "FR", "+33"),
    CountryCode("Italy", "IT", "+39"),
    CountryCode("Spain", "ES", "+34"),
    CountryCode("Netherlands", "NL", "+31"),
    CountryCode("Brazil", "BR", "+55"),
    CountryCode("Mexico", "MX", "+52"),
    CountryCode("Russia", "RU", "+7"),
    CountryCode("Ukraine", "UA", "+380"),
    CountryCode("Turkey", "TR", "+90"),
    CountryCode("United Arab Emirates", "AE", "+971"),
    CountryCode("Saudi Arabia", "SA", "+966"),
    CountryCode("Qatar", "QA", "+974"),
    CountryCode("Oman", "OM", "+968"),
    CountryCode("Kuwait", "KW", "+965"),
    CountryCode("Bahrain", "BH", "+973"),
    CountryCode("Pakistan", "PK", "+92"),
    CountryCode("Bangladesh", "BD", "+880"),
    CountryCode("Sri Lanka", "LK", "+94"),
    CountryCode("Nepal", "NP", "+977"),
    CountryCode("Singapore", "SG", "+65"),
    CountryCode("Malaysia", "MY", "+60"),
    CountryCode("Indonesia", "ID", "+62"),
    CountryCode("Philippines", "PH", "+63"),
    CountryCode("Thailand", "TH", "+66"),
    CountryCode("Vietnam", "VN", "+84"),
    CountryCode("Japan", "JP", "+81"),
    CountryCode("South Korea", "KR", "+82"),
    CountryCode("China", "CN", "+86"),
    CountryCode("Hong Kong", "HK", "+852"),
    CountryCode("Taiwan", "TW", "+886"),
    CountryCode("New Zealand", "NZ", "+64"),
    CountryCode("South Africa", "ZA", "+27"),
    CountryCode("Nigeria", "NG", "+234"),
    CountryCode("Egypt", "EG", "+20"),
    CountryCode("Kenya", "KE", "+254"),
    CountryCode("Poland", "PL", "+48"),
    CountryCode("Sweden", "SE", "+46"),
    CountryCode("Norway", "NO", "+47"),
    CountryCode("Denmark", "DK", "+45"),
    CountryCode("Finland", "FI", "+358"),
    CountryCode("Switzerland", "CH", "+41"),
    CountryCode("Austria", "AT", "+43"),
    CountryCode("Belgium", "BE", "+32"),
    CountryCode("Portugal", "PT", "+351"),
    CountryCode("Ireland", "IE", "+353"),
    CountryCode("Greece", "GR", "+30"),
    CountryCode("Israel", "IL", "+972"),
    CountryCode("Argentina", "AR", "+54"),
    CountryCode("Colombia", "CO", "+57"),
    CountryCode("Chile", "CL", "+56"),
    CountryCode("Peru", "PE", "+51"),
)

private fun detectCountryIso(context: Context): String {
    val telephony = runCatching {
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    }.getOrNull()
    val simIso = telephony?.simCountryIso?.trim().orEmpty()
    if (simIso.length == 2) return simIso.uppercase(Locale.US)
    val networkIso = telephony?.networkCountryIso?.trim().orEmpty()
    if (networkIso.length == 2) return networkIso.uppercase(Locale.US)
    val localeIso = Locale.getDefault().country.trim()
    if (localeIso.length == 2) return localeIso.uppercase(Locale.US)
    return "IN"
}

private fun isoToFlag(iso: String): String {
    if (iso.length != 2) return ""
    val upper = iso.uppercase(Locale.US)
    val first = Character.toChars(0x1F1E6 + (upper[0] - 'A'))
    val second = Character.toChars(0x1F1E6 + (upper[1] - 'A'))
    return String(first) + String(second)
}

@Composable
private fun CountryCodeDialog(
    selected: CountryCode,
    onSelect: (CountryCode) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim()
        if (q.isEmpty()) {
            CountryCodes
        } else {
            CountryCodes.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.iso.contains(q, ignoreCase = true) ||
                    it.dialCode.contains(q, ignoreCase = true)
            }
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(XSurface)
                .border(1.dp, XDivider, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Select country",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = XTextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(role = Role.Button, onClickLabel = "Close", onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    MovraIcon(
                        icon = MovraIcon.Close,
                        contentDescription = "Close",
                        size = 18.dp,
                        tint = XTextSecondary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            AuthField(
                value = query,
                onValueChange = { query = it },
                label = "Search country or code",
                imeAction = ImeAction.Done,
            )
            Spacer(modifier = Modifier.height(10.dp))
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No matching country",
                        style = MaterialTheme.typography.bodyMedium,
                        color = XTextSecondary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(filtered, key = { "${it.iso}-${it.dialCode}-${it.name}" }) { item ->
                        val isSelected = item == selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) XBlue.copy(alpha = 0.12f) else Color.Transparent,
                                )
                                .clickable(role = Role.Button) { onSelect(item) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = isoToFlag(item.iso),
                                fontSize = 22.sp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isSelected) XBlue else XTextPrimary,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (isSelected) XBlue.copy(alpha = 0.2f) else Color(0xFF202327),
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = item.dialCode,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    fontWeight = FontWeight.Medium,
                                    color = if (isSelected) XBlue else XTextSecondary,
                                )
                            }
                            if (isSelected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                MovraIcon(
                                    icon = MovraIcon.Check,
                                    contentDescription = "Selected",
                                    size = 16.dp,
                                    tint = XBlue,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
