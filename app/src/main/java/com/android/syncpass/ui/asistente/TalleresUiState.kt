package com.android.syncpass.ui.asistente

import com.android.syncpass.core.network.TallerDto

data class TalleresUiState(
    val cargando: Boolean = true,
    val talleres: List<TallerDto> = emptyList(),
    val error: String? = null,
    val trabajando: Long? = null,
    val aviso: String? = null,
)
