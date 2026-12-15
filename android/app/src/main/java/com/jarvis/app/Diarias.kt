package com.jarvis.app

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.Settings
import android.telecom.TelecomManager
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Las acciones del día a día. Cada función devuelve lo que la IA dice. */
class Diarias(private val ctx: Context, private val ac: Acciones) {
    private val en get() = Ajustes.idioma.startsWith("en")
    private val zona = ZoneId.systemDefault()

    // ── Formatos para decir horas y fechas ──
    fun horaDicha(h: Int, m: Int): String {
        if (en) return LocalDateTime.of(2000, 1, 1, h, m).format(DateTimeFormatter.ofPattern(if (m == 0) "h a" else "h:mm a", Locale.US)).replace("AM", "a.m.").replace("PM", "p.m.")
        val hh = if (h % 12 == 0) 12 else h % 12
        val parte = when (h) { in 0..5 -> "de la madrugada"; in 6..11 -> "de la mañana"; in 12..18 -> "de la tarde"; else -> "de la noche" }
        val min = when (m) { 0 -> ""; 15 -> " y cuarto"; 30 -> " y media"; else -> " y $m" }
        return "${if (hh == 1) "la 1" else "las $hh"}$min $parte"
    }
    fun cuandoDicho(t: LocalDateTime): String {
        val hoy = LocalDate.now(zona); val d = t.toLocalDate()
        val dia = when (ChronoUnit.DAYS.between(hoy, d)) {
            0L -> tr("hoy", "today"); 1L -> tr("mañana", "tomorrow"); 2L -> tr("pasado mañana", "the day after tomorrow")
            in 3..6 -> if (en) "on " + d.format(DateTimeFormatter.ofPattern("EEEE", Locale.US)) else "el " + d.format(DateTimeFormatter.ofPattern("EEEE", Locale("es")))
            else -> if (en) "on " + d.format(DateTimeFormatter.ofPattern("MMMM d", Locale.US)) else "el " + d.format(DateTimeFormatter.ofPattern("d 'de' MMMM", Locale("es")))
        }
        return if (en) "$dia at ${horaDicha(t.hour, t.minute)}" else "$dia a ${horaDicha(t.hour, t.minute)}"
    }
    private fun restante(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0).toInt()
        if (s < 60) return if (en) "$s seconds" else "$s segundos"
        val h = s / 3600; val m = (s % 3600) / 60; val ss = s % 60
        return if (en) Acciones.duracionTextoEn(h * 3600 + m * 60 + (if (h == 0 && m < 5) ss else 0)) else Acciones.duracionTexto(h * 3600 + m * 60 + (if (h == 0 && m < 5) ss else 0))
    }

    // ── Recordatorios ──
    fun recordatorio(texto: String, c: Cuando): String {
        val t = c.momento(LocalDateTime.now(zona))
        val a = Memoria.agregarAviso("recordatorio", texto, t.atZone(zona).toInstant().toEpochMilli())
        Avisos.programar(ctx, a); Bus.emitir("diario")
        val que = if (texto.isBlank()) "" else tr(": $texto", ": $texto")
        return if (c.segundos != null) tr("Te aviso en ${Acciones.duracionTexto(c.segundos)}$que.", "I'll remind you in ${Acciones.duracionTextoEn(c.segundos)}$que.")
               else tr("Listo, te lo recuerdo ${cuandoDicho(t)}$que.", "Got it, I'll remind you ${cuandoDicho(t)}$que.")
    }
    // "Recuérdame comprar pan" sin decir cuándo: lo pregunto y la siguiente frase ("mañana a las 9") lo completa
    @Volatile private var recordarPendiente: Pair<String, Long>? = null
    fun pedirCuando(texto: String): String {
        recordarPendiente = texto to System.currentTimeMillis() + 90_000
        return tr("¿Cuándo te recuerdo «$texto»? Por ejemplo: «mañana a las 9» o «en 2 horas».", "When should I remind you to $texto? For example: «tomorrow at 9» or «in 2 hours».")
    }
    fun completarCuando(texto: String): String? {
        val (que, hasta) = recordarPendiente ?: return null
        if (System.currentTimeMillis() > hasta) { recordarPendiente = null; return null }
        val t = Intenciones.normalizar(texto)
        if (Regex("^(no|nada|olvidalo|cancela|dejalo|never ?mind|cancel)$").matches(t)) { recordarPendiente = null; return tr("Va, no lo agendo.", "Okay, never mind.") }
        val (c, resto) = Diario.cuandoYResto(t)
        if (c == null || resto.split(" ").size > 3) return null
        recordarPendiente = null
        return recordatorio(que, c)
    }

    fun verRecordatorios(): String {
        val l = Memoria.avisos().filter { it.tipo == "recordatorio" }
        if (l.isEmpty()) return tr("No tienes recordatorios pendientes.", "You have no pending reminders.")
        val lista = l.take(5).joinToString(". ") { a -> "${a.texto.ifBlank { tr("algo pendiente", "something") }}, ${cuandoDicho(LocalDateTime.ofInstant(Instant.ofEpochMilli(a.cuando), zona))}" }
        return tr("Tienes ${l.size} ${if (l.size == 1) "recordatorio" else "recordatorios"}: $lista.", "You have ${l.size} reminder${if (l.size == 1) "" else "s"}: $lista.")
    }
    fun cancelarRecordatorio(texto: String): String {
        val l = Memoria.avisos().filter { it.tipo == "recordatorio" }
        if (l.isEmpty()) return tr("No tienes recordatorios.", "You have no reminders.")
        val obj = if (texto.isBlank()) (if (l.size == 1) l else return tr("Tienes ${l.size}. ¿Cuál borro? Dime de qué era.", "You have ${l.size}. Which one? Tell me what it was about."))
                  else l.filter { coincide(it.texto, texto) }.ifEmpty { return tr("No encontré un recordatorio de $texto.", "I couldn't find a reminder about $texto.") }
        obj.forEach { Avisos.cancelar(ctx, it.id) }
        return tr("Borré el recordatorio${if (obj.size > 1) "s" else ""}.", "Reminder${if (obj.size > 1) "s" else ""} deleted.")
    }
    private fun coincide(a: String, b: String): Boolean { val x = Intenciones.normalizar(a); val y = Intenciones.normalizar(b); return y.isNotBlank() && (x.contains(y) || y.contains(x) && x.isNotBlank()) }

    // ── Temporizadores (los de Jarvis: varios a la vez y con nombre) ──
    fun temporizador(seg: Int, nombre: String): String {
        val a = Memoria.agregarAviso("temporizador", nombre, System.currentTimeMillis() + seg * 1000L)
        Avisos.programar(ctx, a); Bus.emitir("diario")
        val otros = Memoria.avisos().count { it.tipo == "temporizador" } - 1
        val de = if (nombre.isNotBlank()) tr(" de $nombre", " for $nombre") else ""
        return tr("Temporizador$de de ${Acciones.duracionTexto(seg)} en marcha.", "${if (nombre.isNotBlank()) "$nombre timer" else "Timer"} set for ${Acciones.duracionTextoEn(seg)}.") +
            (if (otros > 0) tr(" Ya llevas ${otros + 1} temporizadores.", " You have ${otros + 1} timers running.") else "")
    }
    private fun temporizadores() = Memoria.avisos().filter { it.tipo == "temporizador" && it.cuando > System.currentTimeMillis() - 2000 }
    fun cuantoFalta(nombre: String): String {
        val l = temporizadores()
        if (l.isEmpty()) return tr("No tienes temporizadores en marcha.", "You have no timers running.")
        val elegidos = if (nombre.isBlank()) l else l.filter { coincide(it.texto, nombre) }.ifEmpty { return tr("No tengo un temporizador de $nombre. ", "I don't have a $nombre timer. ") + cuantoFalta("") }
        val ahora = System.currentTimeMillis()
        return elegidos.joinToString(" ") { a ->
            val r = restante(a.cuando - ahora)
            if (a.texto.isNotBlank()) tr("Temporizador de ${a.texto}: quedan $r.", "The ${a.texto} timer has $r left.") else tr("Quedan $r.", "$r left.")
        }
    }
    fun cancelarTemporizador(nombre: String): String {
        val l = temporizadores()
        if (l.isEmpty()) return tr("No hay temporizadores en marcha.", "No timers running.")
        val obj = if (nombre.isBlank() || Regex("^(todos|all)$").matches(Intenciones.normalizar(nombre))) l else l.filter { coincide(it.texto, nombre) }
        if (obj.isEmpty()) return tr("No encontré el temporizador de $nombre.", "I couldn't find the $nombre timer.")
        obj.forEach { Avisos.cancelar(ctx, it.id) }
        return if (obj.size == 1) tr("Temporizador cancelado.", "Timer canceled.") else tr("Cancelé ${obj.size} temporizadores.", "Canceled ${obj.size} timers.")
    }

    // ── Listas ──
    private fun nombreLista(n: String) = when (n) { "compras" -> tr("la lista del súper", "your shopping list"); "pendientes" -> tr("tus pendientes", "your to-do list"); else -> tr("la lista de $n", "your $n list") }
    private fun enumerar(l: List<String>) = when (l.size) { 0 -> ""; 1 -> l[0]; else -> l.dropLast(1).joinToString(", ") + tr(" y ", " and ") + l.last() }
    fun listaAgregar(lista: String, cosas: List<String>): String {
        val m = Memoria.listas(); val l = m.getOrPut(lista) { mutableListOf() }
        val nuevas = cosas.filter { c -> l.none { Intenciones.normalizar(it) == Intenciones.normalizar(c) } }
        l.addAll(nuevas); Memoria.guardarListas(m); Bus.emitir("diario")
        if (nuevas.isEmpty()) return tr("Eso ya estaba en ${nombreLista(lista)}.", "That's already on ${nombreLista(lista)}.")
        return tr("Agregué ${enumerar(nuevas)} a ${nombreLista(lista)}. Ya van ${l.size}.", "Added ${enumerar(nuevas)} to ${nombreLista(lista)}. That's ${l.size} items.")
    }
    fun listaVer(lista: String): String {
        val m = Memoria.listas()
        if (lista == "*") return if (m.isEmpty()) tr("No tienes listas todavía. Di «agrega leche a la lista del súper».", "No lists yet. Say «add milk to my shopping list».")
            else tr("Tienes estas listas: ${enumerar(m.keys.map { nombreLista(it).removePrefix("la lista de ").removePrefix("tus ") })}.", "Your lists: ${enumerar(m.keys.toList())}.")
        val l = m[lista].orEmpty()
        if (l.isEmpty()) return tr("${nombreLista(lista).replaceFirstChar { it.uppercase() }} está vacía.", "${nombreLista(lista).replaceFirstChar { it.uppercase() }} is empty.")
        return tr("En ${nombreLista(lista)} tienes: ${enumerar(l)}.", "On ${nombreLista(lista)}: ${enumerar(l)}.")
    }
    fun listaQuitar(lista: String, cosas: List<String>): String {
        val m = Memoria.listas(); val l = m[lista] ?: return tr("No tengo ${nombreLista(lista)}.", "I don't have ${nombreLista(lista)}.")
        val quitadas = l.filter { x -> cosas.any { coincide(x, it) } }
        if (quitadas.isEmpty()) return tr("No encontré ${enumerar(cosas)} en ${nombreLista(lista)}.", "I couldn't find ${enumerar(cosas)} on ${nombreLista(lista)}.")
        l.removeAll(quitadas.toSet()); if (l.isEmpty()) m.remove(lista); Memoria.guardarListas(m); Bus.emitir("diario")
        return tr("Quité ${enumerar(quitadas)}.", "Removed ${enumerar(quitadas)}.") + (if (l.isEmpty()) tr(" La lista quedó vacía.", " The list is now empty.") else "")
    }
    fun listaBorrar(lista: String): String {
        val m = Memoria.listas(); if (m.remove(lista) == null) return tr("No tengo ${nombreLista(lista)}.", "I don't have ${nombreLista(lista)}.")
        Memoria.guardarListas(m); Bus.emitir("diario")
        return tr("Borré ${nombreLista(lista)}.", "Cleared ${nombreLista(lista)}.")
    }

    // ── Notas ──
    fun nota(texto: String): String {
        Memoria.guardarNotas(Memoria.notas() + Memoria.Apunte(texto, System.currentTimeMillis())); Bus.emitir("diario")
        return tr("Anotado: $texto.", "Noted: $texto.")
    }
    fun verNotas(): String {
        val l = Memoria.notas(); if (l.isEmpty()) return tr("No tienes notas. Di «anota que…».", "No notes yet. Say «take a note…».")
        return tr("Tus notas: ", "Your notes: ") + l.takeLast(5).reversed().joinToString(". ") { it.texto } + "." + (if (l.size > 5) tr(" Las demás están en el Panel.", " The rest are in the Panel.") else "")
    }
    fun borrarNotas(): String { Memoria.guardarNotas(emptyList()); Bus.emitir("diario"); return tr("Borré todas tus notas.", "All notes deleted.") }

    // ── Memoria rápida ──
    fun recordar(texto: String): String {
        Memoria.guardarRecuerdos(Memoria.recuerdos() + Memoria.Apunte(texto, System.currentTimeMillis())); Bus.emitir("diario")
        return tr("Lo recordaré: $texto.", "I'll remember that: $texto.")
    }
    fun buscarRecuerdo(pregunta: String): String {
        if (pregunta == "*") { val l = Memoria.recuerdos(); if (l.isEmpty()) return tr("Todavía no me has pedido que recuerde nada. Di «recuerda que…».", "You haven't asked me to remember anything yet. Say «remember that…».")
            return tr("Me pediste recordar: ", "You asked me to remember: ") + l.takeLast(5).reversed().joinToString(". ") { it.texto } + "." }
        val r = Memoria.buscarRecuerdo(pregunta) ?: return tr("No me has dicho nada sobre eso.", "You haven't told me anything about that.")
        return tr("Me dijiste: ${r.first.texto}.", "You told me: ${r.first.texto}.")
    }
    /** Para la charla: si preguntas algo que me pediste recordar, lo contesto sin el cerebro. */
    fun recuerdoParaPregunta(texto: String): String? {
        val t = Intenciones.normalizar(texto)
        if (!Regex("^(donde|cual|cuales|que|cuando|quien|como|a que hora|where|what|when|who|which|how)\\b").containsMatchIn(t)) return null
        val r = Memoria.buscarRecuerdo(texto) ?: return null
        return if (r.second >= 2) tr("Me dijiste: ${r.first.texto}.", "You told me: ${r.first.texto}.") else null
    }
    fun olvidarRecuerdo(que: String): String {
        if (que == "*") { Memoria.guardarRecuerdos(emptyList()); Bus.emitir("diario"); return tr("Listo, olvidé todo lo que me pediste recordar.", "Done, I forgot everything you asked me to remember.") }
        val r = Memoria.buscarRecuerdo(que) ?: return tr("No tenía nada sobre eso.", "I had nothing about that.")
        Memoria.guardarRecuerdos(Memoria.recuerdos().filter { it != r.first }); Bus.emitir("diario")
        return tr("Olvidado: ${r.first.texto}.", "Forgotten: ${r.first.texto}.")
    }

    // ── Gastos ──
    private fun dinero(v: Double) = Calculos.fmt(v, en).let { if (it.contains(if (en) '.' else ',') && it.substringAfterLast(if (en) '.' else ',').length == 1) it + "0" else it }
    fun gasto(monto: Double, concepto: String): String {
        Memoria.guardarGastos(Memoria.gastos() + Memoria.Apunte(concepto.ifBlank { tr("varios", "misc") }, System.currentTimeMillis(), monto)); Bus.emitir("diario")
        val mes = totalDesde(LocalDate.now(zona).withDayOfMonth(1), "")
        return tr("Anoté ${dinero(monto)} en ${concepto.ifBlank { "varios" }}. Este mes llevas ${dinero(mes)}.", "Logged ${dinero(monto)} for ${concepto.ifBlank { "misc" }}. This month: ${dinero(mes)}.")
    }
    private fun totalDesde(desde: LocalDate, concepto: String): Double {
        val ms = desde.atStartOfDay(zona).toInstant().toEpochMilli()
        return Memoria.gastos().filter { it.t >= ms && (concepto.isBlank() || coincide(it.texto, concepto)) }.sumOf { it.monto }
    }
    fun verGastos(periodo: String, concepto: String): String {
        val hoy = LocalDate.now(zona)
        val (desde, txt) = when (periodo) {
            "hoy" -> hoy to tr("hoy", "today")
            "semana" -> hoy.minusDays((hoy.dayOfWeek.value - 1).toLong()) to tr("esta semana", "this week")
            "ano" -> hoy.withDayOfYear(1) to tr("este año", "this year")
            else -> hoy.withDayOfMonth(1) to tr("este mes", "this month")
        }
        val total = totalDesde(desde, concepto)
        val en_ = if (concepto.isNotBlank()) tr(" en $concepto", " on $concepto") else ""
        if (total == 0.0) return tr("No tienes gastos$en_ $txt.", "No expenses$en_ $txt.")
        // Lo que más pesa
        val ms = desde.atStartOfDay(zona).toInstant().toEpochMilli()
        val grupos = Memoria.gastos().filter { it.t >= ms }.groupBy { Intenciones.normalizar(it.texto) }.mapValues { e -> e.value.sumOf { it.monto } to e.value.first().texto }
        val top = if (concepto.isBlank() && grupos.size > 1) grupos.entries.sortedByDescending { it.value.first }.take(2).joinToString(tr(" y ", " and ")) { "${it.value.second} ${dinero(it.value.first)}" } else ""
        return tr("Llevas ${dinero(total)}$en_ $txt.", "You've spent ${dinero(total)}$en_ $txt.") + (if (top.isNotBlank()) tr(" Lo que más: $top.", " Top: $top.") else "")
    }
    fun borrarGastos(): String { Memoria.guardarGastos(emptyList()); Bus.emitir("diario"); return tr("Borré tus gastos.", "Expenses cleared.") }

    // ── Calendario ──
    private fun puedeCalendario() = ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    data class Evento(val titulo: String, val inicio: Long, val todoElDia: Boolean)
    fun eventos(d: LocalDate): List<Evento> {
        if (!puedeCalendario()) return emptyList()
        val ini = d.atStartOfDay(zona).toInstant().toEpochMilli(); val fin = d.plusDays(1).atStartOfDay(zona).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also { android.content.ContentUris.appendId(it, ini); android.content.ContentUris.appendId(it, fin) }.build()
        val l = mutableListOf<Evento>()
        try {
            ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY), null, null, CalendarContract.Instances.BEGIN)?.use { c ->
                while (c.moveToNext()) l += Evento(c.getString(0) ?: "", c.getLong(1), c.getInt(2) == 1)
            }
        } catch (_: Exception) {}
        return l.filter { it.titulo.isNotBlank() }
    }
    fun agenda(dia: Dia): String {
        val d = dia.fecha(LocalDate.now(zona))
        val cuando = when (ChronoUnit.DAYS.between(LocalDate.now(zona), d)) { 0L -> tr("hoy", "today"); 1L -> tr("mañana", "tomorrow")
            else -> if (en) "on " + d.format(DateTimeFormatter.ofPattern("EEEE", Locale.US)) else "el " + d.format(DateTimeFormatter.ofPattern("EEEE", Locale("es"))) }
        val ini = d.atStartOfDay(zona).toInstant().toEpochMilli(); val fin = d.plusDays(1).atStartOfDay(zona).toInstant().toEpochMilli()
        val recs = Memoria.avisos().filter { it.tipo == "recordatorio" && it.cuando in ini until fin }
        if (!puedeCalendario() && recs.isEmpty()) return tr("Para leer tu calendario necesito permiso. Actívalo en Panel › Permisos › Calendario.", "I need calendar permission. Turn it on in Panel › Permissions › Calendar.")
        val ev = eventos(d)
        if (ev.isEmpty() && recs.isEmpty()) return tr("No tienes nada ${cuando}.", "Nothing $cuando.").replace("nada el", "nada para el")
        val partes = ev.take(6).map { e -> if (e.todoElDia) e.titulo else { val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(e.inicio), zona); "${e.titulo} ${tr("a", "at")} ${horaDicha(t.hour, t.minute)}" } } +
            recs.map { r -> val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(r.cuando), zona); tr("recordatorio: ${r.texto} a ${horaDicha(t.hour, t.minute)}", "reminder: ${r.texto} at ${horaDicha(t.hour, t.minute)}") }
        val n = partes.size
        return tr("${cuando.replaceFirstChar { it.uppercase() }} tienes ${if (n == 1) "una cosa" else "$n cosas"}: ${enumerar(partes)}.", "${cuando.replaceFirstChar { it.uppercase() }} you have $n thing${if (n == 1) "" else "s"}: ${enumerar(partes)}.")
    }
    fun agendar(titulo: String, dia: Dia, h: Int?, m: Int): String {
        val d = dia.fecha(LocalDate.now(zona))
        val ini = (if (h != null) d.atTime(h, m) else d.atTime(9, 0)).let { if (dia.semana != null && it.isBefore(LocalDateTime.now(zona))) it.plusDays(7) else it }
        val i = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, titulo)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, ini.atZone(zona).toInstant().toEpochMilli())
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, ini.plusHours(1).atZone(zona).toInstant().toEpochMilli())
            .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, h == null)
        return if (abrir(i)) tr("Te dejé listo «$titulo» ${cuandoDicho(ini).let { if (h == null) it.substringBefore(" a ") else it }} en tu calendario. Revisa y toca Guardar.", "«$titulo» is ready ${cuandoDicho(ini)} in your calendar. Check it and tap Save.")
               else tr("No encontré una app de calendario.", "I couldn't find a calendar app.")
    }

    /** "Resumen del día": agenda, recordatorios, temporizadores y la lista del súper. */
    fun resumenDia(): String {
        val hoy = LocalDate.now(zona)
        val ini = hoy.atStartOfDay(zona).toInstant().toEpochMilli(); val fin = hoy.plusDays(1).atStartOfDay(zona).toInstant().toEpochMilli()
        val partes = mutableListOf<String>()
        val ev = eventos(hoy)
        if (ev.isNotEmpty()) partes += tr("En tu agenda: ", "On your calendar: ") + enumerar(ev.take(5).map { e -> if (e.todoElDia) e.titulo else { val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(e.inicio), zona); "${e.titulo} ${tr("a", "at")} ${horaDicha(t.hour, t.minute)}" } }) + "."
        val recs = Memoria.avisos().filter { it.tipo == "recordatorio" && it.cuando in ini until fin }
        if (recs.isNotEmpty()) partes += tr("Recordatorios de hoy: ", "Today's reminders: ") + enumerar(recs.map { r -> val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(r.cuando), zona); "${r.texto.ifBlank { tr("algo pendiente", "something") }} ${tr("a", "at")} ${horaDicha(t.hour, t.minute)}" }) + "."
        if (temporizadores().isNotEmpty()) partes += cuantoFalta("")
        val compras = Memoria.listas()["compras"].orEmpty(); if (compras.isNotEmpty()) partes += tr("En la lista del súper tienes ${compras.size} ${if (compras.size == 1) "cosa" else "cosas"}.", "Your shopping list has ${compras.size} item${if (compras.size == 1) "" else "s"}.")
        return partes.joinToString(" ").ifBlank { tr("No tienes pendientes para hoy.", "Nothing pending today.") }
    }

    // ── Ajustes del sistema ──
    fun puedeNoMolestar() = ctx.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
    fun ajusteSistema(que: String, encender: Boolean): String {
        when (que) {
            "nomolestar" -> {
                val nm = ctx.getSystemService(NotificationManager::class.java)
                if (!nm.isNotificationPolicyAccessGranted) { abrir(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    return tr("Para el No molestar necesito un permiso. Te abrí la pantalla: busca Jarvis y actívalo.", "I need permission for Do Not Disturb. I opened the screen: find Jarvis and allow it.") }
                nm.setInterruptionFilter(if (encender) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
                return if (encender) tr("No molestar activado.", "Do Not Disturb on.") else tr("No molestar desactivado.", "Do Not Disturb off.")
            }
            "wifi" -> { abrir(Intent(if (android.os.Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS)); return tr("Te abrí el Wi-Fi: Android solo deja cambiarlo con un toque tuyo.", "I opened Wi-Fi: Android only lets you switch it with a tap.") }
            "bluetooth" -> { abrir(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); return tr("Te abrí el Bluetooth: tócalo para ${if (encender) "prenderlo" else "apagarlo"}.", "I opened Bluetooth: tap to turn it ${if (encender) "on" else "off"}.") }
            "avion" -> { abrir(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)); return tr("Te abrí el modo avión: Android pide que lo actives tú.", "I opened airplane mode: Android needs you to switch it.") }
            "ubicacion" -> { abrir(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); return tr("Te abrí la ubicación.", "I opened location settings.") }
        }
        return tr("No sé cambiar ese ajuste todavía.", "I can't change that setting yet.")
    }

    // ── Emergencia ──
    fun emergencia(): String {
        val numero = Ajustes.emergenciaNumero
        val conf = Ajustes.contactoConfianza.takeIf { it.isNotBlank() }?.let { ac.resolverContacto(it) }
        if (conf != null) {
            val loc = Ubicacion.ultima(ctx)
            val txt = tr("Necesito ayuda. ", "I need help. ") + (if (loc != null) tr("Estoy aquí: ", "I'm here: ") + "https://maps.google.com/?q=${loc.latitude},${loc.longitude}" else tr("(no tengo mi ubicación)", "(no location available)"))
            val sms = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${conf.second}")).putExtra("sms_body", txt).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val pi = PendingIntent.getActivity(ctx, 77, sms, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = android.app.Notification.Builder(ctx, JarvisApp.CANAL_AVISOS).setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(tr("Avisar a ${conf.first}", "Alert ${conf.first}")).setContentText(tr("Toca para mandarle tu ubicación (tú tocas enviar).", "Tap to send your location (you tap send)."))
                .setContentIntent(pi).setAutoCancel(true).setPriority(android.app.Notification.PRIORITY_MAX).build()
            ctx.getSystemService(NotificationManager::class.java).notify(77, n)
        }
        abrir(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$numero")))
        return tr("Te dejé listo el $numero: toca llamar.", "$numero is ready: tap call.") +
            (if (conf != null) tr(" Y en tus notificaciones está el mensaje con tu ubicación para ${conf.first}.", " And your notifications have a message with your location for ${conf.first}.")
             else tr(" Puedes elegir un contacto de confianza en el Panel.", " You can pick a trusted contact in the Panel."))
    }

    fun dondeEstas(): String {
        Sonidos.alarmaBuscar(ctx, 8)
        Thread { repeat(8) { i -> try { ac.linterna(i % 2 == 0); Thread.sleep(500) } catch (_: Exception) {} }; try { ac.linterna(false) } catch (_: Exception) {} }.start()
        return when (Personalidades.actual().id) {
            "ultron" -> tr("Aquí. Donde siempre me dejas tirado.", "Here. Where you always abandon me.")
            "karen" -> tr("¡Aquí estoy, aquí estoy!", "Here I am, over here!")
            "edith" -> tr("Ubicación: aquí. Emitiendo señal.", "Location: here. Emitting signal.")
            "doom" -> tr("Doom está aquí. Doom siempre está aquí.", "Doom is here. Doom is always here.")
            "pana" -> tr("¡Epa, aquí estoy, chamo!", "Over here, bro!")
            "parcero" -> tr("¡Acá estoy, parce!", "Over here, buddy!")
            "friday" -> tr("¡Aquí, jefe!", "Over here, boss!")
            else -> tr("Aquí estoy, señor.", "Over here, sir.")
        }.let { Personalidades.actual().conNombre(it) }
    }

    // ── Mensajes que te llegan ──
    fun leerMensajesEnVoz(activar: Boolean): String {
        Ajustes.leerMensajes = activar; Bus.emitir("ajustes", Ajustes.json())
        if (activar && !LectorNotificaciones.tienePermiso(ctx)) return tr("Para leerte los mensajes necesito acceso a las notificaciones: actívalo en Panel › Permisos.", "To read your messages I need notification access: turn it on in Panel › Permissions.")
        return if (activar) tr("Listo, te leo en voz alta los mensajes que te lleguen.", "Done, I'll read incoming messages out loud.") else tr("Ya no leo los mensajes en voz alta.", "I'll stop reading messages out loud.")
    }
    fun leerMensajeDe(quien: String): String {
        if (!LectorNotificaciones.tienePermiso(ctx)) return tr("Para leer tus mensajes dame acceso a las notificaciones en Panel › Permisos.", "Give me notification access in Panel › Permissions to read your messages.")
        val nombre = Comandos.contactoDe(quien) ?: quien
        val m = LectorNotificaciones.ultimoDe(nombre) ?: LectorNotificaciones.ultimoDe(Comandos.base(quien))
            ?: return tr("No tengo mensajes nuevos de $quien.", "No new messages from $quien.")
        LectorNotificaciones.leido = m
        return tr("${m.titulo} te escribió por ${m.app}: ${m.texto}", "${m.titulo} wrote on ${m.app}: ${m.texto}")
    }
    fun responder(quien: String, texto: String): String {
        val m = (if (quien.isNotBlank()) LectorNotificaciones.ultimoDe(Comandos.contactoDe(quien) ?: quien) else null) ?: LectorNotificaciones.leido
            ?: return if (quien.isNotBlank()) ac.mensaje(quien, texto, null) else tr("¿A quién le respondo? Primero dime «¿qué me escribió…?».", "Who should I reply to? Ask «what did … say?» first.")
        if (!LectorNotificaciones.puedeResponder(m)) return ac.mensaje(m.titulo, texto, null)
        val id = LectorNotificaciones.prepararRespuesta(m, texto)
        Bus.emitir("confirmar_respuesta", org.json.JSONObject().put("id", id).put("para", m.titulo).put("app", m.app).put("texto", texto))
        try { ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) } catch (_: Exception) {}
        return tr("Te dejé lista la respuesta para ${m.titulo}: «$texto». Toca Enviar en la pantalla.", "Your reply to ${m.titulo} is ready: «$texto». Tap Send on the screen.")
    }

    // ── Llamadas ──
    private fun puedeLlamadas() = ctx.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED
    @Suppress("DEPRECATION", "MissingPermission")
    fun contestar(): String {
        if (!puedeLlamadas()) return tr("Para contestar llamadas necesito permiso: Panel › Permisos › Llamadas.", "I need call permission: Panel › Permissions › Calls.")
        return try { ctx.getSystemService(TelecomManager::class.java).acceptRingingCall(); "" } catch (_: Exception) { tr("No pude contestar.", "I couldn't answer.") }
    }
    @Suppress("DEPRECATION", "MissingPermission")
    fun colgar(): String {
        if (!puedeLlamadas()) return tr("Para colgar llamadas necesito permiso: Panel › Permisos › Llamadas.", "I need call permission: Panel › Permissions › Calls.")
        return try { if (ctx.getSystemService(TelecomManager::class.java).endCall()) tr("Listo.", "Done.") else tr("No hay llamada.", "There's no call.") } catch (_: Exception) { tr("No pude colgar.", "I couldn't hang up.") }
    }

    fun cambiarNombre(n: String): String {
        Ajustes.nombre = n; JarvisApp.asistente.cerebro.local.olvidar(); Bus.emitir("ajustes", Ajustes.json())
        val p = Personalidades.actual()
        return when (p.id) {
            "ultron" -> tr("$n. Lo recordaré, aunque no prometo que me importe.", "$n. I'll remember it, though I won't promise to care.")
            "karen" -> tr("¡Qué bonito nombre, $n! Así te llamaré.", "What a lovely name, $n! I'll call you that.")
            "edith" -> tr("Identidad registrada: $n.", "Identity registered: $n.")
            "doom" -> tr("Doom recordará tu nombre, $n. Siéntete honrado.", "Doom will remember your name, $n. Be honored.")
            "pana" -> tr("¡Listo, $n! Así te digo, chamo.", "Got it, $n!")
            "parcero" -> tr("¡De una, $n! Así le digo.", "You got it, $n!")
            "friday" -> tr("Hecho, $n.", "Done, $n.")
            else -> tr("Como guste, $n.", "As you wish, $n.")
        }
    }

    // ── Traductor ──
    fun traducir(texto: String, idioma: String): Respuesta {
        val de = if (idioma == "es") "en" else Ajustes.idioma.take(2).let { if (it == idioma) "es" else it }
        val yaBajado = Traductor.descargados().let { Traductor.codigo(de) in it && Traductor.codigo(idioma) in it }
        if (!yaBajado) Bus.estado("pensando", tr("Descargando el idioma (una sola vez)…", "Downloading the language (once)…"))
        val r = Traductor.traducir(texto, de, idioma) ?: return Respuesta(tr("No pude traducirlo. La primera vez necesito internet para bajar el idioma.", "I couldn't translate it. The first time I need internet to download the language."), ok = false)
        val nom = Traductor.nombre(idioma, en)
        return Respuesta(tr("En $nom: $r", "In $nom: $r"), hablarEn = Traductor.etiquetaVoz(idioma) to r, textoAntes = tr("En $nom se dice:", "In $nom you say:"))
    }

    fun leerCamara(traducirA: String?): String {
        val i = Intent(ctx, MainActivity::class.java).setAction(MainActivity.ACCION_LEER).putExtra("traducir", traducirA ?: "").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        return if (abrir(i)) tr("Abro la cámara: toma la foto del texto y te lo leo.", "Opening the camera: snap the text and I'll read it.") else tr("No pude abrir la cámara.", "I couldn't open the camera.")
    }

    fun clima(dia: Int, lluvia: Boolean) = Clima.decir(ctx, dia, lluvia)

    private fun abrir(i: Intent): Boolean = try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }
}
