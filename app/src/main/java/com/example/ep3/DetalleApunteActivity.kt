package com.example.ep3

import android.Manifest
import android.database.sqlite.SQLiteException
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.example.ep3.modelo.Cuenta
import com.example.ep3.modelo.RespuestaIA
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DetalleApunteActivity : AppCompatActivity() {
    private var guardado = false
    private lateinit var cuenta: Cuenta
    private lateinit var datos: RespuestaIA
    private lateinit var btnFavorito: Button

    // Android 13 o superior pide permiso para mostrar notificaciones; se conceda o no, el favorito se guarda.
    private val pedirPermisoNotificaciones = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { guardarFavorito() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cuenta = Sesion.exigir(this) ?: return
        setContentView(R.layout.activity_detalle)
        respetarBarrasDelSistema()

        val tipo = findViewById<TextView>(R.id.tvTipoConsulta)
        val resultado = findViewById<TextView>(R.id.tvResultadoFinal)
        btnFavorito = findViewById(R.id.btnFavorito)
        val recibidos = IntentCompat.getSerializableExtra(intent, EXTRA_DATOS, RespuestaIA::class.java)
        if (recibidos == null || recibidos.resultadoGenerado.isBlank() || recibidos.textoOriginal.isBlank() || recibidos.tipoConsulta.isBlank()) {
            resultado.setText(R.string.detalle_sin_respuesta)
            btnFavorito.isEnabled = false
            return
        }
        datos = recibidos
        tipo.text = datos.tipoConsulta
        resultado.text = contenido()

        guardado = savedInstanceState?.getBoolean("guardado") ?: false
        if (guardado) marcarComoGuardado(R.string.detalle_guardado) else comprobarSiYaExiste()

        btnFavorito.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificacionFavoritos.tienePermiso(this)) {
                pedirPermisoNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                guardarFavorito()
            }
        }
    }

    private fun contenido() = "Tema: ${datos.textoOriginal}\n\n${datos.resultadoGenerado}"

    // Evita que la misma cuenta guarde dos veces el mismo resultado, incluso si se vuelve a abrir esta pantalla.
    private fun comprobarSiYaExiste() {
        lifecycleScope.launch {
            val existe = withContext(Dispatchers.IO) {
                try {
                    BaseDatos(applicationContext).use { it.existeFavorito(cuenta, datos.tipoConsulta, contenido()) }
                } catch (_: SQLiteException) { false }
            }
            if (existe) {
                guardado = true
                marcarComoGuardado(R.string.detalle_ya_guardado)
            }
        }
    }

    private fun guardarFavorito() {
        if (guardado || !::datos.isInitialized) return
        btnFavorito.isEnabled = false
        lifecycleScope.launch {
            val resultado = withContext(Dispatchers.IO) {
                try {
                    BaseDatos(applicationContext).use { it.guardarFavorito(cuenta, datos.tipoConsulta, contenido()) }
                } catch (_: SQLiteException) { ResultadoFavorito.ERROR }
            }
            if (isDestroyed || isFinishing) return@launch
            when (resultado) {
                ResultadoFavorito.GUARDADO -> {
                    guardado = true
                    marcarComoGuardado(R.string.detalle_guardado)
                    // La notificación solo aparece cuando se registra un favorito nuevo.
                    NotificacionFavoritos.mostrar(applicationContext, datos.textoOriginal)
                    Toast.makeText(this@DetalleApunteActivity, "Guardado en Favoritos correctamente", Toast.LENGTH_LONG).show()
                }
                ResultadoFavorito.DUPLICADO -> {
                    guardado = true
                    marcarComoGuardado(R.string.detalle_ya_guardado)
                    Toast.makeText(this@DetalleApunteActivity, "Este resultado ya estaba en Favoritos", Toast.LENGTH_LONG).show()
                }
                ResultadoFavorito.ERROR -> {
                    btnFavorito.isEnabled = true
                    Toast.makeText(this@DetalleApunteActivity, "No se pudo guardar en SQLite. Intenta de nuevo.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun marcarComoGuardado(@StringRes texto: Int) {
        btnFavorito.isEnabled = false
        btnFavorito.setText(texto)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("guardado", guardado)
        super.onSaveInstanceState(outState)
    }

    companion object {
        // Clave con la que ApuntesActivity envía a esta pantalla la respuesta de la IA.
        const val EXTRA_DATOS = "DATOS_API"
    }
}
