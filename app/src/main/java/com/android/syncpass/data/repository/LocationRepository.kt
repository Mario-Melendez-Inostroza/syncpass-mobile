package com.android.syncpass.data.repository

import com.android.syncpass.core.Coordinates
import com.android.syncpass.core.LocationProvider

/** La ubicación del teléfono (API nativa), que el ViewModel pide sin conocer el proveedor de Android. */
class LocationRepository(private val proveedor: LocationProvider) {

    /** La ubicación es referencial: si no hay permiso o señal devuelve null y el registro sigue sin ella. */
    suspend fun actual(): Coordinates? = proveedor.actual()
}
