package com.android.syncpass.ui.coordinator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.data.local.AttendeeEntity
import com.android.syncpass.data.repository.CatalogRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class CredentialsViewModel(catalogo: CatalogRepository) : ViewModel() {
    // Sin los provisionales (id negativo): todavía no existen en el servidor y QrPayload no admite ids no positivos.
    val asistentes: StateFlow<List<AttendeeEntity>> = catalogo.observarAsistentes()
        .map { lista -> lista.filter { it.id > 0 } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
