package com.android.syncpass.ui

import com.android.syncpass.data.local.AttendanceLocalDataSource
import com.android.syncpass.data.local.CatalogLocalDataSource
import com.android.syncpass.data.local.SurveyLocalDataSource
import com.android.syncpass.core.Coordinates
import com.android.syncpass.core.LocationProvider
import com.android.syncpass.data.repository.CheckInRepository
import com.android.syncpass.data.repository.LocationRepository
import com.android.syncpass.data.local.AttendeeEntity
import com.android.syncpass.data.local.SyncStatus
import com.android.syncpass.data.local.EventEntity
import com.android.syncpass.testing.FakeAttendanceDao
import com.android.syncpass.testing.FakeCatalogDao
import com.android.syncpass.testing.FakeSurveyDao
import com.android.syncpass.testing.MainDispatcherRule
import com.android.syncpass.testing.FakeScheduler
import com.android.syncpass.testing.FixedClock
import com.android.syncpass.testing.SequentialUuid
import com.android.syncpass.testing.catalogoRepositoryDePrueba
import com.android.syncpass.testing.sincronizacionDePrueba
import com.android.syncpass.ui.attendance.CheckInViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

private class TestLocation(var coordenadas: Coordinates? = Coordinates(-33.5122, -70.6001)) : LocationProvider {
    override suspend fun actual() = coordenadas
}

/** Lo que ve el monitor al dar de alta a alguien sin inscripción previa (caso §3.1). */
class FieldRegistrationViewModelTest {

    @get:Rule
    val principal = MainDispatcherRule()

    private val sub = "sub-monitor"
    private lateinit var catalogo: FakeCatalogDao
    private lateinit var asistencias: FakeAttendanceDao
    private lateinit var planificador: FakeScheduler
    private lateinit var ubicacion: TestLocation

    @Before
    fun preparar() {
        catalogo = FakeCatalogDao().apply {
            eventos[1] = EventEntity(1, 1, "Taller", "2026-11-05T15:00:00Z", 30, "Sede", -33.5, -70.6, 200)
            asistentes[340] = AttendeeEntity(340, "ASI-0001", "VECINO", "INSCRITO")
        }
        asistencias = FakeAttendanceDao()
        planificador = FakeScheduler()
        ubicacion = TestLocation()
    }

    private fun vm(evento: Long = 1) = CheckInViewModel(
        eventoId = evento,
        sub = sub,
        registro = CheckInRepository(CatalogLocalDataSource(catalogo), AttendanceLocalDataSource(asistencias), SurveyLocalDataSource(FakeSurveyDao()), FixedClock(), SequentialUuid()),
        catalogo = catalogoRepositoryDePrueba(catalogo, asistencias),
        ubicacion = LocationRepository(ubicacion),
        sincronizacion = sincronizacionDePrueba(catalogo, asistencias, planificador),
        reloj = FixedClock(),
    )

    @Test
    fun `dar de alta registra, avisa, ofrece la encuesta y pide sincronizar`() {
        val vm = vm()

        vm.altaYMarcar("VECINO")

        val aviso = vm.ultimo.value!!
        assertFalse(aviso.esError)
        assertTrue(aviso.texto, aviso.texto.contains("Persona nueva registrada y marcada"))
        assertTrue("avisa que viaja cuando haya conexión", aviso.texto.contains("conexión"))
        assertNotNull("se puede abrir su encuesta de inmediato", aviso.asistenciaUuid)
        assertEquals(1, asistencias.filas.size)
        assertEquals(1, planificador.pedidos)
        assertEquals(1, vm.sesionMarcadas.value)
    }

    @Test
    fun `el asistente nuevo aparece en la lista de ese evento como ya marcado`() {
        val vm = vm()

        vm.altaYMarcar("ESTUDIANTE")

        // Se reabre la pantalla (nuevo ViewModel): el fake del catálogo toma una foto al crearse. Con tiempo límite para no colgar.
        val lista = runBlocking { withTimeout(5_000) { vm().asistentes.first { it.size == 2 } } }
        val nuevo = lista.single { it.asistente.esProvisional }
        assertTrue("queda marcado: no se puede marcar dos veces", nuevo.marcado)
        assertEquals(SyncStatus.PENDIENTE, nuevo.asistente.estadoSync)
        assertEquals("SIN_INSCRIPCION", nuevo.asistente.estadoInscripcion)
        assertFalse("el del catálogo sigue sin marcar", lista.single { it.asistente.id == 340L }.marcado)
    }

    @Test
    fun `sin ubicacion registra igual`() {
        ubicacion.coordenadas = null
        val vm = vm()

        vm.altaYMarcar("DOCENTE")

        assertFalse(vm.ultimo.value!!.esError)
        assertEquals(null, asistencias.filas.values.single().latitud)
    }

    @Test
    fun `con la ubicacion disponible la guarda en la marcacion`() {
        val vm = vm()

        vm.altaYMarcar("VECINO")

        assertEquals(-33.5122, asistencias.filas.values.single().latitud!!, 0.0)
    }

    @Test
    fun `un evento que ya no esta en el catalogo avisa y no crea nada`() {
        val vm = vm(evento = 999)

        vm.altaYMarcar("VECINO")

        assertTrue(vm.ultimo.value!!.esError)
        assertEquals(1, catalogo.asistentes.size)
        assertTrue(asistencias.filas.isEmpty())
        assertEquals(0, planificador.pedidos)
    }

    @Test
    fun `dos altas seguidas crean dos personas distintas`() {
        val vm = vm()

        vm.altaYMarcar("VECINO")
        vm.altaYMarcar("VECINO")

        assertEquals(2, asistencias.filas.size)
        assertEquals(setOf(-1L, -2L), catalogo.asistentes.keys.filter { it < 0 }.toSet())
        assertEquals(2, vm.sesionMarcadas.value)
    }
}
