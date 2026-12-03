# Alcance de SyncPass (levantamiento funcional)

Este documento define **qué hace SyncPass y qué no**: requerimientos funcionales (RF), no funcionales (RNF), casos de uso detallados y flujos
principales. Nace del caso del curso (**DSY1105 · Desarrollo de Aplicaciones Móviles**, `caso.md`) y de lo que está implementado hoy.

- Arquitectura (cómo está hecho): [`ARQUITECTURA.md`](ARQUITECTURA.md).
- Decisiones (por qué): [`DECISIONES.md`](DECISIONES.md).
- **Verificado** significa que hay evidencia: **U** = prueba unitaria o de contrato, **E** = probado a mano en el emulador, **T** = probado en teléfono real.
  Donde dice «sin verificar» no se ha comprobado y no se afirma.

---

## 1. Qué problema resuelve

La asistencia a los talleres de vinculación comunitaria se toma **en papel**: se pierden hojas, hay filas de 15 a 20 minutos en la entrada, las
encuestas llegan semanas después (menos de 15 % responde) y varias unidades vecinales **no tienen señal**. SyncPass reemplaza el papel por una app
Android **offline-first** que registra la asistencia con **QR**, aplica la **encuesta en el momento**, y **sincroniza por lotes** con un backend
cuando vuelve la conexión. El coordinador ve el **quórum** y los **informes** en tiempo casi real.

**Metas del caso (son objetivos, no mediciones):** registrar en **menos de 5 segundos** por persona, **más de 65 %** de respuesta a la encuesta, **80 %** menos tiempo de
consolidación y **100 %** de operación sin conexión.

## 2. Perfiles de usuario

| Perfil de la rúbrica | Perfil del caso | Rol en el sistema (grupo de Cognito) | Qué hace |
|---|---|---|---|
| **Docente** | Docente / Coordinador(a) de Proyecto | `COORDINADOR` | Todo lo del monitor, más gestionar proyectos, eventos y asistentes, ver el quórum, los informes y el CSV |
| **Voluntario** (y **Estudiante** voluntario) | Estudiante Voluntario / Monitor | `MONITOR` | Descargar el catálogo, marcar asistencia, dar de alta a quien llega sin inscripción, aplicar la encuesta y sincronizar |
| **Estudiante** (beneficiario) | Beneficiario Comunitario / Asistente | `ASISTENTE` (tipo `ESTUDIANTE`, `VECINO` o `DOCENTE`) | Crear su cuenta, ver los talleres, inscribirse o cancelar y mostrar su QR. No accede a nada del equipo |
| **Administrador** (opcional en la rúbrica) | — | — | **No está implementado** (fuera de alcance) |

Los asistentes **no son personas identificadas**: son un **código sintético** y un tipo. No existe ningún campo de nombre, correo, teléfono ni documento (caso §5.1).
Cada rol se decide por el grupo del token (`cognito:groups`) y el servidor responde **403** si la acción no le corresponde, aunque la app mostrara el botón
(`SecurityConfig.java` en el backend, `core/auth/JwtClaims.kt` en la app).

## 3. Requerimientos funcionales (RF)

| ID | Requerimiento | Rol | Prioridad | Verificado |
|---|---|---|---|---|
| **RF-01** | Iniciar sesión con correo y contraseña; la sesión se conserva al cerrar y abrir la app | Todos | Alta | U · E (coordinador) |
| **RF-02** | Renovar el token automáticamente al vencer, sin pedir otra vez la contraseña | Todos | Alta | U |
| **RF-03** | Mostrar solo las pantallas y acciones del rol; el servidor rechaza con 403 lo que no corresponde | Todos | Alta | U · E (coordinador) |
| **RF-04** | Descargar y guardar en el teléfono el catálogo de proyectos, eventos y asistentes (incremental) | Monitor, Coordinador | Alta | U · E |
| **RF-05** | Registrar la asistencia **escaneando el QR** del asistente | Monitor, Coordinador | Alta | U · sin verificar en cámara |
| **RF-06** | Registrar la asistencia **eligiendo al asistente de una lista** con búsqueda por código, con confirmación | Monitor, Coordinador | Alta | U · E |
| **RF-07** | **Dar de alta a una persona sin inscripción** y marcarla presente en un solo paso, sin datos personales | Monitor, Coordinador | Alta | U · sin verificar en el emulador |
| **RF-08** | Impedir marcar dos veces a la misma persona en el mismo evento | Monitor, Coordinador | Alta | U · E |
| **RF-09** | Registrar **sin conexión**: toda marcación y encuesta se guarda primero en el teléfono con estado `PENDIENTE` | Monitor, Coordinador | Alta | U · verificado en emulador con modo avión y servidor de prueba local (2-dic-2026) |
| **RF-10** | **Sincronizar por lotes**: en segundo plano cuando hay red y con el botón «Sincronizar ahora»; reenviar es inocuo (idempotente por `uuid`) | Monitor, Coordinador | Alta | U · E (envío automático) |
| **RF-11** | Mostrar cuánto hay **pendiente**, **sincronizado** y **rechazado**, explicar el motivo del rechazo y permitir **reintentar** | Monitor, Coordinador | Media | U · E (pendientes) |
| **RF-12** | Aplicar la **encuesta de valoración** al marcar: satisfacción 1–5, utilidad 1–5 y comentario opcional (máx. 1000 caracteres) | Monitor, Coordinador | Alta | U |
| **RF-13** | Guardar la **ubicación referencial** de cada marcación; el servidor la clasifica (`VALIDA`, `FUERA_DE_RADIO`, `SIN_UBICACION`) y **nunca rechaza** por ella | Monitor, Coordinador | Media | U · sin verificar en el emulador |
| **RF-14** | Dar **retroalimentación inmediata** (confirmación, error, «Registrando…», pendiente de enviar) y avisos del sistema | Todos | Media | U · E · aviso de sincronización visto en emulador (2-dic-2026) |
| **RF-15** | **Gestionar proyectos, eventos (cupos, quórum mínimo, recinto, GPS) y asistentes** (crear, editar, eliminar) con las reglas del servidor (409 si hay dependencias) | Coordinador | Alta | U |
| **RF-16** | Ver el **quórum del evento** (marcados, mínimo, dentro/fuera del radio, encuestas y promedios); solo lo que ya se sincronizó | Coordinador | Alta | U · sin verificar con datos reales |
| **RF-17** | Imprimir o ver las **credenciales QR** de los asistentes (solo identificador sintético) | Coordinador | Media | U · sin verificar con lector |
| **RF-18** | **Informe de impacto** consolidado y **CSV** de asistencias (sin datos que identifiquen a nadie) | Coordinador (web) | Media | U (web) · sin verificar con datos reales |
| **RF-19** | **Crear cuenta de asistente** (correo, contraseña y tipo) e iniciar sesión sola | Asistente | Media | U |
| **RF-20** | Ver los **talleres próximos** con cupos disponibles; **inscribirse y cancelar** (409 si no hay cupo, ya está inscrito o el taller ya ocurrió) | Asistente | Media | U |
| **RF-21** | Mostrar la **credencial QR propia** | Asistente | Media | U · sin verificar con lector |
| **RF-22** | **Cerrar sesión** sin perder los registros pendientes de ese usuario | Todos | Media | U |
| **RF-23** | **Recuperar la contraseña** | Todos | Baja | API: implementado y con pruebas del controlador; web: **implementado** (`/#/recuperar`; no se prueba contra el backend real por decisión del estudiante); app: **no implementado** |
| **RF-24** | **Panel web** del coordinador: ingreso, proyectos, eventos, quórum, asistentes, credenciales e informe | Coordinador | Alta | U (235 pruebas); sin verificar contra el servidor real |

## 4. Requerimientos no funcionales (RNF)

| ID | Categoría | Requerimiento | Cómo se cumple | Verificado |
|---|---|---|---|---|
| **RNF-01** | Rendimiento | Registrar a una persona en **menos de 5 segundos** | Guardado local inmediato; la espera del GPS se acota a **3 s** y nunca bloquea el registro | Sin medir (es una meta) |
| **RNF-02** | Disponibilidad | **100 % de las acciones de terreno sin conexión** | Room como fuente de datos; WorkManager reintenta; ninguna acción de terreno exige red | U · sin verificar con modo avión |
| **RNF-03** | Integridad | Sin pérdida ni duplicados al reenviar | `uuid` generado en el teléfono; lotes idempotentes; cada registro en su transacción; una marcación por persona y evento | U |
| **RNF-04** | Seguridad | Tokens protegidos; solo HTTPS en producción; sin secretos en el repositorio | Tokens en DataStore **cifrado** con Android Keystore; `allowBackup=false`; registro HTTP solo en debug y con `Authorization` oculto; `.env` y llaves ignorados por git | U · revisión de código |
| **RNF-05** | Seguridad | Autenticación y roles delegados a un servicio especializado | Amazon Cognito (la API no guarda contraseñas); API Gateway rechaza peticiones sin token válido | Verificado en la nube (401 sin token) |
| **RNF-06** | Privacidad | **Sin datos personales reales** (caso §5.1) | Asistentes con código sintético y tipo; datos de prueba ficticios; el CSV no identifica a nadie | Revisión |
| **RNF-07** | Compatibilidad | Android **8.0 (API 26) o superior** | `minSdk = 26`, `targetSdk = 37` | Compila; probado en Android API 37 (emulador) |
| **RNF-08** | Usabilidad | Botones grandes (56 dp principales, ≥ 48 dp táctiles), una mano, español simple, **modo claro y oscuro** | Tema Material 3 propio; componentes comunes | E (claro); modo oscuro y teléfono sin verificar |
| **RNF-09** | Mantenibilidad | **MVVM estricto**: la pantalla solo dibuja y el ViewModel solo conoce repositorios | 8 repositorios; ningún ViewModel importa DAO ni Retrofit | `grep` de imports · 213 pruebas |
| **RNF-10** | Calidad | Cobertura mínima de **30 %** verificable | JaCoCo: **83 %** de líneas en la lógica; en el reporte completo (con Compose y código generado), 55 % de líneas y 38 % de instrucciones y ramas | Reporte JaCoCo |
| **RNF-11** | Evolución | Cambios de esquema sin perder datos | Migraciones de Room y esquemas exportados; no se usa `fallbackToDestructiveMigration`; Flyway en el servidor | 3 pruebas instrumentadas ejecutadas en emulador (2-dic-2026) |
| **RNF-12** | Portabilidad | La URL de la API no está escrita en el código | `.env` → `BuildConfig` → `AppConfig` | Verificado |

## 5. Casos de uso

### CU-01 · Iniciar sesión
- **Actor:** cualquier usuario con cuenta · **Precondición:** tiene correo y contraseña; hay conexión.
- **Flujo principal:** (1) escribe correo y contraseña; (2) pulsa «Iniciar sesión»; (3) la app valida los campos; (4) el backend autentica contra Cognito y devuelve los tokens; (5) la app los guarda cifrados y abre las pantallas de su rol.
- **Alternativas y casos borde:** campos vacíos o sin `@` → «Escribe tu correo y tu contraseña.» **sin llamar al servidor**; credenciales inválidas → mensaje del servidor y se conserva el correo; cuenta sin confirmar o con contraseña temporal → mensaje específico; sin conexión → aviso claro; usuario sin ningún grupo válido → no entra.
- **Postcondición:** sesión activa y persistida; al reabrir la app entra directo.

### CU-02 · Registrar asistencia por QR
- **Actor:** monitor o coordinador · **Precondición:** sesión activa, catálogo descargado, evento abierto, permiso de cámara.
- **Flujo principal:** (1) abre el evento y pulsa «Escanear QR»; (2) apunta la cámara al QR; (3) la app valida el código y obtiene la ubicación (máx. 3 s); (4) guarda la asistencia como `PENDIENTE`; (5) muestra «Asistencia registrada» y ofrece la encuesta; (6) pide el envío en segundo plano.
- **Alternativas:** el mismo QR leído varias veces seguidas se ignora (antirrebote); QR que no es de SyncPass → error; persona ya marcada → aviso; asistente que no está en el catálogo → «Sincroniza y vuelve a intentar»; sin permiso de cámara → se ofrece la lista; sin ubicación → se guarda igual.
- **Postcondición:** una fila de asistencia con `uuid` propio; el contador «Marcados en esta visita» sube.

### CU-03 · Registrar asistencia desde la lista
- **Actor:** monitor o coordinador · **Precondición:** igual a CU-02.
- **Flujo principal:** (1) abre «Elegir de la lista»; (2) busca por código; (3) toca a la persona; (4) confirma «¿Marcar a X como presente?»; (5) ve «Registrando asistencia…»; (6) aparece «Asistencia registrada: X».
- **Casos borde:** quien ya está marcado se ve con ✔ y no se puede tocar; **mientras se guarda se bloquean más toques**; si el usuario sale durante la espera del GPS, **el registro igual se guarda** (corregido el 1-dic).

### CU-04 · Dar de alta a una persona sin inscripción
- **Actor:** monitor o coordinador · **Precondición:** evento abierto; **no necesita conexión**.
- **Flujo principal:** (1) «Agregar persona sin inscripción»; (2) elige el tipo (estudiante, vecino o docente); (3) la app crea la persona con un **id provisional negativo** y un código provisional (`NUEVO-…`) y la marca presente, **en una sola transacción**; (4) al sincronizar, el servidor le asigna su código real.
- **Regla:** cada toque crea una persona **nueva** (cada persona que llega sin inscripción es distinta). **No se guarda ningún dato personal.** Las altas se suben **antes** que las asistencias que las usan.

### CU-05 · Responder la encuesta
- **Actor:** monitor o coordinador (con el asistente) · **Precondición:** la asistencia existe.
- **Flujo principal:** (1) «Responder encuesta ahora» o desde el detalle del evento; (2) elige satisfacción y utilidad de 1 a 5 y, si quiere, un comentario; (3) guarda en el teléfono (sin conexión) y pide el envío.
- **Casos borde:** incompleta → no guarda; ya respondida → «Esta asistencia ya tiene una encuesta»; el comentario se corta en 1000 caracteres.

### CU-06 · Sincronizar
- **Actor:** monitor o coordinador (también ocurre solo) · **Precondición:** sesión activa; hay conexión.
- **Flujo principal:** (1) pulsa «Sincronizar ahora» o WorkManager lo hace al volver la red; (2) la app descarga el catálogo nuevo; (3) sube en orden **altas de asistentes → asistencias → encuestas**; (4) marca cada registro `SINCRONIZADO` o `FALLIDO` con su motivo; (5) muestra el resultado («Sincronizado: se enviaron N registros»).
- **Alternativas:** sin sesión → «Inicia sesión para sincronizar»; sin red → «Se enviará solo cuando vuelva la señal»; error del servidor → se reintenta más tarde; **nunca hay dos sincronizaciones a la vez**.

### CU-07 · Revisar y reintentar rechazados
- **Actor:** monitor o coordinador. (1) Abre la pestaña «Sincronización»; (2) ve cada rechazo con su motivo en lenguaje simple (p. ej. «El evento no existe en el servidor»); (3) pulsa «Reintentar» y el registro vuelve a `PENDIENTE`.

### CU-08 · Gestionar proyectos, eventos y asistentes
- **Actor:** coordinador (app y web) · **Precondición:** conexión (son tareas de oficina).
- **Flujo principal:** crear, editar o eliminar; la lista se recarga y se muestra «Proyecto creado.» o el aviso del servidor.
- **Reglas del servidor:** el quórum no supera los cupos; latitud y longitud van juntas; **no se elimina un proyecto con eventos ni un evento o asistente con asistencias** (409 con el motivo); el código del asistente lo genera el servidor (alta de 1 a 200).

### CU-09 · Ver el quórum
- **Actor:** coordinador · (1) abre el evento y «Ver quórum del evento»; (2) ve marcados y cupos, dentro/fuera del radio, sin ubicación, encuestas y promedios, primera y última marcación.
- **Caso borde:** solo cuenta lo **ya sincronizado**; un usuario sin grupo COORDINADOR recibe 403 y un mensaje que lo explica.

### CU-10 · Informe de impacto y CSV (web)
- **Actor:** coordinador. Consulta el informe consolidado (por proyecto o general) y descarga el CSV. Las celdas que empiezan con `=`, `+`, `-` o `@` se neutralizan contra inyección de fórmulas.

### CU-11 · Crear cuenta de asistente
- **Actor:** asistente. (1) «Soy asistente · Crear mi cuenta»; (2) correo, contraseña (mín. 8) y tipo; (3) la app crea la cuenta en el grupo ASISTENTE e inicia sesión sola.
- **Casos borde:** correo sin `@` o contraseña corta → error sin llamar al servidor; correo ya registrado → el motivo del servidor y se conserva la contraseña escrita. **El servidor no guarda correo ni nombre**, solo un código sintético.

### CU-12 · Inscribirse o cancelar en un taller
- **Actor:** asistente. Ve los talleres con cupos; «Inscribirme» o «Cancelar inscripción». **409** si no hay cupos, ya está inscrito o el taller ya ocurrió: se muestra el motivo tal cual.

### CU-13 · Mostrar mi credencial QR
- **Actor:** asistente. Su QR contiene solo el identificador sintético; el monitor lo escanea en la entrada (CU-02).

### CU-14 · Cerrar sesión
- **Actor:** cualquiera. Borra los tokens; **los registros pendientes no se borran** y esperan a que ese mismo usuario vuelva a entrar.

## 6. Flujos principales

**Día del evento (con y sin red)**

```
Monitor abre el evento ─► escanea QR / elige de la lista ─► [Room: PENDIENTE]  ◄── funciona SIN red
        │                                                         │
        └─► encuesta inmediata ─► [Room: PENDIENTE]               ▼
                                              WorkManager / «Sincronizar ahora»  (cuando hay red)
                                                         │
          altas de asistentes ─► asistencias ─► encuestas  (lotes idempotentes por uuid)
                                                         ▼
                          servidor: ACEPTADO | DUPLICADO | RECHAZADO(motivo)  ─►  [Room: SINCRONIZADO | FALLIDO]
```

**Autenticación:** App → API Gateway → API (EC2) → Cognito → tokens → almacenamiento cifrado → renovación automática en 401 (detalle en `ARQUITECTURA.md`, C2).

**Quórum en vivo:** el coordinador consulta `GET /api/eventos/{id}/resumen`; el servidor suma lo que los teléfonos ya subieron.

## 7. Fuera de alcance

| Fuera de alcance | Motivo |
|---|---|
| Perfil **Administrador** | Opcional en la rúbrica; no se implementó |
| **iOS** y **tablets** | El caso pide Android en teléfono (iOS «si aplica») |
| **Publicación en Google Play** | El caso es un **MVP académico** (§5.1); la app **no está publicada**. Se genera un AAB firmado solo como entregable |
| Datos personales reales, biometría | Prohibido por el caso (§5.1) |
| Recuperar contraseña desde la app | La API y la web ya lo ofrecen; en la app falta la pantalla (RF-23) |
| Gráficos en el informe, horas de participación por estudiante | Pendientes; hoy hay tablas y conteos |
| Propagar borrados del catálogo a teléfonos ya sincronizados | Límite conocido: el catálogo incremental solo envía lo nuevo o modificado |
| Propiedad usuario ↔ proyecto | Hoy cualquier coordinador edita cualquier proyecto |

## 8. Matriz de trazabilidad (RF ↔ pantalla ↔ endpoint ↔ prueba)

Pantallas de la app Android (`ui/…`); pruebas de la app (`app/src/test`) y del backend (`fs2-api/src/test`). La web se rastrea por ruta.

| RF | Pantalla (Android) | Endpoint | Pruebas |
|---|---|---|---|
| RF-01, RF-02, RF-22 | `LoginScreen`, `ProfileScreen` | `POST /api/auth/login`, `/refresh`, `/logout` | `AuthFlowTest`, `ViewModelsTest`, `ScreenViewModelsTest`; backend: `AuthControllerTest`, `AuthServiceTest` |
| RF-03 | Navegación por rol (`Navigation.kt`) | Todas las rutas protegidas (401/403) | `JwtClaimsTest`, `UserInfoTest`; backend: `SyncSecurityTest`, `SyncSecurityRealDecoderTest`, `JwtAuthoritiesConverterTest` |
| RF-04 | `EventsScreen`, `EventDetailScreen` | `GET /api/sync/catalogo` | `SyncEngineTest`, `SyncApiContractTest`, `RepositoriesTest`; backend: `SyncControllerTest`, `SyncServiceTest` |
| RF-05 | `ScannerScreen` | `POST /api/sync/asistencias` | `QrCodeTest`, `ViewModelsTest`, `CheckInRepositoryTest` |
| RF-06, RF-08 | `AttendeeListScreen` | `POST /api/sync/asistencias` | `ViewModelsTest`, `CheckInRepositoryTest` |
| RF-07 | `AttendeeListScreen` (diálogo «persona sin inscripción») | `POST /api/sync/asistentes` | `FieldRegistrationRepositoryTest`, `FieldRegistrationViewModelTest`, `FieldRegistrationSyncTest`, `AttendeesApiContractTest`; backend: `AttendeeCreateTest` |
| RF-09, RF-10, RF-11 | `SyncScreen`, `EventsScreen` | `POST /api/sync/{asistentes,asistencias,encuestas}` | `SyncEngineTest`, `ScreenViewModelsTest`, `RepositoriesTest`; backend: `SyncPersistenceTest`, `SyncServiceTest` |
| RF-12 | `SurveyScreen` | `POST /api/sync/encuestas` | `CheckInRepositoryTest`, `ScreenViewModelsTest` |
| RF-13 | `EventDetailScreen` (estado de la ubicación) | (en el lote de asistencias) | `ViewModelsTest`, `RepositoriesTest`; backend: `GeoTest` |
| RF-14 | Avisos de cada pantalla, `ResultCard` | — | `ViewModelsTest`, `FieldRegistrationViewModelTest` |
| RF-15 | `ManagementScreen`, `ProjectManagementScreen`, `EventManagementScreen`, `AttendeeManagementScreen` | `POST/PUT/DELETE /api/proyectos`, `/api/eventos`, `/api/asistentes` | `ManagementTest`, `RepositoriesTest`; backend: `CatalogAdminControllerTest`, `AttendeeManagementTest`, `MinimumQuorumTest` |
| RF-16 | `SummaryScreen` | `GET /api/eventos/{id}/resumen` | `ViewModelsTest`, `RepositoriesTest`; backend: `EventAttendancesTest`, `MinimumQuorumTest` |
| RF-17 | `CredentialsScreen` | (usa el catálogo) | `QrCodeTest`, `ScreenViewModelsTest` |
| RF-18 | Web: `/#/informes` | `GET /api/informes`, `/api/eventos/{id}/asistencias` | Web: pruebas de `ReportsPage` y `utils/csv`; backend: `ReportTest`, `EventAttendancesTest` |
| RF-19 | `SignUpScreen` | `POST /api/auth/registro-asistente` | `ScreenViewModelsTest`; backend: `AttendeeAccountTest` |
| RF-20 | `WorkshopsScreen` | `GET /api/mi/talleres`, `POST/DELETE /api/mi/talleres/{id}/inscripcion` | `ScreenViewModelsTest`, `RepositoriesTest`; backend: `AttendeeAccountTest` |
| RF-21 | `CredentialScreen` | `GET /api/mi/perfil` | `ScreenViewModelsTest`; backend: `MyProfileDtoTest` |
| RF-23 | App: sin pantalla · Web: `/#/recuperar` | `POST /api/auth/olvide-contrasena/{solicitar,confirmar}` | Backend: `PasswordRecoveryControllerTest`; web: pruebas de `RecoverPage`. Sin prueba contra el servidor real |
| RF-24 | Web: `/#/`, `/#/ingresar`, `/#/eventos/:id`, `/#/proyectos/…`, `/#/asistentes`, `/#/informes` | Todas las de coordinador | Web: 235 pruebas (Vitest Browser Mode) |

> Esta matriz se revisa cada vez que cambia una pantalla, un endpoint o una prueba. Si una fila deja de ser cierta, se corrige en el mismo commit.
