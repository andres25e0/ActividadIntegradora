package com.example.ep3

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

// Las contraseñas locales no se guardan en texto plano: se guarda un hash PBKDF2 con una sal aleatoria.
// Formato guardado en SQLite: "pbkdf2:<sal en hexadecimal>:<hash en hexadecimal>".
object Contrasenas {
    private const val PREFIJO = "pbkdf2"
    private const val ITERACIONES = 120_000
    private const val BITS = 160

    fun crearHash(contrasena: String): String {
        val sal = ByteArray(16)
        SecureRandom().nextBytes(sal)
        return "$PREFIJO:${aHex(sal)}:${aHex(derivar(contrasena, sal))}"
    }

    fun coincide(contrasena: String, guardada: String): Boolean {
        val partes = guardada.split(":")
        if (partes.size != 3 || partes[0] != PREFIJO) return false
        return try {
            // isEqual compara en tiempo constante para no dar pistas sobre el hash.
            MessageDigest.isEqual(derivar(contrasena, deHex(partes[1])), deHex(partes[2]))
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    fun esHash(valor: String) = valor.startsWith("$PREFIJO:")

    // PBKDF2 con HMAC-SHA1 existe en todas las versiones de Android que soporta la app (minSdk 24)
    // y sigue siendo seguro para derivar contraseñas.
    private fun derivar(contrasena: String, sal: ByteArray): ByteArray {
        val especificacion = PBEKeySpec(contrasena.toCharArray(), sal, ITERACIONES, BITS)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(especificacion).encoded
        } finally {
            especificacion.clearPassword()
        }
    }

    private fun aHex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    private fun deHex(texto: String) = ByteArray(texto.length / 2) { i ->
        texto.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }
}
