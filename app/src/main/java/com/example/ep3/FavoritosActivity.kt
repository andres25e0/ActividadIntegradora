package com.example.ep3

import android.content.Context
import android.database.sqlite.SQLiteException
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.ep3.modelo.Cuenta
import com.example.ep3.modelo.Favorito
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FavoritosActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var cuenta: Cuenta
    private lateinit var rvFavoritos: RecyclerView
    private lateinit var rootView: View
    private lateinit var tvTitulo: TextView
    private lateinit var tvSensor: TextView
    private lateinit var tvVacio: TextView
    private lateinit var adapter: FavoritoAdapter
    private var sensorManager: SensorManager? = null
    private var sensorLuz: Sensor? = null
    private var modoOscuro = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Solo se muestran los favoritos que guardó la cuenta con la sesión iniciada.
        cuenta = Sesion.exigir(this) ?: return
        setContentView(R.layout.activity_favoritos)
        respetarBarrasDelSistema()

        rvFavoritos = findViewById(R.id.rvFavoritos)
        rootView = findViewById(R.id.rootView)
        tvTitulo = findViewById(R.id.tvTitulo)
        tvSensor = findViewById(R.id.tvSensor)
        tvVacio = findViewById(R.id.tvVacio)
        rvFavoritos.layoutManager = LinearLayoutManager(this)

        adapter = FavoritoAdapter { favorito -> confirmarEliminacion(favorito) }
        rvFavoritos.adapter = adapter

        // El sensor de luz solo se usa en esta pantalla. Algunos dispositivos no lo tienen.
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        sensorLuz = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
        if (sensorLuz == null) {
            tvSensor.setText(R.string.favoritos_sin_sensor)
        }

        modoOscuro = savedInstanceState?.getBoolean("modo_oscuro") ?: false
        aplicarModo(modoOscuro)
        cargarFavoritos()
    }

    override fun onResume() {
        super.onResume()
        sensorLuz?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onPause() {
        super.onPause()
        // Se deja de escuchar el sensor para no gastar batería cuando la pantalla no está visible.
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_LIGHT) return
        val lux = event.values[0]
        // Dos umbrales distintos evitan que el modo cambie sin parar cerca del límite.
        val nuevoModo = when {
            lux < UMBRAL_OSCURO -> true
            lux > UMBRAL_CLARO -> false
            else -> modoOscuro
        }
        val modo = getString(if (nuevoModo) R.string.modo_oscuro else R.string.modo_claro)
        tvSensor.text = getString(R.string.favoritos_luz, lux.toInt(), modo)
        if (nuevoModo != modoOscuro) {
            modoOscuro = nuevoModo
            aplicarModo(modoOscuro)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun aplicarModo(oscuro: Boolean) {
        if (oscuro) {
            rootView.setBackgroundColor(Color.BLACK)
            tvTitulo.setTextColor(Color.WHITE)
            tvSensor.setTextColor(Color.LTGRAY)
            tvVacio.setTextColor(Color.LTGRAY)
        } else {
            rootView.setBackgroundColor(ContextCompat.getColor(this, R.color.lila))
            tvTitulo.setTextColor(ContextCompat.getColor(this, R.color.morado))
            tvSensor.setTextColor(ContextCompat.getColor(this, R.color.texto))
            tvVacio.setTextColor(ContextCompat.getColor(this, R.color.texto))
        }
        // Iconos claros de la barra de estado sobre fondo oscuro y viceversa.
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !oscuro
            isAppearanceLightNavigationBars = !oscuro
        }
        adapter.setModoOscuro(oscuro)
    }

    private fun cargarFavoritos() {
        lifecycleScope.launch {
            try {
                val favoritos = withContext(Dispatchers.IO) {
                    BaseDatos(applicationContext).use { it.obtenerFavoritos(cuenta) }
                }
                adapter.submitList(favoritos)
                tvVacio.visibility = if (favoritos.isEmpty()) View.VISIBLE else View.GONE
            } catch (_: SQLiteException) {
                Toast.makeText(this@FavoritosActivity, "Error al cargar favoritos", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun confirmarEliminacion(favorito: Favorito) {
        // La primera línea del contenido es "Tema: ...", que identifica mejor al favorito.
        val nombre = favorito.contenido.lineSequence().first().take(80)
        AlertDialog.Builder(this)
            .setTitle("Eliminar favorito")
            .setMessage("¿Quieres eliminar \"$nombre\" de tus favoritos?")
            .setPositiveButton("Eliminar") { _, _ -> eliminarFavorito(favorito.id) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun eliminarFavorito(id: Int) {
        lifecycleScope.launch {
            try {
                val eliminado = withContext(Dispatchers.IO) {
                    BaseDatos(applicationContext).use { it.eliminarFavorito(cuenta, id) }
                }
                if (eliminado) {
                    Toast.makeText(this@FavoritosActivity, "Favorito eliminado", Toast.LENGTH_SHORT).show()
                    cargarFavoritos()
                } else {
                    Toast.makeText(this@FavoritosActivity, "Error al eliminar favorito", Toast.LENGTH_SHORT).show()
                }
            } catch (_: SQLiteException) {
                Toast.makeText(this@FavoritosActivity, "Error al eliminar favorito", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("modo_oscuro", modoOscuro)
        super.onSaveInstanceState(outState)
    }

    companion object {
        private const val UMBRAL_OSCURO = 10f
        private const val UMBRAL_CLARO = 30f
    }
}
