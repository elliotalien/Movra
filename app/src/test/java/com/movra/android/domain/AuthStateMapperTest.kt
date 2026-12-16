package com.movra.android.domain

import com.movra.android.td.TdException
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthStateMapperTest {

    @Test
    fun mapsWaitPhoneNumber() {
        assertTrue(AuthStateMapper.map(TdApi.AuthorizationStateWaitPhoneNumber()) is AuthUiState.EnterPhone)
    }

    @Test
    fun mapsWaitCode() {
        assertTrue(AuthStateMapper.map(TdApi.AuthorizationStateWaitCode()) is AuthUiState.EnterCode)
    }

    @Test
    fun mapsWaitPasswordWithHint() {
        val state = TdApi.AuthorizationStateWaitPassword().apply { passwordHint = "pet" }
        val mapped = AuthStateMapper.map(state)
        assertTrue(mapped is AuthUiState.EnterPassword)
        assertEquals("pet", (mapped as AuthUiState.EnterPassword).hint)
    }

    @Test
    fun mapsWaitPasswordWithoutHint() {
        val mapped = AuthStateMapper.map(TdApi.AuthorizationStateWaitPassword())
        assertEquals(null, (mapped as AuthUiState.EnterPassword).hint)
    }

    @Test
    fun mapsWaitEmailAddress() {
        assertTrue(AuthStateMapper.map(TdApi.AuthorizationStateWaitEmailAddress()) is AuthUiState.EnterEmail)
    }

    @Test
    fun mapsWaitEmailCodeWithAddress() {
        val state = TdApi.AuthorizationStateWaitEmailCode().apply {
            codeInfo = TdApi.EmailAddressAuthenticationCodeInfo().apply { emailAddressPattern = "a•••@b.c" }
        }
        val mapped = AuthStateMapper.map(state)
        assertTrue(mapped is AuthUiState.EnterEmailCode)
        assertEquals("a•••@b.c", (mapped as AuthUiState.EnterEmailCode).email)
    }

    @Test
    fun mapsWaitRegistration() {
        assertTrue(AuthStateMapper.map(TdApi.AuthorizationStateWaitRegistration()) is AuthUiState.Registration)
    }

    @Test
    fun mapsOtherDeviceConfirmationAsUnsupported() {
        assertTrue(
            AuthStateMapper.map(TdApi.AuthorizationStateWaitOtherDeviceConfirmation()) is AuthUiState.UnsupportedOtherDevice
        )
    }

    @Test
    fun mapsReady() {
        assertTrue(AuthStateMapper.map(TdApi.AuthorizationStateReady()) is AuthUiState.Ready)
    }

    @Test
    fun mapsWaitTdlibParametersToWaiting() {
        assertTrue(AuthStateMapper.map(TdApi.AuthorizationStateWaitTdlibParameters()) is AuthUiState.WaitingParameters)
    }

    @Test
    fun mapsLoggingOut() {
        assertTrue(AuthStateMapper.map(TdApi.AuthorizationStateLoggingOut()) is AuthUiState.LoggingOut)
    }

    @Test
    fun mapsWaitCodeWithPhoneAndTimeout() {
        val state = TdApi.AuthorizationStateWaitCode().apply {
            codeInfo = TdApi.AuthenticationCodeInfo().apply {
                phoneNumber = "+15551234567"
                timeout = 120
            }
        }
        val mapped = AuthStateMapper.map(state) as AuthUiState.EnterCode
        assertEquals("4567", mapped.phoneTail)
        assertEquals(120, mapped.timeoutSec)
    }

    @Test
    fun mapsPremiumPurchaseToUnsupportedWithEmail() {
        val state = TdApi.AuthorizationStateWaitPremiumPurchase().apply {
            supportEmailAddress = "help@example.com"
        }
        val mapped = AuthStateMapper.map(state)
        assertTrue(mapped is AuthUiState.Unsupported)
        assertTrue((mapped as AuthUiState.Unsupported).message.contains("help@example.com"))
    }

    @Test
    fun mapsOtherDeviceConfirmationPreservesLink() {
        val state = TdApi.AuthorizationStateWaitOtherDeviceConfirmation("tg://login?token=abc")
        val mapped = AuthStateMapper.map(state) as AuthUiState.UnsupportedOtherDevice
        assertEquals("tg://login?token=abc", mapped.link)
    }

    @Test
    fun floodWaitErrorIncludesSeconds() {
        val text = AuthErrorText.map(TdException(420, "FLOOD_WAIT_7"))
        assertTrue(text.contains("7"))
    }

    @Test
    fun phoneInvalidErrorIsFriendly() {
        val text = AuthErrorText.map(TdException(400, "PHONE_NUMBER_INVALID"))
        assertTrue(text.contains("phone", ignoreCase = true))
    }

    @Test
    fun expiredCodeErrorIsFriendly() {
        val text = AuthErrorText.map(TdException(400, "PHONE_CODE_EXPIRED"))
        assertTrue(text.contains("expired", ignoreCase = true))
    }

    @Test
    fun wrongPasswordErrorIsFriendly() {
        val text = AuthErrorText.map(TdException(400, "PASSWORD_HASH_INVALID"))
        assertTrue(text.contains("password", ignoreCase = true))
    }

    @Test
    fun unknownErrorPassesMessageThrough() {
        assertEquals("WEIRD_ERROR", AuthErrorText.map(TdException(500, "WEIRD_ERROR")))
    }
}
