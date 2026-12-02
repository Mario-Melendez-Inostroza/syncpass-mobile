package com.android.syncpass.ui.coordinator

import com.android.syncpass.core.network.EventSummaryDto

data class SummaryUiState(
    val cargando: Boolean = true,
    val resumen: EventSummaryDto? = null,
    val error: String? = null,
)
