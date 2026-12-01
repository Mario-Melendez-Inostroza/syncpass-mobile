package com.android.syncpass.data.repository

import com.android.syncpass.core.Coordenadas
import com.android.syncpass.core.UbicacionProvider

/** La ubicación del teléfono (API nativa), que el ViewModel pide sin conocer el proveedor de Android. */
class UbicacionRepository(private val proveedor: UbicacionProvider) {

    /** La ubicación es referencial: si no hay permiso o señal devuelve null y el registro sigue sin ella. */
    suspend fun actual(): Coordenadas? = proveedor.actual()
}
