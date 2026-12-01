package com.android.syncpass.ui.sync

/** Explica en lenguaje simple por qué el servidor rechazó un registro. */
internal fun motivoLegible(motivo: String?): String {
    val codigo = motivo?.substringBefore(":")
    val detalle = motivo?.substringAfter(":", "")?.trim().orEmpty()
    return when (codigo) {
        "EVENTO_NO_ENCONTRADO" -> "El evento no existe en el servidor."
        "ASISTENTE_NO_ENCONTRADO" -> "El asistente no existe en el servidor."
        "ASISTENCIA_NO_ENCONTRADA" -> "La asistencia de esta encuesta nunca llegó al servidor."
        "DATOS_INVALIDOS" -> "El servidor consideró inválidos los datos" + if (detalle.isNotEmpty()) " ($detalle)." else "."
        else -> motivo ?: "Rechazado por el servidor."
    }
}
