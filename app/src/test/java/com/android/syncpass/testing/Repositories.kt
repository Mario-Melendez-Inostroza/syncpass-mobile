package com.android.syncpass.testing

import com.android.syncpass.data.local.SurveyLocalDataSource
import com.android.syncpass.data.local.AttendanceLocalDataSource
import com.android.syncpass.data.local.CatalogLocalDataSource
import com.android.syncpass.core.network.SyncPassApi
import com.android.syncpass.data.local.AttendanceDao
import com.android.syncpass.data.local.CatalogDao
import com.android.syncpass.data.local.SurveyDao
import com.android.syncpass.data.repository.CatalogRepository
import com.android.syncpass.data.repository.SyncRepository
import com.android.syncpass.sync.SyncEngine
import com.android.syncpass.sync.SyncState
import com.android.syncpass.sync.SyncScheduler

/** Planificador que solo cuenta cuántas veces se pidió enviar, sin tocar WorkManager. */
class FakeScheduler : SyncScheduler {
    var pedidos = 0

    override fun solicitarAhora() {
        pedidos++
    }

    override fun programarPeriodica() = Unit
}

/** El repositorio de catálogo sobre los DAO falsos. */
fun catalogoRepositoryDePrueba(catalogo: CatalogDao, asistencias: AttendanceDao) =
    CatalogRepository(CatalogLocalDataSource(catalogo), AttendanceLocalDataSource(asistencias))

/** El repositorio de sincronización armado con fakes: sin red, sin Room y sin WorkManager. */
fun sincronizacionDePrueba(
    catalogo: CatalogDao,
    asistencias: AttendanceDao,
    planificador: SyncScheduler,
    encuestas: SurveyDao = FakeSurveyDao(),
    api: SyncPassApi = FakeSyncApi(),
    sub: String = "sub-monitor",
): SyncRepository {
    val prefs = FakeSyncPrefs()
    return SyncRepository(
        estado = SyncState(asistencias, encuestas, prefs),
        motor = SyncEngine(api, catalogo, asistencias, encuestas, prefs, { sub }, FixedClock()),
        scheduler = planificador,
        asistenciaDao = AttendanceLocalDataSource(asistencias),
        encuestaDao = SurveyLocalDataSource(encuestas),
    )
}
