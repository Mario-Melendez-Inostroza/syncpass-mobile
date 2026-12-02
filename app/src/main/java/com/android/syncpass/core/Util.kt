package com.android.syncpass.core

import java.util.UUID

/** Reloj inyectable: las pruebas fijan la hora en lugar de depender del reloj real. */
fun interface TimeSource {
    fun ahoraMillis(): Long

    companion object {
        val Sistema = TimeSource { System.currentTimeMillis() }
    }
}

/** El uuid de cada registro lo genera el teléfono: es la clave de idempotencia frente al servidor. */
fun interface UuidGenerator {
    fun nuevo(): String

    companion object {
        val Aleatorio = UuidGenerator { UUID.randomUUID().toString() }
    }
}

/** Ubicación referencial de una marcación (caso §3.3). */
data class Coordinates(val latitud: Double, val longitud: Double)

/** Fuente de ubicación. null si no hay permiso, no hay señal o tardó demasiado: nunca bloquea la marcación. */
interface LocationProvider {
    suspend fun actual(): Coordinates?
}

/** Avisos visuales inmediatos (caso §3.3), p. ej. "sincronización completa". */
interface Notifier {
    fun avisar(titulo: String, texto: String)
}
