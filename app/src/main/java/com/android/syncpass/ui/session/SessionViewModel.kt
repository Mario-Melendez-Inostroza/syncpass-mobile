package com.android.syncpass.ui.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.core.auth.AuthRepository
import com.android.syncpass.core.auth.UserInfo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface SessionState {
    /** Todavía se está leyendo si hay una sesión guardada. */
    data object Checking : SessionState

    data object NoSession : SessionState

    data class Active(val usuario: UserInfo) : SessionState
}

/**
 * Sigue la sesión guardada. Cuando los tokens desaparecen (cierre de sesión, o el servidor rechazó la
 * renovación) el estado pasa a NoSession y la interfaz vuelve sola al login, sin navegar a mano.
 */
class SessionViewModel(private val auth: AuthRepository) : ViewModel() {

    val estado: StateFlow<SessionState> = auth.sesionActiva
        .map { activa ->
            if (!activa) {
                SessionState.NoSession
            } else {
                auth.usuarioActual()?.let { SessionState.Active(it) } ?: SessionState.NoSession
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SessionState.Checking)
}
