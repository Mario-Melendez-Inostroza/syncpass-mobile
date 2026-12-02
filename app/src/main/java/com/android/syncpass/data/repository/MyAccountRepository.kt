package com.android.syncpass.data.repository

import com.android.syncpass.core.network.MyProfileDto
import com.android.syncpass.core.network.WorkshopDto
import com.android.syncpass.data.remote.MyAccountRemoteDataSource

/**
 * La cuenta del asistente en el servidor: su perfil, los talleres y sus inscripciones. Necesita conexión.
 * Los fallos de red o del servidor se propagan como excepción; el ViewModel los traduce con ApiErrors.
 */
class MyAccountRepository(private val api: MyAccountRemoteDataSource) {

    suspend fun perfil(): MyProfileDto? = api.perfil().data

    suspend fun talleres(): List<WorkshopDto> = api.talleres().data.orEmpty()

    suspend fun inscribir(tallerId: Long) {
        api.inscribir(tallerId)
    }

    suspend fun cancelarInscripcion(tallerId: Long) {
        api.cancelar(tallerId)
    }
}
