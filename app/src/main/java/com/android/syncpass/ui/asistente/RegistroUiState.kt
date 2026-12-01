package com.android.syncpass.ui.asistente

data class RegistroUiState(
    val email: String = "",
    val password: String = "",
    val tipo: String = "VECINO",
    val cargando: Boolean = false,
    val error: String? = null,
)
