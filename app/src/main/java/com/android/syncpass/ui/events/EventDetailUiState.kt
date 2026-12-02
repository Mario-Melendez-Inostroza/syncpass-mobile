package com.android.syncpass.ui.events

import com.android.syncpass.data.local.AttendanceWithAttendee
import com.android.syncpass.data.local.EventEntity

data class EventDetailUiState(
    val cargado: Boolean = false,
    val evento: EventEntity? = null,
    val asistencias: List<AttendanceWithAttendee> = emptyList(),
)
