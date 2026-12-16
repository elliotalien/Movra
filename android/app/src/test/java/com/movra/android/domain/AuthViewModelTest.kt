package com.movra.android.domain

import com.movra.android.td.TdClient
import com.movra.android.td.TdException
import com.movra.android.td.TdNative
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.drinkless.tdlib.TdApi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    private class FakeClient(scope: CoroutineScope) :
        TdClient(TdNative { _, onResult -> onResult(TdApi.Ok()) }, scope) {

        val queries = mutableListOf<TdApi.Object>()
        var failPhone: Boolean = false

        @Suppress("UNCHECKED_CAST")
        override suspend fun <T : TdApi.Object> send(query: TdApi.Object): T {
            queries += query
            if (query is TdApi.SetAuthenticationPhoneNumber && failPhone) {
                throw TdException(400, "PHONE_NUMBER_INVALID")
            }
            return TdApi.Ok() as T
        }
    }

    @Before
    fun setUpMain() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDownMain() {
        Dispatchers.resetMain()
    }

    @Test
    fun submitPhoneErrorSurfacesFriendlyText() = runTest {
        val client = FakeClient(CoroutineScope(UnconfinedTestDispatcher(testScheduler)))
        client.failPhone = true
        val viewModel = AuthViewModel(client)

        viewModel.submitPhone("not-a-number")
        testScheduler.advanceUntilIdle()

        assertTrue(viewModel.error.value?.contains("phone", ignoreCase = true) == true)
    }

    @Test
    fun resendCodeSendsResendQuery() = runTest {
        val client = FakeClient(CoroutineScope(UnconfinedTestDispatcher(testScheduler)))
        val viewModel = AuthViewModel(client)

        viewModel.resendCode()
        testScheduler.advanceUntilIdle()

        assertTrue(client.queries.any { it is TdApi.ResendAuthenticationCode })
    }

    @Test
    fun resendEmailCodeSendsResendQuery() = runTest {
        val client = FakeClient(CoroutineScope(UnconfinedTestDispatcher(testScheduler)))
        val viewModel = AuthViewModel(client)

        viewModel.resendEmailCode()
        testScheduler.advanceUntilIdle()

        assertTrue(client.queries.any { it is TdApi.ResendLoginEmailAddressCode })
    }

    @Test
    fun startResyncsAuthorizationState() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = object : TdClient(TdNative { _, onResult -> onResult(TdApi.Ok()) }, scope) {
            @Suppress("UNCHECKED_CAST")
            override suspend fun <T : TdApi.Object> send(query: TdApi.Object): T {
                return when (query) {
                    is TdApi.GetAuthorizationState -> TdApi.AuthorizationStateWaitPhoneNumber() as T
                    else -> TdApi.Ok() as T
                }
            }
        }
        val viewModel = AuthViewModel(client)
        val config = com.movra.android.td.TdConfigFactory.fromValues(
            1, "hash", java.io.File("/tmp/db"), java.io.File("/tmp/files"), ByteArray(32), "en"
        )

        viewModel.start(config)
        testScheduler.advanceUntilIdle()

        assertEquals(AuthUiState.EnterPhone, viewModel.state.value)
    }
}
