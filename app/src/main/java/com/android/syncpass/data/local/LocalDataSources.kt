package com.android.syncpass.data.local

/**
 * Capa Datasource Local: lo único que sabe de Room. Cada clase envuelve un DAO y expone sus mismas operaciones,
 * así los Repository dependen de un Datasource y no del DAO. Si mañana el origen local cambia, se cambia aquí.
 */
class CatalogLocalDataSource(dao: CatalogDao) : CatalogDao by dao

class AttendanceLocalDataSource(dao: AttendanceDao) : AttendanceDao by dao

class SurveyLocalDataSource(dao: SurveyDao) : SurveyDao by dao
