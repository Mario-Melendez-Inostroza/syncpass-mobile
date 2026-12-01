package com.android.syncpass.core.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppConfigTest {

    @Test
    fun `la URL siempre termina en barra, que es lo que exige Retrofit`() {
        assertEquals("https://api.ejemplo.cl/", AppConfig.normalizarUrl("https://api.ejemplo.cl"))
        assertEquals("https://api.ejemplo.cl/", AppConfig.normalizarUrl("https://api.ejemplo.cl/"))
    }

    @Test
    fun `se descartan los espacios que se cuelan al copiar la URL en el archivo env`() {
        assertEquals("http://10.0.2.2:8080/", AppConfig.normalizarUrl("  http://10.0.2.2:8080  "))
    }

    @Test
    fun `la URL configurada para el build es una URL absoluta terminada en barra`() {
        assertTrue(AppConfig.apiBaseUrl, AppConfig.apiBaseUrl.startsWith("http"))
        assertTrue(AppConfig.apiBaseUrl.endsWith("/"))
    }
}
