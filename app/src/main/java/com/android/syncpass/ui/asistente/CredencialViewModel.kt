package com.android.syncpass.ui.asistente

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.core.network.ApiErrors
import com.android.syncpass.data.repository.MiCuentaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CredencialViewModel(private val miCuenta: MiCuentaRepository) : ViewModel() {
    private val _ui = MutableStateFlow(CredencialUiState())
    val ui: StateFlow<CredencialUiState> = _ui.asStateFlow()

    init {
        cargar()
    }

    fun cargar() {
        _ui.update { CredencialUiState(cargando = true) }
        viewModelScope.launch {
            try {
                _ui.update { CredencialUiState(cargando = false, perfil = miCuenta.perfil()) }
            } catch (e: Exception) {
                _ui.update { CredencialUiState(cargando = false, error = ApiErrors.describir(e)) }
            }
        }
    }
}
