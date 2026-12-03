package com.android.syncpass.ui.attendee

data class SignUpUiState(
    val email: String = "",
    val password: String = "",
    val tipo: String = "VECINO",
    val cargando: Boolean = false,
    val error: String? = null,
)
