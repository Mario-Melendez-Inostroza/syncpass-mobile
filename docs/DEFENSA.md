# Guía de estudio para la defensa

La defensa vale el **40 %** de la nota: el docente hace 3 preguntas y hay que responder bien **2**. Se evalúa: autoría del código, sincronización offline,
flujo de autenticación, arquitectura MVVM y coherencia entre `/docs` y el código. Esta guía es para **estudiar**, no para leer en voz alta.

Rutas relativas a `SyncPass/app/src/main/java/com/android/syncpass/` (app) y a `fs2-api/src/main/java/com/duoc/cursos/` (backend), salvo que se indique otra cosa.

---

## 1. Mapa pregunta → archivo

| Si preguntan por… | Abre primero | Luego |
|---|---|---|
| **El flujo de login** | `ui/login/LoginViewModel.kt` | `core/auth/AuthRepository.kt` → `core/network/Apis.kt` (`AuthApi.login`) → backend `controller/AuthController.java` → `service/AuthService.java` |
| **Dónde se guarda el token** | `core/auth/TokenStorage.kt` (`DataStoreTokenStorage`, `KeystoreSecretCipher`) | `AppContainer.kt` |
| **Cómo se envía el token y se renueva** | `core/network/TokenInterceptors.kt` (`TokenInterceptor`, `TokenAuthenticator`) | `core/network/NetworkFactory.kt` |
| **Cómo se sabe el rol** | `core/auth/JwtClaims.kt` (lee `cognito:groups`), `core/auth/UserInfo` | `ui/Navegacion.kt` (rutas por rol); backend `config/SecurityConfig.java` |
| **La sesión y el cierre de sesión** | `ui/sesion/SesionViewModel.kt` | `AuthRepository.cerrarSesion()` |
| **Cómo funciona el modo sin conexión** | `data/repository/RegistroRepository.kt` (`marcarAsistencia`) | `data/local/Entities.kt`, `data/local/Daos.kt`, `data/local/AppDatabase.kt` |
| **Cómo se sincroniza** | `sync/SyncEngine.kt` | `sync/SyncWork.kt` (WorkManager), `data/repository/SincronizacionRepository.kt`; backend `sync/service/SyncService.java` |
| **Por qué no se duplican los registros** | el `uuid` que genera el teléfono (`core/Util.kt` `GeneradorUuid`) | backend `SyncService` (idempotencia por `uuid`), prueba `SyncServiceTest` |
| **Qué es MVVM aquí** | `ui/asistencia/MarcarViewModel.kt` (ViewModel) y `ui/asistencia/MarcarScreens.kt` (View) | `data/repository/*` (Repository), `data/local` y `core/network` (Local y Remote) |
| **Por qué ningún ViewModel toca la base ni Retrofit** | `data/repository/CatalogoRepository.kt` | `docs/ARQUITECTURA.md` (C3) |
| **Cómo se prueba** | `app/src/test/…/ui/ViewModelsTest.kt`, `data/repository/RepositoriosTest.kt` | `app/build.gradle.kts` (`jacocoLogicaReport`); web: `src/**/*.test.tsx` |
| **La nube** | `docs/ARQUITECTURA.md` (C2) | `fs2-api/deploy/crear-api-gateway.sh`, `fs2-api/README.md` |
| **El alta de alguien sin inscripción** | `RegistroRepository.altaYMarcar` | `sync/SyncEngine.kt` (las altas se suben antes que las asistencias) |
| **La URL de la API / secretos** | `core/config/AppConfig.kt`, `app/build.gradle.kts` | `.env.example` |
| **La firma del AAB** | `docs/GUIA_FIRMADO_AAB.md` | `app/build.gradle.kts` (`signingConfigs`) |
| **Qué se pidió y qué se hizo** | `docs/ALCANCE.md` (RF, RNF, matriz) | `docs/MOCKUPS.md` |

---

## 2. Respuestas modelo (30 a 60 segundos cada una)

**¿Cómo funciona el login de punta a punta?**
El usuario escribe correo y contraseña en `LoginScreen`; `LoginViewModel` valida (correo con `@`, contraseña no vacía) **sin llamar al servidor** si falla. Si es válido llama a
`AuthRepository`, que hace `POST /api/auth/login` por Retrofit. La petición pasa por el **API Gateway** hasta la API de Spring, que autentica contra **Cognito** y devuelve `accessToken`,
`idToken` y `refreshToken`. La app los guarda **cifrados** (DataStore + Android Keystore). `SesionViewModel` observa si hay tokens y cambia la pantalla sola; el **rol** sale del claim
`cognito:groups` del token. Desde ahí `TokenInterceptor` pone `Authorization: Bearer` en cada petición, y `TokenAuthenticator` renueva el token si el servidor responde 401.

**¿Cómo se protege la API?**
Dos capas. El Gateway valida el JWT (emisor y cliente) en las rutas protegidas. **Pero** el puerto 8080 de la EC2 es público (arquitectura del proyecto de referencia), así que la
seguridad real está en **Spring Security**, que por sí mismo valida firma, emisor, caducidad, `token_use=access` y `client_id`, y exige el rol por ruta (`SecurityConfig`): coordinador, monitor o asistente.
Sin token responde 401; con el rol equivocado, 403. Lo documentamos como riesgo aceptado (`AUDITORIA_GENERAL.md` §9 ter, en la carpeta `docs/` de `SyncPass-Analisis`, fuera de los repositorios): el tramo Gateway → EC2 va por HTTP y falta *throttling*; la mejora sería un VPC Link.

**¿Cómo funciona el modo offline?**
Cuando el monitor marca a alguien, `RegistroRepository` lo guarda **primero en Room** con estado `PENDIENTE` y un `uuid` que genera el teléfono; no necesita red. Después se pide el envío:
`WorkManager` ejecuta `SyncEngine` en cuanto hay conexión (o el botón «Sincronizar ahora»). El motor descarga el catálogo y sube **en orden**: altas de personas nuevas, asistencias y encuestas, en lotes.
El servidor responde por cada registro `ACEPTADO`, `DUPLICADO` o `RECHAZADO` y la app marca `SINCRONIZADO` o `FALLIDO` con su motivo.

**¿Por qué reenviar un lote no duplica datos?**
Porque la clave es el `uuid` generado en el teléfono y el servidor es **idempotente**: si ya lo tiene, responde `DUPLICADO` y no inserta de nuevo. Además cada registro corre en su propia transacción: uno inválido no tumba al resto.

**¿Qué es MVVM en su proyecto y qué lo hace «estricto»?**
Tres capas. **View**: las pantallas de Compose, que solo dibujan y avisan toques. **ViewModel**: guarda el estado (`StateFlow` y un `UiState`) y ejecuta acciones; **solo conoce repositorios**.
**Model**: los repositorios, que deciden si algo sale de **Room** (local) o de **Retrofit** (remoto). Lo comprobamos con `grep`: ningún ViewModel importa un DAO, una API de Retrofit, `SyncEngine` ni `SyncScheduler`.

**¿Por qué los repositorios y no llamar directo al DAO desde el ViewModel?**
Porque así el ViewModel se prueba con repositorios falsos, sin Room ni red; y si cambia el origen de los datos (Room o servidor) no se toca la pantalla. Tenemos 198 pruebas unitarias en la app (ViewModels, repositorios, sincronización y red).

**¿Qué hace el ViewModel y qué la pantalla?**
La pantalla muestra el `UiState` y reenvía eventos. El ViewModel valida, decide y llama al repositorio. Ejemplo: `MarcarViewModel` evita lecturas repetidas del mismo QR (antirrebote de 4 s) y bloquea toques mientras guarda.

**¿Qué APIs nativas usan?**
**Cámara** (CameraX + ML Kit para leer QR) y **ubicación** (FusedLocation, referencial); además notificaciones del sistema y WorkManager. La ubicación **nunca rechaza** una marcación: el servidor solo la clasifica
(`VALIDA`, `FUERA_DE_RADIO`, `SIN_UBICACION`).

**¿Cómo se prueba y cuánta cobertura hay?**
198 pruebas unitarias en la app y 217 en el backend, 230 en la web. Cobertura con JaCoCo: **82 % de líneas en la lógica** (ViewModels, repositorios, sincronización, red); 28 % si se cuentan también las pantallas de
Compose, que no se prueban con pruebas unitarias. En la web, Vitest Browser Mode: 96 % de líneas. Probamos también que las pruebas **fallan** si se rompe una regla a propósito.

**¿Por qué Room y cómo manejan los cambios de esquema?**
Room es la persistencia local con 5 entidades. No usamos `fallbackToDestructiveMigration`: cada cambio lleva su `Migration` y una prueba instrumentada (`MigracionRoomTest`, 3 de 3 pasan en el emulador).

**¿Qué falta o qué limitaciones tiene?**
Decirlo con franqueza (ver §5): la ubicación no se pudo verificar en el emulador, la lectura de QR no se probó con una cámara real, el 8080 es público, y el tiempo de registro «menos de 5 s» es una meta, no una medición.

**¿Cómo se relaciona la documentación con el código?**
`ALCANCE.md` lista 24 RF y 12 RNF y una **matriz** RF ↔ pantalla ↔ endpoint ↔ prueba; `ARQUITECTURA.md` tiene los diagramas C4 y el flujo App → Gateway → Cognito → EC2 → Supabase. Cada fila apunta a archivos reales.

---

## 3. Guion de demostración (≈ 8 minutos)

Preparar **antes**: ver §4. Datos: solo ficticios (`DEMO-001`…).

| Min | Qué se muestra | Qué se dice |
|---|---|---|
| 0:00 | Pantalla de login; error con campos vacíos | Valida en el ViewModel, no llama al servidor |
| 0:45 | Iniciar sesión como **coordinador** | Token cifrado; el rol sale de `cognito:groups` |
| 1:30 | Lista de eventos y «Todo sincronizado» | Estado de sincronización siempre visible |
| 2:15 | **Apagar Wi-Fi y datos** → abrir evento → «Elegir de la lista» → registrar a alguien | Se guarda en Room como `PENDIENTE`; no hace falta red |
| 3:30 | Mostrar la banda «1 registro pendiente» | Offline-first |
| 4:00 | **Encender la red**: se envía solo (o «Sincronizar ahora») | `WorkManager` + `SyncEngine`, lotes idempotentes |
| 4:45 | Responder la **encuesta** al momento | Meta: subir la tasa de respuesta |
| 5:30 | **Quórum** del evento | Lo que ya se sincronizó; mínimo cumplido |
| 6:15 | **Gestión**: abrir Proyectos (sin borrar nada) | Reglas del servidor (409 al borrar con eventos) |
| 7:00 | Panel **web**: eventos, quórum, «Quién asistió» | Mismo backend, otro cliente |
| 7:45 | Abrir `docs/ARQUITECTURA.md` (C2) | Flujo de datos y por qué |

### Plan B

| Si falla… | Haz… |
|---|---|
| La EC2 está apagada o `/api/health` no responde | Iniciarla en el Learner Lab (revisar el rol `LabInstanceProfile`); mientras tanto mostrar **solo lo offline** (registrar sin red) y las capturas de `docs/MOCKUPS.md` |
| El Gateway da 503 | Es la EC2: igual que arriba |
| No hay internet en la sala | La demo offline funciona igual; mostrar la sincronización con las pruebas (`SyncEngineTest`) |
| El emulador o el teléfono fallan | Mostrar `docs/MOCKUPS.md` y el código; ejecutar `gradlew :app:testDebugUnitTest` en vivo |
| Se pierde la sesión de la app | Volver a iniciar sesión (la contraseña la escribes tú); tener la cuenta lista |

---

## 4. Lista del día

- [ ] **Learner Lab** iniciado y **EC2 `SyncPass-API` en ejecución** (se apaga al terminar cada sesión).
- [ ] `curl https://<api-gateway>/api/health` → `{"status":"UP"}` (el Gateway, no solo la EC2).
- [ ] La EC2 con el rol IAM `LabInstanceProfile` (sin él, crear cuentas de asistente falla con 503).
- [ ] Si hace falta desplegar: abrir el SSH del Security Group a **tu IP actual** (cambia).
- [ ] App instalada (`installDebug` o el APK firmado) y **con sesión iniciada**; Wi-Fi funcionando.
- [ ] Cuentas de prueba: coordinador (y, si las creas, monitor y asistente).
- [ ] Teléfono cargado, cámara y ubicación con permiso; modo avión a mano.
- [ ] Abiertos: `docs/ARQUITECTURA.md`, `docs/ALCANCE.md`, `docs/MOCKUPS.md`.
- [ ] Copia del keystore guardada fuera del PC.

---

## 5. Lo que NO hay que afirmar (para no caer en una pregunta trampa)

| No digas… | Di… |
|---|---|
| «Ya probé la ubicación» | Está implementada y la clasificación del servidor tiene pruebas; **no la pude verificar en el emulador** y falta un teléfono real |
| «El escáner lee los QR» | La cámara abre y la lectura tiene pruebas del código QR, pero **no la probé apuntando a un QR real** |
| «Registra en menos de 5 segundos» | Es una **meta del caso**; la espera del GPS está acotada a 3 s, pero no se midió |
| «La API es completamente segura» | Spring valida JWT y roles por sí mismo, pero el **8080 es público y el tramo Gateway → EC2 va sin cifrar**; riesgo documentado, mejora futura con VPC Link |
| «Cubrimos el 82 % de todo el código» | **82 % de la lógica**; 28 % contando las pantallas de Compose |
| «Probamos los tres roles» | Se probó el **coordinador**; monitor y asistente tienen pruebas automáticas, no recorrido real |
| «Recuperar contraseña funciona» | La pantalla web existe y tiene pruebas; **no se probó contra el backend real** |
| «Las horas de participación están hechas» | No: el modelo solo guarda la hora de marcación |

---

## 6. Simulacro: 10 preguntas para autoevaluarte

Responde en voz alta, 45 segundos cada una, y revisa con el §2.

1. ¿Qué pasa, paso a paso, desde que el monitor escanea un QR hasta que el registro está en Supabase?
2. ¿Por qué el `uuid` lo genera el teléfono y no el servidor?
3. ¿Qué diferencia hay entre `accessToken`, `idToken` y `refreshToken`, y cuál usa la API?
4. ¿Qué pasa si el token vence mientras el monitor trabaja?
5. Muéstrame en el código por qué `MarcarViewModel` no sabe que existe Room.
6. ¿Qué haría el sistema si dos monitores marcan a la misma persona sin red y luego sincronizan?
7. ¿Por qué se sube primero el alta de una persona nueva y después su asistencia?
8. ¿Qué protege tu API si alguien llama directo a la EC2 sin pasar por el Gateway?
9. ¿Dónde está la regla que impide que un asistente use `/api/sync`?
10. ¿Qué parte de `ALCANCE.md` no está implementada o no está comprobada?
