package com.android.syncpass.ui.coordinador

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.core.network.ApiErrors
import com.android.syncpass.data.repository.ResumenRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Quórum y satisfacción en vivo (caso §2.4 y §4.1). Es lo único que necesita conexión: viene del servidor y
 * solo lo ve el grupo COORDINADOR (el servidor responde 403 a cualquier otro, aunque la app mostrara el botón).
 */
class ResumenViewModel(private val eventoId: Long, private val repositorio: ResumenRepository) : ViewModel() {

    private val _ui = MutableStateFlow(ResumenUiState())
    val ui: StateFlow<ResumenUiState> = _ui.asStateFlow()

    init {
        cargar()
    }

    fun cargar() {
        _ui.update { it.copy(cargando = true, error = null) }
        viewModelScope.launch {
            try {
                val respuesta = repositorio.resumenDelEvento(eventoId)
                val datos = respuesta.data
                _ui.update {
                    if (respuesta.success && datos != null) ResumenUiState(false, datos, null)
                    else ResumenUiState(false, null, "El servidor no devolvió el resumen.")
                }
            } catch (e: Exception) {
                val mensaje = if (ApiErrors.esHttp(e, 403)) {
                    "Tu usuario no pertenece al grupo COORDINADOR en el servidor, así que no puede ver el quórum."
                } else {
                    ApiErrors.describir(e)
                }
                _ui.update { ResumenUiState(false, null, mensaje) }
            }
        }
    }
}
