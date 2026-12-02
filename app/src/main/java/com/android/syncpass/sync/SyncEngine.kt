package com.android.syncpass.sync

import com.android.syncpass.core.TimeSource
import com.android.syncpass.core.network.AttendeeResultDto
import com.android.syncpass.core.network.SyncResultDto
import com.android.syncpass.core.network.SyncAttendeesRequest
import com.android.syncpass.core.network.SyncAttendancesRequest
import com.android.syncpass.core.network.SyncSurveysRequest
import com.android.syncpass.core.network.SyncPassApi
import com.android.syncpass.data.Transaction
import com.android.syncpass.data.aDto
import com.android.syncpass.data.aEntidad
import com.android.syncpass.data.local.AttendanceDao
import com.android.syncpass.data.local.AttendanceEntity
import com.android.syncpass.data.local.AttendeeEntity
import com.android.syncpass.data.local.CatalogDao
import com.android.syncpass.data.local.SurveyDao
import com.android.syncpass.data.local.SurveyEntity
import com.android.syncpass.data.local.SyncStatus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.io.IOException

/** Cuántos registros de cada tipo se mandan por petición. El servidor admite hasta 500. */
const val TAMANO_LOTE = 100

data class CatalogSummary(val proyectos: Int, val eventos: Int, val asistentes: Int) {
    val hayNovedades: Boolean get() = proyectos + eventos + asistentes > 0
}

/**
 * @property sincronizados registros que el servidor ya tiene (lo aceptó, o ya existía).
 * @property fallidos rechazados definitivamente; quedan visibles con su motivo.
 * @property pendientes siguen esperando (p. ej. una encuesta cuya asistencia aún no llega).
 */
data class BatchSummary(val sincronizados: Int, val fallidos: Int, val pendientes: Int)

data class SyncSummary(
    val catalogo: CatalogSummary,
    val asistencias: BatchSummary,
    val encuestas: BatchSummary,
    /** Altas de asistentes hechas en terreno (caso §3.1). No suman a [totalSincronizados]: viajan con su asistencia. */
    val asistentesNuevos: BatchSummary = BatchSummary(0, 0, 0),
) {
    val totalSincronizados: Int get() = asistencias.sincronizados + encuestas.sincronizados
}

sealed interface SyncOutcome {
    data class Completed(val resumen: SyncSummary) : SyncOutcome

    /** No hay sesión (nunca inició o el servidor rechazó la renovación). No se reintenta hasta el próximo login. */
    data object NoSession : SyncOutcome

    /** Sin conexión o sin alcanzar el servidor. Se reintenta cuando vuelva la red. */
    data class NetworkFailure(val causa: Throwable) : SyncOutcome

    /** El servidor respondió con un error o con algo que la app no entiende. */
    data class ServerFailure(val codigo: Int?) : SyncOutcome
}

private class InvalidResponseException : Exception("El servidor respondió con un formato inesperado")

/**
 * Sincronización bidireccional (caso §3.4): baja el catálogo y sube, en lotes, las asistencias y encuestas
 * acumuladas sin conexión.
 *
 * Principios:
 *  - IDEMPOTENTE: cada registro lleva el uuid generado en el teléfono, así que reenviar es seguro. Si la
 *    conexión se corta a mitad, lo no confirmado sigue PENDIENTE y se reenvía; el servidor responde
 *    DUPLICADO a lo que ya recibió.
 *  - ACEPTADO y DUPLICADO significan lo mismo para la app: el servidor ya lo tiene.
 *  - Un registro rechazado no frena al resto del lote.
 *  - Solo se envían los registros del usuario con sesión: el servidor atribuye lo que recibe al dueño del
 *    token, y subir lo de otro usuario falsearía quién registró.
 *  - El orden es catálogo, asistentes nuevos, asistencias y encuestas: cada paso depende del anterior (la asistencia
 *    de alguien dado de alta en terreno necesita su id real; la encuesta cuelga de una asistencia).
 *  - Nunca hay dos sincronizaciones a la vez.
 */
class SyncEngine(
    private val api: SyncPassApi,
    private val catalogoDao: CatalogDao,
    private val asistenciaDao: AttendanceDao,
    private val encuestaDao: SurveyDao,
    private val prefs: SyncPrefs,
    private val subActual: suspend () -> String?,
    private val reloj: TimeSource,
    private val transaccion: Transaction = Transaction.InlineTransaction,
) {
    private val candado = Mutex()

    suspend fun sincronizar(): SyncOutcome = candado.withLock { ejecutar() }

    private suspend fun ejecutar(): SyncOutcome {
        val sub = subActual() ?: return SyncOutcome.NoSession
        return try {
            val catalogo = bajarCatalogo()
            // Las altas en terreno van ANTES: las asistencias de un asistente nuevo esperan a que se confirme.
            val asistentesNuevos = subirAsistentesNuevos()
            val asistencias = subirAsistencias(sub)
            val encuestas = subirEncuestas(sub)
            prefs.registrarSincronizacion(reloj.ahoraMillis())
            SyncOutcome.Completed(SyncSummary(catalogo, asistencias, encuestas, asistentesNuevos))
        } catch (e: HttpException) {
            if (e.code() == 401) {
                // Si la sesión sigue ahí, el 401 vino de no poder renovar el token por falta de red.
                if (subActual() == null) SyncOutcome.NoSession else SyncOutcome.NetworkFailure(e)
            } else {
                SyncOutcome.ServerFailure(e.code())
            }
        } catch (e: IOException) {
            SyncOutcome.NetworkFailure(e)
        } catch (e: InvalidResponseException) {
            SyncOutcome.ServerFailure(null)
        }
    }

    // ------------------------------------------------------------------ catálogo

    private suspend fun bajarCatalogo(): CatalogSummary {
        val respuesta = api.catalogo(prefs.ultimoCatalogoEn())
        val datos = respuesta.data
        if (!respuesta.success || datos == null) throw InvalidResponseException()

        // Una fila que llegue incompleta se descarta en vez de romper toda la descarga.
        val proyectos = datos.proyectos.orEmpty().mapNotNull { it.aEntidad() }
        val eventos = datos.eventos.orEmpty().mapNotNull { it.aEntidad() }
        val asistentes = datos.asistentes.orEmpty().mapNotNull { it.aEntidad() }

        catalogoDao.upsertProyectos(proyectos)
        catalogoDao.upsertEventos(eventos)
        catalogoDao.upsertAsistentes(asistentes)
        // La marca se guarda DESPUÉS de escribir: si algo falla antes, la próxima vez se vuelve a pedir.
        datos.servidorEn?.let { prefs.guardarCatalogoEn(it) }

        if (eventos.isNotEmpty() || asistentes.isNotEmpty()) {
            // Lo que falló por un evento o asistente desconocido puede resolverse con el catálogo nuevo.
            asistenciaDao.reintentarPorReferencias()
        }
        return CatalogSummary(proyectos.size, eventos.size, asistentes.size)
    }

    // ------------------------------------------------------------------ asistentes dados de alta en terreno

    /**
     * Sube las altas de asistentes (caso §3.1) y reemplaza cada asistente PROVISIONAL (id negativo) por el real que
     * asigna el servidor. No depende de qué usuario subió: el servidor no atribuye el alta a nadie.
     *
     * ACEPTADO y DUPLICADO traen el id y código reales (un reenvío tras perder la respuesta devuelve los mismos).
     * Con ellos se reasignan las asistencias que apuntaban al provisional y se borra la fila provisional, todo en
     * una transacción: nunca queda una asistencia apuntando a un asistente que ya no existe. La fila definitiva no
     * lleva el uuid: ya cumplió su función, y repetirlo chocaría con el índice único mientras exista la provisional.
     */
    private suspend fun subirAsistentesNuevos(): BatchSummary {
        var sincronizados = 0
        var fallidos = 0
        val pendientes = catalogoDao.asistentesPendientes()

        for (lote in pendientes.chunked(TAMANO_LOTE)) {
            val respuesta = api.subirAsistentes(SyncAttendeesRequest(lote.map(AttendeeEntity::aDto)))
            val resultados = respuesta.data?.resultados
            if (!respuesta.success || resultados == null) throw InvalidResponseException()

            for (resultado in resultados) {
                val provisional = encontrarAsistente(lote, resultado) ?: continue
                when (resultado.estado) {
                    ESTADO_ACEPTADO, ESTADO_DUPLICADO -> {
                        val idReal = resultado.id
                        val codigoReal = resultado.codigo
                        if (idReal == null || codigoReal == null) continue // respuesta incompleta: se reintenta
                        reemplazarProvisional(provisional, idReal, codigoReal)
                        sincronizados++
                    }
                    ESTADO_RECHAZADO -> {
                        catalogoDao.marcarAsistenteFallido(provisional.id, motivoDeAsistente(resultado))
                        fallidos++
                    }
                }
            }
        }
        return BatchSummary(sincronizados, fallidos, pendientes = pendientes.size - sincronizados - fallidos)
    }

    private suspend fun reemplazarProvisional(provisional: AttendeeEntity, idReal: Long, codigoReal: String) {
        transaccion.ejecutar {
            catalogoDao.upsertAsistentes(
                listOf(
                    AttendeeEntity(
                        id = idReal,
                        codigo = codigoReal,
                        tipo = provisional.tipo,
                        estadoInscripcion = provisional.estadoInscripcion,
                        estadoSync = SyncStatus.SINCRONIZADO,
                    ),
                ),
            )
            asistenciaDao.reasignarAsistente(provisional.id, idReal)
            catalogoDao.eliminarAsistente(provisional.id)
        }
    }

    private fun encontrarAsistente(lote: List<AttendeeEntity>, resultado: AttendeeResultDto): AttendeeEntity? =
        resultado.uuid?.let { u -> lote.firstOrNull { it.uuid == u } }
            ?: resultado.indice?.let { lote.getOrNull(it) }

    private fun motivoDeAsistente(resultado: AttendeeResultDto): String {
        val motivo = resultado.motivo ?: ESTADO_RECHAZADO
        return resultado.detalle?.takeIf { it.isNotBlank() }?.let { "$motivo: $it" } ?: motivo
    }

    // ------------------------------------------------------------------ asistencias

    private suspend fun subirAsistencias(sub: String): BatchSummary {
        var sincronizados = 0
        var fallidos = 0
        val pendientes = asistenciaDao.pendientes(sub)

        for (lote in pendientes.chunked(TAMANO_LOTE)) {
            val respuesta = api.subirAsistencias(SyncAttendancesRequest(lote.map(AttendanceEntity::aDto)))
            val resultados = respuesta.data?.resultados
            if (!respuesta.success || resultados == null) throw InvalidResponseException()

            for (resultado in resultados) {
                val registro = encontrar(lote, resultado, AttendanceEntity::uuid) ?: continue
                when (resultado.estado) {
                    ESTADO_ACEPTADO, ESTADO_DUPLICADO -> {
                        asistenciaDao.marcarSincronizada(
                            registro.uuid,
                            resultado.id,
                            resultado.estadoValidacion,
                            resultado.distanciaMetros,
                        )
                        sincronizados++
                    }
                    ESTADO_RECHAZADO -> {
                        asistenciaDao.marcarFallida(registro.uuid, motivoDe(resultado))
                        fallidos++
                    }
                    // Un estado que la app no conoce: se deja PENDIENTE y se reintenta en el próximo ciclo.
                }
            }
        }
        return BatchSummary(sincronizados, fallidos, pendientes = pendientes.size - sincronizados - fallidos)
    }

    // ------------------------------------------------------------------ encuestas

    private suspend fun subirEncuestas(sub: String): BatchSummary {
        var sincronizados = 0
        var fallidos = 0
        val pendientes = encuestaDao.pendientes(sub)

        for (lote in pendientes.chunked(TAMANO_LOTE)) {
            val respuesta = api.subirEncuestas(SyncSurveysRequest(lote.map(SurveyEntity::aDto)))
            val resultados = respuesta.data?.resultados
            if (!respuesta.success || resultados == null) throw InvalidResponseException()

            for (resultado in resultados) {
                val registro = encontrar(lote, resultado, SurveyEntity::uuid) ?: continue
                when (resultado.estado) {
                    ESTADO_ACEPTADO, ESTADO_DUPLICADO -> {
                        encuestaDao.marcarSincronizada(registro.uuid, resultado.id)
                        sincronizados++
                    }
                    ESTADO_RECHAZADO -> {
                        if (resultado.motivo == MOTIVO_ASISTENCIA_NO_ENCONTRADA && asistenciaAunPuedeLlegar(registro)) {
                            // Transitorio: la encuesta llegó antes que su asistencia. Se queda PENDIENTE.
                            continue
                        }
                        encuestaDao.marcarFallida(registro.uuid, motivoDe(resultado))
                        fallidos++
                    }
                }
            }
        }
        return BatchSummary(sincronizados, fallidos, pendientes = pendientes.size - sincronizados - fallidos)
    }

    /** Si la asistencia ya está marcada como FALLIDA nunca llegará, y esperar no sirve de nada. */
    private suspend fun asistenciaAunPuedeLlegar(encuesta: SurveyEntity): Boolean =
        asistenciaDao.porUuid(encuesta.asistenciaUuid)?.estadoSync != SyncStatus.FALLIDO

    // ------------------------------------------------------------------ utilidades

    /**
     * Une un resultado con el registro que se envió. Primero por uuid, que es lo fiable, y si el resultado
     * no lo trae (venía inválido) por su posición en el lote.
     */
    private fun <T> encontrar(lote: List<T>, resultado: SyncResultDto, uuid: (T) -> String): T? =
        resultado.uuid?.let { u -> lote.firstOrNull { uuid(it) == u } }
            ?: resultado.indice?.let { lote.getOrNull(it) }

    private fun motivoDe(resultado: SyncResultDto): String {
        val motivo = resultado.motivo ?: ESTADO_RECHAZADO
        return resultado.detalle?.takeIf { it.isNotBlank() }?.let { "$motivo: $it" } ?: motivo
    }

    private companion object {
        const val ESTADO_ACEPTADO = "ACEPTADO"
        const val ESTADO_DUPLICADO = "DUPLICADO"
        const val ESTADO_RECHAZADO = "RECHAZADO"
        const val MOTIVO_ASISTENCIA_NO_ENCONTRADA = "ASISTENCIA_NO_ENCONTRADA"
    }
}

