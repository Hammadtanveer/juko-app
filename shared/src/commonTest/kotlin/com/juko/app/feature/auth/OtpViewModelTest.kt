package com.juko.app.feature.auth

import app.cash.turbine.test
import com.juko.app.core.data.InMemoryTokenManager
import com.juko.app.core.network.dto.OtpPurpose
import com.juko.app.feature.auth.data.repository.FakeAuthRepository
import com.juko.app.core.util.ProfileImageData
import com.juko.app.feature.auth.domain.model.User
import com.juko.app.feature.auth.domain.repository.AuthRepository
import com.juko.app.feature.auth.domain.usecase.SendOtpUseCase
import com.juko.app.feature.auth.domain.usecase.VerifyOtpUseCase
import com.juko.app.feature.auth.presentation.otp.OtpEvent
import com.juko.app.feature.auth.presentation.otp.OtpFlow
import com.juko.app.feature.auth.presentation.otp.OtpSideEffect
import com.juko.app.feature.auth.presentation.otp.OtpViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class OtpViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var tokenManager: InMemoryTokenManager

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        tokenManager = InMemoryTokenManager()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun passwordResetFlowEmitsNavigateToNextWithResetTokenWhenVerifyOtpReturnsToken() = runTest {
        val fakeRepo = FakeAuthRepository(tokenManager)
        val viewModel = OtpViewModel(SendOtpUseCase(fakeRepo), VerifyOtpUseCase(fakeRepo))

        viewModel.effect.test {
            viewModel.onEvent(OtpEvent.Init(email = "reset@juko.app", flow = OtpFlow.PASSWORD_RESET))
            viewModel.onEvent(OtpEvent.OtpChanged("1234"))

            val effect = awaitItem()
            assertEquals(OtpSideEffect.NavigateToNext(OtpFlow.PASSWORD_RESET, "fake_reset_token"), effect)
            assertEquals("fake_reset_token", viewModel.state.value.resetToken)
            assertEquals(null, tokenManager.getAccessToken())
        }
    }

    @Test
    fun passwordResetFlowShowsErrorAndBlocksNavigationWhenResetTokenIsMissing() = runTest {
        val repoWithMissingToken = object : AuthRepository {
            override suspend fun login(email: String, password: String): Result<User> = Result.failure(UnsupportedOperationException())
            override suspend fun signup(name: String, email: String, phone: String, password: String, confirmPassword: String, profileImage: ProfileImageData?): Result<User> = Result.failure(UnsupportedOperationException())
            override suspend fun verifyOtp(email: String, otp: String, purpose: Int, type: Int): Result<User> =
                Result.success(User(id = "1", name = "Reset", email = email, phone = "", isVerified = true, resetToken = "   "))
            override suspend fun resendOtp(email: String, purpose: Int, type: Int): Result<Unit> = Result.success(Unit)
            override suspend fun forgotPassword(email: String): Result<Unit> = Result.success(Unit)
            override suspend fun resetPassword(email: String, resetToken: String, newPassword: String, confirmPassword: String): Result<Unit> = Result.success(Unit)
            override suspend fun changePassword(currentPassword: String, newPassword: String, confirmPassword: String): Result<Unit> = Result.success(Unit)
            override suspend fun logout(): Result<Unit> = Result.success(Unit)
        }
        val viewModel = OtpViewModel(SendOtpUseCase(repoWithMissingToken), VerifyOtpUseCase(repoWithMissingToken))

        viewModel.effect.test {
            viewModel.onEvent(OtpEvent.Init(email = "reset@juko.app", flow = OtpFlow.PASSWORD_RESET))
            viewModel.onEvent(OtpEvent.OtpChanged("1234"))

            val effect = awaitItem()
            assertTrue(effect is OtpSideEffect.ShowError)
            assertFalse(viewModel.state.value.isLoading)
            assertTrue(viewModel.state.value.canResend)
            assertEquals("Reset session could not be verified. Please request a new code.", viewModel.state.value.error)
            expectNoEvents()
        }
    }
}
