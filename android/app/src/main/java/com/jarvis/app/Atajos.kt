package com.jarvis.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import android.widget.RemoteViews

/** Widget de la pantalla de inicio: un toque y te escucha. */
class WidgetJarvis : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        val abrir = PendingIntent.getActivity(c, 501, Intent(c, MainActivity::class.java).setAction(MainActivity.ACCION_HABLAR)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val nombre = try { Personalidades.actual().nombre } catch (_: Throwable) { "Jarvis" }
        for (id in ids) {
            val v = RemoteViews(c.packageName, R.layout.widget_jarvis)
            v.setTextViewText(R.id.widgetTexto, tr("Hablar con $nombre", "Talk to $nombre"))
            v.setOnClickPendingIntent(R.id.widgetRaiz, abrir)
            m.updateAppWidget(id, v)
        }
    }
}

/** Botón en los ajustes rápidos (deslizando desde arriba): "Hablar con Jarvis". */
class MosaicoJarvis : TileService() {
    override fun onClick() {
        super.onClick()
        val i = Intent(this, MainActivity::class.java).setAction(MainActivity.ACCION_HABLAR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 502, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        else abrirViejo(i)
    }
    @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
    private fun abrirViejo(i: Intent) = startActivityAndCollapse(i)
}
