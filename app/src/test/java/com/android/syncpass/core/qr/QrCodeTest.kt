package com.android.syncpass.core.qr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class QrCodeTest {

    @Test
    fun `genera el formato ASISTENTE_id`() {
        assertEquals("ASISTENTE_340", QrPayload.generarAsistente(340))
    }

    @Test
    fun `lee de vuelta lo que genera`() {
        assertEquals(340L, QrPayload.leerAsistente(QrPayload.generarAsistente(340)))
        assertEquals(1L, QrPayload.leerAsistente("ASISTENTE_1"))
    }

    @Test
    fun `tolera espacios y saltos de linea alrededor`() {
        assertEquals(7L, QrPayload.leerAsistente("  ASISTENTE_7\n"))
    }

    @Test
    fun `rechaza contenido que no es un asistente`() {
        assertNull(QrPayload.leerAsistente(null))
        assertNull(QrPayload.leerAsistente(""))
        assertNull(QrPayload.leerAsistente("EVENTO_5"))
        assertNull(QrPayload.leerAsistente("https://ejemplo.cl/qr"))
        assertNull(QrPayload.leerAsistente("asistente_5"), "el prefijo distingue mayúsculas")
    }

    @Test
    fun `rechaza ids que no son un numero positivo`() {
        assertNull(QrPayload.leerAsistente("ASISTENTE_"))
        assertNull(QrPayload.leerAsistente("ASISTENTE_abc"))
        assertNull(QrPayload.leerAsistente("ASISTENTE_-1"))
        assertNull(QrPayload.leerAsistente("ASISTENTE_+5"))
        assertNull(QrPayload.leerAsistente("ASISTENTE_0"))
        assertNull(QrPayload.leerAsistente("ASISTENTE_12 34"))
        assertNull(QrPayload.leerAsistente("ASISTENTE_12abc"))
    }

    @Test
    fun `rechaza numeros demasiado largos en vez de desbordar`() {
        assertNull(QrPayload.leerAsistente("ASISTENTE_" + "9".repeat(19)))
        assertNull(QrPayload.leerAsistente("ASISTENTE_" + "9".repeat(40)))
    }

    @Test
    fun `no genera un QR para un id no positivo`() {
        assertThrows(IllegalArgumentException::class.java) { QrPayload.generarAsistente(0) }
        assertThrows(IllegalArgumentException::class.java) { QrPayload.generarAsistente(-3) }
    }

    @Test
    fun `acepta ceros a la izquierda y hasta 18 cifras`() {
        assertEquals(7L, QrPayload.leerAsistente("ASISTENTE_007"))
        assertEquals(999999999999999999L, QrPayload.leerAsistente("ASISTENTE_" + "9".repeat(18)))
    }

    private fun assertNull(valor: Any?, mensaje: String) = org.junit.Assert.assertNull(mensaje, valor)
}
