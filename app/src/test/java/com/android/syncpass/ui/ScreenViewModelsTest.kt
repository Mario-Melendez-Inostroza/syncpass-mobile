package com.android.syncpass.ui

import com.android.syncpass.data.local.AttendanceLocalDataSource
import com.android.syncpass.data.local.CatalogLocalDataSource
import com.android.syncpass.data.local.SurveyLocalDataSource
import com.android.syncpass.data.remote.MyAccountRemoteDataSource
import com.android.syncpass.core.auth.AuthRepository
import com.android.syncpass.core.auth.Tokens
import com.android.syncpass.core.network.NetworkFactory
import com.android.syncpass.core.network.WorkshopDto
import com.android.syncpass.data.local.AttendanceEntity
import com.android.syncpass.data.local.AttendeeEntity
import com.android.syncpass.data.local.SurveyEntity
import com.android.syncpass.data.local.SyncStatus
import com.android.syncpass.data.local.EventEntity
import com.android.syncpass.data.repository.MyAccountRepository
import com.android.syncpass.data.repository.CheckInRepository
import com.android.syncpass.testing.FakeAttendanceDao
import com.android.syncpass.testing.FakeCatalogDao
import com.android.syncpass.testing.FakeSurveyDao
import com.android.syncpass.testing.FakeMyAccountApi
import com.android.syncpass.testing.FakeTokenStorage
import com.android.syncpass.testing.MainDispatcherRule
import com.android.syncpass.testing.FakeScheduler
import com.android.syncpass.testing.FixedClock
import com.android.syncpass.testing.SequentialUuid
import com.android.syncpass.testing.catalogoRepositoryDePrueba
import com.android.syncpass.testing.jwtDePrueba
import com.android.syncpass.testing.sincronizacionDePrueba
import com.android.syncpass.ui.attendee.CredentialViewModel
import com.android.syncpass.ui.attendee.SignUpViewModel
import com.android.syncpass.ui.attendee.WorkshopsViewModel
import com.android.syncpass.ui.coordinator.CredentialsViewModel
import com.android.syncpass.ui.survey.SurveyViewModel
import com.android.syncpass.ui.events.EventDetailViewModel
import com.android.syncpass.ui.events.EventsViewModel
import com.android.syncpass.ui.profile.ProfileViewModel
import com.android.syncpass.ui.sync.SyncViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

/**
 * Lógica de las pantallas que no cubría ViewModelsTest: registro y cuenta del asistente, eventos, encuesta,
 * perfil y sincronización. Todo con dobles en memoria, sin emulador y sin red real.
 */
class ScreenViewModelsTest {

    @get:Rule
    val principal = MainDispatcherRule()

    private val sub = "sub-monitor"
    private lateinit var catalogoDao: FakeCatalogDao
    private lateinit var asistenciaDao: FakeAttendanceDao
    private lateinit var encuestaDao: FakeSurveyDao
    private lateinit var planificador: FakeScheduler
    private var servidor: MockWebServer? = null

    @Before
    fun preparar() {
        catalogoDao = FakeCatalogDao().apply {
            eventos[1] = EventEntity(1, 1, "Taller", "2026-11-05T15:00:00Z", 30, "Sede", -33.5, -70.6, 200)
            asistentes[340] = AttendeeEntity(340, "ASI-0001", "VECINO", "INSCRITO")
            asistentes[341] = AttendeeEntity(341, "ASI-0002", "ESTUDIANTE", "INSCRITO")
        }
        asistenciaDao = FakeAttendanceDao()
        encuestaDao = FakeSurveyDao()
        planificador = FakeScheduler()
    }

    @After
    fun cerrar() {
        servidor?.shutdown()
    }

    // ------------------------------------------------------------------ ayudas

    private fun catalogo() = catalogoRepositoryDePrueba(catalogoDao, asistenciaDao)

    private fun sincronizacion() = sincronizacionDePrueba(catalogoDao, asistenciaDao, planificador, encuestaDao, sub = sub)

    private fun registro() = CheckInRepository(CatalogLocalDataSource(catalogoDao), AttendanceLocalDataSource(asistenciaDao), SurveyLocalDataSource(encuestaDao), FixedClock(), SequentialUuid())

    /** Los flujos con `stateIn(WhileSubscribed)` solo calculan mientras alguien los observa. */
    private fun <T> StateFlow<T>.activar(): Job = CoroutineScope(Dispatchers.Unconfined).launch { collect { } }

    private fun <T> esperar(bloque: suspend () -> T): T = runBlocking { withTimeout(10_000) { bloque() } }

    private fun autenticacion(storage: FakeTokenStorage): AuthRepository {
        val abierto = MockWebServer().apply { start() }
        servidor = abierto
        val red = NetworkFactory(abierto.url("/").toString(), storage, depurar = false)
        return AuthRepository(red.authApi, red.sesionApi, storage)
    }

    private fun json(codigo: Int, cuerpo: String) =
        MockResponse().setResponseCode(codigo).setHeader("Content-Type", "application/json").setBody(cuerpo)

    private fun error409(mensaje: String) =
        HttpException(Response.error<Any>(409, """{"error":"CONFLICTO","mensaje":"$mensaje","status":409}""".toResponseBody()))

    private fun asistencia(uuid: String, asistente: Long = 340, estado: SyncStatus = SyncStatus.PENDIENTE, motivo: String? = null) =
        AttendanceEntity(
            uuid, eventoId = 1, asistenteId = asistente, marcadoEnMillis = 1_793_199_851_000L, latitud = null, longitud = null,
            usuarioSub = sub, estadoSync = estado, motivoFallo = motivo,
        )

    // ------------------------------------------------------------------ registro del asistente

    @Test
    fun `el registro rechaza un correo sin arroba o una contrasena corta sin llamar al servidor`() {
        val vm = SignUpViewModel(autenticacion(FakeTokenStorage()))

        vm.onEmail("no-es-un-correo")
        vm.onPassword("Clave-de-prueba-1!")
        vm.crear()
        assertTrue(vm.ui.value.error!!.contains("correo"))

        vm.onEmail("asistente.demo@example.com")
        vm.onPassword("corta")
        vm.crear()
        assertTrue(vm.ui.value.error!!.contains("8 caracteres"))
        assertEquals(0, servidor!!.requestCount)
    }

    @Test
    fun `escribir en el registro borra el error y elegir tipo lo cambia`() {
        val vm = SignUpViewModel(autenticacion(FakeTokenStorage()))
        vm.crear()
        assertNotNull(vm.ui.value.error)

        vm.onTipo("ESTUDIANTE")

        assertNull(vm.ui.value.error)
        assertEquals("ESTUDIANTE", vm.ui.value.tipo)
    }

    @Test
    fun `si el servidor rechaza el registro se muestra su motivo y se conserva la contrasena`() {
        val vm = SignUpViewModel(autenticacion(FakeTokenStorage()))
        servidor!!.enqueue(json(409, """{"error":"CONFLICTO","mensaje":"Ese correo ya tiene una cuenta","status":409}"""))
        vm.onEmail("asistente.demo@example.com")
        vm.onPassword("Clave-de-prueba-1!")

        vm.crear()
        esperar { vm.ui.first { !it.cargando && it.error != null } }

        assertEquals("Ese correo ya tiene una cuenta", vm.ui.value.error)
        assertEquals("Clave-de-prueba-1!", vm.ui.value.password)
    }

    @Test
    fun `una cuenta nueva inicia sesion sola y limpia la contrasena`() {
        val storage = FakeTokenStorage()
        val vm = SignUpViewModel(autenticacion(storage))
        servidor!!.enqueue(json(200, """{"success":true,"data":{"id":5}}"""))
        servidor!!.enqueue(
            json(
                200,
                """{"success":true,"data":{"accessToken":"a","idToken":"${jwtDePrueba(grupos = listOf("ASISTENTE"))}","refreshToken":"r"}}""",
            ),
        )
        vm.onEmail("asistente.demo@example.com")
        vm.onPassword("Clave-de-prueba-1!")

        vm.crear()
        esperar { vm.ui.first { !it.cargando && it.password.isEmpty() } }

        assertNull(vm.ui.value.error)
        assertNotNull(runBlocking { storage.tokens() })
    }

    // ------------------------------------------------------------------ talleres y credencial del asistente

    private val taller = WorkshopDto(id = 1, nombre = "Uno", inscrito = false, cuposDisponibles = 5)

    @Test
    fun `los talleres se cargan al abrir la pantalla`() {
        val api = FakeMyAccountApi().apply { talleres = listOf(taller) }

        val vm = WorkshopsViewModel(MyAccountRepository(MyAccountRemoteDataSource(api)))

        assertFalse(vm.ui.value.cargando)
        assertEquals(listOf("Uno"), vm.ui.value.talleres.map { it.nombre })
        assertNull(vm.ui.value.error)
    }

    @Test
    fun `sin conexion los talleres avisan y se pueden recargar`() {
        val api = FakeMyAccountApi().apply { falloDeLectura = IOException("sin red") }
        val vm = WorkshopsViewModel(MyAccountRepository(MyAccountRemoteDataSource(api)))
        assertTrue(vm.ui.value.error!!.contains("Sin conexión"))

        api.falloDeLectura = null
        api.talleres = listOf(taller)
        vm.cargar()

        assertNull(vm.ui.value.error)
        assertEquals(1, vm.ui.value.talleres.size)
    }

    @Test
    fun `inscribirse avisa, recarga la lista y no queda ocupado`() {
        val api = FakeMyAccountApi().apply { talleres = listOf(taller) }
        val vm = WorkshopsViewModel(MyAccountRepository(MyAccountRemoteDataSource(api)))

        vm.cambiarInscripcion(taller)

        assertEquals(listOf("talleres", "inscribir:1", "talleres"), api.llamadas)
        assertTrue(vm.ui.value.aviso!!.contains("Quedaste inscrito en Uno"))
        assertNull(vm.ui.value.trabajando)
    }

    @Test
    fun `quien ya esta inscrito cancela su inscripcion`() {
        val inscrito = taller.copy(inscrito = true)
        val api = FakeMyAccountApi().apply { talleres = listOf(inscrito) }
        val vm = WorkshopsViewModel(MyAccountRepository(MyAccountRemoteDataSource(api)))

        vm.cambiarInscripcion(inscrito)

        assertTrue(api.llamadas.contains("cancelar:1"))
        assertEquals("Inscripción cancelada.", vm.ui.value.aviso)
    }

    @Test
    fun `un 409 sin cupos muestra el motivo del servidor tal cual`() {
        val api = FakeMyAccountApi().apply {
            talleres = listOf(taller)
            falloDeEscritura = error409("No quedan cupos")
        }
        val vm = WorkshopsViewModel(MyAccountRepository(MyAccountRemoteDataSource(api)))

        vm.cambiarInscripcion(taller)

        assertEquals("No quedan cupos", vm.ui.value.aviso)
        vm.avisoMostrado()
        assertNull(vm.ui.value.aviso)
    }

    @Test
    fun `la credencial carga el perfil y avisa si falla`() {
        val api = FakeMyAccountApi()
        val vm = CredentialViewModel(MyAccountRepository(MyAccountRemoteDataSource(api)))
        assertEquals(7L, vm.ui.value.perfil?.id)
        assertFalse(vm.ui.value.cargando)

        api.falloDeLectura = IOException("sin red")
        vm.cargar()

        assertNull(vm.ui.value.perfil)
        assertTrue(vm.ui.value.error!!.contains("Sin conexión"))
    }

    // ------------------------------------------------------------------ credenciales QR del coordinador

    @Test
    fun `las credenciales QR dejan fuera a las personas provisionales`() {
        catalogoDao.asistentes[-1] = AttendeeEntity(-1, "NUEVO-ABC123", "VECINO", "SIN_INSCRIPCION")
        val vm = CredentialsViewModel(catalogo())
        vm.asistentes.activar()

        assertEquals(listOf(340L, 341L), vm.asistentes.value.map { it.id }.sorted())
    }

    // ------------------------------------------------------------------ eventos

    @Test
    fun `la lista de eventos muestra el catalogo y cuanto hay pendiente de enviar`() {
        runBlocking { asistenciaDao.insertar(asistencia("u1")) }
        val vm = EventsViewModel(catalogo(), sincronizacion(), sub)
        vm.ui.activar()

        assertEquals(listOf("Taller"), vm.ui.value.eventos.map { it.evento.nombre })
        assertEquals(1, vm.ui.value.resumen.pendientes)
        assertFalse(vm.ui.value.sincronizando)
    }

    @Test
    fun `sincronizar a mano avisa el resultado y no deja el boton ocupado`() {
        val vm = EventsViewModel(catalogo(), sincronizacion(), sub)
        val mensajes = mutableListOf<String>()
        CoroutineScope(Dispatchers.Unconfined).launch { vm.mensajes.collect { mensajes += it } }
        vm.ui.activar()

        vm.sincronizarAhora()

        assertEquals(listOf("Todo está al día."), mensajes)
        assertFalse(vm.ui.value.sincronizando)
    }

    @Test
    fun `el detalle del evento muestra el evento y sus marcaciones`() {
        runBlocking { asistenciaDao.insertar(asistencia("u1")) }
        val vm = EventDetailViewModel(1, catalogo())
        vm.ui.activar()

        assertTrue(vm.ui.value.cargado)
        assertEquals("Taller", vm.ui.value.evento?.nombre)
        assertEquals(listOf("u1"), vm.ui.value.asistencias.map { it.asistencia.uuid })
    }

    @Test
    fun `un evento que no existe se informa como cargado y vacio`() {
        val vm = EventDetailViewModel(99, catalogo())
        vm.ui.activar()

        assertTrue(vm.ui.value.cargado)
        assertNull(vm.ui.value.evento)
    }

    // ------------------------------------------------------------------ encuesta

    private fun encuestaVm(asistenciaUuid: String = "u1") =
        SurveyViewModel(asistenciaUuid, sub, registro(), catalogo(), sincronizacion())

    @Test
    fun `la encuesta muestra el codigo del asistente al que se evalua`() {
        runBlocking { asistenciaDao.insertar(asistencia("u1")) }

        val vm = encuestaVm()

        assertTrue(vm.ui.value.cargado)
        assertTrue(vm.ui.value.existe)
        assertEquals("ASI-0001", vm.ui.value.asistenteCodigo)
    }

    @Test
    fun `una encuesta de una asistencia que no existe lo informa`() {
        val vm = encuestaVm("no-existe")

        assertTrue(vm.ui.value.cargado)
        assertFalse(vm.ui.value.existe)
    }

    @Test
    fun `la encuesta incompleta no se guarda`() {
        runBlocking { asistenciaDao.insertar(asistencia("u1")) }
        val vm = encuestaVm()
        var terminado = false
        vm.onSatisfaccion(5) // falta la utilidad

        vm.guardar { terminado = true }

        assertFalse(terminado)
        assertTrue(encuestaDao.filas.isEmpty())
        assertFalse(vm.ui.value.completa)
    }

    @Test
    fun `una encuesta completa se guarda en el telefono, pide enviar y cierra la pantalla`() {
        runBlocking { asistenciaDao.insertar(asistencia("u1")) }
        val vm = encuestaVm()
        var terminado = false
        vm.onSatisfaccion(5)
        vm.onUtilidad(4)
        vm.onComentarios("  Muy buen taller  ")

        vm.guardar { terminado = true }

        assertTrue(terminado)
        val guardada = encuestaDao.filas.values.single()
        assertEquals(5, guardada.satisfaccion)
        assertEquals(4, guardada.utilidad)
        assertEquals("Muy buen taller", guardada.comentarios)
        assertEquals(1, planificador.pedidos)
    }

    @Test
    fun `responder dos veces la misma encuesta avisa que ya existe`() {
        runBlocking { asistenciaDao.insertar(asistencia("u1")) }
        val primera = encuestaVm()
        primera.onSatisfaccion(4)
        primera.onUtilidad(4)
        primera.guardar {}

        val segunda = encuestaVm()
        segunda.onSatisfaccion(3)
        segunda.onUtilidad(3)
        segunda.guardar { error("no debe cerrar") }

        assertTrue(segunda.ui.value.yaRespondida)
        assertTrue(segunda.ui.value.error!!.contains("ya tiene una encuesta"))
        assertEquals(1, encuestaDao.filas.size)
    }

    @Test
    fun `los comentarios de la encuesta se limitan al maximo del servidor`() {
        runBlocking { asistenciaDao.insertar(asistencia("u1")) }
        val vm = encuestaVm()

        vm.onComentarios("x".repeat(CheckInRepository.MAX_COMENTARIO + 500))

        assertEquals(CheckInRepository.MAX_COMENTARIO, vm.ui.value.comentarios.length)
    }

    // ------------------------------------------------------------------ perfil

    @Test
    fun `el perfil resume lo pendiente y lo rechazado del usuario`() {
        runBlocking {
            asistenciaDao.insertar(asistencia("u1"))
            asistenciaDao.insertar(asistencia("u2", asistente = 341, estado = SyncStatus.FALLIDO, motivo = "DATOS_INVALIDOS"))
        }
        val vm = ProfileViewModel(sub, sincronizacion(), autenticacion(FakeTokenStorage()))
        vm.resumen.activar()

        assertEquals(1, vm.resumen.value.pendientes)
        assertEquals(1, vm.resumen.value.fallidos)
    }

    @Test
    fun `cerrar sesion borra los tokens y deja intactos los registros pendientes`() {
        runBlocking { asistenciaDao.insertar(asistencia("u1")) }
        val storage = FakeTokenStorage(Tokens("a", jwtDePrueba(), "r"))
        val auth = autenticacion(storage)
        servidor!!.enqueue(json(200, """{"success":true}"""))
        val vm = ProfileViewModel(sub, sincronizacion(), auth)

        vm.cerrarSesion()
        esperar { storage.sesionActiva().first { !it } }

        assertNull(runBlocking { storage.tokens() })
        assertEquals("el registro pendiente no se borra", 1, asistenciaDao.filas.size)
    }

    // ------------------------------------------------------------------ sincronización

    @Test
    fun `la pantalla de sincronizacion explica por que el servidor rechazo cada registro`() {
        runBlocking {
            asistenciaDao.insertar(asistencia("u1", estado = SyncStatus.FALLIDO, motivo = "EVENTO_NO_ENCONTRADO"))
            asistenciaDao.insertar(asistencia("ok", asistente = 341))
            encuestaDao.insertar(
                SurveyEntity("e1", "u1", 4, 5, null, 1_793_199_860_000L, sub, SyncStatus.FALLIDO, "DATOS_INVALIDOS: utilidad"),
            )
        }
        val vm = SyncViewModel(sub, catalogo(), sincronizacion())
        vm.ui.activar()

        val fallidos = vm.ui.value.fallidos
        assertEquals(2, fallidos.size)
        assertEquals("Asistencia de ASI-0001", fallidos[0].titulo)
        assertEquals("El evento no existe en el servidor.", fallidos[0].motivo)
        assertTrue(fallidos[1].esEncuesta)
        assertTrue(fallidos[1].titulo.contains("satisfacción 4, utilidad 5"))
        assertTrue(fallidos[1].motivo.contains("utilidad"))
        assertEquals(1, vm.ui.value.resumen.pendientes)
    }

    @Test
    fun `reintentar un rechazado lo deja pendiente y pide el envio`() {
        runBlocking { asistenciaDao.insertar(asistencia("u1", estado = SyncStatus.FALLIDO, motivo = "EVENTO_NO_ENCONTRADO")) }
        val vm = SyncViewModel(sub, catalogo(), sincronizacion())
        vm.ui.activar()

        vm.reintentar(vm.ui.value.fallidos.single())

        assertEquals(SyncStatus.PENDIENTE, asistenciaDao.filas.getValue("u1").estadoSync)
        assertEquals(1, planificador.pedidos)
    }

    @Test
    fun `sincronizar desde la pestana avisa el resultado`() {
        val vm = SyncViewModel(sub, catalogo(), sincronizacion())
        val mensajes = mutableListOf<String>()
        CoroutineScope(Dispatchers.Unconfined).launch { vm.mensajes.collect { mensajes += it } }
        vm.ui.activar()

        vm.sincronizarAhora()

        assertEquals(listOf("Todo está al día."), mensajes)
    }
}
