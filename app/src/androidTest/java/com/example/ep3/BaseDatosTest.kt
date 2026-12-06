package com.example.ep3

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ep3.modelo.Cuenta
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

// Pruebas de los favoritos en SQLite. Se ejecutan en el emulador con una base de datos aparte,
// así que no tocan los datos de la app.
@RunWith(AndroidJUnit4::class)
class BaseDatosTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var bd: BaseDatos

    private val ana = Cuenta("ana", Sesion.LOCAL)
    private val google = Cuenta("uid-de-google", Sesion.GOOGLE)
    private val github = Cuenta("uid-de-github", Sesion.GITHUB)

    @Before
    fun crearBase() {
        context.deleteDatabase(NOMBRE)
        bd = BaseDatos(context, NOMBRE)
    }

    @After
    fun borrarBase() {
        bd.close()
        context.deleteDatabase(NOMBRE)
    }

    @Test
    fun cadaCuentaVeSoloSusFavoritos() {
        assertEquals(ResultadoFavorito.GUARDADO, bd.guardarFavorito(ana, "Resumen", "Tema: Física"))
        assertEquals(ResultadoFavorito.GUARDADO, bd.guardarFavorito(google, "Resumen", "Tema: Química"))

        assertEquals(listOf("Tema: Física"), bd.obtenerFavoritos(ana).map { it.contenido })
        assertEquals(listOf("Tema: Química"), bd.obtenerFavoritos(google).map { it.contenido })
        assertTrue(bd.obtenerFavoritos(github).isEmpty())
    }

    @Test
    fun elMismoResultadoSoloSeRepiteEnOtraCuenta() {
        assertEquals(ResultadoFavorito.GUARDADO, bd.guardarFavorito(ana, "Resumen", "Tema: Física"))
        assertEquals(ResultadoFavorito.DUPLICADO, bd.guardarFavorito(ana, "Resumen", "Tema: Física"))
        assertEquals(ResultadoFavorito.GUARDADO, bd.guardarFavorito(github, "Resumen", "Tema: Física"))

        assertTrue(bd.existeFavorito(github, "Resumen", "Tema: Física"))
        assertFalse(bd.existeFavorito(google, "Resumen", "Tema: Física"))
    }

    @Test
    fun elMismoIdConOtroProveedorEsOtraCuenta() {
        bd.guardarFavorito(Cuenta("abc", Sesion.LOCAL), "Resumen", "Tema: Inglés")

        assertTrue(bd.obtenerFavoritos(Cuenta("abc", Sesion.GITHUB)).isEmpty())
    }

    @Test
    fun soloLaCuentaQueLoGuardoPuedeEliminarlo() {
        bd.guardarFavorito(ana, "Resumen", "Tema: Física")
        val id = bd.obtenerFavoritos(ana).single().id

        assertFalse(bd.eliminarFavorito(google, id))
        assertEquals(1, bd.obtenerFavoritos(ana).size)
        assertTrue(bd.eliminarFavorito(ana, id))
        assertTrue(bd.obtenerFavoritos(ana).isEmpty())
    }

    @Test
    fun alActualizarDesdeLaVersion4SeConservanLasCuentasYSeVacianLosFavoritos() {
        bd.close()
        context.deleteDatabase(NOMBRE)
        // Base de datos como la dejaba la versión 4, cuando los favoritos no tenían cuenta.
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(NOMBRE), null).use { anterior ->
            anterior.execSQL("CREATE TABLE usuarios (id INTEGER PRIMARY KEY AUTOINCREMENT, usuario TEXT UNIQUE, contrasena TEXT, nivel TEXT, correo TEXT)")
            anterior.execSQL("CREATE TABLE favoritos (id INTEGER PRIMARY KEY AUTOINCREMENT, tipo TEXT, contenido TEXT)")
            anterior.execSQL("CREATE UNIQUE INDEX idx_favoritos_unico ON favoritos (tipo, contenido)")
            anterior.execSQL(
                "INSERT INTO usuarios (usuario, contrasena, nivel, correo) VALUES (?, ?, ?, ?)",
                arrayOf("ana", Contrasenas.crearHash("clave123"), "Universidad", "ana@correo.com")
            )
            anterior.execSQL("INSERT INTO favoritos (tipo, contenido) VALUES ('Resumen', 'Tema: Física')")
            anterior.version = 4
        }

        bd = BaseDatos(context, NOMBRE)

        assertTrue(bd.iniciarSesion("ana", "clave123"))
        assertTrue(bd.obtenerFavoritos(ana).isEmpty())
        assertEquals(ResultadoFavorito.GUARDADO, bd.guardarFavorito(ana, "Resumen", "Tema: Física"))
    }

    companion object {
        private const val NOMBRE = "prueba_favoritos.db"
    }
}
