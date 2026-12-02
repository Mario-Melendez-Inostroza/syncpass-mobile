package com.android.syncpass.ui.coordinator

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.syncpass.core.qr.QrPayload
import com.android.syncpass.core.qr.QrBitmap
import com.android.syncpass.ui.Formats
import com.android.syncpass.ui.components.EmptyState
import com.android.syncpass.ui.components.BaseScreen
import com.android.syncpass.ui.viewModelDe

// ------------------------------------------------------------------ quórum del evento

@Composable
private fun DataRow(etiqueta: String, valor: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(etiqueta, style = MaterialTheme.typography.bodyLarge)
        Text(valor, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun SummaryScreen(eventoId: Long, onAtras: () -> Unit) {
    val vm = viewModelDe { c -> SummaryViewModel(eventoId, c.resumenRepository) }
    val ui by vm.ui.collectAsStateWithLifecycle()

    BaseScreen(
        titulo = "Quórum del evento",
        onAtras = onAtras,
        acciones = {
            IconButton(onClick = vm::cargar, enabled = !ui.cargando) {
                Icon(Icons.Default.Refresh, contentDescription = "Actualizar")
            }
        },
    ) { relleno ->
        Box(Modifier.fillMaxSize().padding(relleno)) {
            when {
                ui.cargando -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                ui.error != null -> EmptyState("No se pudo cargar el quórum", detalle = ui.error)
                ui.resumen != null -> {
                    val r = ui.resumen!!
                    Column(Modifier.padding(16.dp)) {
                        Text(r.nombre.orEmpty(), style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Datos del servidor: solo incluye lo que ya se sincronizó.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Card(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                            Column(Modifier.padding(16.dp)) {
                                DataRow("Asistentes marcados", "${r.totalMarcados ?: 0}" + (r.cuposMaximos?.let { " de $it" } ?: ""))
                                r.quorumMinimo?.let { minimo ->
                                    DataRow(
                                        "Quórum mínimo",
                                        "$minimo" + when (r.quorumCumplido) {
                                            true -> " · cumplido"
                                            false -> " · aún no se cumple"
                                            null -> ""
                                        },
                                    )
                                }
                                HorizontalDivider()
                                DataRow("Dentro del radio", "${r.validas ?: 0}")
                                DataRow("Fuera del radio", "${r.fueraDeRadio ?: 0}")
                                DataRow("Sin ubicación", "${r.sinUbicacion ?: 0}")
                                HorizontalDivider()
                                DataRow("Encuestas recibidas", "${r.encuestasRecibidas ?: 0}")
                                DataRow("Satisfacción promedio", Formats.decimal(r.satisfaccionPromedio) + " / 5")
                                DataRow("Utilidad promedio", Formats.decimal(r.utilidadPromedio) + " / 5")
                                HorizontalDivider()
                                DataRow("Primera marcación", Formats.fechaHoraIso(r.primeraMarcacion))
                                DataRow("Última marcación", Formats.fechaHoraIso(r.ultimaMarcacion))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ credenciales QR

/**
 * Credenciales de los asistentes. Los beneficiarios no tienen cuenta en la app: el monitor escanea este QR.
 * El código solo contiene el identificador sintético, ningún dato personal (caso §5.1).
 */
@Composable
fun CredentialsScreen(onAtras: () -> Unit) {
    val vm = viewModelDe { c -> CredentialsViewModel(c.catalogoRepository) }
    val asistentes by vm.asistentes.collectAsStateWithLifecycle()

    BaseScreen(titulo = "Credenciales QR", onAtras = onAtras) { relleno ->
        if (asistentes.isEmpty()) {
            EmptyState(
                "No hay asistentes en el catálogo",
                Modifier.padding(relleno),
                detalle = "Sincroniza para descargar el catálogo.",
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(relleno),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        "Muestra o imprime estos códigos. El monitor los escanea para registrar la asistencia. " +
                            "No contienen datos personales.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(asistentes, key = { it.id }) { asistente ->
                    val contenido = QrPayload.generarAsistente(asistente.id)
                    val imagen = remember(contenido) { QrBitmap.generar(contenido, 600).asImageBitmap() }
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(asistente.codigo, style = MaterialTheme.typography.titleLarge)
                            Text(
                                asistente.tipo.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Image(
                                bitmap = imagen,
                                contentDescription = "Código QR de ${asistente.codigo}",
                                modifier = Modifier.padding(top = 12.dp).size(220.dp),
                            )
                            Text(contenido, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
