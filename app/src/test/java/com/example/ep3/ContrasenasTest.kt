package com.example.ep3

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrasenasTest {

    @Test fun elHashNoContieneLaContrasena() {
        val hash = Contrasenas.crearHash("Prueba123")
        assertTrue(Contrasenas.esHash(hash))
        assertFalse(hash.contains("Prueba123"))
    }

    @Test fun aceptaSoloLaContrasenaCorrecta() {
        val hash = Contrasenas.crearHash("Prueba123")
        assertTrue(Contrasenas.coincide("Prueba123", hash))
        assertFalse(Contrasenas.coincide("prueba123", hash))
        assertFalse(Contrasenas.coincide("", hash))
    }

    @Test fun cadaHashUsaUnaSalDistinta() {
        assertNotEquals(Contrasenas.crearHash("Prueba123"), Contrasenas.crearHash("Prueba123"))
    }

    @Test fun rechazaValoresQueNoSonUnHashValido() {
        assertFalse(Contrasenas.esHash("Prueba123"))
        assertFalse(Contrasenas.coincide("Prueba123", "Prueba123"))
        assertFalse(Contrasenas.coincide("Prueba123", "pbkdf2:zz:zz"))
        assertFalse(Contrasenas.coincide("Prueba123", "pbkdf2::"))
    }
}
