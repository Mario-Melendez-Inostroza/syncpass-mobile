package com.android.syncpass.ui.eventos

import com.android.syncpass.data.local.EventoConProyecto
import com.android.syncpass.sync.ResumenPendientes

data class EventosUiState(
    val eventos: List<EventoConProyecto> = emptyList(),
    val resumen: ResumenPendientes = ResumenPendientes(0, 0, 0, null),
    val sincronizando: Boolean = false,
)
