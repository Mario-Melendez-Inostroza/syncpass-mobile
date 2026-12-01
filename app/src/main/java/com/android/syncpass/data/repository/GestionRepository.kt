package com.android.syncpass.data.repository

import com.android.syncpass.core.network.ApiResponse
import com.android.syncpass.core.network.AsistenteAltaRequest
import com.android.syncpass.core.network.AsistenteEdicionRequest
import com.android.syncpass.core.network.AsistenteFilaDto
import com.android.syncpass.core.network.CatalogoDto
import com.android.syncpass.core.network.EventoRequest
import com.android.syncpass.core.network.ProyectoRequest
import com.android.syncpass.data.remote.GestionRemoteDataSource
import com.android.syncpass.data.remote.SyncRemoteDataSource

/**
 * Mantenedores del coordinador: proyectos, eventos y asistentes. Necesitan conexión. La lista de proyectos y
 * eventos viene del catálogo del servidor (no de Room) para ver lo vigente.
 */
class GestionRepository(
    private val sync: SyncRemoteDataSource,
    private val api: GestionRemoteDataSource,
) {
    /** El catálogo completo del servidor, o null si respondió sin datos. */
    suspend fun catalogo(): CatalogoDto? = sync.catalogo(null).data

    suspend fun asistentes(): List<AsistenteFilaDto> = api.asistentes().data.orEmpty()

    suspend fun crearProyecto(req: ProyectoRequest): ApiResponse<*> = api.crearProyecto(req)

    suspend fun editarProyecto(id: Long, req: ProyectoRequest): ApiResponse<*> = api.editarProyecto(id, req)

    suspend fun eliminarProyecto(id: Long): ApiResponse<*> = api.eliminarProyecto(id)

    suspend fun crearEvento(req: EventoRequest): ApiResponse<*> = api.crearEvento(req)

    suspend fun editarEvento(id: Long, req: EventoRequest): ApiResponse<*> = api.editarEvento(id, req)

    suspend fun eliminarEvento(id: Long): ApiResponse<*> = api.eliminarEvento(id)

    suspend fun crearAsistentes(tipo: String, estado: String, cantidad: Int): ApiResponse<*> =
        api.crearAsistentes(AsistenteAltaRequest(tipo, estado, cantidad))

    suspend fun editarAsistente(id: Long, tipo: String, estado: String): ApiResponse<*> =
        api.editarAsistente(id, AsistenteEdicionRequest(tipo, estado))

    suspend fun eliminarAsistente(id: Long): ApiResponse<*> = api.eliminarAsistente(id)
}
