package com.android.syncpass.data.repository

import com.android.syncpass.data.local.AttendanceLocalDataSource
import com.android.syncpass.data.local.CatalogLocalDataSource
import com.android.syncpass.data.remote.ManagementRemoteDataSource
import com.android.syncpass.data.remote.MyAccountRemoteDataSource
import com.android.syncpass.data.remote.SyncRemoteDataSource
import com.android.syncpass.core.Coordinates
import com.android.syncpass.core.LocationProvider
import com.android.syncpass.core.network.ApiResponse
import com.android.syncpass.core.network.AttendeeCreateRequest
import com.android.syncpass.core.network.AttendeeUpdateRequest
import com.android.syncpass.core.network.AttendeeRowDto
import com.android.syncpass.core.network.EventDto
import com.android.syncpass.core.network.EventRequest
import com.android.syncpass.core.network.ManagementApi
import com.android.syncpass.core.network.MyAccountApi
import com.android.syncpass.core.network.MyProfileDto
import com.android.syncpass.core.network.ProjectDto
import com.android.syncpass.core.network.ProjectRequest
import com.android.syncpass.core.network.EventSummaryDto
import com.android.syncpass.core.network.WorkshopDto
import com.android.syncpass.data.local.AttendanceEntity
import com.android.syncpass.data.local.AttendeeEntity
import com.android.syncpass.data.local.SurveyEntity
import com.android.syncpass.data.local.SyncStatus
import com.android.syncpass.data.local.EventEntity
import com.android.syncpass.sync.SyncOutcome
import com.android.syncpass.testing.FakeAttendanceDao
import com.android.syncpass.testing.FakeCatalogDao
import com.android.syncpass.testing.FakeSurveyDao
import com.android.syncpass.testing.FakeSyncApi
import com.android.syncpass.testing.FakeScheduler
import com.android.syncpass.testing.sincronizacionDePrueba
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val SUB = "sub-monitor"

/** Los repositorios son lo único que ven los ViewModels: aquí se comprueba que ofrecen lo que necesitan. */
class RepositoriesTest {

    private lateinit var catalogoDao: FakeCatalogDao
    private lateinit var asistenciaDao: FakeAttendanceDao
    private lateinit var encuestaDao: FakeSurveyDao

    @Before
    fun preparar() {
        catalogoDao = FakeCatalogDao().apply {
            eventos[1] = EventEntity(1, 1, "Taller", "2026-11-05T15:00:00Z", 30, "Sede", -33.5, -70.6, 200)
            asistentes[340] = AttendeeEntity(340, "ASI-0001", "VECINO", "INSCRITO")
        }
        asistenciaDao = FakeAttendanceDao()
        encuestaDao = FakeSurveyDao()
    }

    private fun asistencia(uuid: String, estado: SyncStatus = SyncStatus.PENDIENTE) = AttendanceEntity(
        uuid, eventoId = 1, asistenteId = 340, marcadoEnMillis = 1_793_199_851_000L, latitud = null, longitud = null,
        usuarioSub = SUB, estadoSync = estado, motivoFallo = if (estado == SyncStatus.FALLIDO) "EVENTO_NO_ENCONTRADO" else null,
    )

    // ------------------------------------------------------------------ CatalogRepository

    @Test
    fun `el catalogo ofrece eventos, evento, asistentes y asistencias sin exponer los DAO`() = runBlocking {
        asistenciaDao.insertar(asistencia("u1"))
        val repo = CatalogRepository(CatalogLocalDataSource(catalogoDao), AttendanceLocalDataSource(asistenciaDao))

        assertEquals(listOf("Taller"), repo.observarEventos().first().map { it.evento.nombre })
        assertEquals("Taller", repo.observarEvento(1).first()?.nombre)
        assertNull(repo.observarEvento(99).first())
        assertEquals(listOf("ASI-0001"), repo.observarAsistentes().first().map { it.codigo })
        assertEquals(listOf("u1"), repo.observarAsistenciasDelEvento(1).first().map { it.asistencia.uuid })
        assertTrue(repo.observarAsistenciasDelEvento(2).first().isEmpty())
    }

    @Test
    fun `el catalogo busca una asistencia por uuid y un asistente por id`() = runBlocking {
        asistenciaDao.insertar(asistencia("u1"))
        val repo = CatalogRepository(CatalogLocalDataSource(catalogoDao), AttendanceLocalDataSource(asistenciaDao))

        assertNotNull(repo.asistencia("u1"))
        assertNull(repo.asistencia("no-existe"))
        assertEquals("ASI-0001", repo.asistente(340)?.codigo)
        assertNull(repo.asistente(1))
    }

    // ------------------------------------------------------------------ SyncRepository

    @Test
    fun `reintentar una asistencia rechazada la deja pendiente y pide el envio`() = runBlocking {
        asistenciaDao.insertar(asistencia("u1", SyncStatus.FALLIDO))
        val planificador = FakeScheduler()
        val repo = sincronizacionDePrueba(catalogoDao, asistenciaDao, planificador)

        repo.reintentar("u1", esEncuesta = false)

        assertEquals(SyncStatus.PENDIENTE, asistenciaDao.filas.getValue("u1").estadoSync)
        assertEquals(1, planificador.pedidos)
    }

    @Test
    fun `reintentar una encuesta rechazada solo toca la encuesta`() = runBlocking {
        asistenciaDao.insertar(asistencia("u1", SyncStatus.FALLIDO))
        encuestaDao.insertar(
            SurveyEntity("e1", "u1", 4, 5, null, 1_793_199_851_000L, SUB, SyncStatus.FALLIDO, "DATOS_INVALIDOS"),
        )
        val planificador = FakeScheduler()
        val repo = sincronizacionDePrueba(catalogoDao, asistenciaDao, planificador, encuestaDao)

        repo.reintentar("e1", esEncuesta = true)

        assertEquals(SyncStatus.PENDIENTE, encuestaDao.filas.getValue("e1").estadoSync)
        assertEquals("la asistencia no cambia", SyncStatus.FALLIDO, asistenciaDao.filas.getValue("u1").estadoSync)
        assertEquals(1, planificador.pedidos)
    }

    @Test
    fun `el resumen y los fallidos salen del repositorio de sincronizacion`() = runBlocking {
        asistenciaDao.insertar(asistencia("u1"))
        asistenciaDao.insertar(asistencia("u2", SyncStatus.FALLIDO).copy(asistenteId = 341))
        val repo = sincronizacionDePrueba(catalogoDao, asistenciaDao, FakeScheduler())

        val resumen = repo.observarResumen(SUB).first()

        assertEquals(1, resumen.pendientes)
        assertEquals(1, resumen.fallidos)
        assertEquals(listOf("u2"), repo.observarAsistenciasFallidas(SUB).first().map { it.uuid })
        assertTrue(repo.observarEncuestasFallidas(SUB).first().isEmpty())
    }

    @Test
    fun `sincronizar delega en el motor y solicitar envio avisa al planificador`() = runBlocking {
        val api = FakeSyncApi()
        val planificador = FakeScheduler()
        val repo = sincronizacionDePrueba(catalogoDao, asistenciaDao, planificador, api = api)

        val resultado = repo.sincronizar()
        repo.solicitarEnvio()

        assertTrue(resultado.toString(), resultado is SyncOutcome.Completed)
        assertTrue(api.llamadas.contains("catalogo"))
        assertEquals(1, planificador.pedidos)
    }

    // ------------------------------------------------------------------ LocationRepository

    @Test
    fun `la ubicacion se pide al proveedor y puede ser nula`() = runBlocking {
        val conSenal = LocationRepository(object : LocationProvider {
            override suspend fun actual() = Coordinates(-33.5, -70.6)
        })
        val sinSenal = LocationRepository(object : LocationProvider {
            override suspend fun actual(): Coordinates? = null
        })

        assertEquals(-33.5, conSenal.actual()!!.latitud, 0.0)
        assertNull(sinSenal.actual())
    }

    // ------------------------------------------------------------------ MyAccountRepository

    private class FakeMyAccount : MyAccountApi {
        val llamadas = mutableListOf<String>()

        override suspend fun perfil() = ApiResponse(true, MyProfileDto(id = 7))
        override suspend fun talleres() = ApiResponse(true, listOf(WorkshopDto(id = 1, nombre = "Uno")))
        override suspend fun inscribir(eventoId: Long): ApiResponse<Any> {
            llamadas += "inscribir:$eventoId"
            return ApiResponse(true, null)
        }

        override suspend fun cancelar(eventoId: Long): ApiResponse<Any> {
            llamadas += "cancelar:$eventoId"
            return ApiResponse(true, null)
        }
    }

    @Test
    fun `mi cuenta entrega el perfil, los talleres y gestiona la inscripcion`() = runBlocking {
        val api = FakeMyAccount()
        val repo = MyAccountRepository(MyAccountRemoteDataSource(api))

        assertEquals(7L, repo.perfil()?.id)
        assertEquals(listOf("Uno"), repo.talleres().map { it.nombre })
        repo.inscribir(1)
        repo.cancelarInscripcion(2)

        assertEquals(listOf("inscribir:1", "cancelar:2"), api.llamadas)
    }

    // ------------------------------------------------------------------ SummaryRepository

    @Test
    fun `el resumen del evento se pide al servidor con el id del evento`() = runBlocking {
        val api = FakeSyncApi().apply {
            alResumen = { ApiResponse(true, EventSummaryDto(eventoId = it, totalMarcados = 18)) }
        }

        val respuesta = SummaryRepository(SyncRemoteDataSource(api)).resumenDelEvento(12)

        assertEquals(12L, respuesta.data?.eventoId)
        assertEquals(18L, respuesta.data?.totalMarcados)
    }

    // ------------------------------------------------------------------ ManagementRepository

    private class FakeManagement : ManagementApi {
        val llamadas = mutableListOf<String>()

        private fun <T> ok(dato: T? = null): ApiResponse<T> = ApiResponse(true, dato)

        override suspend fun crearProyecto(request: ProjectRequest): ApiResponse<ProjectDto> {
            llamadas += "crearProyecto"
            return ok()
        }

        override suspend fun editarProyecto(id: Long, request: ProjectRequest): ApiResponse<ProjectDto> {
            llamadas += "editarProyecto:$id"
            return ok()
        }

        override suspend fun eliminarProyecto(id: Long): ApiResponse<Any> {
            llamadas += "eliminarProyecto:$id"
            return ok()
        }

        override suspend fun crearEvento(request: EventRequest): ApiResponse<EventDto> {
            llamadas += "crearEvento"
            return ok()
        }

        override suspend fun editarEvento(id: Long, request: EventRequest): ApiResponse<EventDto> {
            llamadas += "editarEvento:$id"
            return ok()
        }

        override suspend fun eliminarEvento(id: Long): ApiResponse<Any> {
            llamadas += "eliminarEvento:$id"
            return ok()
        }

        override suspend fun asistentes(): ApiResponse<List<AttendeeRowDto>> =
            ok(listOf(AttendeeRowDto(id = 5, codigo = "ASI-0005")))

        override suspend fun crearAsistentes(request: AttendeeCreateRequest): ApiResponse<List<AttendeeRowDto>> {
            llamadas += "crearAsistentes:${request.tipo}:${request.cantidad}"
            return ok()
        }

        override suspend fun editarAsistente(id: Long, request: AttendeeUpdateRequest): ApiResponse<AttendeeRowDto> {
            llamadas += "editarAsistente:$id:${request.tipo}"
            return ok()
        }

        override suspend fun eliminarAsistente(id: Long): ApiResponse<Any> {
            llamadas += "eliminarAsistente:$id"
            return ok()
        }
    }

    @Test
    fun `la gestion lee el catalogo del servidor sin pedir solo lo nuevo y lista asistentes`() = runBlocking {
        val sync = FakeSyncApi()
        val repo = ManagementRepository(SyncRemoteDataSource(sync), ManagementRemoteDataSource(FakeManagement()))

        assertNotNull(repo.catalogo())
        assertEquals(listOf<String?>(null), sync.desdeRecibidos)
        assertEquals(listOf("ASI-0005"), repo.asistentes().map { it.codigo })
    }

    @Test
    fun `la gestion envia cada escritura a su ruta con su id`() = runBlocking {
        val api = FakeManagement()
        val repo = ManagementRepository(SyncRemoteDataSource(FakeSyncApi()), ManagementRemoteDataSource(api))
        val proyecto = ProjectRequest("Nuevo", null, "Tecnología", "U1", "2026-11-01", null, "PLANIFICADO")
        val evento = EventRequest(1, "Taller", "2026-11-05T15:00:00Z", 30, null, "Sede", null, null, 200)

        repo.crearProyecto(proyecto)
        repo.editarProyecto(4, proyecto)
        repo.eliminarProyecto(4)
        repo.crearEvento(evento)
        repo.editarEvento(8, evento)
        repo.eliminarEvento(8)
        repo.crearAsistentes("VECINO", "INSCRITO", 3)
        repo.editarAsistente(9, "ESTUDIANTE", "INSCRITO")
        repo.eliminarAsistente(9)

        assertEquals(
            listOf(
                "crearProyecto", "editarProyecto:4", "eliminarProyecto:4",
                "crearEvento", "editarEvento:8", "eliminarEvento:8",
                "crearAsistentes:VECINO:3", "editarAsistente:9:ESTUDIANTE", "eliminarAsistente:9",
            ),
            api.llamadas,
        )
    }
}
