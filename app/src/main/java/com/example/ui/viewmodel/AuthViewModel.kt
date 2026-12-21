package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.HealthDto
import com.example.data.model.RegistrationStatusDto
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
  val isRegisterMode: Boolean = false,
  val isLoading: Boolean = false,
  val errorMessage: String? = null,
  val fieldErrors: Map<String, String> = emptyMap(),
  val health: HealthDto? = null,
  val registrationStatus: RegistrationStatusDto? = null,
)

class AuthViewModel(private val repo: CardinalRepository) : ViewModel() {
  private val _uiState = MutableStateFlow(AuthUiState())
  val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

  init {
    loadServerStatus()
  }

  fun loadServerStatus() {
    viewModelScope.launch {
      val healthRes = repo.getHealth()
      val regRes = repo.getRegistrationStatus()
      _uiState.update { state ->
        state.copy(
          health = (healthRes as? ApiResult.Success)?.data ?: state.health,
          registrationStatus = (regRes as? ApiResult.Success)?.data ?: state.registrationStatus,
        )
      }
    }
  }

  fun setMode(registerMode: Boolean) {
    val shouldRefreshStatus = _uiState.value.registrationStatus == null
    _uiState.update {
      it.copy(isRegisterMode = registerMode, errorMessage = null, fieldErrors = emptyMap())
    }
    if (shouldRefreshStatus) {
      loadServerStatus()
    }
  }

  fun clearError() {
    _uiState.update { it.copy(errorMessage = null, fieldErrors = emptyMap()) }
  }

  fun login(phone: String, password: String) {
    if (phone.isBlank() || password.isBlank()) {
      _uiState.update { it.copy(errorMessage = "شماره موبایل و رمز عبور را وارد کنید.") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null, fieldErrors = emptyMap()) }
      when (val res = repo.login(phone, password)) {
        is ApiResult.Success -> _uiState.update { it.copy(isLoading = false) }
        is ApiResult.Error ->
          _uiState.update {
            it.copy(
              isLoading = false,
              errorMessage = res.message,
              fieldErrors = res.fieldErrors,
            )
          }
      }
    }
  }

  fun register(phone: String, fullName: String, password: String, username: String?) {
    if (phone.isBlank() || fullName.isBlank() || password.length < 6) {
      _uiState.update {
        it.copy(errorMessage = "شماره موبایل، نام کامل و رمز عبور (حداقل ۶ کاراکتر) الزامی است.")
      }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null, fieldErrors = emptyMap()) }
      when (val res = repo.register(phone, fullName, password, username)) {
        is ApiResult.Success -> _uiState.update { it.copy(isLoading = false) }
        is ApiResult.Error ->
          _uiState.update {
            it.copy(
              isLoading = false,
              errorMessage = res.message,
              fieldErrors = res.fieldErrors,
            )
          }
      }
    }
  }

  class Factory(private val repo: CardinalRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = AuthViewModel(repo) as T
  }
}
