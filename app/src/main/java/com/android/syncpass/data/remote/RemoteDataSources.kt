package com.android.syncpass.data.remote

import com.android.syncpass.core.network.GestionApi
import com.android.syncpass.core.network.MiCuentaApi
import com.android.syncpass.core.network.SyncPassApi

/**
 * Capa Datasource Remote: lo único que sabe de Retrofit. Cada clase envuelve una API REST y expone sus mismas
 * llamadas, así los Repository dependen de un Datasource y no de la interfaz de Retrofit.
 */
class SyncRemoteDataSource(api: SyncPassApi) : SyncPassApi by api

class GestionRemoteDataSource(api: GestionApi) : GestionApi by api

class MiCuentaRemoteDataSource(api: MiCuentaApi) : MiCuentaApi by api
