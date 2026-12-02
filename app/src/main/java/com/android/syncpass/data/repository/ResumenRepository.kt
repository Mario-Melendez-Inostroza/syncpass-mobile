package com.android.syncpass.data.repository

import com.android.syncpass.core.network.ApiResponse
import com.android.syncpass.core.network.ResumenEventoDto
import com.android.syncpass.data.remote.SyncRemoteDataSource

/** Quórum y satisfacción de un evento. Viene del servidor y solo lo ve el grupo COORDINADOR. */
class ResumenRepository(private val api: SyncRemoteDataSource) {

    suspend fun resumenDelEvento(eventoId: Long): ApiResponse<ResumenEventoDto> = api.resumenEvento(eventoId)
}
