package com.android.syncpass.ui.gestion

import com.android.syncpass.core.network.EventoDto
import com.android.syncpass.core.network.EventoRequest
import com.android.syncpass.core.network.ProyectoDto
import com.android.syncpass.data.repository.GestionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Mantenedor de eventos (talleres): además de la lista guarda los proyectos para elegir a cuál pertenece. */
class EventosGestionViewModel(private val gestion: GestionRepository) : MantenedorViewModel<EventoDto>() {

    private val _proyectos = MutableStateFlow<List<ProyectoDto>>(emptyList())
    val proyectos: StateFlow<List<ProyectoDto>> = _proyectos.asStateFlow()

    init {
        cargar()
    }

    override suspend fun traer(): List<EventoDto> {
        val catalogo = gestion.catalogo()
        _proyectos.value = catalogo?.proyectos.orEmpty()
        return catalogo?.eventos.orEmpty().sortedByDescending { it.fechaHoraProgramada }
    }

    fun crear(req: EventoRequest, alOk: () -> Unit) = escribir("Evento creado.", alOk) { gestion.crearEvento(req) }

    fun editar(id: Long, req: EventoRequest, alOk: () -> Unit) =
        escribir("Evento actualizado.", alOk) { gestion.editarEvento(id, req) }

    fun eliminar(id: Long) = escribir("Evento eliminado.", {}) { gestion.eliminarEvento(id) }
}
