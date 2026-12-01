# Firma de la app y generación del AAB

Se siguió la guía `guia-firmando-aab` del profesor, **con los datos del titular de este proyecto** (no los del ejemplo de la guía). Este documento
deja constancia verificable de la firma. **No contiene contraseñas.**

## Resultado

| Dato | Valor |
|---|---|
| Archivo | `app/build/outputs/bundle/release/app-release.aab` (≈ 28 MB; la carpeta `build/` no se versiona) |
| Generado con | `./gradlew :app:bundleRelease` (release **sin minificar**: `optimization { enable = false }`) |
| `applicationId` | `com.android.syncpass` |
| Publicada en Google Play | **No.** Es un MVP académico (caso §5.1); la clave de esta guía solo firma el AAB |
| Titular del certificado | `CN=Mario Meléndez, OU=Vespucio, O=Duoc UC, L=Santiago, ST=Metropolitana, C=CL, EMAILADDRESS=<correo institucional del titular>` (el correo real está en el certificado, no se publica aquí) |
| Alias | `upload` |
| Algoritmo | RSA 2048 bits, firma `SHA384withRSA`, tipo de almacén JKS |
| Vigencia | del 01-12-2026 al 17-04-2054 (10000 días) |
| **Huella SHA-256** | `29:85:A8:93:36:23:1C:D4:FD:D7:96:0B:30:E4:5F:D6:5E:E1:BA:8A:1D:CA:55:68:95:DF:48:BA:C0:08:E8:B2` |

## Verificación realizada (1-dic-2026)

| Comprobación | Comando | Resultado |
|---|---|---|
| Compila el bundle | `./gradlew :app:bundleRelease` | `BUILD SUCCESSFUL` |
| La firma es válida | `jarsigner -verify -verbose -certs app-release.aab` | `jar verified.` |
| Las huellas coinciden | `keytool -list -v -keystore … -alias upload` y `keytool -printcert -jarfile app-release.aab` | Las dos líneas `SHA256:` son idénticas |
| El debug sigue compilando | `./gradlew :app:assembleDebug` | `BUILD SUCCESSFUL` |
| Los secretos no se versionan | `git check-ignore` y `git status` | `.jks` y `.properties` ignorados |

Los avisos de «cadena no validada» y «sin marca de tiempo» de `jarsigner` son normales en un certificado autofirmado de subida.

## Dónde está cada cosa

| Qué | Dónde | ¿Se versiona? |
|---|---|---|
| Keystore | `app/keystore/upload-keystore.jks` | **No** (`/app/keystore/*.jks`) |
| Contraseñas | `app/keystore/upload-keystore.properties` | **No** (`/app/keystore/*.properties`) |
| Configuración de firma | `app/build.gradle.kts` (`signingConfigs.upload` y `release { signingConfig }`) | Sí, **sin** valores secretos |
| URL de la API del release | `.env` (`API_BASE_URL`) o la propiedad `SYNCPASS_API_URL`; si falta, el release apunta a `…syncpass.invalid` a propósito | `.env` no |

Las contraseñas se generaron al azar (`openssl rand -base64 24`), son distintas para el almacén y para la clave, y no se mostraron en pantalla ni en registros.
Si falta `upload-keystore.properties`, el release falla con un mensaje de contraseña incorrecta, pero **debug compila igual**.

## Para recordar

1. **Haz una copia de seguridad de `app/keystore/`** (el `.jks` y el `.properties`) en un lugar privado. Si se pierden, no se puede reemplazar la clave de subida.
2. Nunca subas esos archivos a Git ni los compartas.
3. Si más adelante la app se publica en Google Play, hay que **seguir usando esta misma clave de subida**: generar otra bloquea las actualizaciones.
4. El AAB **no se instala directamente**: es el formato para Google Play. Para probar el release en un teléfono hay que generar un APK (ver más abajo).

## Probar el release en un dispositivo

Se siguió el Paso 7 de la guía (APK universal con `bundletool`) el 1-dic-2026:

| Paso | Resultado |
|---|---|
| Descarga de `bundletool-all-1.18.3.jar` desde `github.com/google/bundletool` (32 520 401 bytes) | El tamaño y el **SHA-256** (`a099cfa1…028e29`) coinciden con los que publica GitHub para ese release. Se descargó en una carpeta aislada, fuera del repositorio |
| `bundletool build-apks --mode=universal` con la clave de subida | `universal.apk` (≈ 40 MB) |
| `apksigner verify --print-certs` | Firma **v2 y v3 válidas**; certificado SHA-256 `2985a893…08e8b2`, **idéntico** al de la clave y al del AAB |
| `adb install` en el emulador (Android API 37) y apertura | Instala, abre en la pantalla de login y no falla (sin `debuggable`) |

Notas: `jarsigner` responde «no manifest» con un APK porque este usa la firma v2/v3, no la de JAR; para APK se usa `apksigner`. Instalar el release en un
dispositivo que tiene el debug exige desinstalar antes el debug (otra firma: `INSTALL_FAILED_UPDATE_INCOMPATIBLE`), y eso borra la sesión de la app.
La alternativa sin descargar nada es `./gradlew :app:assembleRelease`, que produce un APK firmado con la misma clave.
