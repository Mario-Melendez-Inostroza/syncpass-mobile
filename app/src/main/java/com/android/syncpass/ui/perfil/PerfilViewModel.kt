package com.android.syncpass.ui.perfil

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.core.auth.AuthRepository
import com.android.syncpass.data.repository.SincronizacionRepository
import com.android.syncpass.sync.ResumenPendientes
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PerfilViewModel(
    sub: String,
    sincronizacion: SincronizacionRepository,
    private val auth: AuthRepository,
) : ViewModel() {

    val resumen: StateFlow<ResumenPendientes> = sincronizacion.observarResumen(sub)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ResumenPendientes(0, 0, 0, null))

    /** Cierra la sesión. Los registros pendientes NO se borran: esperan a que este usuario vuelva a entrar. */
    fun cerrarSesion() {
        viewModelScope.launch { auth.cerrarSesion() }
    }
}
