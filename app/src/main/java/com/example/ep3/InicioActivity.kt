package com.example.ep3

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.ClearCredentialException
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class InicioActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Sesion.exigir(this) ?: return
        setContentView(R.layout.activity_inicio)
        respetarBarrasDelSistema()

        val txtSaludo = findViewById<TextView>(R.id.txtSaludo)
        val btnSalir = findViewById<Button>(R.id.btnSalir)
        val btnAsistenteIA = findViewById<Button>(R.id.btnAsistenteIA)
        val btnFavoritos = findViewById<Button>(R.id.btnFavoritos)

        txtSaludo.text = getString(R.string.inicio_saludo, Sesion.usuarioActivo(this).orEmpty())

        btnAsistenteIA.setOnClickListener {
            startActivity(Intent(this, ApuntesActivity::class.java))
        }

        btnFavoritos.setOnClickListener {
            startActivity(Intent(this, FavoritosActivity::class.java))
        }

        btnSalir.setOnClickListener {
            cerrarSesion()
        }
    }

    private fun cerrarSesion() {
        // Cierra la sesión local y la de Firebase (Google o GitHub).
        Sesion.cerrar(this)

        lifecycleScope.launch {
            try {
                // Borra la cuenta de Google recordada para que pregunte cuál usar la próxima vez.
                CredentialManager.create(this@InicioActivity).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: ClearCredentialException) {
                Log.w("InicioActivity", "No se pudo limpiar el estado de credenciales", e)
            }

            // Regresa al inicio de sesión limpiando la pila de pantallas.
            val intent = Intent(this@InicioActivity, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }
    }
}
