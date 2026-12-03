package com.android.syncpass.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * Una instalación con la base v1 se abre con [AppDatabase.crear]: corre la migración, Room valida el esquema y los
 * datos siguen ahí. La v1 se arma desde el esquema exportado (app/schemas/.../1.json).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DatabaseUpgradeTest {

    @Test
    fun actualizarDesdeLaVersion1ConservaLosDatos() {
        val context: Context = RuntimeEnvironment.getApplication()
        crearVersion1(context)

        val db = AppDatabase.crear(context)
        try {
            val asistente = runBlocking { db.catalogoDao().asistente(340) }!!
            assertEquals("DEMO-001", asistente.codigo)
            assertEquals(SyncStatus.SINCRONIZADO, asistente.estadoSync)
            assertNull(asistente.uuid)
        } finally {
            db.close()
        }
    }

    private fun crearVersion1(context: Context) {
        val esquema = JSONObject(File("schemas/com.android.syncpass.data.local.AppDatabase/1.json").readText())
            .getJSONObject("database")
        val archivo = context.getDatabasePath("syncpass.db").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(archivo, null).use { db ->
            val tablas = esquema.getJSONArray("entities")
            for (i in 0 until tablas.length()) {
                val tabla = tablas.getJSONObject(i)
                val nombre = tabla.getString("tableName")
                db.execSQL(tabla.getString("createSql").replace("\${TABLE_NAME}", nombre))
                val indices = tabla.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", nombre))
                }
            }
            val preparacion = esquema.getJSONArray("setupQueries")
            for (i in 0 until preparacion.length()) db.execSQL(preparacion.getString(i))
            db.execSQL("INSERT INTO asistentes (id, codigo, tipo, estadoInscripcion) VALUES (340, 'DEMO-001', 'VECINO', 'INSCRITO')")
            db.version = 1
        }
    }
}
