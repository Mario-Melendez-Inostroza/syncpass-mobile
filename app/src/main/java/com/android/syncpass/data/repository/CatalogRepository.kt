package com.android.syncpass.data.repository

import com.android.syncpass.data.local.AttendanceWithAttendee
import com.android.syncpass.data.local.AttendanceLocalDataSource
import com.android.syncpass.data.local.AttendanceEntity
import com.android.syncpass.data.local.AttendeeEntity
import com.android.syncpass.data.local.CatalogLocalDataSource
import com.android.syncpass.data.local.EventWithProject
import com.android.syncpass.data.local.EventEntity
import kotlinx.coroutines.flow.Flow

/**
 * Lectura del catálogo descargado (proyectos, eventos y asistentes) y de las asistencias ya registradas.
 * Todo sale de Room, así que funciona sin conexión; los ViewModels no conocen los DAO.
 */
class CatalogRepository(
    private val catalogoDao: CatalogLocalDataSource,
    private val asistenciaDao: AttendanceLocalDataSource,
) {
    fun observarEventos(): Flow<List<EventWithProject>> = catalogoDao.observarEventos()

    fun observarEvento(id: Long): Flow<EventEntity?> = catalogoDao.observarEvento(id)

    fun observarAsistentes(): Flow<List<AttendeeEntity>> = catalogoDao.observarAsistentes()

    /** Las asistencias de un evento, cada una con los datos de su asistente. */
    fun observarAsistenciasDelEvento(eventoId: Long): Flow<List<AttendanceWithAttendee>> =
        asistenciaDao.observarPorEvento(eventoId)

    suspend fun asistencia(uuid: String): AttendanceEntity? = asistenciaDao.porUuid(uuid)

    suspend fun asistente(id: Long): AttendeeEntity? = catalogoDao.asistente(id)
}
