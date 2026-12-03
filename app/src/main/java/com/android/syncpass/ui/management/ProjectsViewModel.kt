package com.android.syncpass.ui.management

import com.android.syncpass.core.network.ProjectDto
import com.android.syncpass.core.network.ProjectRequest
import com.android.syncpass.data.repository.ManagementRepository

/** Mantenedor de proyectos. La lista viene del catálogo del servidor (no de Room) para ver lo vigente. */
class ProjectsViewModel(private val gestion: ManagementRepository) : CrudViewModel<ProjectDto>() {

    init {
        cargar()
    }

    override suspend fun traer(): List<ProjectDto> =
        gestion.catalogo()?.proyectos.orEmpty().sortedByDescending { it.fechaInicio }

    fun crear(req: ProjectRequest, alOk: () -> Unit) = escribir("Proyecto creado.", alOk) { gestion.crearProyecto(req) }

    fun editar(id: Long, req: ProjectRequest, alOk: () -> Unit) =
        escribir("Proyecto actualizado.", alOk) { gestion.editarProyecto(id, req) }

    fun eliminar(id: Long) = escribir("Proyecto eliminado.", {}) { gestion.eliminarProyecto(id) }
}
