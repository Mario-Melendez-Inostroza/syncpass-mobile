package com.android.syncpass

import android.app.Application
import android.content.Context
import com.android.syncpass.core.AndroidNotifier
import com.android.syncpass.core.FusedLocationProvider
import com.android.syncpass.core.UuidGenerator
import com.android.syncpass.core.Notifier
import com.android.syncpass.core.TimeSource
import com.android.syncpass.core.ThemePrefs
import com.android.syncpass.core.config.AppConfig
import com.android.syncpass.core.LocationProvider
import com.android.syncpass.core.auth.AuthRepository
import com.android.syncpass.core.auth.DataStoreTokenStorage
import com.android.syncpass.core.auth.KeystoreSecretCipher
import com.android.syncpass.core.auth.TokenStorage
import com.android.syncpass.core.network.NetworkFactory
import com.android.syncpass.data.repository.CatalogRepository
import com.android.syncpass.data.repository.ManagementRepository
import com.android.syncpass.data.repository.MyAccountRepository
import com.android.syncpass.data.repository.CheckInRepository
import com.android.syncpass.data.repository.SummaryRepository
import com.android.syncpass.data.repository.SyncRepository
import com.android.syncpass.data.repository.LocationRepository
import com.android.syncpass.data.RoomTransaction
import com.android.syncpass.data.local.AppDatabase
import com.android.syncpass.data.local.AttendanceLocalDataSource
import com.android.syncpass.data.local.CatalogLocalDataSource
import com.android.syncpass.data.local.SurveyLocalDataSource
import com.android.syncpass.data.remote.ManagementRemoteDataSource
import com.android.syncpass.data.remote.MyAccountRemoteDataSource
import com.android.syncpass.data.remote.SyncRemoteDataSource
import com.android.syncpass.sync.DataStoreSyncPrefs
import com.android.syncpass.sync.SyncEngine
import com.android.syncpass.sync.SyncState
import com.android.syncpass.sync.SyncPrefs
import com.android.syncpass.sync.SyncScheduler
import com.android.syncpass.sync.WorkManagerSyncScheduler

/**
 * Inyección de dependencias manual. El caso exige Kotlin, Compose, MVVM, Room y Retrofit; no exige un
 * framework de DI, y para esta app un contenedor explícito es más fácil de leer y de probar.
 *
 * Todo es perezoso: nada se construye hasta que alguien lo pide. Los parámetros con valor por defecto son lo que
 * las pruebas de pantallas sustituyen (servidor, base, Keystore y WorkManager); la app usa siempre los de verdad.
 */
class AppContainer(
    contexto: Context,
    private val urlBase: String = AppConfig.apiBaseUrl,
    private val crearTokens: (Context) -> TokenStorage = { DataStoreTokenStorage(it, KeystoreSecretCipher()) },
    private val crearBase: (Context) -> AppDatabase = AppDatabase::crear,
    private val crearPreferencias: (Context) -> SyncPrefs = ::DataStoreSyncPrefs,
    private val crearProgramador: (Context) -> SyncScheduler = ::WorkManagerSyncScheduler,
) {

    private val contextoApp = contexto.applicationContext

    val tokenStorage: TokenStorage by lazy { crearTokens(contextoApp) }

    val red: NetworkFactory by lazy { NetworkFactory(urlBase, tokenStorage, BuildConfig.DEBUG) }

    val baseDeDatos: AppDatabase by lazy { crearBase(contextoApp) }

    val authRepository: AuthRepository by lazy { AuthRepository(red.authApi, red.sesionApi, tokenStorage) }

    val syncPrefs: SyncPrefs by lazy { crearPreferencias(contextoApp) }

    val temaPrefs: ThemePrefs by lazy { ThemePrefs(contextoApp) }

    val notificador: Notifier by lazy { AndroidNotifier(contextoApp) }

    val ubicacion: LocationProvider by lazy { FusedLocationProvider(contextoApp) }

    val syncScheduler: SyncScheduler by lazy { crearProgramador(contextoApp) }

    val registroRepository: CheckInRepository by lazy {
        CheckInRepository(
            catalogoDao = CatalogLocalDataSource(baseDeDatos.catalogoDao()),
            asistenciaDao = AttendanceLocalDataSource(baseDeDatos.asistenciaDao()),
            encuestaDao = SurveyLocalDataSource(baseDeDatos.encuestaDao()),
            reloj = TimeSource.Sistema,
            uuid = UuidGenerator.Aleatorio,
            transaccion = RoomTransaction(baseDeDatos),
        )
    }

    val syncEstado: SyncState by lazy {
        SyncState(baseDeDatos.asistenciaDao(), baseDeDatos.encuestaDao(), syncPrefs)
    }

    // Capa Repository: es lo único que los ViewModels conocen. Los DAO (Local) y las APIs de Retrofit (Remote)
    // quedan detrás de estos repositorios.
    val catalogoRepository: CatalogRepository by lazy {
        CatalogRepository(
            CatalogLocalDataSource(baseDeDatos.catalogoDao()),
            AttendanceLocalDataSource(baseDeDatos.asistenciaDao()),
        )
    }

    val sincronizacionRepository: SyncRepository by lazy {
        SyncRepository(
            estado = syncEstado,
            motor = syncEngine,
            scheduler = syncScheduler,
            asistenciaDao = AttendanceLocalDataSource(baseDeDatos.asistenciaDao()),
            encuestaDao = SurveyLocalDataSource(baseDeDatos.encuestaDao()),
        )
    }

    val ubicacionRepository: LocationRepository by lazy { LocationRepository(ubicacion) }

    val miCuentaRepository: MyAccountRepository by lazy { MyAccountRepository(MyAccountRemoteDataSource(red.miCuentaApi)) }

    val resumenRepository: SummaryRepository by lazy { SummaryRepository(SyncRemoteDataSource(red.syncPassApi)) }

    val gestionRepository: ManagementRepository by lazy { ManagementRepository(SyncRemoteDataSource(red.syncPassApi), ManagementRemoteDataSource(red.gestionApi)) }

    val syncEngine: SyncEngine by lazy {
        SyncEngine(
            api = red.syncPassApi,
            catalogoDao = baseDeDatos.catalogoDao(),
            asistenciaDao = baseDeDatos.asistenciaDao(),
            encuestaDao = baseDeDatos.encuestaDao(),
            prefs = syncPrefs,
            // Un asistente no sincroniza (el servidor se lo niega): sin usuario del equipo no hay nada que subir.
            subActual = { authRepository.usuarioActual()?.takeUnless { it.soloAsistente }?.sub },
            reloj = TimeSource.Sistema,
            transaccion = RoomTransaction(baseDeDatos),
        )
    }
}

class SyncPassApp : Application() {

    lateinit var contenedor: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        contenedor = AppContainer(this)
        // Descarga periódica de catálogo y reenvío de pendientes. Si ya está programada, no se duplica.
        contenedor.syncScheduler.programarPeriodica()
    }
}
