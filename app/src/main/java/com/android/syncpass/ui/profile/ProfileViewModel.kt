package com.android.syncpass.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.core.auth.AuthRepository
import com.android.syncpass.data.repository.SyncRepository
import com.android.syncpass.sync.PendingSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(
    sub: String,
    sincronizacion: SyncRepository,
    private val auth: AuthRepository,
) : ViewModel() {

    val resumen: StateFlow<PendingSummary> = sincronizacion.observarResumen(sub)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PendingSummary(0, 0, 0, null))

    /** Cierra la sesión. Los registros pendientes NO se borran: esperan a que este usuario vuelva a entrar. */
    fun cerrarSesion() {
        viewModelScope.launch { auth.cerrarSesion() }
    }
}
