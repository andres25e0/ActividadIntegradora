package com.example.ep3

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.ep3.modelo.Favorito

enum class ResultadoFavorito { GUARDADO, DUPLICADO, ERROR }

class BaseDatos(context: Context, nombre: String = "tustudio.db") : SQLiteOpenHelper(context, nombre, null, 4) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE usuarios (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "usuario TEXT UNIQUE, " +
                "contrasena TEXT, " +
                "nivel TEXT, " +
                "correo TEXT)"
        )
        db.execSQL(
            "CREATE TABLE favoritos (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "tipo TEXT, " +
                "contenido TEXT)"
        )
        crearIndiceFavoritos(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("CREATE TABLE IF NOT EXISTS favoritos (id INTEGER PRIMARY KEY AUTOINCREMENT, tipo TEXT, contenido TEXT)")
        }
        if (oldVersion < 3) {
            // Conserva solo el primer registro de cada favorito repetido antes de crear el índice único.
            db.execSQL("DELETE FROM favoritos WHERE id NOT IN (SELECT MIN(id) FROM favoritos GROUP BY tipo, contenido)")
            crearIndiceFavoritos(db)
        }
        if (oldVersion < 4) {
            cifrarContrasenasAnteriores(db)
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

    // El índice único impide que el mismo resultado se guarde dos veces.
    private fun crearIndiceFavoritos(db: SQLiteDatabase) {
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_favoritos_unico ON favoritos (tipo, contenido)")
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

    fun guardarFavorito(tipo: String, contenido: String): ResultadoFavorito {
        if (tipo.isBlank() || contenido.isBlank()) return ResultadoFavorito.ERROR
        if (existeFavorito(tipo, contenido)) return ResultadoFavorito.DUPLICADO

        val datos = ContentValues()
        datos.put("tipo", tipo)
        datos.put("contenido", contenido)

        val resultado = writableDatabase.insert("favoritos", null, datos)
        return if (resultado != -1L) ResultadoFavorito.GUARDADO else ResultadoFavorito.ERROR
    }

    fun existeFavorito(tipo: String, contenido: String): Boolean {
        val cursor = readableDatabase.rawQuery(
            "SELECT id FROM favoritos WHERE tipo = ? AND contenido = ? LIMIT 1",
            arrayOf(tipo, contenido)
        )
        val existe = cursor.count > 0
        cursor.close()
        return existe
    }

    fun obtenerFavoritos(): List<Favorito> {
        val lista = mutableListOf<Favorito>()
        val cursor = readableDatabase.rawQuery("SELECT id, tipo, contenido FROM favoritos ORDER BY id DESC", null)
        if (cursor.moveToFirst()) {
            do {
                val id = cursor.getInt(cursor.getColumnIndexOrThrow("id"))
                val tipo = cursor.getString(cursor.getColumnIndexOrThrow("tipo"))
                val contenido = cursor.getString(cursor.getColumnIndexOrThrow("contenido"))
                lista.add(Favorito(id, tipo, contenido))
            } while (cursor.moveToNext())
        }
        cursor.close()
        return lista
    }

    fun eliminarFavorito(id: Int): Boolean {
        val resultado = writableDatabase.delete("favoritos", "id = ?", arrayOf(id.toString()))
        return resultado > 0
    }
}
