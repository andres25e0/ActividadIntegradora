package com.example.ep3

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.example.ep3.modelo.Cuenta
import com.google.firebase.auth.FirebaseAuth

// Guarda la sesión iniciada (local con SQLite, Google o GitHub) para mantenerla al reabrir la app.
object Sesion {
    const val LOCAL = "local"
    const val GOOGLE = "google"
    const val GITHUB = "github"

    private const val PREFERENCIAS = "sesion_app"
    private const val CLAVE_USUARIO = "usuario_activo"
    private const val CLAVE_PROVEEDOR = "proveedor"

    fun guardar(context: Context, usuario: String, proveedor: String) {
        context.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE).edit {
            putString(CLAVE_USUARIO, usuario)
            putString(CLAVE_PROVEEDOR, proveedor)
        }
    }

    // Devuelve el nombre del usuario o null si no hay una sesión válida.
    fun usuarioActivo(context: Context): String? {
        val preferencias = context.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE)
        val usuario = preferencias.getString(CLAVE_USUARIO, null) ?: return null
        val proveedor = preferencias.getString(CLAVE_PROVEEDOR, LOCAL)
        // Las sesiones de Google y GitHub también deben seguir activas en Firebase Authentication.
        if (proveedor != LOCAL && FirebaseAuth.getInstance().currentUser == null) {
            cerrar(context)
            return null
        }
        return usuario
    }

    // Devuelve la cuenta con la sesión iniciada o null si no hay una sesión válida.
    fun cuentaActiva(context: Context): Cuenta? {
        val usuario = usuarioActivo(context) ?: return null
        val proveedor = context.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE)
            .getString(CLAVE_PROVEEDOR, LOCAL) ?: LOCAL
        if (proveedor == LOCAL) return Cuenta(usuario, LOCAL)
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return null
        return Cuenta(uid, proveedor)
    }

    fun cerrar(context: Context) {
        context.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE).edit { clear() }
        FirebaseAuth.getInstance().signOut()
    }

    // Protege una pantalla: devuelve la cuenta con la sesión iniciada. Si no hay sesión, regresa al
    // inicio de sesión, cierra la pantalla y devuelve null.
    fun exigir(activity: Activity): Cuenta? {
        val cuenta = cuentaActiva(activity)
        if (cuenta != null) return cuenta
        val intent = Intent(activity, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        activity.startActivity(intent)
        activity.finish()
        return null
    }
}
