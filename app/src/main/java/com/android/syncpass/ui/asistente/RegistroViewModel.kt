package com.android.syncpass.ui.asistente

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.core.auth.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Crear la cuenta de asistente (caso §3.1). Solo correo, contraseña y tipo: el servidor no guarda nombre ni correo,
 * solo un código sintético (§5.1). Al terminar bien se inicia sesión sola y la app cambia de pantalla.
 */
class RegistroViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _ui = MutableStateFlow(RegistroUiState())
    val ui: StateFlow<RegistroUiState> = _ui.asStateFlow()

    fun onEmail(v: String) = _ui.update { it.copy(email = v, error = null) }
    fun onPassword(v: String) = _ui.update { it.copy(password = v, error = null) }
    fun onTipo(v: String) = _ui.update { it.copy(tipo = v, error = null) }

    fun crear() {
        val actual = _ui.value
        if (actual.cargando) return
        val correo = actual.email.trim()
        when {
            !correo.contains("@") -> return _ui.update { it.copy(error = "Escribe un correo válido.") }
            actual.password.length < 8 -> return _ui.update { it.copy(error = "La contraseña debe tener al menos 8 caracteres.") }
        }
        _ui.update { it.copy(cargando = true, error = null) }
        viewModelScope.launch {
            val resultado = auth.registrarAsistente(correo, actual.password, actual.tipo)
            _ui.update {
                it.copy(
                    cargando = false,
                    password = if (resultado.isSuccess) "" else it.password,
                    error = resultado.exceptionOrNull()?.message,
                )
            }
        }
    }
}
