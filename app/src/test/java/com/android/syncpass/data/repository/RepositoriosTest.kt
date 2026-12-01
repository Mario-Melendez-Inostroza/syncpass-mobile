package com.android.syncpass.data.repository

import com.android.syncpass.data.local.AsistenciaLocalDataSource
import com.android.syncpass.data.local.CatalogoLocalDataSource
import com.android.syncpass.data.remote.GestionRemoteDataSource
import com.android.syncpass.data.remote.MiCuentaRemoteDataSource
import com.android.syncpass.data.remote.SyncRemoteDataSource
import com.android.syncpass.core.Coordenadas
import com.android.syncpass.core.UbicacionProvider
import com.android.syncpass.core.network.ApiResponse
import com.android.syncpass.core.network.AsistenteAltaRequest
import com.android.syncpass.core.network.AsistenteEdicionRequest
import com.android.syncpass.core.network.AsistenteFilaDto
import com.android.syncpass.core.network.EventoDto
import com.android.syncpass.core.network.EventoRequest
import com.android.syncpass.core.network.GestionApi
import com.android.syncpass.core.network.MiCuentaApi
import com.android.syncpass.core.network.MiPerfilDto
import com.android.syncpass.core.network.ProyectoDto
import com.android.syncpass.core.network.ProyectoRequest
import com.android.syncpass.core.network.ResumenEventoDto
import com.android.syncpass.core.network.TallerDto
import com.android.syncpass.data.local.AsistenciaEntity
import com.android.syncpass.data.local.AsistenteEntity
import com.android.syncpass.data.local.EncuestaEntity
import com.android.syncpass.data.local.EstadoSync
import com.android.syncpass.data.local.EventoEntity
import com.android.syncpass.sync.ResultadoSync
import com.android.syncpass.testing.FakeAsistenciaDao
import com.android.syncpass.testing.FakeCatalogoDao
import com.android.syncpass.testing.FakeEncuestaDao
import com.android.syncpass.testing.FakeSyncApi
import com.android.syncpass.testing.PlanificadorFalso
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
class RepositoriosTest {

    private lateinit var catalogoDao: FakeCatalogoDao
    private lateinit var asistenciaDao: FakeAsistenciaDao
    private lateinit var encuestaDao: FakeEncuestaDao

    @Before
    fun preparar() {
        catalogoDao = FakeCatalogoDao().apply {
            eventos[1] = EventoEntity(1, 1, "Taller", "2026-11-05T15:00:00Z", 30, "Sede", -33.5, -70.6, 200)
            asistentes[340] = AsistenteEntity(340, "ASI-0001", "VECINO", "INSCRITO")
        }
        asistenciaDao = FakeAsistenciaDao()
        encuestaDao = FakeEncuestaDao()
    }

    private fun asistencia(uuid: String, estado: EstadoSync = EstadoSync.PENDIENTE) = AsistenciaEntity(
        uuid, eventoId = 1, asistenteId = 340, marcadoEnMillis = 1_793_199_851_000L, latitud = null, longitud = null,
        usuarioSub = SUB, estadoSync = estado, motivoFallo = if (estado == EstadoSync.FALLIDO) "EVENTO_NO_ENCONTRADO" else null,
    )

    // ------------------------------------------------------------------ CatalogoRepository

    @Test
    fun `el catalogo ofrece eventos, evento, asistentes y asistencias sin exponer los DAO`() = runBlocking {
        asistenciaDao.insertar(asistencia("u1"))
        val repo = CatalogoRepository(CatalogoLocalDataSource(catalogoDao), AsistenciaLocalDataSource(asistenciaDao))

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
        val repo = CatalogoRepository(CatalogoLocalDataSource(catalogoDao), AsistenciaLocalDataSource(asistenciaDao))

        assertNotNull(repo.asistencia("u1"))
        assertNull(repo.asistencia("no-existe"))
        assertEquals("ASI-0001", repo.asistente(340)?.codigo)
        assertNull(repo.asistente(1))
    }

    // ------------------------------------------------------------------ SincronizacionRepository

    @Test
    fun `reintentar una asistencia rechazada la deja pendiente y pide el envio`() = runBlocking {
        asistenciaDao.insertar(asistencia("u1", EstadoSync.FALLIDO))
        val planificador = PlanificadorFalso()
        val repo = sincronizacionDePrueba(catalogoDao, asistenciaDao, planificador)

        repo.reintentar("u1", esEncuesta = false)

        assertEquals(EstadoSync.PENDIENTE, asistenciaDao.filas.getValue("u1").estadoSync)
        assertEquals(1, planificador.pedidos)
    }

    @Test
    fun `reintentar una encuesta rechazada solo toca la encuesta`() = runBlocking {
        asistenciaDao.insertar(asistencia("u1", EstadoSync.FALLIDO))
        encuestaDao.insertar(
            EncuestaEntity("e1", "u1", 4, 5, null, 1_793_199_851_000L, SUB, EstadoSync.FALLIDO, "DATOS_INVALIDOS"),
        )
        val planificador = PlanificadorFalso()
        val repo = sincronizacionDePrueba(catalogoDao, asistenciaDao, planificador, encuestaDao)

        repo.reintentar("e1", esEncuesta = true)

        assertEquals(EstadoSync.PENDIENTE, encuestaDao.filas.getValue("e1").estadoSync)
        assertEquals("la asistencia no cambia", EstadoSync.FALLIDO, asistenciaDao.filas.getValue("u1").estadoSync)
        assertEquals(1, planificador.pedidos)
    }

    @Test
    fun `el resumen y los fallidos salen del repositorio de sincronizacion`() = runBlocking {
        asistenciaDao.insertar(asistencia("u1"))
        asistenciaDao.insertar(asistencia("u2", EstadoSync.FALLIDO).copy(asistenteId = 341))
        val repo = sincronizacionDePrueba(catalogoDao, asistenciaDao, PlanificadorFalso())

        val resumen = repo.observarResumen(SUB).first()

        assertEquals(1, resumen.pendientes)
        assertEquals(1, resumen.fallidos)
        assertEquals(listOf("u2"), repo.observarAsistenciasFallidas(SUB).first().map { it.uuid })
        assertTrue(repo.observarEncuestasFallidas(SUB).first().isEmpty())
    }

    @Test
    fun `sincronizar delega en el motor y solicitar envio avisa al planificador`() = runBlocking {
        val api = FakeSyncApi()
        val planificador = PlanificadorFalso()
        val repo = sincronizacionDePrueba(catalogoDao, asistenciaDao, planificador, api = api)

        val resultado = repo.sincronizar()
        repo.solicitarEnvio()

        assertTrue(resultado.toString(), resultado is ResultadoSync.Completa)
        assertTrue(api.llamadas.contains("catalogo"))
        assertEquals(1, planificador.pedidos)
    }

    // ------------------------------------------------------------------ UbicacionRepository

    @Test
    fun `la ubicacion se pide al proveedor y puede ser nula`() = runBlocking {
        val conSenal = UbicacionRepository(object : UbicacionProvider {
            override suspend fun actual() = Coordenadas(-33.5, -70.6)
        })
        val sinSenal = UbicacionRepository(object : UbicacionProvider {
            override suspend fun actual(): Coordenadas? = null
        })

        assertEquals(-33.5, conSenal.actual()!!.latitud, 0.0)
        assertNull(sinSenal.actual())
    }

    // ------------------------------------------------------------------ MiCuentaRepository

    private class MiCuentaFalsa : MiCuentaApi {
        val llamadas = mutableListOf<String>()

        override suspend fun perfil() = ApiResponse(true, MiPerfilDto(id = 7))
        override suspend fun talleres() = ApiResponse(true, listOf(TallerDto(id = 1, nombre = "Uno")))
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
        val api = MiCuentaFalsa()
        val repo = MiCuentaRepository(MiCuentaRemoteDataSource(api))

        assertEquals(7L, repo.perfil()?.id)
        assertEquals(listOf("Uno"), repo.talleres().map { it.nombre })
        repo.inscribir(1)
        repo.cancelarInscripcion(2)

        assertEquals(listOf("inscribir:1", "cancelar:2"), api.llamadas)
    }

    // ------------------------------------------------------------------ ResumenRepository

    @Test
    fun `el resumen del evento se pide al servidor con el id del evento`() = runBlocking {
        val api = FakeSyncApi().apply {
            alResumen = { ApiResponse(true, ResumenEventoDto(eventoId = it, totalMarcados = 18)) }
        }

        val respuesta = ResumenRepository(SyncRemoteDataSource(api)).resumenDelEvento(12)

        assertEquals(12L, respuesta.data?.eventoId)
        assertEquals(18L, respuesta.data?.totalMarcados)
    }

    // ------------------------------------------------------------------ GestionRepository

    private class GestionFalsa : GestionApi {
        val llamadas = mutableListOf<String>()

        private fun <T> ok(dato: T? = null): ApiResponse<T> = ApiResponse(true, dato)

        override suspend fun crearProyecto(request: ProyectoRequest): ApiResponse<ProyectoDto> {
            llamadas += "crearProyecto"
            return ok()
        }

        override suspend fun editarProyecto(id: Long, request: ProyectoRequest): ApiResponse<ProyectoDto> {
            llamadas += "editarProyecto:$id"
            return ok()
        }

        override suspend fun eliminarProyecto(id: Long): ApiResponse<Any> {
            llamadas += "eliminarProyecto:$id"
            return ok()
        }

        override suspend fun crearEvento(request: EventoRequest): ApiResponse<EventoDto> {
            llamadas += "crearEvento"
            return ok()
        }

        override suspend fun editarEvento(id: Long, request: EventoRequest): ApiResponse<EventoDto> {
            llamadas += "editarEvento:$id"
            return ok()
        }

        override suspend fun eliminarEvento(id: Long): ApiResponse<Any> {
            llamadas += "eliminarEvento:$id"
            return ok()
        }

        override suspend fun asistentes(): ApiResponse<List<AsistenteFilaDto>> =
            ok(listOf(AsistenteFilaDto(id = 5, codigo = "ASI-0005")))

        override suspend fun crearAsistentes(request: AsistenteAltaRequest): ApiResponse<List<AsistenteFilaDto>> {
            llamadas += "crearAsistentes:${request.tipo}:${request.cantidad}"
            return ok()
        }

        override suspend fun editarAsistente(id: Long, request: AsistenteEdicionRequest): ApiResponse<AsistenteFilaDto> {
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
        val repo = GestionRepository(SyncRemoteDataSource(sync), GestionRemoteDataSource(GestionFalsa()))

        assertNotNull(repo.catalogo())
        assertEquals(listOf<String?>(null), sync.desdeRecibidos)
        assertEquals(listOf("ASI-0005"), repo.asistentes().map { it.codigo })
    }

    @Test
    fun `la gestion envia cada escritura a su ruta con su id`() = runBlocking {
        val api = GestionFalsa()
        val repo = GestionRepository(SyncRemoteDataSource(FakeSyncApi()), GestionRemoteDataSource(api))
        val proyecto = ProyectoRequest("Nuevo", null, "Tecnología", "U1", "2026-11-01", null, "PLANIFICADO")
        val evento = EventoRequest(1, "Taller", "2026-11-05T15:00:00Z", 30, null, "Sede", null, null, 200)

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
