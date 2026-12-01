package com.android.syncpass.ui.sync

import com.android.syncpass.sync.ResumenPendientes

data class FallidoItem(val uuid: String, val titulo: String, val motivo: String, val esEncuesta: Boolean, val marcadoEnMillis: Long)

data class SincronizacionUiState(
    val resumen: ResumenPendientes = ResumenPendientes(0, 0, 0, null),
    val fallidos: List<FallidoItem> = emptyList(),
    val sincronizando: Boolean = false,
)
