package com.movra.android.domain

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movra.android.td.TdClient
import com.movra.android.td.TdConfig
import com.movra.android.td.TdException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/** UI-facing mirror of TDLib's authorization state machine. */
sealed interface AuthUiState {
    data object WaitingParameters : AuthUiState
    data object EnterPhone : AuthUiState
    data class EnterCode(val phoneTail: String, val timeoutSec: Int = 0) : AuthUiState
    data class EnterPassword(val hint: String?) : AuthUiState
    data object EnterEmail : AuthUiState
    data class EnterEmailCode(val email: String) : AuthUiState
    data object Registration : AuthUiState
    data class UnsupportedOtherDevice(val link: String) : AuthUiState
    data class Unsupported(val message: String) : AuthUiState
    data object LoggingOut : AuthUiState
    data object Ready : AuthUiState
    data class Fatal(val message: String) : AuthUiState
}

/** Pure mapping from TDLib authorization states to [AuthUiState]. */
object AuthStateMapper {
    fun map(state: TdApi.AuthorizationState): AuthUiState = when (state) {
        is TdApi.AuthorizationStateWaitPhoneNumber -> AuthUiState.EnterPhone
        is TdApi.AuthorizationStateWaitTdlibParameters -> AuthUiState.WaitingParameters
        is TdApi.AuthorizationStateWaitCode -> AuthUiState.EnterCode(
            phoneTail = state.codeInfo?.phoneNumber?.takeLast(4) ?: "",
            timeoutSec = state.codeInfo?.timeout ?: 0
        )
        is TdApi.AuthorizationStateWaitPassword ->
            AuthUiState.EnterPassword(hint = state.passwordHint?.takeIf { it.isNotEmpty() })
        is TdApi.AuthorizationStateWaitEmailAddress -> AuthUiState.EnterEmail
        is TdApi.AuthorizationStateWaitEmailCode ->
            AuthUiState.EnterEmailCode(email = state.codeInfo?.emailAddressPattern ?: "")
        is TdApi.AuthorizationStateWaitRegistration -> AuthUiState.Registration
        is TdApi.AuthorizationStateWaitOtherDeviceConfirmation ->
            AuthUiState.UnsupportedOtherDevice(link = state.link ?: "")
        is TdApi.AuthorizationStateWaitPremiumPurchase -> AuthUiState.Unsupported(
            buildString {
                append("This account needs a Premium purchase step that MOVRA cannot complete.")
                state.supportEmailAddress?.takeIf { it.isNotBlank() }?.let { append(" Contact: $it") }
            }
        )
        is TdApi.AuthorizationStateLoggingOut -> AuthUiState.LoggingOut
        is TdApi.AuthorizationStateReady -> AuthUiState.Ready
        is TdApi.AuthorizationStateClosing,
        is TdApi.AuthorizationStateClosed -> AuthUiState.Fatal("Connection closed. Reopen the app to try again.")
        else -> AuthUiState.Fatal("Unsupported sign-in state.")
    }
}

/** Human-readable text for auth failures; flood-wait includes the wait. */
object AuthErrorText {
    fun map(e: TdException): String = when {
        e.errorCode == 420 && e.floodWaitSeconds != null ->
            "Too many attempts. Try again in ${e.floodWaitSeconds} seconds."
        e.message.contains("PHONE_NUMBER_INVALID") ->
            "Invalid phone number. Check the country code and try again."
        e.message.contains("PHONE_CODE_EXPIRED") || e.message.contains("CODE_EXPIRED") ->
            "That code has expired. Request a new one."
        e.message.contains("PHONE_CODE_INVALID") || e.message.contains("CODE_INVALID") ->
            "Incorrect code. Check it and try again."
        e.message.contains("PASSWORD_HASH_INVALID") ->
            "Incorrect password."
        e.message.contains("EMAIL") && e.message.contains("INVALID") ->
            "Invalid email address."
        else -> e.message
    }
}

class AuthViewModel(
    private val client: TdClient,
    private val onSessionClosed: () -> Unit = {},
) : ViewModel() {

    private val _state = MutableStateFlow<AuthUiState>(AuthUiState.WaitingParameters)
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var submittedPhone: String = ""
    private var lastConfig: TdConfig? = null
    private var restartConfig: TdConfig? = null
    private var restartingSession = false

    init {
        viewModelScope.launch {
            client.updates.collect { update ->
                if (update is TdApi.UpdateAuthorizationState) {
                    applyState(update.authorizationState)
                }
            }
        }
    }

    private fun applyState(authorizationState: TdApi.AuthorizationState) {
        if (restartingSession && authorizationState is TdApi.AuthorizationStateClosing) {
            _state.value = AuthUiState.LoggingOut
            return
        }
        if (restartingSession && authorizationState is TdApi.AuthorizationStateClosed) {
            restartingSession = false
            restartConfig = null
            _state.value = AuthUiState.WaitingParameters
            onSessionClosed()
            return
        }
        val mapped = AuthStateMapper.map(authorizationState)
        _state.value = if (mapped is AuthUiState.EnterCode && mapped.phoneTail.isEmpty()) {
            mapped.copy(phoneTail = submittedPhone.takeLast(4))
        } else {
            mapped
        }
        if (mapped is AuthUiState.WaitingParameters) {
            restartConfig?.let { config ->
                restartConfig = null
                start(config)
            }
        }
    }

    fun clearError() {
        _error.value = null
    }

    /** Sends `SetTdlibParameters`, then resyncs auth state explicitly. */
    fun start(config: TdConfig) {
        lastConfig = config
        launch {
            try {
                client.send<TdApi.Ok>(config.toTdApiParameters())
                val current = client.send<TdApi.AuthorizationState>(TdApi.GetAuthorizationState())
                applyState(current)
            } catch (e: TdException) {
                _state.value = AuthUiState.Fatal(AuthErrorText.map(e))
            }
        }
    }

    fun failFatal(message: String) {
        _state.value = AuthUiState.Fatal(message)
    }

    /**
     * Sends `LogOut` on the current client. TDLib transitions through
     * `LoggingOut` -> `Closing` -> `Closed`, where [onSessionClosed] asks the
     * host to spin up a fresh `TdClient` that lands back on phone sign-in.
     */
    suspend fun logout(): Boolean {
        restartConfig = lastConfig
        restartingSession = true
        _state.value = AuthUiState.LoggingOut
        return try {
            client.send<TdApi.Ok>(TdApi.LogOut())
            true
        } catch (e: TdException) {
            restartingSession = false
            restartConfig = null
            _error.value = AuthErrorText.map(e)
            false
        }
    }

    /** Escape hatch from dead-end states: recreate the TDLib session for fresh sign-in. */
    fun restartSignIn() {
        val config = lastConfig ?: return
        _error.value = null
        if (_state.value is AuthUiState.Fatal) {
            restartingSession = false
            restartConfig = null
            _state.value = AuthUiState.WaitingParameters
            onSessionClosed()
            return
        }
        restartConfig = config
        restartingSession = true
        viewModelScope.launch {
            try {
                client.send<TdApi.Ok>(TdApi.LogOut())
            } catch (e: TdException) {
                restartingSession = false
                restartConfig = null
                _state.value = AuthUiState.WaitingParameters
                onSessionClosed()
            }
        }
    }

    fun resendCode() {
        launch {
            client.send<TdApi.Ok>(TdApi.ResendAuthenticationCode(TdApi.ResendCodeReasonUserRequest()))
        }
    }

    fun resendEmailCode() {
        launch {
            client.send<TdApi.Ok>(TdApi.ResendLoginEmailAddressCode())
        }
    }

    fun submitPhone(number: String) {
        submittedPhone = number
        launch {
            client.send<TdApi.Ok>(
                TdApi.SetAuthenticationPhoneNumber(
                    number,
                    TdApi.PhoneNumberAuthenticationSettings()
                )
            )
        }
    }

    fun submitCode(code: String) {
        launch { client.send<TdApi.Ok>(TdApi.CheckAuthenticationCode(code)) }
    }

    fun submitPassword(password: String) {
        launch { client.send<TdApi.Ok>(TdApi.CheckAuthenticationPassword(password)) }
    }

    fun submitEmail(email: String) {
        launch {
            client.send<TdApi.Ok>(
                TdApi.SetAuthenticationEmailAddress().apply { this.emailAddress = email }
            )
        }
    }

    fun submitEmailCode(code: String) {
        launch {
            client.send<TdApi.Ok>(
                TdApi.CheckAuthenticationEmailCode(
                    TdApi.EmailAddressAuthenticationCode().apply { this.code = code }
                )
            )
        }
    }

    fun submitRegistration(firstName: String, lastName: String) {
        launch {
            client.send<TdApi.Ok>(TdApi.RegisterUser(firstName, lastName, false))
        }
    }

    private fun launch(block: suspend () -> Unit) {
        _error.value = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: TdException) {
                _error.value = AuthErrorText.map(e)
            }
        }
    }
}
