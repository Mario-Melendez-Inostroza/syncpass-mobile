package com.android.syncpass.data.repository

import com.android.syncpass.data.local.AsistenciaConAsistente
import com.android.syncpass.data.local.AsistenciaLocalDataSource
import com.android.syncpass.data.local.AsistenciaEntity
import com.android.syncpass.data.local.AsistenteEntity
import com.android.syncpass.data.local.CatalogoLocalDataSource
import com.android.syncpass.data.local.EventoConProyecto
import com.android.syncpass.data.local.EventoEntity
import kotlinx.coroutines.flow.Flow

/**
 * Lectura del catálogo descargado (proyectos, eventos y asistentes) y de las asistencias ya registradas.
 * Todo sale de Room, así que funciona sin conexión; los ViewModels no conocen los DAO.
 */
class CatalogoRepository(
    private val catalogoDao: CatalogoLocalDataSource,
    private val asistenciaDao: AsistenciaLocalDataSource,
) {
    fun observarEventos(): Flow<List<EventoConProyecto>> = catalogoDao.observarEventos()

    fun observarEvento(id: Long): Flow<EventoEntity?> = catalogoDao.observarEvento(id)

    fun observarAsistentes(): Flow<List<AsistenteEntity>> = catalogoDao.observarAsistentes()

    /** Las asistencias de un evento, cada una con los datos de su asistente. */
    fun observarAsistenciasDelEvento(eventoId: Long): Flow<List<AsistenciaConAsistente>> =
        asistenciaDao.observarPorEvento(eventoId)

    suspend fun asistencia(uuid: String): AsistenciaEntity? = asistenciaDao.porUuid(uuid)

    suspend fun asistente(id: Long): AsistenteEntity? = catalogoDao.asistente(id)
}
