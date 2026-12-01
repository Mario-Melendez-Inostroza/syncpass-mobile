package com.android.syncpass.ui.gestion

import com.android.syncpass.core.network.ProyectoDto
import com.android.syncpass.core.network.ProyectoRequest
import com.android.syncpass.data.repository.GestionRepository

/** Mantenedor de proyectos. La lista viene del catálogo del servidor (no de Room) para ver lo vigente. */
class ProyectosViewModel(private val gestion: GestionRepository) : MantenedorViewModel<ProyectoDto>() {

    init {
        cargar()
    }

    override suspend fun traer(): List<ProyectoDto> =
        gestion.catalogo()?.proyectos.orEmpty().sortedByDescending { it.fechaInicio }

    fun crear(req: ProyectoRequest, alOk: () -> Unit) = escribir("Proyecto creado.", alOk) { gestion.crearProyecto(req) }

    fun editar(id: Long, req: ProyectoRequest, alOk: () -> Unit) =
        escribir("Proyecto actualizado.", alOk) { gestion.editarProyecto(id, req) }

    fun eliminar(id: Long) = escribir("Proyecto eliminado.", {}) { gestion.eliminarProyecto(id) }
}
