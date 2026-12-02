package com.android.syncpass.data.repository

import com.android.syncpass.data.local.AsistenciaLocalDataSource
import com.android.syncpass.data.local.AsistenciaEntity
import com.android.syncpass.data.local.EncuestaLocalDataSource
import com.android.syncpass.data.local.EncuestaEntity
import com.android.syncpass.sync.ResultadoSync
import com.android.syncpass.sync.ResumenPendientes
import com.android.syncpass.sync.SyncEngine
import com.android.syncpass.sync.SyncEstado
import com.android.syncpass.sync.SyncScheduler
import kotlinx.coroutines.flow.Flow

/**
 * Todo lo que las pantallas necesitan saber o pedir sobre el envío de datos: cuánto hay pendiente, qué
 * rechazó el servidor, sincronizar a mano, reintentar un registro y pedir el envío en segundo plano.
 */
class SincronizacionRepository(
    private val estado: SyncEstado,
    private val motor: SyncEngine,
    private val scheduler: SyncScheduler,
    private val asistenciaDao: AsistenciaLocalDataSource,
    private val encuestaDao: EncuestaLocalDataSource,
) {
    fun observarResumen(sub: String): Flow<ResumenPendientes> = estado.observar(sub)

    fun observarAsistenciasFallidas(sub: String): Flow<List<AsistenciaEntity>> = asistenciaDao.observarFallidas(sub)

    fun observarEncuestasFallidas(sub: String): Flow<List<EncuestaEntity>> = encuestaDao.observarFallidas(sub)

    /** Sincronización manual ("Sincronizar ahora"). Nunca hay dos a la vez. */
    suspend fun sincronizar(): ResultadoSync = motor.sincronizar()

    /** Pide el envío en cuanto haya conexión (WorkManager). Se llama después de cada registro. */
    fun solicitarEnvio() = scheduler.solicitarAhora()

    /** Devuelve un registro rechazado a PENDIENTE y pide el envío (p. ej. tras corregir el catálogo). */
    suspend fun reintentar(uuid: String, esEncuesta: Boolean) {
        if (esEncuesta) encuestaDao.reintentar(uuid) else asistenciaDao.reintentar(uuid)
        scheduler.solicitarAhora()
    }
}
