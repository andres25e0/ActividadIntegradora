package com.example.ep3

import android.app.Activity
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

// Desde Android 15 la app se dibuja detrás de la barra de estado y de navegación.
// Esto suma el espacio de esas barras (y del teclado) al padding original del layout.
fun Activity.respetarBarrasDelSistema() {
    val raiz = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) ?: return
    val izquierda = raiz.paddingLeft
    val arriba = raiz.paddingTop
    val derecha = raiz.paddingRight
    val abajo = raiz.paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(raiz) { vista, insets ->
        val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
        vista.setPadding(izquierda + barras.left, arriba + barras.top, derecha + barras.right, abajo + barras.bottom)
        insets
    }
}
