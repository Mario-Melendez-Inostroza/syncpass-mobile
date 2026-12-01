package com.android.syncpass.ui.eventos

import com.android.syncpass.data.local.AsistenciaConAsistente
import com.android.syncpass.data.local.EventoEntity

data class DetalleEventoUiState(
    val cargado: Boolean = false,
    val evento: EventoEntity? = null,
    val asistencias: List<AsistenciaConAsistente> = emptyList(),
)
