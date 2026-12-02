package com.android.syncpass.data.remote

import com.android.syncpass.core.network.ManagementApi
import com.android.syncpass.core.network.MyAccountApi
import com.android.syncpass.core.network.SyncPassApi

/**
 * Capa Datasource Remote: lo único que sabe de Retrofit. Cada clase envuelve una API REST y expone sus mismas
 * llamadas, así los Repository dependen de un Datasource y no de la interfaz de Retrofit.
 */
class SyncRemoteDataSource(api: SyncPassApi) : SyncPassApi by api

class ManagementRemoteDataSource(api: ManagementApi) : ManagementApi by api

class MyAccountRemoteDataSource(api: MyAccountApi) : MyAccountApi by api
