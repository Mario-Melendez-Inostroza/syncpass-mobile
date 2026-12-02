package com.android.syncpass.data.repository

import com.android.syncpass.core.network.MiPerfilDto
import com.android.syncpass.core.network.TallerDto
import com.android.syncpass.data.remote.MiCuentaRemoteDataSource

/**
 * La cuenta del asistente en el servidor: su perfil, los talleres y sus inscripciones. Necesita conexión.
 * Los fallos de red o del servidor se propagan como excepción; el ViewModel los traduce con ApiErrors.
 */
class MiCuentaRepository(private val api: MiCuentaRemoteDataSource) {

    suspend fun perfil(): MiPerfilDto? = api.perfil().data

    suspend fun talleres(): List<TallerDto> = api.talleres().data.orEmpty()

    suspend fun inscribir(tallerId: Long) {
        api.inscribir(tallerId)
    }

    suspend fun cancelarInscripcion(tallerId: Long) {
        api.cancelar(tallerId)
    }
}
