package com.android.syncpass.sync

import com.android.syncpass.data.local.AttendanceDao
import com.android.syncpass.data.local.SurveyDao
import com.android.syncpass.data.local.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Cuánto hay por enviar, para mostrarlo en varias pantallas (caso §3.3: "pendientes de sincronización"). */
data class PendingSummary(
    val pendientes: Int,
    val fallidos: Int,
    val sincronizados: Int,
    val ultimaSincronizacion: Long?,
) {
    val hayPendientes: Boolean get() = pendientes > 0
}

/** Cuenta asistencias y encuestas por estado, solo del usuario con sesión. */
class SyncState(
    private val asistenciaDao: AttendanceDao,
    private val encuestaDao: SurveyDao,
    private val prefs: SyncPrefs,
) {
    fun observar(sub: String): Flow<PendingSummary> = combine(
        asistenciaDao.contar(SyncStatus.PENDIENTE, sub),
        encuestaDao.contar(SyncStatus.PENDIENTE, sub),
        asistenciaDao.contar(SyncStatus.FALLIDO, sub),
        encuestaDao.contar(SyncStatus.FALLIDO, sub),
        asistenciaDao.contar(SyncStatus.SINCRONIZADO, sub),
    ) { pa, pe, fa, fe, sa -> listOf(pa + pe, fa + fe, sa) }
        .combine(encuestaDao.contar(SyncStatus.SINCRONIZADO, sub)) { cuentas, se -> cuentas + se }
        .combine(prefs.ultimaSincronizacion()) { cuentas, ultima ->
            PendingSummary(
                pendientes = cuentas[0],
                fallidos = cuentas[1],
                sincronizados = cuentas[2] + cuentas[3],
                ultimaSincronizacion = ultima,
            )
        }
}
