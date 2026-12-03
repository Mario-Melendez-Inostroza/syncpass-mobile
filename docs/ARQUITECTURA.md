# Arquitectura de SyncPass (modelo C4)

Este documento describe la arquitectura de **SyncPass** con el modelo **C4** en tres niveles: **C1 Contexto**, **C2 Contenedores** y
**C3 Componentes** (este último, de la **app Android** y su arquitectura **MVVM**). Los diagramas están en Mermaid, así que se ven
directamente en GitHub y en el editor.

Los tres diagramas se renderizaron en Chromium con Mermaid 11 sin errores de sintaxis (1-dic-2026) y se guardaron como imagen en `docs/diagramas/`.

Todo lo que aparece aquí existe en el código o en la nube desplegada. Lo que **no** está comprobado se dice al final
([Limitaciones](#limitaciones-y-lo-que-no-está-comprobado)).

> Documentos relacionados: [`ALCANCE.md`](ALCANCE.md) (qué hace el sistema), [`DECISIONES.md`](DECISIONES.md) (por qué se decidió así),
> el README de la app y el README del backend (`syncpass-api`).

---

## C1 · Contexto del sistema

**Qué responde este nivel:** quién usa SyncPass y con qué servicios externos habla.

SyncPass resuelve la toma de asistencia en terreno de proyectos de vinculación comunitaria: el monitor registra la asistencia con el
teléfono **aunque no haya señal**, y los datos viajan al servidor cuando vuelve la conexión. El coordinador ve el quórum y los
informes. El asistente (beneficiario) se inscribe a talleres y muestra su código QR.

```mermaid
flowchart TB
    coord(["<b>Coordinador</b><br/>Docente o coordinador(a) de proyecto<br/><i>grupo COORDINADOR</i>"])
    monitor(["<b>Monitor</b><br/>Estudiante voluntario en terreno<br/><i>grupo MONITOR</i>"])
    asistente(["<b>Asistente</b><br/>Beneficiario comunitario<br/><i>grupo ASISTENTE</i>"])

    subgraph sp["Sistema SyncPass"]
        syncpass["<b>SyncPass</b><br/>Registro de asistencia en terreno,<br/>con o sin conexión, y gestión de<br/>proyectos, eventos y quórum"]
    end

    cognito[["<b>Amazon Cognito</b><br/>[sistema externo]<br/>Usuarios, contraseñas y grupos"]]
    supabase[("<b>Supabase PostgreSQL</b><br/>[sistema externo]<br/>Base de datos gestionada")]
    ntfy[["<b>ntfy</b><br/>[sistema externo]<br/>Avisos push"]]

    monitor -- "Marca asistencia con QR o lista,<br/>sincroniza, responde encuestas" --> syncpass
    coord -- "Gestiona proyectos y eventos,<br/>ve quórum e informes, descarga CSV" --> syncpass
    asistente -- "Se registra, se inscribe a talleres,<br/>muestra su QR" --> syncpass
    syncpass -- "Autentica usuarios y lee<br/>sus grupos (HTTPS)" --> cognito
    syncpass -- "Guarda y consulta datos<br/>(JDBC, SQL)" --> supabase
    syncpass -. "Reenvía avisos (HTTPS)" .-> ntfy
```

*Imagen de respaldo (por si el visor no interpreta Mermaid): [`diagramas/c4_1_contexto.png`](diagramas/c4_1_contexto.png).*

| Elemento | Rol | Qué hace con SyncPass |
|---|---|---|
| **Coordinador** | Docente / coordinador(a) de proyecto | Todo lo del monitor, más: gestionar proyectos, eventos y asistentes, ver el quórum, los informes y descargar el CSV |
| **Monitor** | Estudiante voluntario en terreno | Descargar el catálogo, marcar asistencia, dar de alta a quien llega sin inscripción, aplicar la encuesta y sincronizar |
| **Asistente** | Beneficiario comunitario | Crear su cuenta, ver los talleres próximos, inscribirse o cancelar y mostrar su QR. No accede a nada del equipo |
| **Amazon Cognito** | Identidad | Guarda usuarios, contraseñas y grupos. **SyncPass no guarda contraseñas** |
| **Supabase PostgreSQL** | Datos | Base relacional; el esquema lo versiona Flyway |
| **ntfy** | Avisos | Servicio de notificaciones que usa el relé `POST /api/notificar` |

Equivalencia con los perfiles de la rúbrica: Docente = COORDINADOR; Voluntario / Estudiante voluntario = MONITOR; Estudiante
beneficiario = ASISTENTE (tipo ESTUDIANTE). El perfil «Administrador» es opcional en la rúbrica y no está implementado.

---

## C2 · Contenedores

**Qué responde este nivel:** de qué piezas desplegables se compone SyncPass, qué tecnología usa cada una y cómo se comunican.

```mermaid
flowchart LR
    monitor(["Monitor / Asistente"])
    coord(["Coordinador"])

    subgraph cliente["Dispositivos y navegadores"]
        app["<b>App Android</b><br/>[Kotlin, Jetpack Compose, MVVM]<br/>Room (offline), WorkManager,<br/>Retrofit, CameraX + ML Kit, GPS"]
        web["<b>Panel web</b><br/>[React 19, TypeScript, Vite]<br/>Proyectos, eventos, quórum, CSV"]
    end

    subgraph aws["AWS"]
        gw["<b>API Gateway HTTP</b><br/>[syncpass-api]<br/>Rutas públicas de autenticación y<br/>authorizer JWT para el resto"]
        cognito[["<b>Amazon Cognito</b><br/>[User Pool]<br/>Usuarios y grupos<br/>COORDINADOR, MONITOR, ASISTENTE"]]
        api["<b>API REST</b><br/>[Spring Boot 4, Java 21, EC2]<br/>Controller → Service → Repository<br/>Spring Security (resource server JWT)"]
    end

    db[("<b>Supabase PostgreSQL</b><br/>[9 tablas, Flyway V1–V5]<br/>Proyectos, eventos, asistentes,<br/>asistencias, encuestas, inscripciones")]

    monitor --> app
    coord --> web
    coord -.-> app

    app -- "1. HTTPS + JSON<br/>Authorization: Bearer" --> gw
    web -- "HTTPS + JSON" --> gw
    gw -. "2. valida el JWT<br/>(issuer y firma de Cognito)" .-> cognito
    gw -- "3. reenvía si es válido" --> api
    api -- "4. login, refresh, registro<br/>(SDK de AWS)" --> cognito
    api -- "5. JDBC / JPA<br/>(Session pooler)" --> db
```

*Imagen de respaldo (por si el visor no interpreta Mermaid): [`diagramas/c4_2_contenedores.png`](diagramas/c4_2_contenedores.png).*

### Flujo de datos, paso a paso

El recorrido pedido por la rúbrica es **App Móvil → API Gateway → Cognito → EC2 (Spring Boot) → Supabase**. En SyncPass Cognito
participa en **dos momentos distintos**:

| # | Quién → a quién | Qué pasa |
|---|---|---|
| 1 | App → **API Gateway** | Toda petición va al Gateway por HTTPS. La URL base sale de `.env` (`AppConfig`) y nunca está en el código |
| 2 | API Gateway → **Cognito** | En las rutas protegidas, el *authorizer* JWT valida el token contra el *issuer* y la firma del User Pool. Sin token válido responde **401** y la petición **no llega** a la EC2 |
| 3 | API Gateway → **EC2** | Si el token es válido, reenvía la petición a la API |
| 4 | **EC2** → Cognito | Solo para autenticar: `POST /api/auth/login` (entrega `accessToken`, `idToken` y `refreshToken`), `refresh`, `logout`, registro de asistente y recuperación de contraseña. La API **nunca** guarda contraseñas |
| 5 | EC2 → **Supabase** | La API vuelve a validar el JWT (*resource server*), traduce el grupo `cognito:groups` a un rol (`ROLE_*`) y consulta o escribe en PostgreSQL |

**Dos ejemplos concretos**

- **Iniciar sesión:** App → Gateway (ruta pública `/api/auth/login`) → EC2 → Cognito (valida usuario y contraseña) → los tokens vuelven por
  el mismo camino → la app los guarda **cifrados** (DataStore + Android Keystore).
- **Sincronizar asistencias:** App → Gateway (con el `accessToken`) → Cognito valida el JWT → EC2 (`POST /api/sync/asistencias`,
  rol MONITOR o COORDINADOR) → Supabase. El `uuid` que generó el teléfono hace la operación **idempotente**: reenviar el lote es
  inocuo.

**Decisiones de diseño que se ven en este nivel**

| Decisión | Por qué |
|---|---|
| La app y el panel web **no** hablan con Cognito ni con la base de datos: todo pasa por la API | Un solo lugar donde se decide quién puede hacer qué; los secretos nunca viajan al cliente |
| Cognito para usuarios y grupos | No se guardan contraseñas propias; el rol sale del grupo dentro del token |
| La app trabaja primero contra Room y sincroniza después (**offline-first**) | En barrios con poca señal el registro no puede depender de la red |
| API Gateway delante de la EC2 | Rechaza las peticiones sin token antes de que lleguen al servidor |

---

## C3 · Componentes de la app Android (MVVM)

**Qué responde este nivel:** cómo está organizada por dentro la app Android. Sigue **MVVM estricto**: la pantalla solo dibuja y avisa
eventos; el ViewModel guarda el estado y **solo conoce repositorios**; los repositorios son el único punto de acceso a los datos, ya
sean locales (Room) o remotos (Retrofit), y llegan a ellos a través de un **Datasource** (la excepción es la autenticación).

```mermaid
flowchart TB
    subgraph view["View · ui/ (Jetpack Compose)"]
        nav["<b>Navigation</b><br/>Rutas por rol"]
        screens["<b>Screens</b><br/>Login · Events · EventDetail · CheckIn (QR y lista)<br/>Survey · Sync · Profile · Credentials<br/>Summary (quórum) · Management · SignUp · Workshops · Credential"]
        comps["<b>Components</b><br/>BaseScreen · ScannerCamera · tema claro/oscuro"]
    end

    subgraph vm["ViewModel · ui/**/*ViewModel.kt (estado como StateFlow + UiState)"]
        vms["<b>16 ViewModels</b> + base CrudViewModel<br/>LoginViewModel · EventsViewModel · CheckInViewModel · SurveyViewModel ·<br/>SyncViewModel · ProfileViewModel · SessionViewModel · SummaryViewModel ·<br/>WorkshopsViewModel · ViewModels de gestión …"]
    end

    subgraph repo["Model · Repository · data/repository/ y core/auth/"]
        r1["CheckInRepository<br/><i>reglas de marcación y encuesta</i>"]
        r2["CatalogRepository<br/><i>eventos, asistentes, asistencias</i>"]
        r3["SyncRepository<br/><i>pendientes, fallidos, sincronizar</i>"]
        r4["LocationRepository"]
        r5["MyAccountRepository"]
        r6["SummaryRepository"]
        r7["ManagementRepository"]
        r8["AuthRepository<br/><i>login, refresh, sesión</i>"]
    end

    subgraph datasource["Datasource · data/local y data/remote"]
        lds["<b>Local Datasource</b><br/>CatalogLocalDataSource<br/>AttendanceLocalDataSource<br/>SurveyLocalDataSource"]
        rds["<b>Remote Datasource</b><br/>SyncRemoteDataSource<br/>ManagementRemoteDataSource<br/>MyAccountRemoteDataSource"]
    end

    subgraph local["Local"]
        room[("<b>Room</b> · AppDatabase<br/>CatalogDao · AttendanceDao · SurveyDao<br/>5 entidades, migraciones")]
        ds[("<b>Tokens cifrados</b><br/>DataStore + Android Keystore<br/>(TokenStorage)")]
        prefs[("<b>Preferencias</b><br/>SyncPrefs (DataStore)<br/>ThemePrefs (SharedPreferences)")]
    end

    subgraph remote["Remote · core/network/"]
        apis["<b>Retrofit</b><br/>AuthApi · SessionApi · MyAccountApi<br/>ManagementApi · SyncPassApi"]
        intc["<b>OkHttp</b><br/>TokenInterceptor ·<br/>TokenAuthenticator (renueva en 401)"]
    end

    subgraph sync["Sincronización · sync/"]
        engine["<b>SyncEngine</b><br/>lotes idempotentes por uuid"]
        work["<b>SyncWorker</b> (WorkManager)<br/>reintento y descarga periódica"]
    end

    subgraph nativo["APIs nativas de Android"]
        cam["CameraX + ML Kit<br/>(escáner QR)"]
        gps["FusedLocation<br/>(ubicación)"]
        noti["Notificaciones"]
    end

    di["<b>AppContainer</b><br/>inyección de dependencias manual"]
    cfg["<b>AppConfig</b><br/>URL desde .env"]

    nav --> screens
    screens --> comps
    screens -- "eventos del usuario /<br/>observa UiState" --> vms
    vms --> r1 & r2 & r3 & r4 & r5 & r6 & r7 & r8

    r1 --> lds
    r2 --> lds
    r3 --> lds
    r3 --> engine
    r4 --> gps
    r5 --> rds
    r6 --> rds
    r7 --> rds
    lds --> room
    rds --> apis
    r8 -- "autenticación,<br/>sin Datasource" --> apis
    r8 --> ds

    engine --> room
    engine --> prefs
    engine --> apis
    work --> engine
    apis --> intc
    intc -- "HTTPS" --> gw["API Gateway"]
    screens -. "permiso y vista previa" .-> cam
    di -. "crea y entrega" .-> vms
    cfg -. "URL base" .-> apis
    noti -. "avisa el resultado" .-> work
```

*Imagen de respaldo (por si el visor no interpreta Mermaid): [`diagramas/c4_3_componentes.png`](diagramas/c4_3_componentes.png).*

### Qué hace cada capa

| Capa | Dónde está | Responsabilidad | Regla |
|---|---|---|---|
| **View** | `ui/**/*Screen.kt`, `ui/components/`, `ui/Navigation.kt` | Dibujar el estado y avisar los toques | No toma decisiones; no conoce repositorios ni DAOs |
| **ViewModel** | `ui/**/*ViewModel.kt` y `*UiState.kt` | Guardar el estado de la pantalla (`StateFlow`) y ejecutar las acciones; sobrevive a girar la pantalla | **Solo conoce repositorios** (comprobado: ningún ViewModel importa un DAO, una API de Retrofit, `SyncEngine` ni `SyncScheduler`) |
| **Repository** | `data/repository/` (7) y `core/auth/AuthRepository.kt` | Único punto de acceso a los datos; decide si algo sale de Room o del servidor | Los ViewModels no saben de dónde vienen los datos; los repositorios de datos dependen de **Datasource**, no de un DAO ni de Retrofit; `AuthRepository` usa `AuthApi`, `SessionApi` y `TokenStorage` directamente |
| **Datasource** | `data/local/LocalDataSources.kt` y `data/remote/RemoteDataSources.kt` | Envuelven los DAO de Room (Local) y las APIs de datos de Retrofit (Remote) y exponen sus mismas operaciones | Es lo que usan los repositorios de datos para tocar Room o la red; la autenticación no pasa por aquí |
| **Local** | `data/local/` (Room), DataStore | Persistencia en el teléfono: catálogo, asistencias y encuestas pendientes (Room); tokens cifrados (DataStore + Keystore); preferencias de sincronización y de tema | Todo registro de terreno se guarda aquí **primero** |
| **Remote** | `core/network/` | Retrofit, DTO e interceptores; renovación automática del token | La cabecera `Authorization` la pone el interceptor, nunca el código de las pantallas |
| **Sync** | `sync/` | Enviar lo pendiente por lotes y descargar el catálogo; reintentar con WorkManager | Un `uuid` generado en el teléfono hace cada envío idempotente |

### Cómo viaja una marcación de asistencia (offline-first)

1. El monitor escanea un QR (`ScannerCamera`, CameraX + ML Kit) en `CheckInScreens`.
2. `CheckInViewModel` pide la ubicación a `LocationRepository` (opcional: sin permiso o señal, se sigue sin ella).
3. `CheckInRepository.marcarAsistencia` valida (evento y asistente existen, no está ya marcado) y guarda en **Room** con
   `estadoSync = PENDIENTE` y un `uuid` propio. **No necesita red.**
4. `SyncRepository.solicitarEnvio()` pide a WorkManager que envíe en cuanto haya conexión.
5. `SyncEngine` primero baja el catálogo, luego sube los lotes en orden (asistentes nuevos → asistencias → encuestas) y marca cada registro `SINCRONIZADO` o
   `FALLIDO` con su motivo. El botón **Sincronizar ahora** hace lo mismo a mano.

### Secuencia: inicio de sesión y renovación de token

```mermaid
sequenceDiagram
    actor U as Usuario
    participant App as App (LoginViewModel)
    participant API as API Gateway + EC2
    participant Cog as Cognito
    U->>App: correo y contraseña
    App->>API: POST /api/auth/login
    API->>Cog: autenticar
    Cog-->>API: access, id y refresh token + grupo
    API-->>App: tokens y rol (COORDINADOR, MONITOR o ASISTENTE)
    App->>App: guarda los tokens cifrados (DataStore + Keystore)
    Note over App,API: Cada llamada lleva Authorization: Bearer access token
    App->>API: GET /api/sync/catalogo
    API-->>App: 401 (token vencido)
    App->>API: POST /api/auth/refresh (refresh token)
    API-->>App: access token nuevo
    App->>API: repite la llamada original
    API-->>App: 200 con el catálogo
```

### Secuencia: sincronización por lotes

```mermaid
sequenceDiagram
    participant VM as ViewModel
    participant Rep as Repository
    participant Room as Room
    participant WM as WorkManager
    participant SE as SyncEngine
    participant API as API
    VM->>Rep: marcar asistencia
    Rep->>Room: guarda con estadoSync = PENDIENTE y uuid propio
    Rep->>WM: solicitarEnvio()
    WM->>SE: cuando hay conexión
    SE->>API: GET /api/sync/catalogo
    API-->>SE: catálogo incremental
    SE->>Room: actualiza el catálogo
    SE->>API: POST /api/sync/asistentes (nuevos)
    SE->>API: POST /api/sync/asistencias
    SE->>API: POST /api/sync/encuestas
    API-->>SE: ACEPTADO, DUPLICADO o RECHAZADO por registro
    SE->>Room: SINCRONIZADO o FALLIDO con motivo
```

Estos dos diagramas están escritos en Mermaid (GitHub los dibuja); no se exportaron a imagen como los C4.

### Seguridad y configuración

- Los tokens se guardan **cifrados** (DataStore + Android Keystore); el registro HTTP solo existe en debug y oculta `Authorization`.
- La URL de la API viene de `.env` → `BuildConfig.API_BASE_URL` → `AppConfig`; no está escrita en el código.
- Cada ruta del servidor exige un rol; si el rol no corresponde responde **403**, aunque la app mostrara el botón.

---

## Limitaciones y lo que no está comprobado

- **Login real con un usuario de cada rol:** desde la app solo se recorrió el del Coordinador; faltan Monitor y Asistente (hacen falta
  cuentas reales). Sí se comprobó que `GET /api/health` responde 200, que una ruta protegida sin token responde 401 y que un login con
  datos vacíos responde 400.
- **Supabase:** revisado el 2-dic-2026: la Data API está desactivada y el Security Advisor no reporta errores ni advertencias. La base
  solo la usa la API, no los clientes.
- **Ubicación:** la app espera 3 segundos como máximo; si el teléfono tarda más, la marcación se guarda sin ubicación. En el emulador
  la primera lectura tardó unos 4 segundos; falta medirlo en un teléfono real.
- **Validación del JWT en la API:** emisor, firma, caducidad, `token_use=access` y `client_id` (`AccessTokenValidator`). El access
  token de Cognito no trae `aud`; su equivalente es `client_id`, que solo se comprueba si está configurado.
- **Capa `Datasource`:** agregada el 1-dic (la rúbrica la nombra; el proyecto de referencia del profesor no la tiene). Son envoltorios finos
  por delegación (`class CatalogLocalDataSource(dao: CatalogDao) : CatalogDao by dao`): no agregan lógica. `SyncEngine` y `SyncState`
  (capa de sincronización, no de pantallas) siguen usando los DAO directamente, `SyncEngine` también `SyncPassApi`, y `AuthRepository` usa
  `AuthApi` y `SessionApi` sin Datasource.
- **Equivalencia de perfiles** con la rúbrica (Estudiante, Docente, Voluntario): ver C1; el perfil «Administrador» no existe.
- Los diagramas describen lo implementado hoy; si cambia la arquitectura, se actualizan en el mismo commit.
