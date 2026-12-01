package com.android.syncpass.ui.eventos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.data.repository.CatalogoRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class DetalleEventoViewModel(eventoId: Long, catalogo: CatalogoRepository) : ViewModel() {
    val ui: StateFlow<DetalleEventoUiState> = combine(
        catalogo.observarEvento(eventoId),
        catalogo.observarAsistenciasDelEvento(eventoId),
    ) { evento, asistencias -> DetalleEventoUiState(cargado = true, evento = evento, asistencias = asistencias) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetalleEventoUiState())
}
