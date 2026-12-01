package com.android.syncpass.ui.coordinador

import com.android.syncpass.core.network.ResumenEventoDto

data class ResumenUiState(
    val cargando: Boolean = true,
    val resumen: ResumenEventoDto? = null,
    val error: String? = null,
)
