package com.android.syncpass.ui.attendee

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.core.network.ApiErrors
import com.android.syncpass.core.network.WorkshopDto
import com.android.syncpass.data.repository.MyAccountRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class WorkshopsViewModel(private val miCuenta: MyAccountRepository) : ViewModel() {
    private val _ui = MutableStateFlow(WorkshopsUiState())
    val ui: StateFlow<WorkshopsUiState> = _ui.asStateFlow()

    init {
        cargar()
    }

    fun cargar() {
        _ui.update { it.copy(cargando = true, error = null) }
        viewModelScope.launch {
            try {
                val datos = miCuenta.talleres()
                _ui.update { it.copy(cargando = false, talleres = datos) }
            } catch (e: Exception) {
                _ui.update { it.copy(cargando = false, error = ApiErrors.describir(e)) }
            }
        }
    }

    /** Inscribe o cancela según el estado actual del taller; el servidor valida cupos y duplicados. */
    fun cambiarInscripcion(taller: WorkshopDto) {
        if (_ui.value.trabajando != null) return
        _ui.update { it.copy(trabajando = taller.id, aviso = null) }
        viewModelScope.launch {
            val aviso = try {
                if (taller.inscrito == true) {
                    miCuenta.cancelarInscripcion(taller.id ?: 0)
                    "Inscripción cancelada."
                } else {
                    miCuenta.inscribir(taller.id ?: 0)
                    "¡Listo! Quedaste inscrito en ${taller.nombre}."
                }
            } catch (e: Exception) {
                // Un 409 trae el motivo ("sin cupos", "ya estás inscrito"): se muestra tal cual.
                ApiErrors.mensajeDelServidor(e) ?: ApiErrors.describir(e)
            }
            _ui.update { it.copy(trabajando = null, aviso = aviso) }
            cargar()
        }
    }

    fun avisoMostrado() = _ui.update { it.copy(aviso = null) }
}
