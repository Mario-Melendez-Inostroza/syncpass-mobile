package com.android.syncpass.ui.survey

import com.android.syncpass.data.repository.CheckInRepository

data class SurveyUiState(
    val cargado: Boolean = false,
    val asistenteCodigo: String? = null,
    val existe: Boolean = true,
    val satisfaccion: Int = 0,
    val utilidad: Int = 0,
    val comentarios: String = "",
    val guardando: Boolean = false,
    val error: String? = null,
    /** true si esa asistencia ya tiene encuesta registrada. */
    val yaRespondida: Boolean = false,
) {
    val completa: Boolean get() = satisfaccion in CheckInRepository.ESCALA && utilidad in CheckInRepository.ESCALA
}
