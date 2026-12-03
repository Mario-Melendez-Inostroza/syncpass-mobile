package com.android.syncpass.ui.attendee

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.core.network.ApiErrors
import com.android.syncpass.data.repository.MyAccountRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CredentialViewModel(private val miCuenta: MyAccountRepository) : ViewModel() {
    private val _ui = MutableStateFlow(CredentialUiState())
    val ui: StateFlow<CredentialUiState> = _ui.asStateFlow()

    init {
        cargar()
    }

    fun cargar() {
        _ui.update { CredentialUiState(cargando = true) }
        viewModelScope.launch {
            try {
                _ui.update { CredentialUiState(cargando = false, perfil = miCuenta.perfil()) }
            } catch (e: Exception) {
                _ui.update { CredentialUiState(cargando = false, error = ApiErrors.describir(e)) }
            }
        }
    }
}
