package com.android.syncpass.testing

import android.database.sqlite.SQLiteConstraintException
import com.android.syncpass.core.UuidGenerator
import com.android.syncpass.core.TimeSource
import com.android.syncpass.core.network.ApiResponse
import com.android.syncpass.core.network.CatalogDto
import com.android.syncpass.core.network.AttendeeBatchDto
import com.android.syncpass.core.network.SyncBatchDto
import com.android.syncpass.core.network.AttendeeResultDto
import com.android.syncpass.core.network.EventSummaryDto
import com.android.syncpass.core.network.SyncAttendancesRequest
import com.android.syncpass.core.network.SyncAttendeesRequest
import com.android.syncpass.core.network.SyncSurveysRequest
import com.android.syncpass.core.network.SyncPassApi
import com.android.syncpass.data.Transaction
import com.android.syncpass.data.local.AttendanceWithAttendee
import com.android.syncpass.data.local.AttendanceDao
import com.android.syncpass.data.local.AttendanceEntity
import com.android.syncpass.data.local.AttendeeEntity
import com.android.syncpass.data.local.CatalogDao
import com.android.syncpass.data.local.SurveyDao
import com.android.syncpass.data.local.SurveyEntity
import com.android.syncpass.data.local.SyncStatus
import com.android.syncpass.data.local.EventWithProject
import com.android.syncpass.data.local.EventEntity
import com.android.syncpass.data.local.ProjectEntity
import com.android.syncpass.sync.SyncPrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Doble en memoria del DAO de Room: lo bastante fiel (incluidas las restricciones únicas) para probar la lógica. */
class FakeCatalogDao : CatalogDao {
    val proyectos = linkedMapOf<Long, ProjectEntity>()
    val eventos = linkedMapOf<Long, EventEntity>()
    val asistentes = linkedMapOf<Long, AttendeeEntity>()

    override suspend fun upsertProyectos(proyectos: List<ProjectEntity>) = proyectos.forEach { this.proyectos[it.id] = it }
    override suspend fun upsertEventos(eventos: List<EventEntity>) = eventos.forEach { this.eventos[it.id] = it }
    override suspend fun upsertAsistentes(asistentes: List<AttendeeEntity>) = asistentes.forEach { nuevo ->
        // Igual que Room: un upsert por id que repite el código o el uuid de OTRA fila viola el índice único.
        validarUnicos(nuevo)
        this.asistentes[nuevo.id] = nuevo
    }

    private fun validarUnicos(nuevo: AttendeeEntity) {
        val choca = asistentes.values.any {
            it.id != nuevo.id && (it.codigo == nuevo.codigo || (nuevo.uuid != null && it.uuid == nuevo.uuid))
        }
        if (choca) throw SQLiteConstraintException("UNIQUE constraint failed: asistentes")
    }

    override suspend fun insertarAsistente(asistente: AttendeeEntity) {
        if (asistentes.containsKey(asistente.id)) throw SQLiteConstraintException("UNIQUE constraint failed: asistentes.id")
        validarUnicos(asistente)
        asistentes[asistente.id] = asistente
    }

    override suspend fun siguienteIdProvisional(): Long = (asistentes.keys.filter { it < 0 }.minOrNull() ?: 0L) - 1

    override suspend fun asistentesPendientes() =
        asistentes.values.filter { it.id < 0 && it.estadoSync == SyncStatus.PENDIENTE }.sortedByDescending { it.id }

    override suspend fun marcarAsistenteFallido(id: Long, motivo: String) {
        asistentes[id]?.let { asistentes[id] = it.copy(estadoSync = SyncStatus.FALLIDO, motivoFallo = motivo) }
    }

    override suspend fun eliminarAsistente(id: Long) {
        asistentes.remove(id)
    }

    override fun observarEventos(): Flow<List<EventWithProject>> =
        flowOf(eventos.values.map { EventWithProject(it, proyectos[it.proyectoId]?.titulo) })

    override fun observarEvento(id: Long): Flow<EventEntity?> = flowOf(eventos[id])
    override suspend fun evento(id: Long): EventEntity? = eventos[id]
    override fun observarAsistentes(): Flow<List<AttendeeEntity>> = flowOf(asistentes.values.toList())
    override suspend fun asistente(id: Long): AttendeeEntity? = asistentes[id]
}

class FakeAttendanceDao : AttendanceDao {
    val filas = linkedMapOf<String, AttendanceEntity>()
    private val cambios = MutableStateFlow(0)

    override suspend fun insertar(asistencia: AttendanceEntity) {
        val duplicada = filas.containsKey(asistencia.uuid) ||
            filas.values.any { it.eventoId == asistencia.eventoId && it.asistenteId == asistencia.asistenteId }
        if (duplicada) throw SQLiteConstraintException("UNIQUE constraint failed")
        filas[asistencia.uuid] = asistencia
        cambios.value++
    }

    override suspend fun buscar(eventoId: Long, asistenteId: Long) =
        filas.values.firstOrNull { it.eventoId == eventoId && it.asistenteId == asistenteId }

    override suspend fun porUuid(uuid: String) = filas[uuid]

    override fun observarPorEvento(eventoId: Long): Flow<List<AttendanceWithAttendee>> = cambios.map {
        filas.values.filter { it.eventoId == eventoId }
            .map { AttendanceWithAttendee(it, "ASI-${it.asistenteId}", tieneEncuesta = false) }
    }

    override suspend fun pendientes(sub: String) =
        filas.values.filter { it.estadoSync == SyncStatus.PENDIENTE && it.usuarioSub == sub && it.asistenteId > 0 }
            .sortedBy { it.marcadoEnMillis }

    override suspend fun reasignarAsistente(provisional: Long, real: Long) {
        filas.values.filter { it.asistenteId == provisional }.forEach { fila ->
            // Igual que Room: no puede haber dos marcaciones del mismo asistente en un evento.
            val choca = filas.values.any { it.uuid != fila.uuid && it.eventoId == fila.eventoId && it.asistenteId == real }
            if (choca) throw SQLiteConstraintException("UNIQUE constraint failed: asistencias")
            filas[fila.uuid] = fila.copy(asistenteId = real)
        }
    }

    private fun actualizar(uuid: String, cambio: (AttendanceEntity) -> AttendanceEntity) {
        filas[uuid]?.let { filas[uuid] = cambio(it) }
    }

    override suspend fun marcarSincronizada(uuid: String, servidorId: Long?, estadoValidacion: String?, distanciaMetros: Int?) =
        actualizar(uuid) {
            it.copy(
                estadoSync = SyncStatus.SINCRONIZADO,
                motivoFallo = null,
                servidorId = servidorId,
                estadoValidacion = estadoValidacion,
                distanciaMetros = distanciaMetros,
            )
        }

    override suspend fun marcarFallida(uuid: String, motivo: String) =
        actualizar(uuid) { it.copy(estadoSync = SyncStatus.FALLIDO, motivoFallo = motivo) }

    override suspend fun reintentar(uuid: String) =
        actualizar(uuid) { if (it.estadoSync == SyncStatus.FALLIDO) it.copy(estadoSync = SyncStatus.PENDIENTE, motivoFallo = null) else it }

    override suspend fun reintentarPorReferencias(): Int {
        val motivos = setOf("EVENTO_NO_ENCONTRADO", "ASISTENTE_NO_ENCONTRADO")
        var cambiadas = 0
        filas.values.toList().forEach {
            if (it.estadoSync == SyncStatus.FALLIDO && it.motivoFallo in motivos) {
                filas[it.uuid] = it.copy(estadoSync = SyncStatus.PENDIENTE, motivoFallo = null)
                cambiadas++
            }
        }
        return cambiadas
    }

    override fun contar(estado: SyncStatus, sub: String): Flow<Int> =
        flowOf(filas.values.count { it.estadoSync == estado && it.usuarioSub == sub })

    override fun observarFallidas(sub: String): Flow<List<AttendanceEntity>> =
        flowOf(filas.values.filter { it.estadoSync == SyncStatus.FALLIDO && it.usuarioSub == sub })
}

class FakeSurveyDao : SurveyDao {
    val filas = linkedMapOf<String, SurveyEntity>()

    override suspend fun insertar(encuesta: SurveyEntity) {
        val duplicada = filas.containsKey(encuesta.uuid) || filas.values.any { it.asistenciaUuid == encuesta.asistenciaUuid }
        if (duplicada) throw SQLiteConstraintException("UNIQUE constraint failed")
        filas[encuesta.uuid] = encuesta
    }

    override suspend fun porAsistencia(asistenciaUuid: String) = filas.values.firstOrNull { it.asistenciaUuid == asistenciaUuid }

    override suspend fun pendientes(sub: String) =
        filas.values.filter { it.estadoSync == SyncStatus.PENDIENTE && it.usuarioSub == sub }.sortedBy { it.enviadaEnMillis }

    private fun actualizar(uuid: String, cambio: (SurveyEntity) -> SurveyEntity) {
        filas[uuid]?.let { filas[uuid] = cambio(it) }
    }

    override suspend fun marcarSincronizada(uuid: String, servidorId: Long?) =
        actualizar(uuid) { it.copy(estadoSync = SyncStatus.SINCRONIZADO, motivoFallo = null, servidorId = servidorId) }

    override suspend fun marcarFallida(uuid: String, motivo: String) =
        actualizar(uuid) { it.copy(estadoSync = SyncStatus.FALLIDO, motivoFallo = motivo) }

    override suspend fun reintentar(uuid: String) =
        actualizar(uuid) { if (it.estadoSync == SyncStatus.FALLIDO) it.copy(estadoSync = SyncStatus.PENDIENTE, motivoFallo = null) else it }

    override fun contar(estado: SyncStatus, sub: String): Flow<Int> =
        flowOf(filas.values.count { it.estadoSync == estado && it.usuarioSub == sub })

    override fun observarFallidas(sub: String): Flow<List<SurveyEntity>> =
        flowOf(filas.values.filter { it.estadoSync == SyncStatus.FALLIDO && it.usuarioSub == sub })
}

class FakeSyncPrefs : SyncPrefs {
    var catalogoEn: String? = null
    private val ultima = MutableStateFlow<Long?>(null)

    override suspend fun ultimoCatalogoEn() = catalogoEn
    override suspend fun guardarCatalogoEn(valor: String) {
        catalogoEn = valor
    }

    override suspend fun registrarSincronizacion(ahoraMillis: Long) {
        ultima.value = ahoraMillis
    }

    override fun ultimaSincronizacion(): Flow<Long?> = ultima
}

/** Servidor falso: cada operación es una lambda que la prueba reemplaza, y todo lo recibido queda registrado. */
class FakeSyncApi : SyncPassApi {
    /** Orden de las llamadas, para comprobar p. ej. que las asistencias suben antes que las encuestas. */
    val llamadas = mutableListOf<String>()
    val desdeRecibidos = mutableListOf<String?>()
    val lotesAsistencias = mutableListOf<SyncAttendancesRequest>()
    val lotesEncuestas = mutableListOf<SyncSurveysRequest>()

    var alCatalogo: (String?) -> ApiResponse<CatalogDto> =
        { ApiResponse(success = true, data = CatalogDto(servidorEn = "2026-10-28T15:00:00Z")) }
    var alSubirAsistencias: (SyncAttendancesRequest) -> ApiResponse<SyncBatchDto> = { respuestaLote(emptyList()) }
    var alSubirEncuestas: (SyncSurveysRequest) -> ApiResponse<SyncBatchDto> = { respuestaLote(emptyList()) }

    override suspend fun catalogo(desde: String?): ApiResponse<CatalogDto> {
        llamadas += "catalogo"
        desdeRecibidos += desde
        return alCatalogo(desde)
    }

    val lotesAsistentes = mutableListOf<SyncAttendeesRequest>()
    var alSubirAsistentes: (SyncAttendeesRequest) -> ApiResponse<AttendeeBatchDto> = { respuestaAsistentes(emptyList()) }

    override suspend fun subirAsistentes(request: SyncAttendeesRequest): ApiResponse<AttendeeBatchDto> {
        llamadas += "asistentes"
        lotesAsistentes += request
        return alSubirAsistentes(request)
    }

    override suspend fun subirAsistencias(request: SyncAttendancesRequest): ApiResponse<SyncBatchDto> {
        llamadas += "asistencias"
        lotesAsistencias += request
        return alSubirAsistencias(request)
    }

    override suspend fun subirEncuestas(request: SyncSurveysRequest): ApiResponse<SyncBatchDto> {
        llamadas += "encuestas"
        lotesEncuestas += request
        return alSubirEncuestas(request)
    }

    var alResumen: (Long) -> ApiResponse<EventSummaryDto> = { ApiResponse(success = true, data = EventSummaryDto(eventoId = it)) }

    override suspend fun resumenEvento(id: Long): ApiResponse<EventSummaryDto> = alResumen(id)
}

fun respuestaLote(resultados: List<com.android.syncpass.core.network.SyncResultDto>) = ApiResponse(
    success = true,
    data = SyncBatchDto(
        aceptados = resultados.count { it.estado == "ACEPTADO" },
        duplicados = resultados.count { it.estado == "DUPLICADO" },
        rechazados = resultados.count { it.estado == "RECHAZADO" },
        resultados = resultados,
    ),
)

class FixedClock(var ahora: Long = 1_793_199_851_000L) : TimeSource {
    override fun ahoraMillis() = ahora
}

/** Uuid predecibles: "uuid-1", "uuid-2"... */
class SequentialUuid : UuidGenerator {
    private var n = 0
    override fun nuevo() = "uuid-${++n}"
}

fun respuestaAsistentes(resultados: List<AttendeeResultDto>) = ApiResponse(
    success = true,
    data = AttendeeBatchDto(
        aceptados = resultados.count { it.estado == "ACEPTADO" },
        duplicados = resultados.count { it.estado == "DUPLICADO" },
        rechazados = resultados.count { it.estado == "RECHAZADO" },
        resultados = resultados,
    ),
)

/**
 * Transacción de mentira con reversión: si el bloque falla, restaura lo que tenían las tablas en memoria, como
 * haría Room. Sirve para probar que dos escrituras quedan juntas o no queda ninguna.
 */
class RollbackTransaction(
    private val catalogo: FakeCatalogDao,
    private val asistencias: FakeAttendanceDao,
) : Transaction {
    override suspend fun <T> ejecutar(bloque: suspend () -> T): T {
        val asistentesAntes = LinkedHashMap(catalogo.asistentes)
        val asistenciasAntes = LinkedHashMap(asistencias.filas)
        try {
            return bloque()
        } catch (e: Throwable) {
            catalogo.asistentes.clear()
            catalogo.asistentes.putAll(asistentesAntes)
            asistencias.filas.clear()
            asistencias.filas.putAll(asistenciasAntes)
            throw e
        }
    }
}
