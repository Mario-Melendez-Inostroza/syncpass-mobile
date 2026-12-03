package com.android.syncpass.ui

import android.Manifest
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performClick
import com.android.syncpass.core.auth.UserInfo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** La app del equipo en terreno: eventos, marcación, encuesta, sincronización, perfil y quórum. */
class FieldScreensTest : ScreenTest() {

    private val coordinadora = UserInfo(SUB, "demo@example.com", "Coordinadora Demo", listOf("COORDINADOR"))
    private val monitor = UserInfo(SUB, null, null, listOf("MONITOR"))

    private fun asistencias() = runBlocking { base.asistenciaDao().pendientes(SUB) }

    @Test
    fun sinCatalogoSeExplicaComoDescargarlo() {
        iniciarSesionDe("MONITOR")
        falla("GET /api/sync/catalogo", 500)
        mostrar { AppNavigation(monitor) }

        ver("Todavía no hay eventos en este teléfono")
        tocarIcono("Sincronizar ahora")
        ver("El servidor respondió con un error")
    }

    @Test
    fun seMarcaDesdeLaListaYSeRespondeLaEncuesta() {
        iniciarSesionDe("MONITOR")
        sembrarCatalogo()
        mostrar { AppNavigation(monitor) }

        tocar("Taller de compost")
        ver("Todavía no hay asistencias registradas en este evento.")
        tocar("Permitir ubicación")
        tocar("Elegir de la lista")

        escribir("Buscar por código", "ZZZ")
        ver("Ningún código coincide")
        escribir("Buscar por código", "DEMO-00")
        tocar("DEMO-001")
        ver("¿Marcar a DEMO-001 como presente en este evento?")
        tocar("Cancelar")
        tocar("DEMO-001")
        tocar("Registrar")
        esperar("queda guardada en el teléfono") { asistencias().size == 1 }

        tocar("Responder encuesta ahora")
        ver("Elige una nota de 1 a 5 en las dos preguntas.")
        tocarIcono("¿Qué tan satisfecho quedó con el evento?: 5 de 5")
        tocarIcono("¿Qué tan útil le pareció?: 4 de 5")
        escribir("Comentarios (opcional)", "Muy claro")
        tocar("Guardar encuesta")
        esperar("la encuesta queda guardada") { runBlocking { base.encuestaDao().pendientes(SUB).size == 1 } }
    }

    @Test
    fun seDaDeAltaAUnaPersonaSinInscripcion() {
        iniciarSesionDe("MONITOR")
        sembrarCatalogo()
        mostrar { AppNavigation(monitor) }

        tocar("Taller de compost")
        tocar("Elegir de la lista")
        tocar("Agregar persona sin inscripción")
        ver("No se guarda ningún dato personal.")
        tocar("Cancelar")
        tocar("Agregar persona sin inscripción")
        tocarUltimo("Vecino")
        esperar("alta provisional creada") { runBlocking { base.catalogoDao().asistentesPendientes().size == 1 } }
        ver("Pendiente de enviar")
    }

    @Test
    fun sinPermisoDeCamaraElEscanerOfreceLaLista() {
        iniciarSesionDe("MONITOR")
        sembrarCatalogo()
        mostrar { AppNavigation(monitor) }

        tocar("Taller de compost")
        tocar("Escanear QR de asistente")
        ver("Se necesita la cámara para leer los QR")
        ver("Marcados en esta visita: 0")
        tocar("Permitir cámara")
        tocar("Elegir de la lista")
        ver("Buscar por código")
        tocarIcono("Volver")
        ver("Escanear asistente")
    }

    @Test
    fun elDetalleMuestraElEstadoDeCadaRegistro() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        iniciarSesionDe("MONITOR")
        sembrarCatalogo()
        sembrarRegistros()
        mostrar(oscuro = true) { AppNavigation(monitor) }

        tocar("Taller de compost")
        ver("Ubicación referencial activada")
        ver("Ubicación dentro del radio del evento (a 12 m)")
        ver("Rechazado")
        ver("Encuesta registrada")
        tocar("Responder encuesta")
        ver("Encuesta de valoración")
        tocar("Omitir por ahora")
        tocarIcono("Volver")
        ver("Eventos")
    }

    @Test
    fun laPestanaDeSincronizacionMuestraLosRechazadosYPermiteReintentar() {
        iniciarSesionDe("MONITOR")
        sembrarCatalogo()
        sembrarRegistros()
        mostrar { AppNavigation(monitor) }

        tocar("Sincronización")
        ver("Rechazados por el servidor")
        ver("Asistencia de DEMO-002")
        ver("Encuesta (satisfacción 5, utilidad 4)")
        tocar("Reintentar")
        esperar("vuelve a pendiente") { asistencias().size == 1 }

        falla("GET /api/sync/catalogo", 500)
        tocar("Sincronizar ahora")
        ver("El servidor respondió con un error")
    }

    @Test
    fun sincronizarEnviaLoPendiente() {
        iniciarSesionDe("MONITOR")
        sembrarCatalogo()
        runBlocking {
            base.asistenciaDao().insertar(
                com.android.syncpass.data.local.AttendanceEntity("a-1", EVENTO, 340, 1_000, null, null, SUB),
            )
        }
        responde("GET /api/sync/catalogo", """{"servidorEn":"2026-12-03T10:00:00Z"}""")
        responde("POST /api/sync/asistencias", """{"resultados":[{"indice":0,"uuid":"a-1","estado":"ACEPTADO","id":9,"estadoValidacion":"SIN_UBICACION"}]}""")
        mostrar { AppNavigation(monitor) }

        ver("1 registro(s) pendientes de enviar")
        tocar("Sincronización")
        tocar("Sincronizar ahora")
        ver("Sincronizado: se enviaron 1 registro(s) al servidor.")
        assertEquals(0, asistencias().size)
    }

    @Test
    fun elPerfilCambiaElTemaYAvisaAntesDeCerrarConPendientes() {
        iniciarSesionDe("COORDINADOR")
        sembrarCatalogo()
        runBlocking {
            base.asistenciaDao().insertar(
                com.android.syncpass.data.local.AttendanceEntity("a-1", EVENTO, 340, 1_000, null, null, SUB),
            )
        }
        mostrar { AppNavigation(coordinadora) }

        tocar("Perfil")
        ver("Coordinadora Demo")
        ver("Tienes 1 registro(s) sin enviar.")
        compose.onNode(isToggleable()).performClick()
        esperar("modo oscuro guardado") { contenedor.temaPrefs.oscuro.value }
        tocar("  Cerrar sesión")
        ver("Hay 1 registro(s) sin enviar.")
        tocarUltimo("Cerrar sesión")
        esperar("se borra la sesión") { runBlocking { tokens.tokens() } == null }
        assertEquals("los pendientes no se borran", 1, asistencias().size)
    }

    @Test
    fun elCoordinadorVeCredencialesYQuorum() {
        iniciarSesionDe("COORDINADOR")
        sembrarCatalogo()
        responde(
            "GET /api/eventos/$EVENTO/resumen",
            """{"nombre":"Taller de compost","cuposMaximos":30,"quorumMinimo":10,"quorumCumplido":false,"totalMarcados":4,
                "validas":3,"fueraDeRadio":1,"sinUbicacion":0,"encuestasRecibidas":2,"satisfaccionPromedio":4.5,"utilidadPromedio":4.0}""",
        )
        mostrar { AppNavigation(coordinadora) }

        tocarIcono("Credenciales QR de asistentes")
        ver("DEMO-003")
        ver("ASISTENTE_340")
        tocarIcono("Volver")

        tocar("Taller de compost")
        tocar("Ver quórum del evento")
        ver("4 de 30")
        ver("aún no se cumple")
        ver("4,5 / 5")

        falla("GET /api/eventos/$EVENTO/resumen", 403)
        tocarIcono("Actualizar")
        ver("No se pudo cargar el quórum")
    }

    @Test
    fun sinAsistentesLasCredencialesLoDicen() {
        iniciarSesionDe("COORDINADOR")
        mostrar { com.android.syncpass.ui.coordinator.CredentialsScreen(onAtras = {}) }

        ver("No hay asistentes en el catálogo")
    }
}
