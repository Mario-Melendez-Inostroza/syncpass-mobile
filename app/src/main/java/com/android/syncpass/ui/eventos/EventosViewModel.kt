package com.android.syncpass.ui.eventos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.data.repository.CatalogoRepository
import com.android.syncpass.data.repository.SincronizacionRepository
import com.android.syncpass.ui.AccionSincronizar
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class EventosViewModel(
    catalogo: CatalogoRepository,
    sincronizacion: SincronizacionRepository,
    sub: String,
) : ViewModel() {

    private val _mensajes = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val mensajes = _mensajes.asSharedFlow()

    private val accion = AccionSincronizar(sincronizacion, viewModelScope) { _mensajes.tryEmit(it) }

    val ui: StateFlow<EventosUiState> = combine(
        catalogo.observarEventos(),
        sincronizacion.observarResumen(sub),
        accion.sincronizando,
    ) { eventos, resumen, sincronizando -> EventosUiState(eventos, resumen, sincronizando) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EventosUiState())

    fun sincronizarAhora() = accion.ejecutar()
}
