package com.jarvis.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import org.json.JSONObject

/** Programa los recordatorios y temporizadores propios de Jarvis (suenan aunque la app esté cerrada). */
object Avisos {
    const val CANAL = "recordatorios2"

    fun crearCanal(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CANAL, "Recordatorios y temporizadores", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true); vibrationPattern = longArrayOf(0, 400, 200, 400)
        }
        nm.createNotificationChannel(ch)
    }

    private fun pi(c: Context, id: Int) = PendingIntent.getBroadcast(c, id, Intent(c, Despertador::class.java).putExtra("id", id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun programar(c: Context, a: Memoria.Aviso) {
        val am = c.getSystemService(AlarmManager::class.java)
        val exacta = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (exacta) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.cuando, pi(c, a.id))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.cuando, pi(c, a.id))
        } catch (_: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.cuando, pi(c, a.id)) }
    }

    fun cancelar(c: Context, id: Int) {
        c.getSystemService(AlarmManager::class.java).cancel(pi(c, id))
        Memoria.quitarAviso(id)
        Bus.emitir("diario")
    }

    /** Al prender el teléfono o al actualizar la app: vuelve a programar todo (lo vencido avisa ya). */
    fun reprogramarTodos(c: Context) {
        val ahora = System.currentTimeMillis()
        Memoria.avisos().forEach { a -> if (a.cuando < ahora - 6 * 3600_000L) Memoria.quitarAviso(a.id) else programar(c, a.copy(cuando = maxOf(a.cuando, ahora + 2000))) }
    }

    fun sonar(c: Context, id: Int) {
        val a = Memoria.aviso(id) ?: return
        Memoria.quitarAviso(id)
        val temporizador = a.tipo == "temporizador"
        val titulo = if (temporizador) tr("⏱ Se acabó el temporizador", "⏱ Timer's up") + (if (a.texto.isNotBlank()) ": ${a.texto}" else "")
                     else tr("🔔 Recordatorio", "🔔 Reminder")
        val texto = if (temporizador) tr("¡Tiempo!", "Time's up!") else a.texto.ifBlank { tr("Tenías algo pendiente.", "You had something to do.") }
        val abrir = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, CANAL).setSmallIcon(R.drawable.ic_notif).setContentTitle(titulo).setContentText(texto)
            .setStyle(Notification.BigTextStyle().bigText(texto)).setContentIntent(abrir).setAutoCancel(true)
            .setCategory(if (temporizador) Notification.CATEGORY_ALARM else Notification.CATEGORY_REMINDER).build()
        c.getSystemService(NotificationManager::class.java).notify(id, n)
        // Y lo dice en voz alta, con la personalidad de la IA
        val p = Personalidades.actual()
        val dicho = if (temporizador) {
            if (a.texto.isNotBlank()) tr("${p.conNombre("¡Listo!")} Se acabó el temporizador de ${a.texto}.", "Time's up for the ${a.texto} timer.")
            else tr("Se acabó el temporizador.", "Your timer is done.")
        } else tr("Te recuerdo: ${a.texto.ifBlank { "tenías algo pendiente" }}.", "Reminder: ${a.texto.ifBlank { "you had something to do" }}.")
        try { JarvisApp.asistente.anunciar(dicho) } catch (_: Throwable) {}
        Bus.emitir("diario", JSONObject().put("sono", id))
    }
}

/** Recibe la alarma del sistema y avisa. */
class Despertador : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getIntExtra("id", -1)
        if (id >= 0) Avisos.sonar(c, id)
    }
}
