package pl.piggo.app.work

import android.Manifest
import android.annotation.SuppressLint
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
import pl.piggo.app.MainActivity
import pl.piggo.app.R

/** Powiadomienia aplikacji: jeden kanał, dotknięcie otwiera aplikację. Zgoda systemowa jest wymagana od Androida 13. */
object Notifier {
    const val CHANNEL = "strategie"
    private const val ID_STRATEGY = 1
    private const val ID_TEST = 2
    const val ID_MATURITY = 3

    fun permissionGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Zwraca true, jeśli powiadomienie zostało wysłane (false: brak zgody albo powiadomienia wyłączone w systemie). */
    @SuppressLint("MissingPermission") // zgoda sprawdzana w permissionGranted() powyżej
    fun post(context: Context, title: String, text: String, test: Boolean = false, id: Int = ID_STRATEGY): Boolean {
        if (!permissionGranted(context)) return false
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        val system = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        system.createNotificationChannel(NotificationChannel(CHANNEL, "Strategie lokat", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_tab_strategies)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(if (test) ID_TEST else id, n)
        return true
    }
}
