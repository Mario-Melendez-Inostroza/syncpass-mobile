package com.android.syncpass.data

import com.android.syncpass.core.network.AttendanceSyncDto
import com.android.syncpass.core.network.AttendeeDto
import com.android.syncpass.core.network.AttendeeSyncDto
import com.android.syncpass.core.network.SurveySyncDto
import com.android.syncpass.core.network.EventDto
import com.android.syncpass.core.network.ProjectDto
import com.android.syncpass.data.local.AttendanceEntity
import com.android.syncpass.data.local.AttendeeEntity
import com.android.syncpass.data.local.SurveyEntity
import com.android.syncpass.data.local.EventEntity
import com.android.syncpass.data.local.ProjectEntity
import java.time.Instant

/** Radio por defecto, igual que el del servidor, si un evento llegara sin él. */
private const val RADIO_POR_DEFECTO_METROS = 200

// ------------------------------------------------------------------ servidor -> teléfono
// Devuelven null si falta un campo obligatorio: esa fila se descarta, no se rompe la descarga completa.

fun ProjectDto.aEntidad(): ProjectEntity? {
    return ProjectEntity(
        id = id ?: return null,
        titulo = titulo ?: return null,
        descripcion = descripcion,
        areaTematica = areaTematica ?: return null,
        unidadVecinal = unidadVecinal ?: return null,
        fechaInicio = fechaInicio ?: return null,
        fechaTermino = fechaTermino,
        estado = estado ?: return null,
    )
}

fun EventDto.aEntidad(): EventEntity? {
    return EventEntity(
        id = id ?: return null,
        proyectoId = proyectoId ?: return null,
        nombre = nombre ?: return null,
        fechaHoraProgramada = fechaHoraProgramada ?: return null,
        cuposMaximos = cuposMaximos,
        recinto = recinto,
        latitud = latitud,
        longitud = longitud,
        radioMetros = radioMetros ?: RADIO_POR_DEFECTO_METROS,
    )
}

fun AttendeeDto.aEntidad(): AttendeeEntity? {
    return AttendeeEntity(
        id = id ?: return null,
        codigo = codigo ?: return null,
        tipo = tipo ?: return null,
        estadoInscripcion = estadoInscripcion ?: return null,
    )
}

// ------------------------------------------------------------------ teléfono -> servidor

/** Instante en ISO-8601 UTC, como lo espera el backend (java.time.Instant). */
fun Long.aIso(): String = Instant.ofEpochMilli(this).toString()

/** Solo uuid y tipo: el servidor asigna el código y la inscripción. Quien llama garantiza que [uuid] no es nulo. */
fun AttendeeEntity.aDto(): AttendeeSyncDto = AttendeeSyncDto(uuid = requireNotNull(uuid), tipo = tipo)

/** No incluye el usuario que registra: el servidor lo toma del token. */
fun AttendanceEntity.aDto(): AttendanceSyncDto = AttendanceSyncDto(
    uuid = uuid,
    eventoId = eventoId,
    asistenteId = asistenteId,
    marcadoEn = marcadoEnMillis.aIso(),
    latitud = latitud,
    longitud = longitud,
)

fun SurveyEntity.aDto(): SurveySyncDto = SurveySyncDto(
    uuid = uuid,
    asistenciaUuid = asistenciaUuid,
    satisfaccion = satisfaccion,
    utilidad = utilidad,
    comentarios = comentarios,
    enviadaEn = enviadaEnMillis.aIso(),
)
