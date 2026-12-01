package com.android.syncpass.data.repository

import com.android.syncpass.core.network.ApiResponse
import com.android.syncpass.core.network.ResumenEventoDto
import com.android.syncpass.core.network.SyncPassApi

/** Quórum y satisfacción de un evento. Viene del servidor y solo lo ve el grupo COORDINADOR. */
class ResumenRepository(private val api: SyncPassApi) {

    suspend fun resumenDelEvento(eventoId: Long): ApiResponse<ResumenEventoDto> = api.resumenEvento(eventoId)
}
