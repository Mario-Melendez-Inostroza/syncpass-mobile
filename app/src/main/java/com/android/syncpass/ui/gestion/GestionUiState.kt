package com.android.syncpass.ui.gestion

/** Estado de un mantenedor: la lista, si hay una operación en curso y el último aviso o error. */
data class GestionUiState<T>(
    val cargando: Boolean = true,
    val items: List<T> = emptyList(),
    val trabajando: Boolean = false,
    val error: String? = null,
    val aviso: String? = null,
)
