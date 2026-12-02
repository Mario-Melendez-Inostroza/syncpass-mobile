package com.android.syncpass.data.repository

import com.android.syncpass.data.local.AttendanceLocalDataSource
import com.android.syncpass.data.local.AttendanceEntity
import com.android.syncpass.data.local.SurveyLocalDataSource
import com.android.syncpass.data.local.SurveyEntity
import com.android.syncpass.sync.SyncOutcome
import com.android.syncpass.sync.PendingSummary
import com.android.syncpass.sync.SyncEngine
import com.android.syncpass.sync.SyncState
import com.android.syncpass.sync.SyncScheduler
import kotlinx.coroutines.flow.Flow

/**
 * Todo lo que las pantallas necesitan saber o pedir sobre el envío de datos: cuánto hay pendiente, qué
 * rechazó el servidor, sincronizar a mano, reintentar un registro y pedir el envío en segundo plano.
 */
class SyncRepository(
    private val estado: SyncState,
    private val motor: SyncEngine,
    private val scheduler: SyncScheduler,
    private val asistenciaDao: AttendanceLocalDataSource,
    private val encuestaDao: SurveyLocalDataSource,
) {
    fun observarResumen(sub: String): Flow<PendingSummary> = estado.observar(sub)

    fun observarAsistenciasFallidas(sub: String): Flow<List<AttendanceEntity>> = asistenciaDao.observarFallidas(sub)

    fun observarEncuestasFallidas(sub: String): Flow<List<SurveyEntity>> = encuestaDao.observarFallidas(sub)

    /** Sincronización manual ("Sincronizar ahora"). Nunca hay dos a la vez. */
    suspend fun sincronizar(): SyncOutcome = motor.sincronizar()

    /** Pide el envío en cuanto haya conexión (WorkManager). Se llama después de cada registro. */
    fun solicitarEnvio() = scheduler.solicitarAhora()

    /** Devuelve un registro rechazado a PENDIENTE y pide el envío (p. ej. tras corregir el catálogo). */
    suspend fun reintentar(uuid: String, esEncuesta: Boolean) {
        if (esEncuesta) encuestaDao.reintentar(uuid) else asistenciaDao.reintentar(uuid)
        scheduler.solicitarAhora()
    }
}
