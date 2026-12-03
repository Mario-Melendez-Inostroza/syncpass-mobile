package com.android.syncpass.ui.management

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.core.network.ApiErrors
import com.android.syncpass.core.network.ApiResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** El servidor explica sus 400 y 409 ("no se elimina un proyecto con eventos"): se muestra tal cual. */
internal fun motivoDeError(e: Throwable): String {
    if (ApiErrors.esHttp(e, 403)) return "Esta acción es solo del grupo COORDINADOR."
    return ApiErrors.mensajeDelServidor(e) ?: ApiErrors.describir(e)
}

/**
 * Base de los tres mantenedores (MVVM): carga la lista, y ejecuta crear, editar y eliminar recargando después.
 * Necesitan conexión, a diferencia del registro de asistencia: son tareas de oficina del coordinador.
 */
abstract class CrudViewModel<T> : ViewModel() {

    protected val _ui = MutableStateFlow(ManagementUiState<T>())
    val ui: StateFlow<ManagementUiState<T>> = _ui.asStateFlow()

    protected abstract suspend fun traer(): List<T>

    fun cargar() {
        _ui.update { it.copy(cargando = true, error = null) }
        viewModelScope.launch {
            try {
                val lista = traer()
                _ui.update { it.copy(cargando = false, items = lista) }
            } catch (e: Exception) {
                _ui.update { it.copy(cargando = false, error = motivoDeError(e)) }
            }
        }
    }

    /** Ejecuta una escritura; si sale bien recarga y llama a [alOk] (para cerrar el formulario). */
    protected fun escribir(exito: String, alOk: () -> Unit, operacion: suspend () -> ApiResponse<*>) {
        if (_ui.value.trabajando) return
        _ui.update { it.copy(trabajando = true, aviso = null, error = null) }
        viewModelScope.launch {
            try {
                val respuesta = operacion()
                if (!respuesta.success) {
                    _ui.update { it.copy(trabajando = false, aviso = respuesta.message ?: "No se pudo completar la acción.") }
                    return@launch
                }
                val lista = traer()
                _ui.update { it.copy(trabajando = false, items = lista, aviso = exito) }
                alOk()
            } catch (e: Exception) {
                _ui.update { it.copy(trabajando = false, aviso = motivoDeError(e)) }
            }
        }
    }

    fun avisoMostrado() = _ui.update { it.copy(aviso = null) }
}
