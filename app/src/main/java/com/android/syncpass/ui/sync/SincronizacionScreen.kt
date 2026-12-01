package com.android.syncpass.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.syncpass.ui.Formato
import com.android.syncpass.ui.componentes.BotonPrimario
import com.android.syncpass.ui.componentes.PantallaBase
import com.android.syncpass.ui.viewModelDe

@Composable
private fun Cifra(titulo: String, valor: Int, modifier: Modifier = Modifier, destacada: Boolean = false) {
    Card(
        modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (destacada) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text("$valor", style = MaterialTheme.typography.headlineMedium)
            Text(titulo, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun SincronizacionScreen(sub: String, barraInferior: @Composable () -> Unit) {
    val vm = viewModelDe { c ->
        SincronizacionViewModel(
            sub, c.catalogoRepository, c.sincronizacionRepository,
        )
    }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val avisos = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.mensajes.collect { avisos.showSnackbar(it) } }

    PantallaBase(titulo = "Sincronización", avisos = avisos, barraInferior = barraInferior) { relleno ->
        LazyColumn(
            Modifier.fillMaxSize().padding(relleno),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Cifra("Pendientes", ui.resumen.pendientes, Modifier.weight(1f), destacada = ui.resumen.hayPendientes)
                    Cifra("Enviados", ui.resumen.sincronizados, Modifier.weight(1f))
                    Cifra("Rechazados", ui.resumen.fallidos, Modifier.weight(1f))
                }
            }
            item {
                BotonPrimario(
                    texto = "Sincronizar ahora",
                    onClick = vm::sincronizarAhora,
                    icono = Icons.Default.Sync,
                    cargando = ui.sincronizando,
                )
            }
            item {
                Text(
                    "Última sincronización completa: ${Formato.fechaHoraMillis(ui.resumen.ultimaSincronizacion)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Lo que registras se guarda primero en este teléfono y se envía solo cuando hay conexión. " +
                        "Si cierras la app o apagas el teléfono, no se pierde.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (ui.fallidos.isNotEmpty()) {
                item { Text("Rechazados por el servidor", style = MaterialTheme.typography.titleMedium) }
                items(ui.fallidos, key = { it.uuid }) { f ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(f.titulo, style = MaterialTheme.typography.titleSmall)
                            Text(Formato.fechaHoraMillis(f.marcadoEnMillis), style = MaterialTheme.typography.bodySmall)
                            Text(f.motivo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = { vm.reintentar(f) }) { Text("Reintentar") }
                        }
                    }
                }
            }
        }
    }
}
