package com.android.syncpass.ui.asistente

import com.android.syncpass.core.network.MiPerfilDto

data class CredencialUiState(val cargando: Boolean = true, val perfil: MiPerfilDto? = null, val error: String? = null)
