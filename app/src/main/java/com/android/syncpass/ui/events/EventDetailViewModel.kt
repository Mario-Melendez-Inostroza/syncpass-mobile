package com.android.syncpass.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.data.repository.CatalogRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class EventDetailViewModel(eventoId: Long, catalogo: CatalogRepository) : ViewModel() {
    val ui: StateFlow<EventDetailUiState> = combine(
        catalogo.observarEvento(eventoId),
        catalogo.observarAsistenciasDelEvento(eventoId),
    ) { evento, asistencias -> EventDetailUiState(cargado = true, evento = evento, asistencias = asistencias) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EventDetailUiState())
}
