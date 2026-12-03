package com.android.syncpass.ui

import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import com.android.syncpass.AppContainer
import com.android.syncpass.core.auth.Tokens
import com.android.syncpass.data.local.AppDatabase
import com.android.syncpass.data.local.AttendanceEntity
import com.android.syncpass.data.local.AttendeeEntity
import com.android.syncpass.data.local.EventEntity
import com.android.syncpass.data.local.ProjectEntity
import com.android.syncpass.data.local.SurveyEntity
import com.android.syncpass.data.local.SyncStatus
import com.android.syncpass.sync.SyncScheduler
import com.android.syncpass.testing.FakeSyncPrefs
import com.android.syncpass.testing.FakeTokenStorage
import com.android.syncpass.testing.jwtDePrueba
import com.android.syncpass.ui.theme.SyncPassTheme
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.ConcurrentHashMap

/**
 * Base de las pruebas de pantallas: la interfaz real de Compose sobre repositorios reales, con Room en memoria y un
 * servidor simulado en la misma máquina. No usan emulador, red externa ni la API desplegada.
 *
 * La pantalla simulada es muy alta para que las listas dibujen todas sus filas.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w411dp-h2400dp")
abstract class ScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val servidor = MockWebServer()
    private val respuestas = ConcurrentHashMap<String, Pair<Int, String>>()

    /** Peticiones recibidas, como "POST /api/proyectos". */
    val pedidos: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())

    lateinit var base: AppDatabase
    lateinit var contenedor: AppContainer
    val tokens = FakeTokenStorage()
    var enviosPedidos = 0

    @Before
    fun montar() {
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val clave = "${request.method} ${request.path.orEmpty().substringBefore('?')}"
                pedidos.add(clave)
                val (codigo, cuerpo) = respuestas[clave] ?: (200 to """{"success":true,"data":{}}""")
                return MockResponse().setResponseCode(codigo).setBody(cuerpo)
            }
        }
        servidor.start()
        base = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        contenedor = AppContainer(
            RuntimeEnvironment.getApplication(),
            urlBase = servidor.url("/").toString(),
            crearTokens = { tokens },
            crearBase = { base },
            crearPreferencias = { FakeSyncPrefs() },
            crearProgramador = {
                object : SyncScheduler {
                    override fun solicitarAhora() {
                        enviosPedidos++
                    }

                    override fun programarPeriodica() = Unit
                }
            },
        )
    }

    @After
    fun desmontar() {
        servidor.shutdown()
        base.close()
    }

    // ---------------------------------------------------------------- servidor y datos

    fun responde(ruta: String, datos: String, codigo: Int = 200) {
        respuestas[ruta] = codigo to """{"success":true,"data":$datos}"""
    }

    fun falla(ruta: String, codigo: Int, mensaje: String = "Fallo de prueba") {
        respuestas[ruta] = codigo to """{"error":"x","mensaje":"$mensaje","status":$codigo}"""
    }

    fun iniciarSesionDe(grupo: String) = runBlocking {
        val jwt = jwtDePrueba(sub = SUB, grupos = listOf(grupo))
        tokens.guardar(Tokens(jwt, jwt, "refresco"), "demo@example.com")
    }

    fun sembrarCatalogo() = runBlocking {
        base.catalogoDao().upsertProyectos(
            listOf(ProjectEntity(1, "Huertos urbanos", "Demo", "MEDIO_AMBIENTE", "UV 1", "2026-11-01", null, "EN_CURSO")),
        )
        base.catalogoDao().upsertEventos(
            listOf(EventEntity(EVENTO, 1, "Taller de compost", "2026-12-05T13:00:00Z", 30, "Sede vecinal", -33.4, -70.6, 100)),
        )
        base.catalogoDao().upsertAsistentes(
            listOf(
                AttendeeEntity(340, "DEMO-001", "VECINO", "INSCRITO"),
                AttendeeEntity(341, "DEMO-002", "ESTUDIANTE", "SIN_INSCRIPCION"),
                AttendeeEntity(342, "DEMO-003", "DOCENTE", "INSCRITO"),
            ),
        )
    }

    /** Una asistencia por cada estado, y una encuesta rechazada. */
    fun sembrarRegistros() = runBlocking {
        val dao = base.asistenciaDao()
        dao.insertar(AttendanceEntity("a-ok", EVENTO, 340, 1_000, -33.4, -70.6, SUB, SyncStatus.SINCRONIZADO, null, 1, "VALIDA", 12))
        dao.insertar(AttendanceEntity("a-mal", EVENTO, 341, 2_000, null, null, SUB, SyncStatus.FALLIDO, "CUPO_AGOTADO"))
        base.encuestaDao().insertar(SurveyEntity("e-mal", "a-ok", 5, 4, null, 3_000, SUB, SyncStatus.FALLIDO, "ASISTENCIA_NO_ENCONTRADA"))
    }

    // ---------------------------------------------------------------- interfaz

    fun mostrar(oscuro: Boolean = false, contenido: @Composable () -> Unit) {
        compose.setContent {
            SyncPassTheme(oscuro = oscuro) {
                CompositionLocalProvider(LocalContenedor provides contenedor) { contenido() }
            }
        }
    }

    fun hay(texto: String) = compose.onAllNodesWithText(texto, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** Espera a que el texto aparezca (la base y la red responden en otros hilos). */
    fun ver(texto: String) {
        compose.waitUntil("aparece «$texto»", ESPERA) { hay(texto) }
    }

    fun dejarDeVer(texto: String) {
        compose.waitUntil("desaparece «$texto»", ESPERA) { !hay(texto) }
    }

    fun esperar(que: String, condicion: () -> Boolean) {
        compose.waitUntil(que, ESPERA) {
            // Las corrutinas del hilo principal solo avanzan cuando se vacía su cola.
            shadowOf(Looper.getMainLooper()).idle()
            condicion()
        }
    }

    fun tocar(texto: String) {
        ver(texto)
        compose.onAllNodesWithText(texto).onFirst().performClick()
    }

    /** El último con ese texto: el de un diálogo abierto queda después del de la pantalla. */
    fun tocarUltimo(texto: String) {
        ver(texto)
        compose.onAllNodesWithText(texto).onLast().performClick()
    }

    fun tocarIcono(descripcion: String) {
        compose.waitUntil("icono «$descripcion»", ESPERA) {
            compose.onAllNodesWithContentDescription(descripcion).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithContentDescription(descripcion).onFirst().performClick()
    }

    fun escribir(etiqueta: String, texto: String) {
        ver(etiqueta)
        val campo = compose.onAllNodes(hasSetTextAction() and hasText(etiqueta, substring = true)).onFirst()
        runCatching { campo.performScrollTo() }
        campo.performTextClearance()
        campo.performTextInput(texto)
    }

    companion object {
        const val SUB = "sub-pruebas"
        const val EVENTO = 12L
        private const val ESPERA = 10_000L
    }
}
