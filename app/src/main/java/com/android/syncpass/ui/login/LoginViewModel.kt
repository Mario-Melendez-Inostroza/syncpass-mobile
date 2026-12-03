package com.android.syncpass.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.core.auth.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LoginViewModel(private val auth: AuthRepository) : ViewModel() {

    private val _ui = MutableStateFlow(LoginUiState())
    val ui: StateFlow<LoginUiState> = _ui.asStateFlow()

    fun onEmail(valor: String) = _ui.update { it.copy(email = valor, error = null) }

    fun onPassword(valor: String) = _ui.update { it.copy(password = valor, error = null) }

    /** Al terminar bien no hay que navegar: SessionViewModel detecta los tokens guardados y cambia la pantalla. */
    fun iniciarSesion() {
        val actual = _ui.value
        if (actual.cargando) return
        val correo = actual.email.trim()
        if (!correo.contains("@") || actual.password.isEmpty()) {
            _ui.update { it.copy(error = "Escribe tu correo y tu contraseña.") }
            return
        }
        _ui.update { it.copy(cargando = true, error = null) }
        viewModelScope.launch {
            val resultado = auth.iniciarSesion(correo, actual.password)
            _ui.update {
                it.copy(
                    cargando = false,
                    // La contraseña no se conserva en memoria más de lo necesario.
                    password = if (resultado.isSuccess) "" else it.password,
                    error = resultado.exceptionOrNull()?.message,
                )
            }
        }
    }
}
