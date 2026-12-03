package com.android.syncpass.ui.survey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.syncpass.data.repository.CatalogRepository
import com.android.syncpass.data.repository.CheckInRepository
import com.android.syncpass.data.repository.SurveyResult
import com.android.syncpass.data.repository.SyncRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SurveyViewModel(
    private val asistenciaUuid: String,
    private val sub: String,
    private val registro: CheckInRepository,
    catalogo: CatalogRepository,
    private val sincronizacion: SyncRepository,
) : ViewModel() {

    private val _ui = MutableStateFlow(SurveyUiState())
    val ui: StateFlow<SurveyUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            val asistencia = catalogo.asistencia(asistenciaUuid)
            val codigo = asistencia?.let { catalogo.asistente(it.asistenteId)?.codigo }
            _ui.update { it.copy(cargado = true, existe = asistencia != null, asistenteCodigo = codigo) }
        }
    }

    fun onSatisfaccion(valor: Int) = _ui.update { it.copy(satisfaccion = valor, error = null) }

    fun onUtilidad(valor: Int) = _ui.update { it.copy(utilidad = valor, error = null) }

    fun onComentarios(valor: String) =
        _ui.update { it.copy(comentarios = valor.take(CheckInRepository.MAX_COMENTARIO), error = null) }

    /** Guarda en el teléfono (funciona sin conexión) y pide el envío. [alTerminar] cierra la pantalla. */
    fun guardar(alTerminar: () -> Unit) {
        val actual = _ui.value
        if (!actual.completa || actual.guardando) return
        _ui.update { it.copy(guardando = true, error = null) }
        viewModelScope.launch {
            val resultado = registro.registrarEncuesta(
                asistenciaUuid, actual.satisfaccion, actual.utilidad, actual.comentarios, sub,
            )
            when (resultado) {
                is SurveyResult.Recorded -> {
                    sincronizacion.solicitarEnvio()
                    alTerminar()
                }
                SurveyResult.AlreadyAnswered ->
                    _ui.update { it.copy(guardando = false, yaRespondida = true, error = "Esta asistencia ya tiene una encuesta.") }
                SurveyResult.UnknownAttendance ->
                    _ui.update { it.copy(guardando = false, error = "No se encontró la asistencia.") }
                is SurveyResult.InvalidAnswer ->
                    _ui.update { it.copy(guardando = false, error = resultado.motivo) }
            }
        }
    }
}
