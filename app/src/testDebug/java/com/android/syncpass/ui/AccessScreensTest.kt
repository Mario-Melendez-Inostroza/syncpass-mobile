package com.android.syncpass.ui

import com.android.syncpass.core.auth.UserInfo
import com.android.syncpass.testing.jwtDePrueba
import com.android.syncpass.ui.attendee.AttendeeNavigation
import com.android.syncpass.ui.attendee.SignUpScreen
import com.android.syncpass.ui.login.LoginScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Inicio de sesión, registro y portal del asistente. */
class AccessScreensTest : ScreenTest() {

    private val asistente = UserInfo(SUB, "demo@example.com", "Asistente Demo", listOf("ASISTENTE"))

    @Test
    fun elLoginValidaMuestraElErrorDelServidorYEntra() {
        var quiereCuenta = false
        mostrar { LoginScreen(onCrearCuenta = { quiereCuenta = true }) }

        tocarUltimo("Iniciar sesión")
        ver("Escribe tu correo y tu contraseña.")

        falla("POST /api/auth/login", 401, "Credenciales inválidas")
        escribir("Correo", "demo@example.com")
        escribir("Contraseña", "clave-de-prueba")
        tocarIcono("Mostrar contraseña")
        tocarIcono("Ocultar contraseña")
        tocarUltimo("Iniciar sesión")
        esperar("se llama al servidor") { "POST /api/auth/login" in pedidos }
        dejarDeVer("Escribe tu correo y tu contraseña.")
        assertNull(runBlocking { tokens.tokens() })

        val jwt = jwtDePrueba(grupos = listOf("MONITOR"))
        responde("POST /api/auth/login", """{"accessToken":"$jwt","idToken":"$jwt","refreshToken":"r"}""")
        compose.waitForIdle()
        tocarUltimo("Iniciar sesión")
        esperar("quedan los tokens guardados") { runBlocking { tokens.tokens() } != null }

        tocar("Soy asistente · Crear mi cuenta")
        esperar("pide crear cuenta") { quiereCuenta }
    }

    @Test
    fun elRegistroValidaYCreaLaCuenta() {
        var volvio = false
        mostrar(oscuro = true) { SignUpScreen(onVolver = { volvio = true }) }

        tocar("Crear cuenta")
        ver("Escribe un correo válido.")
        escribir("Correo", "nuevo@example.com")
        escribir("Contraseña", "corta")
        tocar("Crear cuenta")
        ver("La contraseña debe tener al menos 8 caracteres.")

        tocar("  Docente")
        escribir("Contraseña", "suficiente-123")
        falla("POST /api/auth/registro-asistente", 409, "Ese correo ya tiene cuenta")
        tocar("Crear cuenta")
        ver("Ese correo ya tiene cuenta")

        val jwt = jwtDePrueba(grupos = listOf("ASISTENTE"))
        responde("POST /api/auth/registro-asistente", "{}", 201)
        responde("POST /api/auth/login", """{"accessToken":"$jwt","idToken":"$jwt","refreshToken":"r"}""")
        tocar("Crear cuenta")
        esperar("entra con la cuenta nueva") { runBlocking { tokens.tokens() } != null }
        assertNotNull(runBlocking { tokens.tokens() })

        tocar("Ya tengo cuenta · Iniciar sesión")
        esperar("vuelve") { volvio }
    }

    @Test
    fun elAsistenteSeInscribeVeSuCredencialYSuPerfil() {
        iniciarSesionDe("ASISTENTE")
        responde(
            "GET /api/mi/talleres",
            """[{"id":1,"nombre":"Taller libre","proyecto":"Huertos","fechaHoraProgramada":"2026-12-05T13:00:00Z","recinto":"Sede","cuposDisponibles":5,"inscrito":false},
                {"id":2,"nombre":"Taller inscrito","proyecto":"Huertos","fechaHoraProgramada":"2026-12-06T13:00:00Z","inscrito":true},
                {"id":3,"nombre":"Taller lleno","proyecto":"Huertos","cuposDisponibles":0,"inscrito":false}]""",
        )
        responde("GET /api/mi/perfil", """{"id":340,"codigo":"DEMO-001","tipo":"VECINO"}""")
        mostrar { AttendeeNavigation(asistente) }

        ver("Taller libre")
        ver("Sin cupos disponibles")
        ver("Sin límite de cupos")
        tocar("Inscribirme")
        ver("Quedaste inscrito en Taller libre")

        falla("DELETE /api/mi/talleres/2/inscripcion", 409, "Ya no se puede cancelar")
        tocar("Cancelar inscripción")
        ver("Ya no se puede cancelar")
        tocarIcono("Actualizar")

        tocar("Mi credencial")
        ver("DEMO-001")
        ver("Muéstraselo al monitor")

        tocar("Perfil")
        ver("Asistente Demo")
        tocar("  Cerrar sesión")
        ver("¿Cerrar sesión?")
        tocar("Cancelar")
        tocar("  Cerrar sesión")
        tocarUltimo("Cerrar sesión")
        esperar("se borra la sesión") { runBlocking { tokens.tokens() } == null }
    }

    @Test
    fun elPortalDelAsistenteExplicaLosFallosDelServidor() {
        iniciarSesionDe("ASISTENTE")
        falla("GET /api/mi/talleres", 500)
        falla("GET /api/mi/perfil", 500)
        mostrar { AttendeeNavigation(asistente) }

        ver("No se pudieron cargar los talleres")
        tocar("Mi credencial")
        ver("No se pudo cargar tu credencial")
    }

    @Test
    fun sinTalleresSeAvisa() {
        iniciarSesionDe("ASISTENTE")
        responde("GET /api/mi/talleres", "[]")
        mostrar { AttendeeNavigation(asistente) }

        ver("Todavía no hay talleres próximos")
    }
}
