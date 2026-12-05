package com.example.ep3

import android.content.Intent
import android.database.sqlite.SQLiteException
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.lifecycleScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var credentialManager: CredentialManager
    private lateinit var botones: List<Button>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Si la sesión sigue activa, se entra directamente a la pantalla de inicio.
        if (Sesion.usuarioActivo(this) != null) {
            irAInicio()
            return
        }

        setContentView(R.layout.activity_main)

        auth = FirebaseAuth.getInstance()
        credentialManager = CredentialManager.create(this)

        val etUsuario = findViewById<EditText>(R.id.etUsuario)
        val etContrasena = findViewById<EditText>(R.id.etContrasena)
        val btnIniciar = findViewById<Button>(R.id.btnIniciar)
        val btnGoogle = findViewById<Button>(R.id.btnGoogle)
        val btnGitHub = findViewById<Button>(R.id.btnGitHub)
        val txtCrearCuenta = findViewById<TextView>(R.id.txtCrearCuenta)
        botones = listOf(btnIniciar, btnGoogle, btnGitHub)

        btnIniciar.setOnClickListener {
            val usuario = etUsuario.text.toString().trim()
            val contrasena = etContrasena.text.toString()
            if (usuario.isBlank() || contrasena.isBlank()) {
                Toast.makeText(this, "Escribe tu usuario y contraseña", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            iniciarSesionLocal(usuario, contrasena)
        }

        btnGoogle.setOnClickListener { iniciarSesionGoogle() }
        btnGitHub.setOnClickListener { iniciarSesionGitHub() }

        txtCrearCuenta.setOnClickListener {
            startActivity(Intent(this, RegistroActivity::class.java))
        }

        // Si Android cerró la app durante el inicio con GitHub, Firebase conserva el resultado pendiente.
        auth.pendingAuthResult?.let { pendiente ->
            mostrarCargando(true)
            pendiente.addOnSuccessListener { resultado -> ingresarConGitHub(resultado) }
                .addOnFailureListener { error -> mostrarErrorGitHub(error) }
        }
    }

    private fun iniciarSesionLocal(usuario: String, contrasena: String) {
        mostrarCargando(true)
        lifecycleScope.launch {
            try {
                val valido = withContext(Dispatchers.IO) {
                    BaseDatos(applicationContext).use { it.iniciarSesion(usuario, contrasena) }
                }
                if (valido) {
                    Sesion.guardar(this@MainActivity, usuario, Sesion.LOCAL)
                    irAInicio()
                } else {
                    Toast.makeText(this@MainActivity, "Usuario o contraseña incorrectos", Toast.LENGTH_SHORT).show()
                }
            } catch (_: SQLiteException) {
                Toast.makeText(this@MainActivity, "No se pudo abrir la base de datos", Toast.LENGTH_LONG).show()
            } finally {
                if (!isDestroyed) mostrarCargando(false)
            }
        }
    }

    private fun iniciarSesionGoogle() {
        // default_web_client_id lo genera el plugin de Google Services a partir de google-services.json.
        val opcionGoogle = GetSignInWithGoogleOption.Builder(getString(R.string.default_web_client_id)).build()
        val solicitud = GetCredentialRequest.Builder()
            .addCredentialOption(opcionGoogle)
            .build()

        mostrarCargando(true)
        lifecycleScope.launch {
            try {
                val credencial = credentialManager.getCredential(this@MainActivity, solicitud).credential
                if (credencial is CustomCredential &&
                    credencial.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val tokenGoogle = GoogleIdTokenCredential.createFrom(credencial.data).idToken
                    autenticarGoogleEnFirebase(tokenGoogle)
                } else {
                    mostrarCargando(false)
                    Toast.makeText(this@MainActivity, "Credencial de Google no reconocida", Toast.LENGTH_SHORT).show()
                }
            } catch (_: GetCredentialCancellationException) {
                mostrarCargando(false)
            } catch (_: NoCredentialException) {
                mostrarCargando(false)
                Toast.makeText(
                    this@MainActivity,
                    "No hay una cuenta de Google en este dispositivo. Agrégala en Ajustes > Cuentas.",
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: GetCredentialException) {
                Log.e(TAG, "Error obteniendo la cuenta de Google", e)
                mostrarCargando(false)
                Toast.makeText(this@MainActivity, "No se pudo iniciar sesión con Google", Toast.LENGTH_LONG).show()
            } catch (e: GoogleIdTokenParsingException) {
                Log.e(TAG, "Token de Google inválido", e)
                mostrarCargando(false)
                Toast.makeText(this@MainActivity, "No se pudo leer la cuenta de Google", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Firebase valida el token de Google y crea o recupera al usuario.
    private fun autenticarGoogleEnFirebase(tokenGoogle: String) {
        val credencialFirebase = GoogleAuthProvider.getCredential(tokenGoogle, null)
        auth.signInWithCredential(credencialFirebase)
            .addOnSuccessListener { resultado ->
                val usuario = resultado.user
                val nombre = usuario?.displayName ?: usuario?.email ?: "Usuario de Google"
                Sesion.guardar(applicationContext, nombre, Sesion.GOOGLE)
                if (pantallaActiva()) irAInicio()
            }
            .addOnFailureListener { error ->
                Log.e(TAG, "Firebase rechazó la credencial de Google", error)
                if (!pantallaActiva()) return@addOnFailureListener
                mostrarCargando(false)
                val mensaje = if (error is FirebaseAuthUserCollisionException) {
                    "Ese correo ya está registrado con GitHub. Inicia sesión con GitHub."
                } else {
                    "No se pudo iniciar sesión con Google"
                }
                Toast.makeText(this, mensaje, Toast.LENGTH_LONG).show()
            }
    }

    private fun iniciarSesionGitHub() {
        val proveedor = OAuthProvider.newBuilder("github.com")
            .setScopes(listOf("user:email"))
            .build()
        mostrarCargando(true)
        // Los listeners no se ligan a la actividad: al abrirse el navegador esta pantalla pasa por onStop()
        // y un listener ligado a ella se eliminaría antes de recibir el resultado de GitHub.
        auth.startActivityForSignInWithProvider(this, proveedor)
            .addOnSuccessListener { resultado -> ingresarConGitHub(resultado) }
            .addOnFailureListener { error -> mostrarErrorGitHub(error) }
    }

    private fun ingresarConGitHub(resultado: AuthResult) {
        val usuario = resultado.user
        val nombre = resultado.additionalUserInfo?.username
            ?: usuario?.displayName
            ?: usuario?.email
            ?: "Usuario de GitHub"
        Sesion.guardar(applicationContext, nombre, Sesion.GITHUB)
        if (pantallaActiva()) irAInicio()
    }

    private fun mostrarErrorGitHub(error: Exception) {
        Log.e(TAG, "Error al iniciar sesión con GitHub", error)
        if (!pantallaActiva()) return
        mostrarCargando(false)
        val codigo = (error as? FirebaseAuthException)?.errorCode
        val mensaje = when {
            codigo == "ERROR_WEB_CONTEXT_CANCELED" -> return
            error is FirebaseAuthUserCollisionException ->
                "Ese correo ya está registrado con Google. Inicia sesión con Google."
            else -> "No se pudo iniciar sesión con GitHub"
        }
        Toast.makeText(this, mensaje, Toast.LENGTH_LONG).show()
    }

    // El resultado de Firebase puede llegar cuando esta pantalla ya se cerró.
    private fun pantallaActiva() = !isFinishing && !isDestroyed

    private fun mostrarCargando(cargando: Boolean) {
        if (::botones.isInitialized) botones.forEach { it.isEnabled = !cargando }
    }

    private fun irAInicio() {
        startActivity(Intent(this, InicioActivity::class.java))
        finish()
    }

    companion object {
        private const val TAG = "MainActivity"
    }
}
