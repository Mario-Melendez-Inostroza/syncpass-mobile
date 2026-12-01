package com.android.syncpass.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.data.repository.CatalogoRepository
import com.android.syncpass.data.repository.SincronizacionRepository
import com.android.syncpass.ui.AccionSincronizar
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SincronizacionViewModel(
    sub: String,
    catalogo: CatalogoRepository,
    private val sincronizacion: SincronizacionRepository,
) : ViewModel() {

    private val _mensajes = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val mensajes = _mensajes.asSharedFlow()

    private val accion = AccionSincronizar(sincronizacion, viewModelScope) { _mensajes.tryEmit(it) }

    val ui: StateFlow<SincronizacionUiState> = combine(
        sincronizacion.observarResumen(sub),
        sincronizacion.observarAsistenciasFallidas(sub),
        sincronizacion.observarEncuestasFallidas(sub),
        catalogo.observarAsistentes(),
        accion.sincronizando,
    ) { resumen, asistenciasFallidas, encuestasFallidas, asistentes, sincronizando ->
        val codigos = asistentes.associate { it.id to it.codigo }
        val items = asistenciasFallidas.map {
            FallidoItem(
                it.uuid,
                "Asistencia de ${codigos[it.asistenteId] ?: "#${it.asistenteId}"}",
                motivoLegible(it.motivoFallo),
                esEncuesta = false,
                marcadoEnMillis = it.marcadoEnMillis,
            )
        } + encuestasFallidas.map {
            FallidoItem(
                it.uuid,
                "Encuesta (satisfacción ${it.satisfaccion}, utilidad ${it.utilidad})",
                motivoLegible(it.motivoFallo),
                esEncuesta = true,
                marcadoEnMillis = it.enviadaEnMillis,
            )
        }
        SincronizacionUiState(resumen, items.sortedBy { it.marcadoEnMillis }, sincronizando)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SincronizacionUiState())

    fun sincronizarAhora() = accion.ejecutar()

    /** Devuelve un registro rechazado a PENDIENTE y pide el envío (p. ej. tras corregir el catálogo). */
    fun reintentar(item: FallidoItem) {
        viewModelScope.launch { sincronizacion.reintentar(item.uuid, item.esEncuesta) }
    }
}
