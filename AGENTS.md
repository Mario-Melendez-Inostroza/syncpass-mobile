# SyncPass (app Android) — guía para la IA

App del monitor y del coordinador, y portal del asistente. Registra asistencia con o sin conexión y sincroniza por lotes con el backend.

**Stack:** Kotlin · Jetpack Compose · Material 3 · MVVM · Room · Retrofit + OkHttp + Gson · WorkManager · CameraX + ML Kit · minSdk 26

Antes de tocar nada lee `docs/REGLAS.md` y `docs/CONTEXTO.md`; las decisiones ya tomadas están en `docs/DECISIONES.md` y
el estado del proyecto en `docs/ROADMAP.md`.

## Comandos

```
.\gradlew.bat :app:testDebugUnitTest    # pruebas unitarias (JVM, sin emulador)
.\gradlew.bat :app:assembleDebug        # APK de debug
.\gradlew.bat :app:lintDebug            # análisis estático
.\gradlew.bat :app:jacocoLogicaReport  # cobertura de la lógica (JaCoCo); rúbrica: mínimo 30 %
```

## Estructura

```
app/src/main/java/com/android/syncpass/
  ui/          Compose + ViewModels, una carpeta por pantalla (attendance, attendee, management, events, profile, theme …)
  sync/        SyncEngine (lógica pura), SyncWork (WorkManager)
  data/        repository/ (los repositorios que usan los ViewModels), local/ (Room y *LocalDataSource), remote/ (*RemoteDataSource), Mappers
  core/config/ AppConfig (URL de la API desde .env, nunca en el código)
  core/        auth/, network/ (Retrofit, DTO), qr/, ThemePrefs
  AppContainer inyección de dependencias manual
```

## Convenciones

- **MVVM estricto:** la pantalla (Compose) solo dibuja y avisa eventos; el ViewModel guarda el estado (`StateFlow`) y ejecuta
  acciones, y **solo conoce repositorios** (`data/repository`): ningún ViewModel importa un DAO, una API de Retrofit, `SyncEngine`
  ni `SyncScheduler`. Los DAO y las APIs de Retrofit quedan detrás de un Datasource (`data/local`, `data/remote`), y el repositorio solo usa Datasources.
- **Una clase por archivo para lo que se prueba o se reutiliza:** `…ViewModel.kt` y `…UiState.kt` van aparte de `…Screen.kt`.
- **Sin URL en el código:** la URL de la API viene de `.env` → `BuildConfig` → `AppConfig`. `.env` no se versiona.
- **Offline-first:** toda acción de registro se guarda primero en Room y se envía después; ninguna acción de terreno exige red.
- El `uuid` de cada registro lo genera el teléfono.
- Cambiar el esquema de Room exige una `Migration` y su prueba; no se usa `fallbackToDestructiveMigration`.
- Botones principales de 56 dp, áreas táctiles de al menos 48 dp, textos en español simple.
- Los colores y formas salen del tema (`ui/theme`), no se escriben colores sueltos en las pantallas.

## Antes de dar algo por terminado

1. `:app:testDebugUnitTest`, `:app:assembleDebug` y `:app:lintDebug` sin errores.
2. Hay pruebas para lo nuevo y fallan si se rompe la regla a propósito.
3. No se versionó ningún secreto, dato personal ni archivo de IDE.
4. El README y `docs/ROADMAP.md` reflejan lo hecho, y lo no comprobado está declarado.
