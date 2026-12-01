package com.android.syncpass.ui.coordinador

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.data.local.AsistenteEntity
import com.android.syncpass.data.repository.CatalogoRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class CredencialesViewModel(catalogo: CatalogoRepository) : ViewModel() {
    // Sin los provisionales (id negativo): todavía no existen en el servidor y CodigoQr no admite ids no positivos.
    val asistentes: StateFlow<List<AsistenteEntity>> = catalogo.observarAsistentes()
        .map { lista -> lista.filter { it.id > 0 } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
