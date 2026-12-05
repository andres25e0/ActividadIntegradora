package com.example.ep3

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

// Notificación local (sin Firebase Cloud Messaging) que se muestra al guardar un favorito nuevo.
object NotificacionFavoritos {
    private const val CANAL_ID = "canal_favoritos"

    // Único canal de notificaciones de la app (necesario desde Android 8.0).
    fun crearCanal(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canal = NotificationChannel(CANAL_ID, "Favoritos", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Avisa cuando se guarda un apunte en favoritos"
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(canal)
        }
    }

    fun tienePermiso(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun mostrar(context: Context, temaCompleto: String) {
        if (!tienePermiso(context)) return
        crearCanal(context)

        // El tema puede ser un apunte largo: en la notificación basta con el inicio.
        val tema = if (temaCompleto.length > 80) temaCompleto.take(80).trimEnd() + "…" else temaCompleto

        // Al tocar la notificación se abre la pantalla de favoritos.
        val intent = Intent(context, FavoritosActivity::class.java)
        val abrirFavoritos = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificacion = NotificationCompat.Builder(context, CANAL_ID)
            .setSmallIcon(R.drawable.ic_notificacion_favorito)
            .setContentTitle("Nuevo favorito guardado")
            .setContentText(tema)
            .setStyle(NotificationCompat.BigTextStyle().bigText("Se guardó en tus favoritos: $tema"))
            .setColor(ContextCompat.getColor(context, R.color.morado))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(abrirFavoritos)
            .setAutoCancel(true)
            .build()

        try {
            // Un id distinto por favorito para que cada aviso se muestre por separado.
            val id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
            NotificationManagerCompat.from(context).notify(id, notificacion)
        } catch (_: SecurityException) {
            // El usuario retiró el permiso de notificaciones.
        }
    }
}
