package com.android.syncpass.ui.sync

import com.android.syncpass.sync.PendingSummary

data class FailedItem(val uuid: String, val titulo: String, val motivo: String, val esEncuesta: Boolean, val marcadoEnMillis: Long)

data class SyncUiState(
    val resumen: PendingSummary = PendingSummary(0, 0, 0, null),
    val fallidos: List<FailedItem> = emptyList(),
    val sincronizando: Boolean = false,
)
