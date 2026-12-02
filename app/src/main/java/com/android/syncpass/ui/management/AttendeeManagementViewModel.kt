package com.android.syncpass.ui.management

import com.android.syncpass.core.network.AttendeeRowDto
import com.android.syncpass.data.repository.ManagementRepository

/** Mantenedor de asistentes: el código lo genera el servidor, el coordinador elige tipo e inscripción. */
class AttendeeManagementViewModel(private val gestion: ManagementRepository) : CrudViewModel<AttendeeRowDto>() {

    init {
        cargar()
    }

    override suspend fun traer(): List<AttendeeRowDto> = gestion.asistentes()

    fun crear(tipo: String, estado: String, cantidad: Int, alOk: () -> Unit) =
        escribir(if (cantidad == 1) "Asistente creado." else "$cantidad asistentes creados.", alOk) {
            gestion.crearAsistentes(tipo, estado, cantidad)
        }

    fun editar(id: Long, tipo: String, estado: String, alOk: () -> Unit) =
        escribir("Asistente actualizado.", alOk) { gestion.editarAsistente(id, tipo, estado) }

    fun eliminar(id: Long) = escribir("Asistente eliminado.", {}) { gestion.eliminarAsistente(id) }
}
