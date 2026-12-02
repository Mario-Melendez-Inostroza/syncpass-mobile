package com.android.syncpass.testing

import com.android.syncpass.data.local.EncuestaLocalDataSource
import com.android.syncpass.data.local.AsistenciaLocalDataSource
import com.android.syncpass.data.local.CatalogoLocalDataSource
import com.android.syncpass.core.network.SyncPassApi
import com.android.syncpass.data.local.AsistenciaDao
import com.android.syncpass.data.local.CatalogoDao
import com.android.syncpass.data.local.EncuestaDao
import com.android.syncpass.data.repository.CatalogoRepository
import com.android.syncpass.data.repository.SincronizacionRepository
import com.android.syncpass.sync.SyncEngine
import com.android.syncpass.sync.SyncEstado
import com.android.syncpass.sync.SyncScheduler

/** Planificador que solo cuenta cuántas veces se pidió enviar, sin tocar WorkManager. */
class PlanificadorFalso : SyncScheduler {
    var pedidos = 0

    override fun solicitarAhora() {
        pedidos++
    }

    override fun programarPeriodica() = Unit
}

/** El repositorio de catálogo sobre los DAO falsos. */
fun catalogoRepositoryDePrueba(catalogo: CatalogoDao, asistencias: AsistenciaDao) =
    CatalogoRepository(CatalogoLocalDataSource(catalogo), AsistenciaLocalDataSource(asistencias))

/** El repositorio de sincronización armado con fakes: sin red, sin Room y sin WorkManager. */
fun sincronizacionDePrueba(
    catalogo: CatalogoDao,
    asistencias: AsistenciaDao,
    planificador: SyncScheduler,
    encuestas: EncuestaDao = FakeEncuestaDao(),
    api: SyncPassApi = FakeSyncApi(),
    sub: String = "sub-monitor",
): SincronizacionRepository {
    val prefs = FakeSyncPrefs()
    return SincronizacionRepository(
        estado = SyncEstado(asistencias, encuestas, prefs),
        motor = SyncEngine(api, catalogo, asistencias, encuestas, prefs, { sub }, RelojFijo()),
        scheduler = planificador,
        asistenciaDao = AsistenciaLocalDataSource(asistencias),
        encuestaDao = EncuestaLocalDataSource(encuestas),
    )
}
