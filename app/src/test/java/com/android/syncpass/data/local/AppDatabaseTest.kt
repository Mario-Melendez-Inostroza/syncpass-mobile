package com.android.syncpass.data.local

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Las consultas SQL de los DAO contra una base Room real en memoria. Las demás pruebas usan DAOs falsos: aquí se
 * comprueba que el SQL, los índices únicos y los conversores hacen lo que esos falsos suponen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class AppDatabaseTest {

    private lateinit var db: AppDatabase
    private lateinit var catalogo: CatalogLocalDataSource
    private lateinit var asistencias: AttendanceLocalDataSource
    private lateinit var encuestas: SurveyLocalDataSource

    @Before
    fun abrir() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        catalogo = CatalogLocalDataSource(db.catalogoDao())
        asistencias = AttendanceLocalDataSource(db.asistenciaDao())
        encuestas = SurveyLocalDataSource(db.encuestaDao())
    }

    @After
    fun cerrar() = db.close()

    // ---------------------------------------------------------------- catálogo

    @Test
    fun losEventosSalenOrdenadosPorFechaConElTituloDeSuProyecto() = runBlocking {
        catalogo.upsertProyectos(listOf(proyecto(1, "Huertos")))
        catalogo.upsertEventos(
            listOf(evento(10, proyectoId = 1, fecha = "2026-12-05T10:00:00Z"), evento(11, proyectoId = 99, fecha = "2026-12-01T10:00:00Z")),
        )

        val lista = catalogo.observarEventos().first()

        assertEquals(listOf(11L, 10L), lista.map { it.evento.id })
        assertNull("sin proyecto descargado el evento igual aparece", lista[0].proyectoTitulo)
        assertEquals("Huertos", lista[1].proyectoTitulo)
    }

    @Test
    fun upsertActualizaElEventoSinDuplicarlo() = runBlocking {
        catalogo.upsertEventos(listOf(evento(10, nombre = "Antes")))
        catalogo.upsertEventos(listOf(evento(10, nombre = "Después")))

        assertEquals(1, catalogo.observarEventos().first().size)
        assertEquals("Después", catalogo.evento(10)?.nombre)
        assertEquals("Después", catalogo.observarEvento(10).first()?.nombre)
        assertNull(catalogo.evento(404))
    }

    @Test
    fun losIdProvisionalesBajanDeUnoEnUno() = runBlocking {
        catalogo.upsertAsistentes(listOf(asistente(340, "DEMO-001")))
        assertEquals(-1L, catalogo.siguienteIdProvisional())

        catalogo.insertarAsistente(alta(-1, "N-1"))
        assertEquals(-2L, catalogo.siguienteIdProvisional())

        catalogo.insertarAsistente(alta(-2, "N-2"))
        assertEquals("se suben en el orden en que se hicieron", listOf(-1L, -2L), catalogo.asistentesPendientes().map { it.id })
        assertEquals(listOf("DEMO-001", "N-1", "N-2"), catalogo.observarAsistentes().first().map { it.codigo })
    }

    @Test
    fun unAltaFallidaDejaDeEstarPendienteYSePuedeEliminar() = runBlocking {
        catalogo.insertarAsistente(alta(-1, "N-1"))
        catalogo.marcarAsistenteFallido(-1, "CODIGO_REPETIDO")

        assertEquals(emptyList<AttendeeEntity>(), catalogo.asistentesPendientes())
        assertEquals(SyncStatus.FALLIDO, catalogo.asistente(-1)?.estadoSync)
        assertEquals("CODIGO_REPETIDO", catalogo.asistente(-1)?.motivoFallo)

        catalogo.eliminarAsistente(-1)
        assertNull(catalogo.asistente(-1))
    }

    @Test
    fun noSeRepiteElCodigoDeUnAsistente() {
        runBlocking { catalogo.insertarAsistente(alta(-1, "N-1")) }

        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { catalogo.insertarAsistente(alta(-2, "N-1")) }
        }
    }

    // ---------------------------------------------------------------- asistencias

    @Test
    fun unAsistenteSeMarcaUnaSolaVezPorEvento() {
        runBlocking { asistencias.insertar(asistencia("a-1", asistenteId = 340)) }

        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { asistencias.insertar(asistencia("a-2", asistenteId = 340)) }
        }
    }

    @Test
    fun pendientesSonSoloDelUsuarioYEsperanElIdRealDelAsistente() = runBlocking {
        asistencias.insertar(asistencia("a-2", asistenteId = 341, marcadoEn = 200))
        asistencias.insertar(asistencia("a-1", asistenteId = 340, marcadoEn = 100))
        asistencias.insertar(asistencia("a-3", asistenteId = -1, marcadoEn = 300))
        asistencias.insertar(asistencia("a-4", asistenteId = 342, sub = "otro"))

        assertEquals(listOf("a-1", "a-2"), asistencias.pendientes(SUB).map { it.uuid })

        asistencias.reasignarAsistente(provisional = -1, real = 500)

        assertEquals(listOf("a-1", "a-2", "a-3"), asistencias.pendientes(SUB).map { it.uuid })
        assertEquals("a-3", asistencias.buscar(EVENTO, 500)?.uuid)
        assertNull(asistencias.buscar(EVENTO, -1))
    }

    @Test
    fun sincronizadaGuardaLoQueRespondeElServidor() = runBlocking {
        asistencias.insertar(asistencia("a-1"))
        asistencias.marcarSincronizada("a-1", servidorId = 77, estadoValidacion = "VALIDA", distanciaMetros = 12)

        val guardada = asistencias.porUuid("a-1")!!
        assertEquals(SyncStatus.SINCRONIZADO, guardada.estadoSync)
        assertEquals(77L, guardada.servidorId)
        assertEquals("VALIDA", guardada.estadoValidacion)
        assertEquals(12, guardada.distanciaMetros)
        assertEquals(1, asistencias.contar(SyncStatus.SINCRONIZADO, SUB).first())
    }

    @Test
    fun unaFallidaSePuedeReintentarPeroUnaSincronizadaNoVuelveAPendiente() = runBlocking {
        asistencias.insertar(asistencia("a-1", asistenteId = 340))
        asistencias.insertar(asistencia("a-2", asistenteId = 341))
        asistencias.marcarFallida("a-1", "CUPO_AGOTADO")
        asistencias.marcarSincronizada("a-2", 1, null, null)

        assertEquals(listOf("a-1"), asistencias.observarFallidas(SUB).first().map { it.uuid })

        asistencias.reintentar("a-1")
        asistencias.reintentar("a-2")

        assertEquals(SyncStatus.PENDIENTE, asistencias.porUuid("a-1")?.estadoSync)
        assertNull(asistencias.porUuid("a-1")?.motivoFallo)
        assertEquals(SyncStatus.SINCRONIZADO, asistencias.porUuid("a-2")?.estadoSync)
    }

    @Test
    fun soloLosFallosPorReferenciaVuelvenSolosAPendiente() = runBlocking {
        listOf("a-1" to "EVENTO_NO_ENCONTRADO", "a-2" to "ASISTENTE_NO_ENCONTRADO", "a-3" to "CUPO_AGOTADO")
            .forEachIndexed { i, (uuid, motivo) ->
                asistencias.insertar(asistencia(uuid, asistenteId = 340L + i))
                asistencias.marcarFallida(uuid, motivo)
            }

        assertEquals(2, asistencias.reintentarPorReferencias())
        assertEquals(2, asistencias.contar(SyncStatus.PENDIENTE, SUB).first())
        assertEquals(SyncStatus.FALLIDO, asistencias.porUuid("a-3")?.estadoSync)
    }

    @Test
    fun laListaDelEventoTraeElCodigoYSiYaTieneEncuesta() = runBlocking {
        catalogo.upsertAsistentes(listOf(asistente(340, "DEMO-001"), asistente(341, "DEMO-002")))
        asistencias.insertar(asistencia("a-1", asistenteId = 340, marcadoEn = 100))
        asistencias.insertar(asistencia("a-2", asistenteId = 341, marcadoEn = 200))
        encuestas.insertar(encuesta("e-1", "a-1"))

        val lista = asistencias.observarPorEvento(EVENTO).first()

        assertEquals("la más reciente primero", listOf("DEMO-002", "DEMO-001"), lista.map { it.asistenteCodigo })
        assertEquals(listOf(false, true), lista.map { it.tieneEncuesta })
    }

    // ---------------------------------------------------------------- encuestas

    @Test
    fun unaAsistenciaTieneUnaSolaEncuesta() {
        runBlocking { encuestas.insertar(encuesta("e-1", "a-1")) }

        assertNotNull(runBlocking { encuestas.porAsistencia("a-1") })
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { encuestas.insertar(encuesta("e-2", "a-1")) }
        }
    }

    @Test
    fun laEncuestaPasaPorPendienteFallidaReintentoYSincronizada() = runBlocking {
        encuestas.insertar(encuesta("e-1", "a-1"))
        assertEquals(listOf("e-1"), encuestas.pendientes(SUB).map { it.uuid })

        encuestas.marcarFallida("e-1", "ASISTENCIA_NO_ENCONTRADA")
        assertEquals(1, encuestas.contar(SyncStatus.FALLIDO, SUB).first())
        assertEquals("ASISTENCIA_NO_ENCONTRADA", encuestas.observarFallidas(SUB).first().single().motivoFallo)

        encuestas.reintentar("e-1")
        assertEquals(1, encuestas.pendientes(SUB).size)

        encuestas.marcarSincronizada("e-1", 9)
        assertEquals(emptyList<SurveyEntity>(), encuestas.pendientes(SUB))
        assertEquals(9L, encuestas.porAsistencia("a-1")?.servidorId)
    }

    // ---------------------------------------------------------------- datos de ejemplo

    private fun proyecto(id: Long, titulo: String) =
        ProjectEntity(id, titulo, null, "MEDIO_AMBIENTE", "UV 1", "2026-11-01", null, "ACTIVO")

    private fun evento(id: Long, proyectoId: Long = 1, nombre: String = "Taller", fecha: String = "2026-12-02T10:00:00Z") =
        EventEntity(id, proyectoId, nombre, fecha, 30, "Sede", -33.4, -70.6, 100)

    private fun asistente(id: Long, codigo: String) = AttendeeEntity(id, codigo, "VECINO", "INSCRITO")

    private fun alta(id: Long, codigo: String) =
        AttendeeEntity(id, codigo, "VECINO", "SIN_INSCRIPCION", uuid = "uuid$id", estadoSync = SyncStatus.PENDIENTE)

    private fun asistencia(uuid: String, asistenteId: Long = 340, marcadoEn: Long = 100, sub: String = SUB) =
        AttendanceEntity(uuid, EVENTO, asistenteId, marcadoEn, null, null, sub)

    private fun encuesta(uuid: String, asistenciaUuid: String) =
        SurveyEntity(uuid, asistenciaUuid, 5, 4, "Bien", 100, SUB)

    private companion object {
        const val SUB = "sub-monitor"
        const val EVENTO = 12L
    }
}
