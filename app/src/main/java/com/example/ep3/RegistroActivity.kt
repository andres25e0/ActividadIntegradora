package com.example.ep3

import android.database.sqlite.SQLiteException
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RegistroActivity : AppCompatActivity() {

    private lateinit var btnCrear: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_registro)
        respetarBarrasDelSistema()

        val etUsuario = findViewById<EditText>(R.id.etUsuario)
        val etContrasena = findViewById<EditText>(R.id.etContrasena)
        val etNivel = findViewById<EditText>(R.id.etNivel)
        val etCorreo = findViewById<EditText>(R.id.etCorreo)
        btnCrear = findViewById(R.id.btnCrear)

        btnCrear.setOnClickListener {
            val usuario = etUsuario.text.toString().trim()
            val contrasena = etContrasena.text.toString()
            val nivel = etNivel.text.toString().trim()
            val correo = etCorreo.text.toString().trim()

            when {
                usuario.isEmpty() || contrasena.isEmpty() || nivel.isEmpty() || correo.isEmpty() ->
                    Toast.makeText(this, "Llena todos los campos", Toast.LENGTH_SHORT).show()
                !Patterns.EMAIL_ADDRESS.matcher(correo).matches() -> {
                    etCorreo.error = "Escribe un correo válido, por ejemplo nombre@correo.com"
                    etCorreo.requestFocus()
                }
                contrasena.length < LONGITUD_MINIMA -> {
                    etContrasena.error = "La contraseña debe tener al menos $LONGITUD_MINIMA caracteres"
                    etContrasena.requestFocus()
                }
                else -> crearCuenta(usuario, contrasena, nivel, correo)
            }
        }
    }

    private fun crearCuenta(usuario: String, contrasena: String, nivel: String, correo: String) {
        btnCrear.isEnabled = false
        lifecycleScope.launch {
            try {
                val creado = withContext(Dispatchers.IO) {
                    BaseDatos(applicationContext).use { it.registrar(usuario, contrasena, nivel, correo) }
                }
                if (creado) {
                    Toast.makeText(this@RegistroActivity, "Cuenta creada", Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    Toast.makeText(this@RegistroActivity, "No se pudo crear la cuenta; comprueba si el usuario ya existe", Toast.LENGTH_SHORT).show()
                }
            } catch (_: SQLiteException) {
                Toast.makeText(this@RegistroActivity, "No se pudo abrir la base de datos", Toast.LENGTH_LONG).show()
            } finally {
                if (!isDestroyed) btnCrear.isEnabled = true
            }
        }
    }

    companion object {
        private const val LONGITUD_MINIMA = 6
    }
}
