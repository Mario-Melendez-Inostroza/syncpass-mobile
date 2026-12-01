package com.android.syncpass.core.config

import com.android.syncpass.BuildConfig

/**
 * Configuración de la app. La URL de la API nunca está escrita en el código: viene de `.env` (o de la variable de
 * entorno / propiedad de Gradle que se explica en app/build.gradle.kts) hasta BuildConfig.API_BASE_URL.
 */
object AppConfig {

    /** URL base de la API, siempre terminada en "/" (Retrofit lo exige). */
    val apiBaseUrl: String = normalizarUrl(BuildConfig.API_BASE_URL)

    /** Quita espacios y asegura la barra final. */
    internal fun normalizarUrl(url: String): String = url.trim().let { if (it.endsWith("/")) it else "$it/" }
}
