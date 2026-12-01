package com.android.syncpass.core.network

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** El resumen del servidor trae el quórum mínimo y si se cumplió; la app tiene que leerlos para mostrarlos. */
class ResumenEventoDtoTest {

    private val gson = Gson()

    @Test
    fun `lee el quorum minimo y si esta cumplido`() {
        val dto = gson.fromJson(
            """{"eventoId":1,"nombre":"Taller","cuposMaximos":30,"quorumMinimo":10,"quorumCumplido":true,"totalMarcados":12}""",
            ResumenEventoDto::class.java,
        )

        assertEquals(10, dto.quorumMinimo)
        assertTrue(dto.quorumCumplido == true)
        assertEquals(12L, dto.totalMarcados)
    }

    @Test
    fun `un evento sin quorum definido llega con ambos campos nulos`() {
        val dto = gson.fromJson("""{"eventoId":1,"quorumMinimo":null,"quorumCumplido":null,"totalMarcados":3}""", ResumenEventoDto::class.java)

        assertNull(dto.quorumMinimo)
        assertNull(dto.quorumCumplido)
    }

    @Test
    fun `un servidor antiguo sin esos campos no rompe la lectura`() {
        val dto = gson.fromJson("""{"eventoId":1,"totalMarcados":3}""", ResumenEventoDto::class.java)

        assertNull(dto.quorumMinimo)
        assertFalse(dto.quorumCumplido == true)
    }
}
