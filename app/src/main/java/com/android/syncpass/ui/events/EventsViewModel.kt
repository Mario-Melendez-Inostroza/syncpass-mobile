package com.android.syncpass.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.data.repository.CatalogRepository
import com.android.syncpass.data.repository.SyncRepository
import com.android.syncpass.ui.SyncAction
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class EventsViewModel(
    catalogo: CatalogRepository,
    sincronizacion: SyncRepository,
    sub: String,
) : ViewModel() {

    private val _mensajes = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val mensajes = _mensajes.asSharedFlow()

    private val accion = SyncAction(sincronizacion, viewModelScope) { _mensajes.tryEmit(it) }

    val ui: StateFlow<EventsUiState> = combine(
        catalogo.observarEventos(),
        sincronizacion.observarResumen(sub),
        accion.sincronizando,
    ) { eventos, resumen, sincronizando -> EventsUiState(eventos, resumen, sincronizando) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EventsUiState())

    fun sincronizarAhora() = accion.ejecutar()
}
