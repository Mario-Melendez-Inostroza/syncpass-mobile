package com.android.syncpass.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.android.syncpass.core.auth.UserInfo
import com.android.syncpass.ui.attendance.ScannerScreen
import com.android.syncpass.ui.attendance.AttendeeListScreen
import com.android.syncpass.ui.coordinator.CredentialsScreen
import com.android.syncpass.ui.coordinator.SummaryScreen
import com.android.syncpass.ui.survey.SurveyScreen
import com.android.syncpass.ui.management.AttendeeManagementScreen
import com.android.syncpass.ui.management.EventManagementScreen
import com.android.syncpass.ui.management.ManagementScreen
import com.android.syncpass.ui.management.ProjectManagementScreen
import com.android.syncpass.ui.events.EventDetailScreen
import com.android.syncpass.ui.events.EventsScreen
import com.android.syncpass.ui.profile.ProfileScreen
import com.android.syncpass.ui.sync.SyncScreen

/** Rutas de la app. Las pestañas principales son EVENTOS, SYNC y PERFIL; el resto cuelga de ellas. */
object Routes {
    const val EVENTOS = "eventos"
    const val SYNC = "sincronizacion"
    const val PERFIL = "perfil"
    const val CREDENCIALES = "credenciales"
    const val GESTION = "gestion"
    const val GESTION_PROYECTOS = "gestion/proyectos"
    const val GESTION_EVENTOS = "gestion/eventos"
    const val GESTION_ASISTENTES = "gestion/asistentes"

    const val ARG_EVENTO = "eventoId"
    const val ARG_ASISTENCIA = "asistenciaUuid"

    const val DETALLE = "evento/{$ARG_EVENTO}"
    const val ESCANEAR = "escanear/{$ARG_EVENTO}"
    const val LISTA = "lista/{$ARG_EVENTO}"
    const val RESUMEN = "resumen/{$ARG_EVENTO}"
    const val ENCUESTA = "encuesta/{$ARG_ASISTENCIA}"

    fun detalle(eventoId: Long) = "evento/$eventoId"
    fun escanear(eventoId: Long) = "escanear/$eventoId"
    fun lista(eventoId: Long) = "lista/$eventoId"
    fun resumen(eventoId: Long) = "resumen/$eventoId"
    fun encuesta(asistenciaUuid: String) = "encuesta/$asistenciaUuid"
}

private data class NavTab(val ruta: String, val titulo: String, val icono: ImageVector)

private val pestanas = listOf(
    NavTab(Routes.EVENTOS, "Eventos", Icons.Default.Event),
    NavTab(Routes.SYNC, "Sincronización", Icons.Default.Sync),
    NavTab(Routes.PERFIL, "Perfil", Icons.Default.Person),
)

private val pestanaGestion = NavTab(Routes.GESTION, "Gestión", Icons.Default.Settings)

/** Las pestañas de la barra: "Gestión" (los mantenedores) solo existe para el coordinador. */
private fun pestanasPara(usuario: UserInfo): List<NavTab> =
    if (usuario.esCoordinador) pestanas.take(2) + pestanaGestion + pestanas.drop(2) else pestanas

@Composable
private fun BottomBar(actual: String, nav: NavHostController, usuario: UserInfo) {
    NavigationBar {
        pestanasPara(usuario).forEach { pestana ->
            NavigationBarItem(
                selected = pestana.ruta == actual,
                onClick = {
                    nav.navigate(pestana.ruta) {
                        // Una sola copia de cada pestaña, conservando su estado al volver a ella.
                        popUpTo(Routes.EVENTOS) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(pestana.icono, contentDescription = null) },
                label = { Text(pestana.titulo) },
            )
        }
    }
}

@Composable
fun AppNavigation(usuario: UserInfo) {
    val nav = rememberNavController()
    val sub = usuario.sub.orEmpty()

    fun barra(actual: String): @Composable () -> Unit = { BottomBar(actual, nav, usuario) }
    val atras: () -> Unit = { nav.popBackStack() }
    val argEvento = listOf(navArgument(Routes.ARG_EVENTO) { type = NavType.LongType })

    NavHost(nav, startDestination = Routes.EVENTOS) {
        composable(Routes.EVENTOS) {
            EventsScreen(
                usuario = usuario,
                onEvento = { nav.navigate(Routes.detalle(it)) },
                onCredenciales = { nav.navigate(Routes.CREDENCIALES) },
                barraInferior = barra(Routes.EVENTOS),
            )
        }
        composable(Routes.SYNC) { SyncScreen(sub, barra(Routes.SYNC)) }
        composable(Routes.PERFIL) { ProfileScreen(usuario, barra(Routes.PERFIL)) }
        composable(Routes.CREDENCIALES) { CredentialsScreen(atras) }
        composable(Routes.GESTION) {
            ManagementScreen(
                onProyectos = { nav.navigate(Routes.GESTION_PROYECTOS) },
                onEventos = { nav.navigate(Routes.GESTION_EVENTOS) },
                onAsistentes = { nav.navigate(Routes.GESTION_ASISTENTES) },
                barraInferior = barra(Routes.GESTION),
            )
        }
        composable(Routes.GESTION_PROYECTOS) { ProjectManagementScreen(atras) }
        composable(Routes.GESTION_EVENTOS) { EventManagementScreen(atras) }
        composable(Routes.GESTION_ASISTENTES) { AttendeeManagementScreen(atras) }

        composable(Routes.DETALLE, arguments = argEvento) { entrada ->
            val id = entrada.arguments!!.getLong(Routes.ARG_EVENTO)
            EventDetailScreen(
                eventoId = id,
                usuario = usuario,
                onAtras = atras,
                onEscanear = { nav.navigate(Routes.escanear(id)) },
                onLista = { nav.navigate(Routes.lista(id)) },
                onEncuesta = { nav.navigate(Routes.encuesta(it)) },
                onResumen = { nav.navigate(Routes.resumen(id)) },
            )
        }
        composable(Routes.ESCANEAR, arguments = argEvento) { entrada ->
            val id = entrada.arguments!!.getLong(Routes.ARG_EVENTO)
            ScannerScreen(
                eventoId = id,
                sub = sub,
                onAtras = atras,
                onLista = { nav.navigate(Routes.lista(id)) },
                onEncuesta = { nav.navigate(Routes.encuesta(it)) },
            )
        }
        composable(Routes.LISTA, arguments = argEvento) { entrada ->
            val id = entrada.arguments!!.getLong(Routes.ARG_EVENTO)
            AttendeeListScreen(id, sub, onAtras = atras, onEncuesta = { nav.navigate(Routes.encuesta(it)) })
        }
        composable(Routes.RESUMEN, arguments = argEvento) { entrada ->
            SummaryScreen(entrada.arguments!!.getLong(Routes.ARG_EVENTO), atras)
        }
        composable(
            Routes.ENCUESTA,
            arguments = listOf(navArgument(Routes.ARG_ASISTENCIA) { type = NavType.StringType }),
        ) { entrada ->
            SurveyScreen(entrada.arguments!!.getString(Routes.ARG_ASISTENCIA).orEmpty(), sub, onTerminar = atras)
        }
    }
}
