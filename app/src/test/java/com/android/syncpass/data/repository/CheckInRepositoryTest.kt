package com.android.syncpass.data.repository

import com.android.syncpass.data.local.AttendanceLocalDataSource
import com.android.syncpass.data.local.CatalogLocalDataSource
import com.android.syncpass.data.local.SurveyLocalDataSource
import com.android.syncpass.core.Coordinates
import com.android.syncpass.data.local.AttendeeEntity
import com.android.syncpass.data.local.SyncStatus
import com.android.syncpass.data.local.EventEntity
import com.android.syncpass.testing.FakeAttendanceDao
import com.android.syncpass.testing.FakeCatalogDao
import com.android.syncpass.testing.FakeSurveyDao
import com.android.syncpass.testing.FixedClock
import com.android.syncpass.testing.SequentialUuid
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CheckInRepositoryTest {

    private val sub = "sub-monitor"
    private lateinit var catalogo: FakeCatalogDao
    private lateinit var asistencias: FakeAttendanceDao
    private lateinit var encuestas: FakeSurveyDao
    private lateinit var reloj: FixedClock
    private lateinit var repo: CheckInRepository

    @Before
    fun preparar() {
        catalogo = FakeCatalogDao().apply {
            eventos[1] = EventEntity(1, 1, "Taller", "2026-11-05T15:00:00Z", 30, "Sede", -33.5, -70.6, 200)
            asistentes[340] = AttendeeEntity(340, "ASI-0001", "VECINO", "INSCRITO")
            asistentes[341] = AttendeeEntity(341, "ASI-0002", "ESTUDIANTE", "INSCRITO")
        }
        asistencias = FakeAttendanceDao()
        encuestas = FakeSurveyDao()
        reloj = FixedClock()
        repo = CheckInRepository(CatalogLocalDataSource(catalogo), AttendanceLocalDataSource(asistencias), SurveyLocalDataSource(encuestas), reloj, SequentialUuid())
    }

    private fun marcar(asistente: Long = 340, evento: Long = 1, coordenadas: Coordinates? = null) =
        runBlocking { repo.marcarAsistencia(evento, asistente, sub, coordenadas) }

    // ------------------------------------------------------------------ asistencia

    @Test
    fun `una marcacion nueva queda PENDIENTE con la hora del dispositivo y quien la registro`() {
        reloj.ahora = 1_793_199_851_000L

        val resultado = marcar(coordenadas = Coordinates(-33.5122, -70.6001)) as CheckInResult.Recorded

        val a = resultado.asistencia
        assertEquals("uuid-1", a.uuid)
        assertEquals(1L, a.eventoId)
        assertEquals(340L, a.asistenteId)
        assertEquals(1_793_199_851_000L, a.marcadoEnMillis)
        assertEquals(-33.5122, a.latitud!!, 0.0)
        assertEquals(-70.6001, a.longitud!!, 0.0)
        assertEquals(sub, a.usuarioSub)
        assertEquals(SyncStatus.PENDIENTE, a.estadoSync)
        assertEquals(a, asistencias.filas["uuid-1"])
    }

    @Test
    fun `sin ubicacion la marcacion se guarda igual`() {
        val resultado = marcar(coordenadas = null) as CheckInResult.Recorded

        assertNull(resultado.asistencia.latitud)
        assertNull(resultado.asistencia.longitud)
        assertEquals(1, asistencias.filas.size)
    }

    @Test
    fun `marcar dos veces al mismo asistente en el mismo evento no crea otra fila`() {
        val primera = marcar() as CheckInResult.Recorded

        val segunda = marcar()

        assertTrue(segunda is CheckInResult.AlreadyCheckedIn)
        assertEquals(primera.asistencia, (segunda as CheckInResult.AlreadyCheckedIn).asistencia)
        assertEquals(1, asistencias.filas.size)
    }

    @Test
    fun `dos asistentes distintos se marcan por separado`() {
        marcar(340)
        marcar(341)

        assertEquals(2, asistencias.filas.size)
        assertEquals(setOf("uuid-1", "uuid-2"), asistencias.filas.keys)
    }

    @Test
    fun `un evento o asistente que no esta en el catalogo no se marca`() {
        assertEquals(CheckInResult.UnknownEvent, marcar(evento = 99))
        assertEquals(CheckInResult.UnknownAttendee, marcar(asistente = 999))
        assertTrue(asistencias.filas.isEmpty())
    }

    // ------------------------------------------------------------------ encuesta

    private fun conAsistencia(): String = (marcar() as CheckInResult.Recorded).asistencia.uuid

    private fun encuesta(uuid: String, satisfaccion: Int = 5, utilidad: Int = 4, comentarios: String? = "Muy útil") =
        runBlocking { repo.registrarEncuesta(uuid, satisfaccion, utilidad, comentarios, sub) }

    @Test
    fun `una encuesta valida queda PENDIENTE y colgada de su asistencia`() {
        val asistenciaUuid = conAsistencia()
        reloj.ahora = 1_793_203_451_000L

        val e = (encuesta(asistenciaUuid) as SurveyResult.Recorded).encuesta

        assertEquals(asistenciaUuid, e.asistenciaUuid)
        assertEquals(5, e.satisfaccion)
        assertEquals(4, e.utilidad)
        assertEquals("Muy útil", e.comentarios)
        assertEquals(1_793_203_451_000L, e.enviadaEnMillis)
        assertEquals(sub, e.usuarioSub)
        assertEquals(SyncStatus.PENDIENTE, e.estadoSync)
    }

    @Test
    fun `la escala es de 1 a 5`() {
        val asistenciaUuid = conAsistencia()

        assertTrue(encuesta(asistenciaUuid, satisfaccion = 0) is SurveyResult.InvalidAnswer)
        assertTrue(encuesta(asistenciaUuid, satisfaccion = 6) is SurveyResult.InvalidAnswer)
        assertTrue(encuesta(asistenciaUuid, utilidad = 0) is SurveyResult.InvalidAnswer)
        assertTrue(encuesta(asistenciaUuid, utilidad = 6) is SurveyResult.InvalidAnswer)
        assertTrue(encuestas.filas.isEmpty())

        assertTrue(encuesta(asistenciaUuid, satisfaccion = 1, utilidad = 5) is SurveyResult.Recorded)
    }

    @Test
    fun `no se puede valorar una asistencia que no existe`() {
        assertEquals(SurveyResult.UnknownAttendance, encuesta("inexistente"))
    }

    @Test
    fun `una asistencia solo admite una encuesta`() {
        val asistenciaUuid = conAsistencia()
        encuesta(asistenciaUuid)

        assertEquals(SurveyResult.AlreadyAnswered, encuesta(asistenciaUuid, satisfaccion = 1))
        assertEquals(1, encuestas.filas.size)
        assertEquals("no se pisa la respuesta original", 5, encuestas.filas.values.single().satisfaccion)
    }

    @Test
    fun `los comentarios se limpian y se acotan`() {
        val asistenciaUuid = conAsistencia()
        val e = (encuesta(asistenciaUuid, comentarios = "   Genial   ") as SurveyResult.Recorded).encuesta
        assertEquals("Genial", e.comentarios)

        val otra = (marcar(341) as CheckInResult.Recorded).asistencia.uuid
        val vacia = (encuesta(otra, comentarios = "   ") as SurveyResult.Recorded).encuesta
        assertNull("un comentario en blanco se guarda como ausente", vacia.comentarios)
    }

    @Test
    fun `un comentario demasiado largo se recorta al limite del servidor`() {
        val asistenciaUuid = conAsistencia()

        val e = (encuesta(asistenciaUuid, comentarios = "x".repeat(2500)) as SurveyResult.Recorded).encuesta

        assertEquals(CheckInRepository.MAX_COMENTARIO, e.comentarios!!.length)
    }
}
