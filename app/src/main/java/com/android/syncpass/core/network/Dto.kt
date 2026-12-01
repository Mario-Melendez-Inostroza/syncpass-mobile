package com.android.syncpass.core.network

/**
 * Contrato con el backend (fs2-api). Los nombres de campo deben coincidir EXACTAMENTE con el JSON del
 * servidor: Gson enlaza por nombre de propiedad y aquí no se usa @SerializedName.
 *
 * Los campos de respuesta son nulables y con valor por defecto a propósito: Gson crea las instancias sin
 * pasar por el constructor, y un campo ausente en el JSON quedaría null aunque el tipo diga lo contrario.
 * Que sean nulables obliga a decidir qué hacer en ese caso.
 */

/** Envoltorio de todas las respuestas correctas: {success, data, message, timestamp}. */
data class ApiResponse<T>(
    val success: Boolean = false,
    val data: T? = null,
    val message: String? = null,
)

/** Cuerpo de los errores del backend: {error, mensaje, status, detalles}. */
data class ErrorDto(
    val error: String? = null,
    val mensaje: String? = null,
    val status: Int? = null,
    val detalles: Map<String, String>? = null,
)

// ------------------------------------------------------------------ autenticación

data class LoginRequest(val email: String, val password: String)

/** Registro de un asistente: el servidor fija el rol; [tipo] es VECINO, ESTUDIANTE o DOCENTE. */
data class RegistroAsistenteRequest(val email: String, val password: String, val tipo: String)

/** Mi perfil de asistente: código sintético, tipo y el id que lleva el QR (ASISTENTE_{id}). */
data class MiPerfilDto(
    val id: Long? = null,
    val codigo: String? = null,
    val tipo: String? = null,
    val qr: String? = null,
)

/** Un taller visto por el asistente: cupos que quedan y si ya está inscrito. */
data class TallerDto(
    val id: Long? = null,
    val nombre: String? = null,
    val proyecto: String? = null,
    val fechaHoraProgramada: String? = null,
    val recinto: String? = null,
    val cuposMaximos: Int? = null,
    val inscritos: Long? = null,
    val cuposDisponibles: Int? = null,
    val inscrito: Boolean? = null,
)

/** [email] solo es obligatorio si el App Client de Cognito tiene client secret; con client público se ignora. */
data class RefreshRequest(val refreshToken: String, val email: String? = null)

data class TokensDto(
    val accessToken: String? = null,
    val idToken: String? = null,
    val refreshToken: String? = null,
    val expiresIn: Int? = null,
)

// ------------------------------------------------------------------ catálogo

data class CatalogoDto(
    val servidorEn: String? = null,
    val proyectos: List<ProyectoDto>? = null,
    val eventos: List<EventoDto>? = null,
    val asistentes: List<AsistenteDto>? = null,
)

data class ProyectoDto(
    val id: Long? = null,
    val titulo: String? = null,
    val descripcion: String? = null,
    val areaTematica: String? = null,
    val unidadVecinal: String? = null,
    val fechaInicio: String? = null,
    val fechaTermino: String? = null,
    val estado: String? = null,
    val actualizadoEn: String? = null,
)

data class EventoDto(
    val id: Long? = null,
    val proyectoId: Long? = null,
    val nombre: String? = null,
    val fechaHoraProgramada: String? = null,
    val cuposMaximos: Int? = null,
    val recinto: String? = null,
    val latitud: Double? = null,
    val longitud: Double? = null,
    val radioMetros: Int? = null,
    val actualizadoEn: String? = null,
    val quorumMinimo: Int? = null,
)

/** Sin datos personales: solo el código sintético y el tipo de participante (caso §3.2 y §5.1). */
data class AsistenteDto(
    val id: Long? = null,
    val codigo: String? = null,
    val tipo: String? = null,
    val estadoInscripcion: String? = null,
    val actualizadoEn: String? = null,
)

// ------------------------------------------------------------------ sincronización por lotes

/** Una marcación pendiente. Lo que se envía; no hay campo del usuario que registra: sale del token. */
data class AsistenciaSyncDto(
    val uuid: String,
    val eventoId: Long,
    val asistenteId: Long,
    /** ISO-8601 en UTC, hora del reloj del dispositivo en el momento de marcar. */
    val marcadoEn: String,
    val latitud: Double? = null,
    val longitud: Double? = null,
)

data class SincronizarAsistenciasRequest(val registros: List<AsistenciaSyncDto>)

/**
 * Un asistente dado de alta en terreno (caso §3.1). Solo el uuid del teléfono y el tipo: el código sintético y la
 * condición de "sin inscripción" los decide el servidor. Sin datos personales (caso §5.1).
 */
data class AsistenteSyncDto(
    val uuid: String,
    /** ESTUDIANTE, VECINO o DOCENTE. */
    val tipo: String,
)

data class SincronizarAsistentesRequest(val registros: List<AsistenteSyncDto>)

data class LoteAsistentesDto(
    val aceptados: Int? = null,
    val duplicados: Int? = null,
    val rechazados: Int? = null,
    val resultados: List<ResultadoAsistenteDto>? = null,
)

/** A diferencia de [ResultadoSyncDto], trae el id y el código REALES que el servidor asignó. */
data class ResultadoAsistenteDto(
    val indice: Int? = null,
    val uuid: String? = null,
    /** ACEPTADO, DUPLICADO o RECHAZADO. */
    val estado: String? = null,
    val motivo: String? = null,
    val id: Long? = null,
    val codigo: String? = null,
    val detalle: String? = null,
)

data class EncuestaSyncDto(
    val uuid: String,
    val asistenciaUuid: String,
    val satisfaccion: Int,
    val utilidad: Int,
    val comentarios: String? = null,
    val enviadaEn: String,
)

data class SincronizarEncuestasRequest(val registros: List<EncuestaSyncDto>)

data class LoteSyncDto(
    val aceptados: Int? = null,
    val duplicados: Int? = null,
    val rechazados: Int? = null,
    val resultados: List<ResultadoSyncDto>? = null,
)

data class ResultadoSyncDto(
    val indice: Int? = null,
    val uuid: String? = null,
    /** ACEPTADO, DUPLICADO o RECHAZADO. */
    val estado: String? = null,
    val motivo: String? = null,
    val id: Long? = null,
    val estadoValidacion: String? = null,
    val distanciaMetros: Int? = null,
    val detalle: String? = null,
)

// ------------------------------------------------------------------ quórum

data class ResumenEventoDto(
    val eventoId: Long? = null,
    val nombre: String? = null,
    val cuposMaximos: Int? = null,
    /** Mínimo de asistentes para que el evento tenga quórum; null si no se definió. */
    val quorumMinimo: Int? = null,
    /** true si ya se alcanzó el mínimo; null si no hay mínimo definido. */
    val quorumCumplido: Boolean? = null,
    val totalMarcados: Long? = null,
    val validas: Long? = null,
    val fueraDeRadio: Long? = null,
    val sinUbicacion: Long? = null,
    val encuestasRecibidas: Long? = null,
    val satisfaccionPromedio: Double? = null,
    val utilidadPromedio: Double? = null,
    val primeraMarcacion: String? = null,
    val ultimaMarcacion: String? = null,
)

// ------------------------------------------------------------------ mantenedores del coordinador

/** Cuerpo de POST/PUT /api/proyectos. Las fechas van como "yyyy-MM-dd"; [estado]: PLANIFICADO, EN_CURSO o CERRADO. */
data class ProyectoRequest(
    val titulo: String,
    val descripcion: String?,
    val areaTematica: String,
    val unidadVecinal: String,
    val fechaInicio: String,
    val fechaTermino: String?,
    val estado: String,
)

/** Cuerpo de POST/PUT /api/eventos. [fechaHoraProgramada] es un instante ISO en UTC. */
data class EventoRequest(
    val proyectoId: Long,
    val nombre: String,
    val fechaHoraProgramada: String,
    val cuposMaximos: Int?,
    val quorumMinimo: Int?,
    val recinto: String?,
    val latitud: Double?,
    val longitud: Double?,
    val radioMetros: Int?,
)

/** Una fila de GET /api/asistentes: el código lo genera el servidor y no lleva datos personales. */
data class AsistenteFilaDto(
    val id: Long? = null,
    val codigo: String? = null,
    val tipo: String? = null,
    val estadoInscripcion: String? = null,
    val totalAsistencias: Long? = null,
    val creadoEnTerreno: Boolean? = null,
)

/** Alta de [cantidad] asistentes (1 a 200) de un mismo tipo. */
data class AsistenteAltaRequest(val tipo: String, val estadoInscripcion: String?, val cantidad: Int?)

data class AsistenteEdicionRequest(val tipo: String, val estadoInscripcion: String)
