package com.android.syncpass.ui.attendee

import com.android.syncpass.core.network.WorkshopDto

data class WorkshopsUiState(
    val cargando: Boolean = true,
    val talleres: List<WorkshopDto> = emptyList(),
    val error: String? = null,
    val trabajando: Long? = null,
    val aviso: String? = null,
)
