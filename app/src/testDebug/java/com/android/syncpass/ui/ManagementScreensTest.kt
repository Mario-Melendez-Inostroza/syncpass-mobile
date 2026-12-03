package com.android.syncpass.ui

import com.android.syncpass.core.auth.UserInfo
import org.junit.Test
import org.robolectric.annotation.Config

/** Los tres mantenedores del coordinador: listar, crear, editar y eliminar. */
@Config(qualifiers = "w800dp-h1280dp")
class ManagementScreensTest : ScreenTest() {

    private val coordinadora = UserInfo(SUB, "demo@example.com", "Coordinadora Demo", listOf("COORDINADOR"))

    private fun abrir(mantenedor: String) {
        iniciarSesionDe("COORDINADOR")
        mostrar { AppNavigation(coordinadora) }
        tocar("Gestión")
        tocar(mantenedor)
    }

    private fun catalogoDelServidor() = responde(
        "GET /api/sync/catalogo",
        """{"proyectos":[{"id":1,"titulo":"Huertos urbanos","areaTematica":"Ambiente","unidadVecinal":"UV 1","fechaInicio":"2026-11-01","estado":"EN_CURSO"}],
            "eventos":[{"id":12,"proyectoId":1,"nombre":"Taller de compost","fechaHoraProgramada":"2026-12-05T13:00:00Z","cuposMaximos":30,"quorumMinimo":10,"recinto":"Sede","latitud":-33.4,"longitud":-70.6,"radioMetros":150}]}""",
    )

    @Test
    fun proyectos() {
        catalogoDelServidor()
        abrir("Proyectos")
        ver("Huertos urbanos")

        tocar("Nuevo proyecto")
        tocar("Guardar")
        ver("El título es obligatorio.")
        escribir("Título", "Biblioteca abierta")
        escribir("Área temática", "Cultura")
        escribir("Unidad vecinal", "UV 2")
        escribir("Fecha de inicio", "2026-12-10")
        tocar("En curso")
        tocar("Guardar")
        ver("Proyecto creado.")

        tocar("Editar")
        ver("Editar proyecto")
        escribir("Título", "Huertos renovados")
        tocar("Guardar")
        ver("Proyecto actualizado.")

        tocar("Eliminar")
        ver("Esta acción no se puede deshacer.")
        tocar("Cancelar")
        falla("DELETE /api/proyectos/1", 409, "No se elimina un proyecto con eventos")
        tocar("Eliminar")
        tocarUltimo("Eliminar")
        ver("No se elimina un proyecto con eventos")
        tocarIcono("Recargar")
        ver("Huertos urbanos")
    }

    @Test
    fun eventos() {
        catalogoDelServidor()
        abrir("Eventos (talleres)")
        ver("Taller de compost")

        tocar("Nuevo evento")
        tocar("Guardar")
        ver("Elige el proyecto del evento.")
        tocarUltimo("Huertos urbanos")
        escribir("Nombre del evento", "Feria")
        escribir("Fecha y hora", "10/12/2026 18:00")
        escribir("Cupos máximos", "40")
        escribir("Quórum mínimo", "5")
        escribir("Recinto", "Plaza")
        escribir("Latitud", "-33.4")
        escribir("Longitud", "-70.6")
        tocar("Guardar")
        ver("Evento creado.")

        tocar("Editar")
        ver("Editar evento")
        tocar("Guardar")
        ver("Evento actualizado.")

        tocar("Eliminar")
        tocarUltimo("Eliminar")
        ver("Evento eliminado.")
        tocarIcono("Volver")
        ver("Eventos (talleres)")
    }

    @Test
    fun asistentes() {
        responde(
            "GET /api/asistentes",
            """[{"id":340,"codigo":"DEMO-001","tipo":"VECINO","estadoInscripcion":"INSCRITO","totalAsistencias":2,"creadoEnTerreno":true}]""",
        )
        responde("POST /api/asistentes", "[]", 201)
        abrir("Asistentes")
        ver("alta en terreno")

        tocar("Nuevo asistente")
        escribir("Cantidad", "500")
        tocar("Guardar")
        ver("La cantidad debe ser un número entre 1 y 200.")
        escribir("Cantidad", "3")
        tocar("Estudiante")
        tocar("Guardar")
        esperar("se pide el alta") { "POST /api/asistentes" in pedidos }
        dejarDeVer("Guardar")

        tocar("Editar")
        ver("(no editable)")
        tocar("Docente")
        tocar("Guardar")
        esperar("se edita") { "PUT /api/asistentes/340" in pedidos }
        dejarDeVer("Guardar")

        tocar("Eliminar")
        tocarUltimo("Eliminar")
        esperar("se elimina") { "DELETE /api/asistentes/340" in pedidos }
    }

    @Test
    fun siElServidorFallaOLaListaEstaVaciaSeAvisa() {
        falla("GET /api/asistentes", 403)
        abrir("Asistentes")
        ver("Esta acción es solo del grupo COORDINADOR.")

        responde("GET /api/asistentes", "[]")
        tocarIcono("Recargar")
        ver("Todavía no hay asistentes")
    }
}
