package com.android.syncpass.testing

import com.android.syncpass.core.network.ApiResponse
import com.android.syncpass.core.network.MyAccountApi
import com.android.syncpass.core.network.MyProfileDto
import com.android.syncpass.core.network.WorkshopDto

/** Servidor falso de la cuenta del asistente: lo que devuelve y lo que falla lo decide cada prueba. */
class FakeMyAccountApi : MyAccountApi {
    var talleres: List<WorkshopDto> = emptyList()
    var perfil: MyProfileDto? = MyProfileDto(id = 7)

    /** Si no es null, las lecturas (perfil y talleres) lanzan esto. */
    var falloDeLectura: Throwable? = null

    /** Si no es null, inscribir y cancelar lanzan esto (p. ej. un 409 con el motivo). */
    var falloDeEscritura: Throwable? = null

    val llamadas = mutableListOf<String>()

    override suspend fun perfil(): ApiResponse<MyProfileDto> {
        falloDeLectura?.let { throw it }
        return ApiResponse(true, perfil)
    }

    override suspend fun talleres(): ApiResponse<List<WorkshopDto>> {
        llamadas += "talleres"
        falloDeLectura?.let { throw it }
        return ApiResponse(true, talleres)
    }

    override suspend fun inscribir(eventoId: Long): ApiResponse<Any> {
        llamadas += "inscribir:$eventoId"
        falloDeEscritura?.let { throw it }
        return ApiResponse(true, null)
    }

    override suspend fun cancelar(eventoId: Long): ApiResponse<Any> {
        llamadas += "cancelar:$eventoId"
        falloDeEscritura?.let { throw it }
        return ApiResponse(true, null)
    }
}
