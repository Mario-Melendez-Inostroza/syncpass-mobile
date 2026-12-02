package com.android.syncpass.ui.management

import com.android.syncpass.core.network.EventRequest
import com.android.syncpass.core.network.ProjectRequest
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Resultado de validar un formulario antes de enviarlo: la solicitud lista o el mensaje para el usuario. */
sealed interface Validation<out T> {
    data class Ok<T>(val valor: T) : Validation<T>
    data class Error(val mensaje: String) : Validation<Nothing>
}

val ESTADOS_PROYECTO = listOf("PLANIFICADO", "EN_CURSO", "CERRADO")
val TIPOS_PARTICIPANTE = listOf("ESTUDIANTE", "VECINO", "DOCENTE")
val ESTADOS_INSCRIPCION = listOf("INSCRITO", "SIN_INSCRIPCION")

/** Formato con el que el coordinador escribe la hora de un evento: la del teléfono, no UTC. */
val FORMATO_FECHA_HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

data class ProjectForm(
    val titulo: String = "",
    val descripcion: String = "",
    val areaTematica: String = "",
    val unidadVecinal: String = "",
    val fechaInicio: String = "",
    val fechaTermino: String = "",
    val estado: String = "PLANIFICADO",
)

data class EventForm(
    val proyectoId: Long? = null,
    val nombre: String = "",
    val fechaHora: String = "",
    val cuposMaximos: String = "",
    val quorumMinimo: String = "",
    val recinto: String = "",
    val latitud: String = "",
    val longitud: String = "",
    val radioMetros: String = "",
)

private fun fecha(texto: String): LocalDate? = runCatching { LocalDate.parse(texto.trim()) }.getOrNull()

private fun entero(texto: String): Result<Int?> {
    val limpio = texto.trim()
    if (limpio.isEmpty()) return Result.success(null)
    return limpio.toIntOrNull()?.let { Result.success(it) } ?: Result.failure(NumberFormatException(limpio))
}

private fun decimal(texto: String): Result<Double?> {
    val limpio = texto.trim().replace(',', '.')
    if (limpio.isEmpty()) return Result.success(null)
    return limpio.toDoubleOrNull()?.let { Result.success(it) } ?: Result.failure(NumberFormatException(limpio))
}

/** Mismas reglas que el servidor (ProjectRequest), para avisar antes de gastar una llamada. */
fun validarProyecto(f: ProjectForm): Validation<ProjectRequest> {
    if (f.titulo.isBlank()) return Validation.Error("El título es obligatorio.")
    if (f.titulo.trim().length > 150) return Validation.Error("El título admite hasta 150 caracteres.")
    if (f.descripcion.trim().length > 1000) return Validation.Error("La descripción admite hasta 1000 caracteres.")
    if (f.areaTematica.isBlank()) return Validation.Error("El área temática es obligatoria.")
    if (f.unidadVecinal.isBlank()) return Validation.Error("La unidad vecinal es obligatoria.")
    val inicio = fecha(f.fechaInicio) ?: return Validation.Error("La fecha de inicio debe tener el formato AAAA-MM-DD.")
    val termino = if (f.fechaTermino.isBlank()) null
    else fecha(f.fechaTermino) ?: return Validation.Error("La fecha de término debe tener el formato AAAA-MM-DD.")
    if (termino != null && termino.isBefore(inicio)) {
        return Validation.Error("La fecha de término no puede ser anterior a la de inicio.")
    }
    return Validation.Ok(
        ProjectRequest(
            titulo = f.titulo.trim(),
            descripcion = f.descripcion.trim().ifEmpty { null },
            areaTematica = f.areaTematica.trim(),
            unidadVecinal = f.unidadVecinal.trim(),
            fechaInicio = inicio.toString(),
            fechaTermino = termino?.toString(),
            estado = f.estado,
        ),
    )
}

/** Mismas reglas que el servidor (EventRequest). [zona] se inyecta para poder probar la conversión a UTC. */
fun validarEvento(f: EventForm, zona: ZoneId = ZoneId.systemDefault()): Validation<EventRequest> {
    val proyectoId = f.proyectoId ?: return Validation.Error("Elige el proyecto del evento.")
    if (f.nombre.isBlank()) return Validation.Error("El nombre es obligatorio.")
    if (f.nombre.trim().length > 150) return Validation.Error("El nombre admite hasta 150 caracteres.")
    if (f.recinto.trim().length > 200) return Validation.Error("El recinto admite hasta 200 caracteres.")
    val instante = try {
        LocalDateTime.parse(f.fechaHora.trim(), FORMATO_FECHA_HORA).atZone(zona).toInstant()
    } catch (_: DateTimeException) {
        return Validation.Error("La fecha y hora deben tener el formato DD/MM/AAAA HH:MM.")
    }
    val cupos = entero(f.cuposMaximos).getOrElse { return Validation.Error("Los cupos deben ser un número entero.") }
    val quorum = entero(f.quorumMinimo).getOrElse { return Validation.Error("El quórum mínimo debe ser un número entero.") }
    val radio = entero(f.radioMetros).getOrElse { return Validation.Error("El radio debe ser un número entero de metros.") }
    val latitud = decimal(f.latitud).getOrElse { return Validation.Error("La latitud debe ser un número.") }
    val longitud = decimal(f.longitud).getOrElse { return Validation.Error("La longitud debe ser un número.") }
    if (cupos != null && cupos < 1) return Validation.Error("Los cupos deben ser al menos 1.")
    if (quorum != null && quorum < 1) return Validation.Error("El quórum mínimo debe ser al menos 1.")
    if (quorum != null && cupos != null && quorum > cupos) {
        return Validation.Error("El quórum mínimo no puede superar los cupos.")
    }
    if (radio != null && radio < 1) return Validation.Error("El radio debe ser al menos 1 metro.")
    if ((latitud == null) != (longitud == null)) return Validation.Error("Indica latitud y longitud juntas, o ninguna.")
    if (latitud != null && latitud !in -90.0..90.0) return Validation.Error("La latitud va entre -90 y 90.")
    if (longitud != null && longitud !in -180.0..180.0) return Validation.Error("La longitud va entre -180 y 180.")
    return Validation.Ok(
        EventRequest(
            proyectoId = proyectoId,
            nombre = f.nombre.trim(),
            fechaHoraProgramada = instante.toString(),
            cuposMaximos = cupos,
            quorumMinimo = quorum,
            recinto = f.recinto.trim().ifEmpty { null },
            latitud = latitud,
            longitud = longitud,
            radioMetros = radio,
        ),
    )
}

/** Un instante UTC del servidor como lo escribe el coordinador en el formulario (hora del teléfono). */
fun fechaHoraParaFormulario(iso: String?, zona: ZoneId = ZoneId.systemDefault()): String =
    runCatching { FORMATO_FECHA_HORA.format(java.time.Instant.parse(iso).atZone(zona)) }.getOrDefault("")
