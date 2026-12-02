package com.android.syncpass.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.android.syncpass.core.Coordinates
import com.android.syncpass.core.UuidGenerator
import com.android.syncpass.core.TimeSource
import com.android.syncpass.data.Transaction
import com.android.syncpass.data.local.AttendanceLocalDataSource
import com.android.syncpass.data.local.AttendanceEntity
import com.android.syncpass.data.local.AttendeeEntity
import com.android.syncpass.data.local.CatalogLocalDataSource
import com.android.syncpass.data.local.SurveyLocalDataSource
import com.android.syncpass.data.local.SurveyEntity
import com.android.syncpass.data.local.SyncStatus

sealed interface CheckInResult {
    data class Recorded(val asistencia: AttendanceEntity) : CheckInResult

    /** Ese asistente ya estaba marcado en este evento (una marcación por persona y evento). */
    data class AlreadyCheckedIn(val asistencia: AttendanceEntity) : CheckInResult

    data object UnknownEvent : CheckInResult

    /** El código no está en el catálogo descargado: puede que falte sincronizar. */
    data object UnknownAttendee : CheckInResult
}

sealed interface SurveyResult {
    data class Recorded(val encuesta: SurveyEntity) : SurveyResult

    data object UnknownAttendance : SurveyResult

    data object AlreadyAnswered : SurveyResult

    data class InvalidAnswer(val motivo: String) : SurveyResult
}

/**
 * Registros hechos en terreno. Todo se guarda en el teléfono primero (offline-first): nada aquí necesita red.
 * Quien llama pide después una sincronización (SyncScheduler.solicitarAhora) para que viaje cuando se pueda.
 */
class CheckInRepository(
    private val catalogoDao: CatalogLocalDataSource,
    private val asistenciaDao: AttendanceLocalDataSource,
    private val encuestaDao: SurveyLocalDataSource,
    private val reloj: TimeSource,
    private val uuid: UuidGenerator,
    private val transaccion: Transaction = Transaction.InlineTransaction,
) {

    /**
     * @param usuarioSub `sub` de Cognito de quien registra. Se guarda con el registro para subirlo solo con
     *                   su sesión.
     * @param coordenadas ubicación referencial; null si no se pudo obtener (la marcación se guarda igual).
     */
    suspend fun marcarAsistencia(
        eventoId: Long,
        asistenteId: Long,
        usuarioSub: String,
        coordenadas: Coordinates?,
    ): CheckInResult {
        catalogoDao.evento(eventoId) ?: return CheckInResult.UnknownEvent
        catalogoDao.asistente(asistenteId) ?: return CheckInResult.UnknownAttendee
        asistenciaDao.buscar(eventoId, asistenteId)?.let { return CheckInResult.AlreadyCheckedIn(it) }

        val nueva = AttendanceEntity(
            uuid = uuid.nuevo(),
            eventoId = eventoId,
            asistenteId = asistenteId,
            marcadoEnMillis = reloj.ahoraMillis(),
            latitud = coordenadas?.latitud,
            longitud = coordenadas?.longitud,
            usuarioSub = usuarioSub,
        )
        try {
            asistenciaDao.insertar(nueva)
        } catch (e: SQLiteConstraintException) {
            // Dos toques casi simultáneos: el otro ganó. No es un error para el usuario.
            asistenciaDao.buscar(eventoId, asistenteId)?.let { return CheckInResult.AlreadyCheckedIn(it) }
            throw e
        }
        return CheckInResult.Recorded(nueva)
    }

    /**
     * Da de alta a alguien que llegó sin inscripción previa Y lo marca como presente, en un solo paso (caso §3.1).
     *
     * Funciona sin conexión: el asistente nace con un id PROVISIONAL negativo y un uuid propio, y se sube después
     * (SyncEngine) para recibir su id y código reales. Las dos filas se escriben en una transacción: o quedan
     * ambas o ninguna, porque una asistencia sin su asistente quedaría huérfana.
     *
     * Sin datos personales (caso §5.1): solo el [tipo] y un código provisional visible, p. ej. NUEVO-A1B2C3.
     *
     * @param tipo uno de [TIPOS_ASISTENTE].
     */
    suspend fun altaYMarcar(
        eventoId: Long,
        tipo: String,
        usuarioSub: String,
        coordenadas: Coordinates?,
    ): CheckInResult {
        require(tipo in TIPOS_ASISTENTE) { "Tipo de asistente desconocido: $tipo" }
        catalogoDao.evento(eventoId) ?: return CheckInResult.UnknownEvent

        val uuidAsistente = uuid.nuevo()
        val ahora = reloj.ahoraMillis()
        return transaccion.ejecutar {
            val id = catalogoDao.siguienteIdProvisional()
            catalogoDao.insertarAsistente(
                AttendeeEntity(
                    id = id,
                    codigo = CODIGO_PROVISIONAL + uuidAsistente.replace("-", "").take(LARGO_CODIGO_PROVISIONAL).uppercase(),
                    tipo = tipo,
                    estadoInscripcion = INSCRIPCION_NUEVO,
                    uuid = uuidAsistente,
                    estadoSync = SyncStatus.PENDIENTE,
                ),
            )
            val asistencia = AttendanceEntity(
                uuid = uuid.nuevo(),
                eventoId = eventoId,
                asistenteId = id,
                marcadoEnMillis = ahora,
                latitud = coordenadas?.latitud,
                longitud = coordenadas?.longitud,
                usuarioSub = usuarioSub,
            )
            asistenciaDao.insertar(asistencia)
            CheckInResult.Recorded(asistencia)
        }
    }

    /** Escala de 1 a 5 para satisfacción y utilidad (caso §3.2). */
    suspend fun registrarEncuesta(
        asistenciaUuid: String,
        satisfaccion: Int,
        utilidad: Int,
        comentarios: String?,
        usuarioSub: String,
    ): SurveyResult {
        if (satisfaccion !in ESCALA) return SurveyResult.InvalidAnswer("La satisfacción debe estar entre 1 y 5")
        if (utilidad !in ESCALA) return SurveyResult.InvalidAnswer("La utilidad debe estar entre 1 y 5")

        asistenciaDao.porUuid(asistenciaUuid) ?: return SurveyResult.UnknownAttendance
        if (encuestaDao.porAsistencia(asistenciaUuid) != null) return SurveyResult.AlreadyAnswered

        val nueva = SurveyEntity(
            uuid = uuid.nuevo(),
            asistenciaUuid = asistenciaUuid,
            satisfaccion = satisfaccion,
            utilidad = utilidad,
            comentarios = comentarios?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_COMENTARIO),
            enviadaEnMillis = reloj.ahoraMillis(),
            usuarioSub = usuarioSub,
        )
        try {
            encuestaDao.insertar(nueva)
        } catch (e: SQLiteConstraintException) {
            return SurveyResult.AlreadyAnswered
        }
        return SurveyResult.Recorded(nueva)
    }

    companion object {
        val ESCALA = 1..5

        /** Tipos de participante que acepta el servidor (caso §3.2). */
        val TIPOS_ASISTENTE = listOf("ESTUDIANTE", "VECINO", "DOCENTE")

        /** Quien llega sin inscripción previa. */
        const val INSCRIPCION_NUEVO = "SIN_INSCRIPCION"
        const val CODIGO_PROVISIONAL = "NUEVO-"
        const val LARGO_CODIGO_PROVISIONAL = 6

        /** Igual que el límite del backend. */
        const val MAX_COMENTARIO = 1000
    }
}
