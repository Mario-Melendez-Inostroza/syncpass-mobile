package com.android.syncpass.data.repository

import com.android.syncpass.core.network.ApiResponse
import com.android.syncpass.core.network.AttendeeCreateRequest
import com.android.syncpass.core.network.AttendeeUpdateRequest
import com.android.syncpass.core.network.AttendeeRowDto
import com.android.syncpass.core.network.CatalogDto
import com.android.syncpass.core.network.EventRequest
import com.android.syncpass.core.network.ProjectRequest
import com.android.syncpass.data.remote.ManagementRemoteDataSource
import com.android.syncpass.data.remote.SyncRemoteDataSource

/**
 * Mantenedores del coordinador: proyectos, eventos y asistentes. Necesitan conexión. La lista de proyectos y
 * eventos viene del catálogo del servidor (no de Room) para ver lo vigente.
 */
class ManagementRepository(
    private val sync: SyncRemoteDataSource,
    private val api: ManagementRemoteDataSource,
) {
    /** El catálogo completo del servidor, o null si respondió sin datos. */
    suspend fun catalogo(): CatalogDto? = sync.catalogo(null).data

    suspend fun asistentes(): List<AttendeeRowDto> = api.asistentes().data.orEmpty()

    suspend fun crearProyecto(req: ProjectRequest): ApiResponse<*> = api.crearProyecto(req)

    suspend fun editarProyecto(id: Long, req: ProjectRequest): ApiResponse<*> = api.editarProyecto(id, req)

    suspend fun eliminarProyecto(id: Long): ApiResponse<*> = api.eliminarProyecto(id)

    suspend fun crearEvento(req: EventRequest): ApiResponse<*> = api.crearEvento(req)

    suspend fun editarEvento(id: Long, req: EventRequest): ApiResponse<*> = api.editarEvento(id, req)

    suspend fun eliminarEvento(id: Long): ApiResponse<*> = api.eliminarEvento(id)

    suspend fun crearAsistentes(tipo: String, estado: String, cantidad: Int): ApiResponse<*> =
        api.crearAsistentes(AttendeeCreateRequest(tipo, estado, cantidad))

    suspend fun editarAsistente(id: Long, tipo: String, estado: String): ApiResponse<*> =
        api.editarAsistente(id, AttendeeUpdateRequest(tipo, estado))

    suspend fun eliminarAsistente(id: Long): ApiResponse<*> = api.eliminarAsistente(id)
}
