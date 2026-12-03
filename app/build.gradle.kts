import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    jacoco
}

// La URL de la API nunca queda escrita en el código: .env -> BuildConfig.API_BASE_URL -> AppConfig.
// `.env` está en la raíz del proyecto, no se versiona (ver .env.example) y es opcional.
val envProps = Properties().apply {
    val texto = providers.fileContents(rootProject.layout.projectDirectory.file(".env")).asText.orNull
    if (texto != null) load(texto.reader())
}

/**
 * Prioridad: `.env` > variable de entorno API_BASE_URL > propiedad de Gradle SYNCPASS_API_URL (-P o
 * ~/.gradle/gradle.properties) > [porDefecto], que depende del tipo de build.
 */
fun apiBaseUrl(porDefecto: String): String =
    envProps.getProperty("API_BASE_URL")
        ?: System.getenv("API_BASE_URL")
        ?: (project.findProperty("SYNCPASS_API_URL") as String?)
        ?: porDefecto

android {
    namespace = "com.android.syncpass"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.android.syncpass"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Firma de la app (guia-firmando-aab). Las credenciales viven en app/keystore/upload-keystore.properties,
    // que NO se versiona. Los valores por defecto vacíos permiten compilar debug sin credenciales; el release
    // falla con un mensaje de contraseña incorrecta si falta ese archivo.
    val keystorePropertiesFile = file("keystore/upload-keystore.properties")
    val keystoreProperties = Properties()
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
    }

    signingConfigs {
        create("upload") {
            storeFile = file(keystoreProperties.getProperty("storeFile", "keystore/upload-keystore.jks"))
            storePassword = keystoreProperties.getProperty("storePassword", "")
            keyAlias = keystoreProperties.getProperty("keyAlias", "upload")
            keyPassword = keystoreProperties.getProperty("keyPassword", "")
        }
    }

    buildTypes {
        debug {
            // 10.0.2.2 es el host de la máquina de desarrollo visto desde el emulador de Android Studio.
            // Para probar contra el API Gateway real sin tocar el código: API_BASE_URL en `.env`.
            val url = apiBaseUrl("http://10.0.2.2:8080/")
            buildConfigField("String", "API_BASE_URL", "\"$url\"")
            // Cobertura de las pruebas unitarias (JaCoCo): `gradlew :app:createDebugUnitTestCoverageReport`.
            enableUnitTestCoverage = true
        }
        release {
            // URL de API Gateway (HTTPS). Se define al desplegar: API_BASE_URL en `.env` o -PSYNCPASS_API_URL=https://...
            // El valor por defecto usa el TLD reservado .invalid para que falle de forma evidente en lugar
            // de apuntar a un dominio que parezca real.
            val url = apiBaseUrl("https://api-gateway.syncpass.invalid/")
            buildConfigField("String", "API_BASE_URL", "\"$url\"")
            signingConfig = signingConfigs.getByName("upload")
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets {
        // Los esquemas exportados de Room (app/schemas) alimentan MigrationTestHelper en las pruebas instrumentadas.
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }
    testOptions {
        unitTests {
            // Las clases de android.* se reemplazan por valores por defecto en las pruebas JVM.
            isReturnDefaultValues = true
            // Las pruebas de pantallas (Robolectric) necesitan los recursos y el manifiesto.
            isIncludeAndroidResources = true
        }
    }
}

// Esquemas de Room exportados: permiten escribir y probar migraciones cuando el esquema cambie.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // --- Compose / Material 3 ---
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)

    // --- Persistencia local (Room) y preferencias (DataStore) ---
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)

    // --- Red: Retrofit + OkHttp + Gson ---
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.gson)

    // --- Sincronización en segundo plano ---
    implementation(libs.androidx.work.runtime.ktx)

    // --- Cámara, lectura y generación de QR, ubicación ---
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.zxing.core)
    implementation(libs.play.services.location)

    // --- Pruebas ---
    testImplementation(libs.junit)
    testImplementation(libs.robolectric) // Room real en la JVM, sin emulador
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4) // pantallas de Compose en la JVM
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.room.testing)
    // room-testing (MigrationTestHelper) necesita kotlinx-serialization 1.8.1; sin esto Gradle deja la 1.7.3 que trae lifecycle
    // y las pruebas de migración fallan con AbstractMethodError (GeneratedSerializer.typeParametersSerializers). Las pruebas
    // instrumentadas heredan las versiones del classpath de debug, así que se sube ahí (el release no cambia).
    debugImplementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1")
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

// ---------------------------------------------------------------------------------------------------------------------
// Cobertura (rúbrica: mínimo 30 % verificable con reporte, enfocada en lógica de negocio, ViewModels y repositorios).
//
//  1) Reporte COMPLETO de AGP:   gradlew :app:createDebugUnitTestCoverageReport
//     -> app/build/reports/coverage/test/debug/index.html   (cuenta TODO, incluidas las pantallas de Compose)
//  2) Reporte de LÓGICA:         gradlew :app:jacocoLogicaReport
//     -> app/build/reports/jacoco/jacocoLogicaReport/html/index.html
//     Excluye solo lo que no se prueba con pruebas unitarias en la JVM:
//       - las pantallas y el tema de Jetpack Compose (sus pruebas, en src/testDebug, cuentan en el reporte completo),
//       - el código que se genera solo (Room `_Impl`, BuildConfig, R, singletons de Compose),
//       - la Activity y la Application, que necesitan un dispositivo.
//     Todo lo demás (ViewModels, repositorios, sincronización, red, autenticación, QR) SÍ cuenta.
// ---------------------------------------------------------------------------------------------------------------------
// Robolectric carga las clases de la app con su propio cargador: sin esto JaCoCo no cuenta lo que ejecutan esas pruebas.
tasks.withType<Test>().configureEach {
    maxHeapSize = "2g" // las pruebas de pantallas no caben en el tamaño por defecto
    extensions.configure(JacocoTaskExtension::class) {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

tasks.register<JacocoReport>("jacocoLogicaReport") {
    group = "verification"
    description = "Cobertura de la lógica (ViewModels, repositorios, sync, red, auth), sin Compose ni código generado."
    dependsOn("testDebugUnitTest")

    executionData.setFrom(layout.buildDirectory.file("outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec"))
    classDirectories.setFrom(
        fileTree(layout.buildDirectory.dir("intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes")) {
            exclude(
                "**/ui/**/*Screen*",
                "**/ui/theme/**",
                "**/ui/components/**",
                "**/ui/Navigation*",
                "**/*ComposableSingletons*",
                "**/*_Impl*",
                "**/BuildConfig*",
                "**/R.class",
                "**/R$*.class",
                "**/MainActivity*",
                "**/SyncPassApp*",
            )
        },
    )
    sourceDirectories.setFrom(files("src/main/java"))
    reports {
        xml.required = true
        html.required = true
    }
}
