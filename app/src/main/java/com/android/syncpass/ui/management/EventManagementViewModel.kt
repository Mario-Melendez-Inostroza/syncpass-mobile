package com.android.syncpass.ui.management

import com.android.syncpass.core.network.EventDto
import com.android.syncpass.core.network.EventRequest
import com.android.syncpass.core.network.ProjectDto
import com.android.syncpass.data.repository.ManagementRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Mantenedor de eventos (talleres): además de la lista guarda los proyectos para elegir a cuál pertenece. */
class EventManagementViewModel(private val gestion: ManagementRepository) : CrudViewModel<EventDto>() {

    private val _proyectos = MutableStateFlow<List<ProjectDto>>(emptyList())
    val proyectos: StateFlow<List<ProjectDto>> = _proyectos.asStateFlow()

    init {
        cargar()
    }

    override suspend fun traer(): List<EventDto> {
        val catalogo = gestion.catalogo()
        _proyectos.value = catalogo?.proyectos.orEmpty()
        return catalogo?.eventos.orEmpty().sortedByDescending { it.fechaHoraProgramada }
    }

    fun crear(req: EventRequest, alOk: () -> Unit) = escribir("Evento creado.", alOk) { gestion.crearEvento(req) }

    fun editar(id: Long, req: EventRequest, alOk: () -> Unit) =
        escribir("Evento actualizado.", alOk) { gestion.editarEvento(id, req) }

    fun eliminar(id: Long) = escribir("Evento eliminado.", {}) { gestion.eliminarEvento(id) }
}
