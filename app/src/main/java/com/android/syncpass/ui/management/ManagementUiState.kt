package com.android.syncpass.ui.management

/** Estado de un mantenedor: la lista, si hay una operación en curso y el último aviso o error. */
data class ManagementUiState<T>(
    val cargando: Boolean = true,
    val items: List<T> = emptyList(),
    val trabajando: Boolean = false,
    val error: String? = null,
    val aviso: String? = null,
)
