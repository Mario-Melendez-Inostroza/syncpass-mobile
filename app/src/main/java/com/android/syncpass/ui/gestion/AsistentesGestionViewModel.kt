package com.android.syncpass.ui.gestion

import com.android.syncpass.core.network.AsistenteFilaDto
import com.android.syncpass.data.repository.GestionRepository

/** Mantenedor de asistentes: el código lo genera el servidor, el coordinador elige tipo e inscripción. */
class AsistentesGestionViewModel(private val gestion: GestionRepository) : MantenedorViewModel<AsistenteFilaDto>() {

    init {
        cargar()
    }

    override suspend fun traer(): List<AsistenteFilaDto> = gestion.asistentes()

    fun crear(tipo: String, estado: String, cantidad: Int, alOk: () -> Unit) =
        escribir(if (cantidad == 1) "Asistente creado." else "$cantidad asistentes creados.", alOk) {
            gestion.crearAsistentes(tipo, estado, cantidad)
        }

    fun editar(id: Long, tipo: String, estado: String, alOk: () -> Unit) =
        escribir("Asistente actualizado.", alOk) { gestion.editarAsistente(id, tipo, estado) }

    fun eliminar(id: Long) = escribir("Asistente eliminado.", {}) { gestion.eliminarAsistente(id) }
}
