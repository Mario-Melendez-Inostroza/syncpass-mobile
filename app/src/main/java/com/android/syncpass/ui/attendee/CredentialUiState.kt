package com.android.syncpass.ui.attendee

import com.android.syncpass.core.network.MyProfileDto

data class CredentialUiState(val cargando: Boolean = true, val perfil: MyProfileDto? = null, val error: String? = null)
