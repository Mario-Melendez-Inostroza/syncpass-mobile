package com.android.syncpass.ui.events

import com.android.syncpass.data.local.EventWithProject
import com.android.syncpass.sync.PendingSummary

data class EventsUiState(
    val eventos: List<EventWithProject> = emptyList(),
    val resumen: PendingSummary = PendingSummary(0, 0, 0, null),
    val sincronizando: Boolean = false,
)
