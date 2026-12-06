package com.example.ep3

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.ep3.modelo.Cuenta
import com.example.ep3.modelo.Favorito

enum class ResultadoFavorito { GUARDADO, DUPLICADO, ERROR }

class BaseDatos(context: Context, nombre: String = "tustudio.db") : SQLiteOpenHelper(context, nombre, null, 5) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE usuarios (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "usuario TEXT UNIQUE, " +
                "contrasena TEXT, " +
                "nivel TEXT, " +
                "correo TEXT)"
        )
        crearTablaFavoritos(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 4) {
            cifrarContrasenasAnteriores(db)
        }
        if (oldVersion < 5) {
            // Hasta la versión 4 los favoritos no guardaban qué cuenta los creó y ninguna cuenta podría
            // verlos: la tabla se crea de nuevo, vacía, ya con la cuenta de cada favorito.
            db.execSQL("DROP TABLE IF EXISTS favoritos")
            crearTablaFavoritos(db)
        }
    }

    // Las versiones anteriores guardaban la contraseña en texto plano: se reemplaza por su hash.
    private fun cifrarContrasenasAnteriores(db: SQLiteDatabase) {
        val pendientes = mutableListOf<Pair<Long, String>>()
        db.rawQuery("SELECT id, contrasena FROM usuarios", null).use { cursor ->
            while (cursor.moveToNext()) {
                val contrasena = cursor.getString(1)
                if (contrasena != null && !Contrasenas.esHash(contrasena)) {
                    pendientes.add(cursor.getLong(0) to contrasena)
                }
            }
        }
        for ((id, contrasena) in pendientes) {
            val datos = ContentValues()
            datos.put("contrasena", Contrasenas.crearHash(contrasena))
            db.update("usuarios", datos, "id = ?", arrayOf(id.toString()))
        }
    }

    // Cada favorito guarda la cuenta que lo creó (usuario y proveedor) para mostrarle solo los suyos.
    private fun crearTablaFavoritos(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE favoritos (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "usuario TEXT NOT NULL, " +
                "proveedor TEXT NOT NULL, " +
                "tipo TEXT, " +
                "contenido TEXT)"
        )
        // Una cuenta no puede guardar dos veces el mismo resultado, pero otra cuenta sí puede guardarlo.
        db.execSQL("CREATE UNIQUE INDEX idx_favoritos_unico ON favoritos (usuario, proveedor, tipo, contenido)")
    }

    fun registrar(usuario: String, contrasena: String, nivel: String, correo: String): Boolean {
        val datos = ContentValues()
        datos.put("usuario", usuario)
        datos.put("contrasena", Contrasenas.crearHash(contrasena))
        datos.put("nivel", nivel)
        datos.put("correo", correo)

        val resultado = writableDatabase.insert("usuarios", null, datos)
        return resultado != -1L
    }

    // Busca el hash guardado del usuario y lo compara con la contraseña escrita.
    fun iniciarSesion(usuario: String, contrasena: String): Boolean {
        val guardada = readableDatabase.rawQuery(
            "SELECT contrasena FROM usuarios WHERE usuario = ?",
            arrayOf(usuario)
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        return guardada != null && Contrasenas.coincide(contrasena, guardada)
    }

    fun guardarFavorito(cuenta: Cuenta, tipo: String, contenido: String): ResultadoFavorito {
        if (tipo.isBlank() || contenido.isBlank()) return ResultadoFavorito.ERROR
        if (existeFavorito(cuenta, tipo, contenido)) return ResultadoFavorito.DUPLICADO

        val datos = ContentValues()
        datos.put("usuario", cuenta.id)
        datos.put("proveedor", cuenta.proveedor)
        datos.put("tipo", tipo)
        datos.put("contenido", contenido)

        val resultado = writableDatabase.insert("favoritos", null, datos)
        return if (resultado != -1L) ResultadoFavorito.GUARDADO else ResultadoFavorito.ERROR
    }

    // Los cursores se cierran con use { } aunque la consulta falle a la mitad.
    fun existeFavorito(cuenta: Cuenta, tipo: String, contenido: String): Boolean {
        return readableDatabase.rawQuery(
            "SELECT id FROM favoritos WHERE usuario = ? AND proveedor = ? AND tipo = ? AND contenido = ? LIMIT 1",
            arrayOf(cuenta.id, cuenta.proveedor, tipo, contenido)
        ).use { cursor -> cursor.count > 0 }
    }

    // Solo devuelve los favoritos que guardó la cuenta indicada, del más reciente al más antiguo.
    fun obtenerFavoritos(cuenta: Cuenta): List<Favorito> {
        val lista = mutableListOf<Favorito>()
        readableDatabase.rawQuery(
            "SELECT id, tipo, contenido FROM favoritos WHERE usuario = ? AND proveedor = ? ORDER BY id DESC",
            arrayOf(cuenta.id, cuenta.proveedor)
        ).use { cursor ->
            val columnaId = cursor.getColumnIndexOrThrow("id")
            val columnaTipo = cursor.getColumnIndexOrThrow("tipo")
            val columnaContenido = cursor.getColumnIndexOrThrow("contenido")
            while (cursor.moveToNext()) {
                lista.add(Favorito(cursor.getInt(columnaId), cursor.getString(columnaTipo), cursor.getString(columnaContenido)))
            }
        }
        return lista
    }

    // También se comprueba la cuenta, para que nadie pueda borrar los favoritos de otra.
    fun eliminarFavorito(cuenta: Cuenta, id: Int): Boolean {
        val resultado = writableDatabase.delete(
            "favoritos",
            "id = ? AND usuario = ? AND proveedor = ?",
            arrayOf(id.toString(), cuenta.id, cuenta.proveedor)
        )
        return resultado > 0
    }
}
