# Vistas de la app Android y trazabilidad visual

Capturas reales de la app (emulador Pixel, Android API 37, build de debug, **1-dic-2026**) y qué está implementado y qué queda pendiente.
**Todos los datos son ficticios** (`DEMO-001`, `docente.demo@example.com`, «Sede ficticia»), como exige el caso (§5.1). En el Perfil se tapó la línea que
muestra la URL del servidor (solo aparece en debug).

Documentos relacionados: [`ALCANCE.md`](ALCANCE.md) (RF y casos de uso) · [`ARQUITECTURA.md`](ARQUITECTURA.md).

---

## 1. Acceso y registro

| Login | Validación sin llamar al servidor | Crear cuenta de asistente |
|---|---|---|
| ![Login](mockups/01_login.png) | ![Validación](mockups/02_login_validacion.png) | ![Registro](mockups/03_registro_asistente.png) |
| RF-01 · CU-01 | RF-01 · CU-01 | RF-19 · CU-11 |

## 2. Registro de asistencia en terreno (Monitor y Coordinador)

| Eventos | Detalle del evento | Escáner QR |
|---|---|---|
| ![Eventos](mockups/04_eventos.png) | ![Detalle](mockups/05_detalle_evento.png) | ![Escáner](mockups/06_escaner_qr.png) |
| RF-04, RF-10 | RF-06, RF-13, RF-14 | RF-05 · CU-02 |

| Elegir de la lista | Quórum del evento | Encuesta de valoración |
|---|---|---|
| ![Lista](mockups/07_lista_asistentes.png) | ![Quórum](mockups/08_quorum.png) | ![Encuesta](mockups/09_encuesta.png) |
| RF-06, RF-07, RF-08 · CU-03, CU-04 | RF-16 · CU-09 | RF-12 · CU-05 |

| Sincronización |
|---|
| ![Sincronización](mockups/10_sincronizacion.png) |
| RF-10, RF-11 · CU-06, CU-07 |

## 3. Gestión (Coordinador)

| Gestión | Proyectos | Eventos (talleres) | Asistentes |
|---|---|---|---|
| ![Gestión](mockups/11_gestion.png) | ![Proyectos](mockups/12_gestion_proyectos.png) | ![Eventos](mockups/13_gestion_eventos.png) | ![Asistentes](mockups/14_gestion_asistentes.png) |
| RF-15 | RF-15 · CU-08 | RF-15 · CU-08 | RF-15 · CU-08 |

## 4. Perfil y credenciales

| Perfil | Credenciales QR |
|---|---|
| ![Perfil](mockups/15_perfil.png) | ![Credenciales](mockups/16_credenciales_qr.png) |
| RF-22 · CU-14 | RF-17 |

## 5. Modo oscuro

| Eventos | Detalle | Perfil | Gestión |
|---|---|---|---|
| ![Eventos oscuro](mockups/17_eventos_oscuro.png) | ![Detalle oscuro](mockups/18_detalle_oscuro.png) | ![Perfil oscuro](mockups/19_perfil_oscuro.png) | ![Gestión oscuro](mockups/20_gestion_oscuro.png) |

---

## 6. Trazabilidad visual: qué está implementado y qué queda

Estados: **Implementada y probada** = hay captura de esta app corriendo y se probó el flujo · **Implementada, sin captura** = existe en el código y en las pruebas
unitarias, pero no se pudo capturar · **Backlog** = no está implementada.

| Vista o funcionalidad | Rol | Estado | Evidencia |
|---|---|---|---|
| Login y validación de campos | Todos | **Implementada y probada** | Capturas 01 y 02; login real del coordinador |
| Crear cuenta de asistente | Asistente | **Implementada**; solo se vio la pantalla (no se envió: no se crean cuentas) | Captura 03; pruebas unitarias |
| Lista de eventos con estado de sincronización | Monitor, Coordinador | **Implementada y probada** | Captura 04; envío automático al volver la red |
| Detalle del evento y registros del teléfono | Monitor, Coordinador | **Implementada y probada** | Captura 05 |
| Escáner QR | Monitor, Coordinador | **Implementada**; la cámara abre y muestra la vista previa, **la lectura de un QR no se pudo probar** (el emulador no tiene un QR que apuntar) | Captura 06 |
| Elegir de la lista y confirmar | Monitor, Coordinador | **Implementada y probada** | Captura 07; el registro se guarda aunque se salga de la pantalla |
| Alta de persona sin inscripción | Monitor, Coordinador | **Implementada**, sin captura propia | Pruebas unitarias; el botón «Agregar persona sin inscripción» se ve en la captura 07 |
| Quórum del evento | Coordinador | **Implementada y probada** | Captura 08 (7 de 30 marcados) |
| Encuesta de valoración | Monitor, Coordinador | **Implementada y probada** | Captura 09; se guardó 5/4 y quedó sincronizada |
| Pestaña Sincronización (pendientes, enviados, rechazados) | Monitor, Coordinador | **Implementada y probada** | Captura 10 |
| Gestión de proyectos, eventos y asistentes | Coordinador | **Implementada**; solo se vieron las listas (no se crearon ni borraron datos) | Capturas 11 a 14; pruebas unitarias |
| Perfil y cerrar sesión | Todos | **Implementada y probada** | Capturas 15 y 19 |
| Credenciales QR de asistentes | Coordinador | **Implementada y probada**; la lectura de esos QR no se probó | Captura 16 |
| Modo oscuro | Todos | **Implementada y probada** en 4 pantallas | Capturas 17 a 20 |
| Talleres e inscripción del asistente | Asistente | **Implementada, sin captura** | Pruebas unitarias; falta una cuenta de asistente |
| Credencial QR del asistente | Asistente | **Implementada, sin captura** | Pruebas unitarias; falta una cuenta de asistente |
| Operación sin conexión | Monitor, Coordinador | **Implementada y probada** | Con el Wi-Fi apagado el registro quedó pendiente; al volver la red se envió solo |
| Ubicación referencial | Monitor, Coordinador | **Implementada, sin verificar en el emulador** (queda `SIN_UBICACION`); el quórum del servidor ya cuenta 2 marcaciones `FUERA_DE_RADIO` hechas antes, no desde este emulador | Captura 08 |
| Recuperar contraseña | Todos | **Backlog** (la API lo ofrece; no hay pantalla) | `ALCANCE.md`, RF-23 |
| Quórum mínimo visible en el evento | Monitor, Coordinador | **Backlog** | `ROADMAP_MOVIL.md`, M-88 |
| Horas de participación y lista de quién asistió | Coordinador | **Backlog** | `ROADMAP_MOVIL.md`, M-94 |
| Propagar borrados del catálogo al teléfono | Todos | **Backlog** (límite de la API) | `ROADMAP_API.md`, A-50 |
| Informe de impacto y CSV | Coordinador | **Solo en la web** | `ROADMAP_WEB.md` |
| Perfil Administrador | — | **Fuera de alcance** | `ALCANCE.md` §7 |

## 7. Observaciones de diseño detectadas al capturar

- La tarjeta de aviso («Asistencia registrada…») empuja la lista hacia abajo y el último asistente queda fuera de la vista: conviene mostrarla como aviso flotante o dejar un margen.
- En «Eventos (talleres)» el campo «Quórum mínimo» aparece como «—» en todos los eventos: los datos de prueba no lo definen.
