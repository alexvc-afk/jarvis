/* Jarvis · núcleo de órdenes (versión JavaScript para la app de Mac).
   Es la misma lógica de la app de Android (Intenciones.kt, Diario.kt, Ingles.kt, Calculos.kt, Juegos.kt,
   Personalidades.kt y Comandos.kt), pasada a JavaScript para que la app de Mac la use tal cual.
   JavaScript puro: se prueba con node, sin Mac. */
(function (G) {
"use strict";

// ── Ajustes que pone la app (idioma, nombre, IA elegida…) ──
let AJ = { idioma: "es-US", nombre: "", personalidad: "jarvis", desbloqueadas: [], comandos: "[]" };
const usarAjustes = a => { AJ = a; };
const en = () => String(AJ.idioma || "").startsWith("en");
const tr = (es, eng) => en() ? eng : es;
let RELOJ = () => new Date();              // las pruebas lo cambian
const ahora = () => RELOJ();

// ── Ayudantes de expresiones (como Regex de Kotlin) ──
const g = (m, i) => (m && m[i] !== undefined) ? m[i] : "";
const fin = m => m.index + m[0].length;
const quitarRango = (s, a, b) => s.slice(0, a) + s.slice(b);
const aleatorio = l => l[Math.floor(Math.random() * l.length)];
const escapar = s => s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
const sinMarcas = t => String(t).toLowerCase().normalize("NFD").replace(/\p{Mn}+/gu, "");
const recortar = (s, chars) => { let a = 0, b = s.length; while (a < b && chars.includes(s[a])) a++; while (b > a && chars.includes(s[b - 1])) b--; return s.slice(a, b); };
const mayuscula = s => s ? s[0].toUpperCase() + s.slice(1) : s;

// ── Las intenciones (lo que el usuario quiere hacer) ──
const CAMPOS = {
  Linterna: [["encender"]], Volumen: [["subir", null], ["porcentaje", null], ["silencio", false]], Brillo: [["subir", null], ["porcentaje", null], ["automatico", false]],
  Hora: [], Fecha: [], Bateria: [], Temporizador: [["segundos"], ["mensaje", ""]], Alarma: [["hora"], ["minuto"], ["mensaje", ""]],
  AbrirApp: [["nombre"]], Llamar: [["quien"]], Reproducir: [["consulta"], ["genero"], ["app"]], Mensaje: [["quien"], ["texto"], ["via"]],
  Buscar: [["consulta"], ["donde"]], Musica: [["control"]], Notificaciones: [], Ayuda: [], Camara: [["video"]], CambiarIdioma: [["codigo"]],
  Silenciar: [], Olvidar: [], CambiarIA: [["id"]], Charla: [["texto"]],
  Recordatorio: [["texto"], ["cuando"]], PedirCuando: [["texto"]], VerRecordatorios: [], CancelarRecordatorio: [["texto"]], CuantoFalta: [["nombre"]],
  CancelarTemporizador: [["nombre"]], ListaAgregar: [["lista"], ["cosas"]], ListaVer: [["lista"]], ListaQuitar: [["lista"], ["cosas"]], ListaBorrar: [["lista"]],
  Nota: [["texto"]], VerNotas: [], BorrarNotas: [], Recordar: [["texto"]], BuscarRecuerdo: [["texto"]], OlvidarRecuerdo: [["texto"]],
  Gasto: [["monto"], ["concepto"]], VerGastos: [["periodo"], ["concepto"]], BorrarGastos: [], Agenda: [["dia"]], AgendarEvento: [["titulo"], ["dia"], ["hora"], ["minuto"]],
  ResumenDia: [], AjusteSistema: [["que"], ["encender"]], Emergencia: [], DondeEstas: [], LeerMensajesEnVoz: [["activar"]], LeerMensajeDe: [["quien"]],
  Responder: [["quien"], ["texto"]], Contestar: [], Colgar: [], CambiarNombre: [["nombre"]], Calculo: [["es"], ["en"]], Traducir: [["texto"], ["idioma"]],
  LeerCamara: [["traducirA"]], Resumir: [], Clima: [["dia"], ["lluvia"]], Juego: [["juego"], ["dato", ""]],
};
/** I.Volumen({porcentaje: 50}) o I.Alarma(7, 30): como los data class de Kotlin (con sus valores por defecto). */
const I = {};
for (const [tipo, campos] of Object.entries(CAMPOS)) {
  I[tipo] = (...args) => {
    const o = { tipo };
    const nombrados = args.length === 1 && args[0] && typeof args[0] === "object" && !Array.isArray(args[0]) && !(args[0] instanceof Dia) && !(args[0] instanceof Cuando) && campos.length > 0 && !(tipo === "Agenda");
    campos.forEach(([c, def], i) => { o[c] = nombrados ? (c in args[0] ? args[0][c] : (def === undefined ? null : def)) : (i < args.length ? args[i] : (def === undefined ? null : def)); });
    return o;
  };
}
const Donde = { YOUTUBE: "YOUTUBE", GOOGLE: "GOOGLE", MAPS: "MAPS", SPOTIFY: "SPOTIFY", APPLEMUSIC: "APPLEMUSIC", YTMUSIC: "YTMUSIC" };
const Control = { PAUSA: "PAUSA", SEGUIR: "SEGUIR", SIGUIENTE: "SIGUIENTE", ANTERIOR: "ANTERIOR" };

// ── Fechas (como java.time, con fechas locales) ──
const DIA_MS = 86400000;
const soloFecha = d => new Date(d.getFullYear(), d.getMonth(), d.getDate());
const masDias = (d, n) => new Date(d.getFullYear(), d.getMonth(), d.getDate() + n, d.getHours(), d.getMinutes(), d.getSeconds(), d.getMilliseconds());
const diasDelMes = (y, m1) => new Date(y, m1, 0).getDate();          // m1 = 1..12
const diaSemana = d => ((d.getDay() + 6) % 7) + 1;                     // lunes = 1 … domingo = 7
const aLas = (d, h, m) => new Date(d.getFullYear(), d.getMonth(), d.getDate(), h, m, 0, 0);
const masMeses = (d, n) => { const y = d.getFullYear(), m = d.getMonth() + n; const nd = new Date(y, m, 1); const dia = Math.min(d.getDate(), diasDelMes(nd.getFullYear(), nd.getMonth() + 1));
  return new Date(nd.getFullYear(), nd.getMonth(), dia, d.getHours(), d.getMinutes()); };
const diasEntre = (a, b) => Math.round((soloFecha(b) - soloFecha(a)) / DIA_MS);

/** Un día dicho: "mañana" (relativo = 1), "el viernes" (semana = 5, lunes = 1). */
class Dia {
  constructor(relativo = null, semana = null, diaMes = null, mes = null) {
    if (relativo && typeof relativo === "object") { const o = relativo; relativo = o.relativo ?? null; semana = o.semana ?? null; diaMes = o.diaMes ?? null; mes = o.mes ?? null; }
    this.relativo = relativo; this.semana = semana; this.diaMes = diaMes; this.mes = mes;
  }
  fecha(hoy) {
    hoy = soloFecha(hoy);
    if (this.relativo != null) return masDias(hoy, this.relativo);
    if (this.semana != null) { let d = hoy; while (diaSemana(d) !== this.semana) d = masDias(d, 1); return d; }
    if (this.diaMes != null) {
      const dm = this.diaMes, ms = this.mes ?? (hoy.getMonth() + 1);
      let d = new Date(hoy.getFullYear(), ms - 1, Math.min(dm, diasDelMes(hoy.getFullYear(), ms)));
      if (d < hoy) {
        if (this.mes != null) d = new Date(d.getFullYear() + 1, ms - 1, Math.min(dm, diasDelMes(d.getFullYear() + 1, ms)));
        else { const x = masMeses(d, 1); d = new Date(x.getFullYear(), x.getMonth(), Math.min(dm, diasDelMes(x.getFullYear(), x.getMonth() + 1))); }
      }
      return d;
    }
    return hoy;
  }
}
/** Cuándo avisar: dentro de X segundos, o un día y/o una hora. */
class Cuando {
  constructor(o = {}) {
    this.segundos = o.segundos ?? null; this.dia = o.dia ?? null; this.hora = o.hora ?? null; this.minuto = o.minuto ?? 0;
    this.tarde = o.tarde ?? false; this.parteDicha = o.parteDicha ?? true;
  }
  momento(ya) {
    if (this.segundos != null) return new Date(ya.getTime() + this.segundos * 1000);
    const h0 = this.hora ?? 9;
    if (this.dia == null) {
      let t = aLas(ya, h0, this.minuto);
      if (!(t > ya) && h0 < 12 && !this.tarde && aLas(ya, h0 + 12, this.minuto) > ya) return aLas(ya, h0 + 12, this.minuto);
      if (!(t > ya)) t = masDias(t, 1);
      return t;
    }
    const h1 = (this.hora != null && !this.parteDicha && this.hora >= 1 && this.hora <= 6) ? this.hora + 12 : h0;
    let t = aLas(this.dia.fecha(ya), h1, this.minuto);
    if (!(t > ya)) t = this.dia.semana != null ? masDias(t, 7) : this.dia.diaMes != null ? masMeses(t, 1) : masDias(t, 1);
    return t;
  }
}

// ═══════════════ Intenciones.kt ═══════════════
function normalizar(t) {
  return sinMarcas(t).replace(/['’]/g, "").replace(/[¿?¡!.,;:"]/g, " ").replace(/\s+/g, " ").trim();
}
const UNIDADES = { cero: 0, un: 1, uno: 1, una: 1, dos: 2, tres: 3, cuatro: 4, cinco: 5, seis: 6, siete: 7, ocho: 8, nueve: 9, diez: 10, once: 11, doce: 12,
  trece: 13, catorce: 14, quince: 15, dieciseis: 16, diecisiete: 17, dieciocho: 18, diecinueve: 19, veinte: 20, veintiun: 21, veintiuno: 21, veintiuna: 21,
  veintidos: 22, veintitres: 23, veinticuatro: 24, veinticinco: 25, veintiseis: 26, veintisiete: 27, veintiocho: 28, veintinueve: 29, treinta: 30, cuarenta: 40,
  cincuenta: 50, sesenta: 60, setenta: 70, ochenta: 80, noventa: 90, cien: 100 };
const entero = s => /^[+-]?\d+$/.test(s) ? parseInt(s, 10) : null;
/** "veinticinco", "treinta y cinco" o "25" → número. */
function numero(t) {
  const s = String(t).trim();
  const n = entero(s); if (n != null) return n;
  const p = s.split(" ").filter(w => w.trim() !== "" && w !== "y");
  if (!p.length) return null;
  let total = 0;
  for (const w of p) { if (!(w in UNIDADES)) return null; total += UNIDADES[w]; }
  return total;
}
const NUM_I = "(\\d+|[a-z]+(?: y [a-z]+)?)";
/** "dentro de cinco minutos", "10 segundos", "media hora", "una hora y media"… → segundos */
function duracion(t) {
  if (/\bmedia hora\b/.test(t) && !/hora y media/.test(t)) return 1800;
  if (/\bun cuarto de hora\b/.test(t)) return 900;
  let seg = 0, encontrado = false;
  for (const m of t.matchAll(new RegExp(NUM_I + " (horas?|minutos?|mins?|segundos?|segs?)\\b", "g"))) {
    const n = numero(m[1]); if (n == null) continue;
    encontrado = true;
    seg += m[2].startsWith("h") ? n * 3600 : m[2].startsWith("m") ? n * 60 : n;
  }
  if (/horas? y media/.test(t)) seg += 1800;
  if (/minutos? y medio/.test(t)) seg += 30;
  return (encontrado && seg > 0) ? seg : null;
}
/** "a las 7", "a las 7:30", "a las siete y media de la noche" → [h, m] */
function horaDelDia(t) {
  const m = t.match(/a las? (\d{1,2})(?:[: ](\d{2}))?(?: y (media|cuarto|\d{1,2}))?|a las? ([a-z]+)(?: y (media|cuarto|[a-z]+(?: y [a-z]+)?|\d{1,2}))?/);
  if (!m) return null;
  let h, min = 0;
  if (g(m, 1)) {
    h = parseInt(m[1], 10);
    min = g(m, 2) ? parseInt(m[2], 10) : g(m, 3) === "media" ? 30 : g(m, 3) === "cuarto" ? 15 : g(m, 3) ? parseInt(m[3], 10) : 0;
  } else {
    h = numero(g(m, 4)); if (h == null) return null;
    const r = g(m, 5);
    min = r === "" ? 0 : r === "media" ? 30 : r === "cuarto" ? 15 : (numero(r) ?? 0);
  }
  const resto = t.slice(fin(m));
  const tarde = /de la (tarde|noche)|\bpm\b|p m/.test(resto);
  const manana = /de la manana|\bam\b|a m|de la madrugada/.test(resto);
  if (tarde && h >= 1 && h <= 11) h += 12;
  if (manana && h === 12) h = 0;
  if (h < 0 || h > 23 || min < 0 || min > 59) return null;
  return [h, min];
}
const acotar = (v, a, b) => Math.max(a, Math.min(b, v));
function porcentaje(t) {
  let m = t.match(/(?:al|a|en) (\d{1,3}) ?(?:%|por ?ciento)?/); if (m) return acotar(parseInt(m[1], 10), 0, 100);
  m = t.match(/(?:al|a|en) ([a-z]+(?: y [a-z]+)?) por ?ciento/); if (m) { const n = numero(m[1]); return n == null ? null : acotar(n, 0, 100); }
  if (/\b(al|a|en) (maximo|tope|todo)\b/.test(t)) return 100;
  if (/\b(al|a|en) (minimo)\b/.test(t)) return 5;
  if (/\b(a la |al )?mitad\b/.test(t)) return 50;
  return null;
}
const SUBIR = /\b(sube|subele|subir|aumenta|aumentale|mas alto|mas fuerte|mas|sube el|subeme)\b/;
const BAJAR = /\b(baja|bajale|bajar|disminuye|reduce|mas bajo|mas suave|menos|bajame)\b/;
const APAGAR = /\b(apaga|apagame|desactiva|quita|cierra|apagar)\b/;

function analizar(textoOriginal) {
  const t = normalizar(textoOriginal);
  if (!t) return I.Charla("");
  const d = Diario.analizar(textoOriginal); if (d) return d;
  const ms = mensaje(textoOriginal); if (ms) return ms;
  const ci = cambioDeIdioma(t); if (ci) return ci;
  const ca = camara(t); if (ca) return ca;
  const ia = cambioDeIA(t); if (ia) return ia;
  const mu = musica(textoOriginal); if (mu) return mu;
  const es = analizarEs(textoOriginal, t);
  if (es.tipo !== "Charla") return es;
  return Ingles.analizar(t) || es;
}
const suave = t => sinMarcas(t);
function via(p) {
  const v = (p == null ? "" : String(p)).trim();
  if (!v) return null;
  if (["whatsapp", "wasap", "guasap", "wsp"].includes(v)) return "whatsapp";
  if (v === "telegram") return "telegram";
  return "sms";
}
const SEP = "[\\s,]+";
const APPS = "whatsapp|wasap|guasap|wsp|telegram|sms|mensaje|texto|text";
const MSJ_ES = new RegExp("^\\s*(?:(?:oye|por favor)" + SEP + ")?(?:mand[ae](?:le)?|envi[ae](?:le)?|escrib[ei](?:le)?|dile|dejale|deja)" +
  "(?:" + SEP + "(?:un|una))?(?:" + SEP + "(mensaje|mensajito|whatsapp|wasap|guasap|wsp|texto|sms|telegram|recado))?" +
  "(?:" + SEP + "por" + SEP + "(" + APPS + "))?" + SEP + "(?:a|al)" + SEP + "(.+?)(?:" + SEP + "por" + SEP + "(" + APPS + "))?" +
  "(?:(?:" + SEP + "|\\s*:\\s*)(?:diciendo(?:le)?(?:" + SEP + "que)?|que|dice(?:" + SEP + "que)?|con el texto)" + SEP + "(.+?))?\\s*$", "d");
const MSJ_EN = new RegExp("^\\s*(?:please" + SEP + ")?(?:send|text|message|write)(?:" + SEP + "(?:a|an))?(?:" + SEP + "(?:message|text|whatsapp|sms))?(?:" + SEP + "to)?" +
  SEP + "(.+?)(?:" + SEP + "(?:on|via|by|through)" + SEP + "(whatsapp|telegram|sms|text))?(?:" + SEP + "(?:saying|that|says)" + SEP + "(.+?))?\\s*$", "d");
const quitarFinal = (s, suf) => s.endsWith(suf) ? s.slice(0, -suf.length) : s;
const quitarInicio = (s, pre) => s.startsWith(pre) ? s.slice(pre.length) : s;
function mensaje(original) {
  const s = suave(original), usar = s.length === original.length;
  let m = s.match(MSJ_ES);
  if (m) {
    const quien = g(m, 3).trim();
    if (!quien || quien.split(" ").length > 5) return null;
    const cuerpo = m[5] !== undefined ? (usar ? original.slice(m.indices[5][0], m.indices[5][1]) : m[5]).trim() : "";
    const tipo = (m[1] !== undefined && !["mensaje", "mensajito", "texto", "recado"].includes(m[1])) ? m[1] : null;
    return I.Mensaje(quien, cuerpo, via(m[2] ?? m[4] ?? tipo));
  }
  m = s.match(MSJ_EN);
  if (m) {
    let quien = quitarInicio(quitarFinal(quitarFinal(g(m, 1).trim(), " a message"), " a text"), "my ").trim();
    if (!quien || quien.split(" ").length > 4 || ["me", "it", "this"].includes(quien)) return null;
    const cuerpo = m[3] !== undefined ? (usar ? original.slice(m.indices[3][0], m.indices[3][1]) : m[3]).trim() : "";
    return I.Mensaje(quien, cuerpo, via(m[2]));
  }
  return null;
}
const APPS_MUSICA = "spotify|apple music|youtube music|yt music";
const appMusica = p => p == null ? null : p.startsWith("spotify") ? "spotify" : p.startsWith("apple") ? "applemusic" : "youtubemusic";
const tipoMusica = p => p == null ? null : (p.startsWith("playlist") || p.startsWith("lista")) ? "playlist" : (p.startsWith("cancion") || p.startsWith("tema") || p === "song") ? "cancion"
  : (p.startsWith("album") || p.startsWith("disco")) ? "album" : "artista";
const MUS_ES = new RegExp("^\\s*(?:(?:abre|abrir|entra a|entra en) (" + APPS_MUSICA + ")[\\s,]+(?:y |e )?)?(pon(?:me)?|reproduce|reproducir|reproduceme|toca|tocame|escuchar|quiero escuchar)" +
  "(?:[\\s,]+(?:la|el|un|una|mi|mis|algo de))?(?:[\\s,]+(playlist|lista de reproduccion|lista|cancion|tema|album|disco|artista|musica de|canciones de))?" +
  "[\\s,]+(.+?)(?:[\\s,]+(?:en|de|desde|por|con) (" + APPS_MUSICA + "))?[\\s.!]*$", "d");
const MUS_EN = new RegExp("^\\s*(?:open (" + APPS_MUSICA + ") and )?(play|put on|listen to)(?: (?:the|my|a|some))?(?: (playlist|song|album|artist|music by|songs by))?" +
  " (.+?)(?: (?:on|in|from) (" + APPS_MUSICA + "))?[\\s.!]*$", "d");
function musica(original) {
  const s = suave(original), usar = s.length === original.length;
  for (const rx of [MUS_ES, MUS_EN]) {
    const m = s.match(rx); if (!m) continue;
    const appG = m[1] ?? m[5] ?? null, tipoG = m[3] ?? null, v = g(m, 2);
    if (m[4] === undefined) continue;
    const consulta = recortar((usar ? original.slice(m.indices[4][0], m.indices[4][1]) : m[4]).trim(), "\"«»");
    const cn = normalizar(consulta);
    const verboMusical = ["reproduce", "reproducir", "reproduceme", "toca", "tocame", "escuchar", "quiero escuchar", "play", "listen to", "put on"].includes(v);
    if (appG == null && tipoG == null && !verboMusical) continue;
    if (!cn || ["musica", "la musica", "music", "some music", "algo", "pausa"].includes(cn)) continue;
    if (/\b(alarma|temporizador|timer|volumen|brillo|linterna|en youtube|on youtube|recordatorio|alarm|reminder)\b/.test(cn)) continue;
    return I.Reproducir(consulta, tipoMusica(tipoG), appMusica(appG));
  }
  return null;
}
const dondeMusica = a => a.startsWith("spotify") ? Donde.SPOTIFY : a.startsWith("apple") ? Donde.APPLEMUSIC : Donde.YTMUSIC;
const IDIOMAS = { ingles: "en-US", english: "en-US", espanol: "es-US", spanish: "es-US", castellano: "es-US", portugues: "pt-BR", portuguese: "pt-BR",
  frances: "fr-FR", french: "fr-FR", italiano: "it-IT", italian: "it-IT", aleman: "de-DE", german: "de-DE" };
function cambioDeIdioma(t) {
  const lista = Object.keys(IDIOMAS).join("|");
  const m = t.match(new RegExp("^(?:(?:cambia(?:te)?|cambiar|pon(?:te)?|habla(?:me)?|responde(?:me)?|contestame|switch|change|speak|talk|answer|respond)" +
      "(?: (?:a|al|el|en|de|in|to|me|to me|the|language|language to|idioma|el idioma|al idioma))*) (" + lista + ")(?: (?:por favor|please))?$"))
    || t.match(new RegExp("^(?:en|in) (" + lista + ")(?: (?:por favor|please))?$"));
  return m ? I.CambiarIdioma(IDIOMAS[m[1]]) : null;
}
function camara(t) {
  if (/\b(graba(me)?|grabar|record|film)\b.*\b(video|clip)\b/.test(t)) return I.Camara(true);
  if (/\b(toma(me)?|tomar|saca(me)?|sacar|haz(me)?|take|snap)\b.*\b(foto|fotos|fotografia|selfie|selfi|picture|photo|pic)\b/.test(t) ||
      /\b(abre|abreme|abrir|open|inicia|launch|start)\b.*\b(camara|camera)\b/.test(t) || /^(?:(la )?(camara|camera))$/.test(t)) return I.Camara(false);
  return null;
}
function cambioDeIA(t) {
  const m = t.match(/^(?:cambia(?:te)?|cambiar|pasa(?:me)?|activa|quiero hablar con|habla como|pon|ponme|switch|change|talk to|activate|use) (?:a |al |con |la |el |to |modo |mode )*(.+?)(?: mode| modo)?$/);
  if (!m) return null;
  const resto = m[1].replace(/\b(\w) (?=\w\b)/g, "$1");     // "e d i t h" → "edith"
  if (resto.split(" ").length > 3) return null;
  const p = Personalidades.porNombreHablado(resto);
  return p ? I.CambiarIA(p.id) : null;
}
function analizarEs(textoOriginal, t) {
  if (/\b(linterna|flash|lampara|luz del (telefono|cel))\b/.test(t)) return I.Linterna(!APAGAR.test(t));
  if (/\b(volumen|sonido)\b/.test(t) || /^(silencio|silencia|mutea)\b/.test(t)) {
    if (/\b(silencia|silencio|mutea|quita el sonido|sin sonido)\b/.test(t)) return I.Volumen({ silencio: true });
    const p = porcentaje(t); if (p != null) return I.Volumen({ porcentaje: p });
    return I.Volumen({ subir: !BAJAR.test(t) });
  }
  if (/\bbrillo\b/.test(t)) {
    if (/\bautomatico\b/.test(t)) return I.Brillo({ automatico: true });
    const p = porcentaje(t); if (p != null) return I.Brillo({ porcentaje: p });
    return I.Brillo({ subir: !BAJAR.test(t) });
  }
  if (/\b(pausa|pausala|pausa la musica|para la musica|deten la musica)\b/.test(t) && !/\bescucha/.test(t)) return I.Musica(Control.PAUSA);
  if (/\b(siguiente cancion|pasa la cancion|salta(la)? (la )?cancion|proxima cancion|siguiente tema)\b/.test(t)) return I.Musica(Control.SIGUIENTE);
  if (/\b(cancion anterior|tema anterior|regresa la cancion)\b/.test(t)) return I.Musica(Control.ANTERIOR);
  if (/^(sigue la musica|reanuda(la)?|reanuda la musica|continua la musica|play|dale play|pon (la |algo de |un poco de )?musica|ponme (algo de )?musica|quiero (escuchar )?musica)$/.test(t)) return I.Musica(Control.SEGUIR);
  if (/\b(alarma|despiertame|levantame)\b/.test(t)) {
    const hm = horaDelDia(t); if (hm) return I.Alarma(hm[0], hm[1], mensajeDe(t));
    const d = duracion(t); if (d != null) return I.Temporizador(d, mensajeDe(t));
  }
  if (/\b(temporizador|timer|cronometro|avisame|recuerdame|cuenta)\b/.test(t) || /^(en|dentro de) /.test(t)) {
    const d = duracion(t); if (d != null) return I.Temporizador(d, mensajeDe(t));
    if (/\b(recuerdame|avisame)\b/.test(t)) { const hm = horaDelDia(t); if (hm) return I.Alarma(hm[0], hm[1], mensajeDe(t)); }
  }
  if (/\b(que hora es|que horas son|dime la hora|la hora)\b/.test(t) || /^(?:(que )?(hora es|horas son|hora))$/.test(t)) return I.Hora();
  if (/\b(que dia es|que fecha es|a cuantos estamos|a que fecha estamos|que fecha tenemos|en que fecha estamos|la fecha|que dia es hoy)\b/.test(t)) return I.Fecha();
  if (/\b(bateria|pila|carga tengo|cuanta carga)\b/.test(t)) return I.Bateria();
  if (/\b(notificaciones|mensajes nuevos|que me llego|leeme (mis )?mensajes|tengo mensajes)\b/.test(t)) return I.Notificaciones();
  let m = t.match(/^(llama|llamame|marca|marcale|llamar) (a |al )?(.+)$/); if (m) return I.Llamar(m[3].trim());
  m = t.match(/(?:busca|buscame|pon|ponme|reproduce|quiero ver) (.+?) en youtube$/); if (m) return I.Buscar(m[1], Donde.YOUTUBE);
  m = t.match(/^(?:busca|buscame|pon|ponme|ve a|abre) (?:en )?youtube (?:y busca |busca )?(.+)$/); if (m) return I.Buscar(m[1], Donde.YOUTUBE);
  m = t.match(/(?:pon|ponme|reproduce|quiero escuchar) (.+?) en spotify$/); if (m) return I.Buscar(m[1], Donde.SPOTIFY);
  m = t.match(/(?:como llego a|como llego al|llevame a|llevame al|navega a|navega al|direccion de|ruta a|ruta al|cuanto (?:me )?(?:tardo|hago|tardo en llegar|hago en llegar) (?:a|al)) (.+)$/); if (m) return I.Buscar(m[1], Donde.MAPS);
  m = t.match(/^(?:busca|buscame|encuentra) (.+?) en (spotify|apple music|youtube music|yt music)$/); if (m) return I.Buscar(m[1], dondeMusica(m[2]));
  m = t.match(/^(?:busca|buscame) en (spotify|apple music|youtube music|yt music) (.+)$/); if (m) return I.Buscar(m[2], dondeMusica(m[1]));
  m = t.match(/^(?:busca|buscame|googlea|busca en google) (.+?)(?: en google)?$/); if (m) return I.Buscar(m[1], Donde.GOOGLE);
  m = t.match(/^(?:abre|abreme|abrir|inicia|lanza|entra a|entra en|ve a) (?:la app (?:de )?|la aplicacion (?:de )?|el |la )?(.+)$/); if (m) return I.AbrirApp(m[1].trim());
  if (/\b(que puedes hacer|que sabes hacer|ayuda|como funcionas|comandos)\b/.test(t)) return I.Ayuda();
  if (/^(callate|silencio|deja de escuchar|no escuches|modo silencio)$/.test(t)) return I.Silenciar();
  if (/\b(olvida (la|esta) conversacion|empecemos de nuevo|borra la conversacion)\b/.test(t)) return I.Olvidar();
  return I.Charla(textoOriginal.trim());
}
function mensajeDe(t) {
  const mm = t.match(/\b(?:para|que) (.+)$/);
  if (!mm) return "";
  const m = mm[1].replace(/^(me )?(acuerde|recuerdes|avises)( de)? /, "").trim();
  return (/^(las?|el|la|manana|hoy|dentro|en) ?(\d|[a-z]+ (y|de la|en punto)|[a-z]+$|manana|tarde|noche|de)/.test(m) &&
    (horaDelDia("a " + m) != null || horaDelDia(m) != null || /^(manana|hoy|dentro|en \d)/.test(m))) ? "" : m;
}

// ═══════════════ Ingles.kt ═══════════════
const Ingles = (() => {
  const N = { a: 1, an: 1, one: 1, two: 2, three: 3, four: 4, five: 5, six: 6, seven: 7, eight: 8, nine: 9, ten: 10, eleven: 11, twelve: 12, thirteen: 13, fourteen: 14,
    fifteen: 15, sixteen: 16, seventeen: 17, eighteen: 18, nineteen: 19, twenty: 20, thirty: 30, forty: 40, fifty: 50, sixty: 60, ninety: 90, hundred: 100 };
  function numero(s) {
    const n = entero(String(s).trim()); if (n != null) return n;
    const p = String(s).trim().split(/[ -]/).filter(w => w.trim() !== "" && w !== "and");
    if (!p.length) return null;
    let t = 0; for (const w of p) { if (!(w in N)) return null; t += N[w]; } return t;
  }
  const NUM = "(\\d+|[a-z]+(?:[ -][a-z]+)?)";
  function duracion(t) {
    if (/\bhalf an hour\b/.test(t)) return 1800;
    if (/\b(a )?quarter of an hour\b/.test(t)) return 900;
    let seg = 0, ok = false;
    for (const m of t.matchAll(new RegExp(NUM + " (hours?|hrs?|minutes?|mins?|seconds?|secs?)\\b", "g"))) {
      const n = numero(m[1]) ?? numero(m[1].split(" ").pop()); if (n == null) continue;
      ok = true; seg += m[2].startsWith("h") ? n * 3600 : m[2].startsWith("m") ? n * 60 : n;
    }
    if (/hours? and a half/.test(t)) seg += 1800;
    return (ok && seg > 0) ? seg : null;
  }
  function hora(t) {
    const m = t.match(/(?:at|for) (\d{1,2})(?:[: ](\d{2}))? ?(am|pm|a m|p m|in the morning|in the evening|at night|tonight)?|(?:at|for) ([a-z]+)(?: (?!am\b|pm\b|a m\b|p m\b)([a-z]+(?:[ -][a-z]+)?))? ?(am|pm|a m|p m)?/);
    if (!m) return null;
    let h, min = 0, suf;
    if (g(m, 1)) { h = parseInt(m[1], 10); if (g(m, 2)) min = parseInt(m[2], 10); suf = g(m, 3); }
    else {
      h = numero(g(m, 4)); if (h == null) return null;
      if (g(m, 5)) min = numero(m[5]) ?? numero(m[5].split(" ")[0]) ?? 0;
      suf = g(m, 6);
    }
    if ((suf.startsWith("p") || suf.includes("evening") || suf.includes("night")) && h >= 1 && h <= 11) h += 12;
    if ((suf.startsWith("a") || suf.includes("morning")) && h === 12) h = 0;
    if (h < 0 || h > 23 || min < 0 || min > 59) return null;
    return [h, min];
  }
  function pct(t) {
    let m = t.match(/to (\d{1,3}) ?(?:%|percent)?/); if (m) return acotar(parseInt(m[1], 10), 0, 100);
    m = t.match(/to ([a-z]+(?:[ -][a-z]+)?) percent/); if (m) { const n = numero(m[1]); return n == null ? null : acotar(n, 0, 100); }
    if (/\b(max|maximum|full)\b/.test(t)) return 100;
    if (/\b(min|minimum)\b/.test(t)) return 5;
    if (/\bhalf\b/.test(t)) return 50;
    return null;
  }
  const ABAJO = /\b(down|quieter|lower|decrease|reduce|less|dimmer|dim)\b/;
  function analizar(t) {
    const apagar = /\b(off|disable|deactivate)\b/.test(t);
    if (/\b(flashlight|torch|flash)\b/.test(t)) return I.Linterna(!apagar);
    if (/\b(volume|sound)\b/.test(t) || /^(mute|unmute|turn it (up|down)|louder|quieter)\b/.test(t)) {
      if (/^mute\b|\bmute (the )?(sound|volume|phone)\b/.test(t)) return I.Volumen({ silencio: true });
      const p = pct(t); if (p != null) return I.Volumen({ porcentaje: p });
      return I.Volumen({ subir: !ABAJO.test(t) });
    }
    if (/\bbrightness\b|\bscreen (brighter|dimmer)\b/.test(t)) {
      if (/\b(auto|automatic|adaptive)\b/.test(t)) return I.Brillo({ automatico: true });
      const p = pct(t); if (p != null) return I.Brillo({ porcentaje: p });
      return I.Brillo({ subir: !ABAJO.test(t) });
    }
    if (/^(pause|stop the music|stop music|pause the music|pause music)\b/.test(t)) return I.Musica(Control.PAUSA);
    if (/\b(next (song|track)|skip (this )?(song|track))\b/.test(t)) return I.Musica(Control.SIGUIENTE);
    if (/\b(previous (song|track)|go back a song|last song)\b/.test(t)) return I.Musica(Control.ANTERIOR);
    if (/^(resume|play music|resume the music|keep playing)\b/.test(t)) return I.Musica(Control.SEGUIR);
    if (/\b(alarm|wake me( up)?)\b/.test(t)) {
      const hm = hora(t); if (hm) return I.Alarma(hm[0], hm[1]);
      const d = duracion(t); if (d != null) return I.Temporizador(d);
    }
    if (/\b(timer|countdown|remind me|let me know)\b/.test(t) || /^in \S+ (minutes?|seconds?|hours?)/.test(t)) {
      const mm = t.replace(/remind me in [^t]+/, "remind me ").match(/\bto (.+)$/);
      const msg = (mm && !/^\d/.test(mm[1])) ? mm[1] : "";
      const d = duracion(t); if (d != null) return I.Temporizador(d, msg);
      if (/remind me/.test(t)) { const hm = hora(t); if (hm) return I.Alarma(hm[0], hm[1], msg); }
    }
    if (/\b(what time is it|whats the time|what is the time|tell me the time|the time)\b/.test(t)) return I.Hora();
    if (/\b(whats the date|what is the date|what day is (it|today)|todays date|the date)\b/.test(t)) return I.Fecha();
    if (/\b(battery|charge left|how much charge)\b/.test(t)) return I.Bateria();
    if (/\b(notifications|new messages|read my messages|any messages)\b/.test(t)) return I.Notificaciones();
    let m = t.match(/^(?:call|dial|phone) (.+)$/); if (m) return I.Llamar(quitarInicio(m[1], "my ").trim());
    m = t.match(/(?:play|search|find|look up|put on) (.+?) on youtube$/); if (m) return I.Buscar(m[1], Donde.YOUTUBE);
    m = t.match(/^(?:search|find|look up) (.+?) (?:on|in) (spotify|apple music|youtube music)$/);
    if (m) return I.Buscar(m[1], m[2].startsWith("spotify") ? Donde.SPOTIFY : m[2].startsWith("apple") ? Donde.APPLEMUSIC : Donde.YTMUSIC);
    m = t.match(/(?:play|put on) (.+?) on spotify$/); if (m) return I.Buscar(m[1], Donde.SPOTIFY);
    m = t.match(/(?:navigate to|directions to|take me to|how do i get to|how long to get to) (.+)$/); if (m) return I.Buscar(m[1], Donde.MAPS);
    m = t.match(/^(?:search for|search|google|look up) (.+?)(?: on google)?$/); if (m) return I.Buscar(m[1], Donde.GOOGLE);
    m = t.match(/^(?:open|launch|start|go to) (?:the )?(?:app )?(.+?)(?: app)?$/); if (m) return I.AbrirApp(m[1].trim());
    if (/\b(what can you do|help me|how do you work|commands)\b/.test(t) || t === "help") return I.Ayuda();
    if (/^(stop listening|be quiet|shut up|quiet|silent mode)$/.test(t)) return I.Silenciar();
    if (/\b(forget (this|our|the) conversation|start over|reset the conversation)\b/.test(t)) return I.Olvidar();
    return null;
  }
  return { numero, duracion, hora, analizar };
})();

// ═══════════════ Diario.kt ═══════════════
const Diario = (() => {
  function n(t) {
    return sinMarcas(t).replace(/['’]/g, "").replace(/[¿?¡!.;:"«»“”]/g, " ").replace(/,/g, " , ").replace(/\s+/g, " ").trim();
  }
  const sinComas = t => t.split(" , ").join(" ").replace(/,/g, " ").replace(/\s+/g, " ").trim();
  function restaurar(pedazo, original) {
    const p = pedazo.trim(); if (!p) return p;
    const ow = original.split(/\s+/).map(w => recortar(w.trim(), "¿?¡!.,;:\"«»“”'")).filter(w => w.trim() !== "");
    const nw = ow.map(normalizar);
    const cw = p.split(" ").filter(w => w.trim() !== "" && w !== ",");
    if (!cw.length) return p;
    for (let i = 0; i <= nw.length - cw.length; i++) {
      let ok = true; for (let k = 0; k < cw.length; k++) if (nw[i + k] !== cw[k]) { ok = false; break; }
      if (ok) return ow.slice(i, i + cw.length).join(" ");
    }
    return p;
  }
  const SEMANA = { lunes: 1, martes: 2, miercoles: 3, jueves: 4, viernes: 5, sabado: 6, domingo: 7, monday: 1, tuesday: 2, wednesday: 3, thursday: 4, friday: 5, saturday: 6, sunday: 7 };
  const RX_DIA = /\b(pasado manana|day after tomorrow)\b|(?<!de la |por la |en la |la )\b(manana|tomorrow)\b|\b(hoy|today|esta noche|esta tarde|tonight|this evening)\b|\b(?:(?:el|este|el proximo|este proximo|on|next|this) )?(lunes|martes|miercoles|jueves|viernes|sabado|domingo|monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b/;
  const MESES = ["enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"];
  const MESES_EN = ["january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december"];
  const RX_DIA_MES = /\b(?:el|para el|on the|the) (\d{1,2})(?:ro|st|nd|rd|th)?(?: de ([a-z]+)| of ([a-z]+))?\b(?! (?:minutos?|horas?|segundos?|por ciento|de la (?:manana|tarde|noche)|dolares|minutes?|hours?))|\b(?:el |on )?(\d{1,2}) de (enero|febrero|marzo|abril|mayo|junio|julio|agosto|septiembre|octubre|noviembre|diciembre)\b/;

  /** [Dia, [desde, hasta]] */
  function dia(t) {
    let m = t.match(RX_DIA_MES);
    if (m) {
      const num = entero(g(m, 1) || g(m, 4));
      const mesTxt = g(m, 2) || g(m, 3) || g(m, 5);
      let mes = MESES.indexOf(mesTxt); if (mes < 0) mes = MESES_EN.indexOf(mesTxt); mes = mes >= 0 ? mes + 1 : null;
      if (num != null && num >= 1 && num <= 31 && (!mesTxt || mes != null) && !RX_DIA.test(t)) return [new Dia({ diaMes: num, mes }), [m.index, fin(m)]];
    }
    m = t.match(RX_DIA); if (!m) return null;
    const d = m[1] !== undefined ? new Dia(2) : m[2] !== undefined ? new Dia(1) : m[3] !== undefined ? new Dia(0) : new Dia({ semana: SEMANA[m[4]] });
    return [d, [m.index, fin(m)]];
  }
  const RX_HORA = /\b(?:a|para) las? (\d{1,2})(?:[: ](\d{2}))?(?: (?:y (media|cuarto)|(?:y )?(\d{1,2})(?! (?:minutos|horas))))?|\b(?:a|para) las? ([a-z]+)(?: y (media|cuarto|[a-z]+(?: y [a-z]+)?|\d{1,2}))?|\b(?:at|by) (\d{1,2})(?:[: ](\d{2}))?|\b(?:at|by) ([a-z]+)(?: ([a-z]+))?(?= (?:am|pm|a m|p m|o ?clock))|\b(al mediodia|at noon|a medianoche|at midnight)\b/;
  const RX_PARTE = /^ ?(?:(?:de|en|por) la (manana|tarde|noche|madrugada)|(am|pm|a m|p m)|in the (morning|afternoon|evening)|at night|o ?clock)\b/;
  const estado = { parteDicha: true };
  /** [[h, m], tarde, [desde, hasta]] */
  function hora(t) {
    estado.parteDicha = false;
    const m = t.match(RX_HORA); if (!m) return null;
    let h, min = 0;
    if (g(m, 1)) { h = parseInt(m[1], 10); min = g(m, 2) ? parseInt(m[2], 10) : g(m, 3) === "media" ? 30 : g(m, 3) === "cuarto" ? 15 : g(m, 4) ? parseInt(m[4], 10) : 0; }
    else if (g(m, 5)) { h = numero(m[5]) ?? Ingles.numero(m[5]); if (h == null) return null;
      const r = g(m, 6); min = r === "" ? 0 : r === "media" ? 30 : r === "cuarto" ? 15 : (numero(r) ?? 0); }
    else if (g(m, 7)) { h = parseInt(m[7], 10); if (g(m, 8)) min = parseInt(m[8], 10); }
    else if (g(m, 9)) { h = Ingles.numero(m[9]); if (h == null) return null; if (g(m, 10)) min = Ingles.numero(m[10]) ?? 0; }
    else { h = (g(m, 11).includes("noche") || g(m, 11).includes("midnight")) ? 0 : 12; estado.parteDicha = true; }
    let final = fin(m) - 1, tarde = false;
    const p = t.slice(final + 1).match(RX_PARTE);
    if (p) {
      const parte = g(p, 1) + g(p, 2) + g(p, 3) + p[0];
      if (/tarde|noche|pm|p m|afternoon|evening|night/.test(parte) && h >= 1 && h <= 11) { h += 12; tarde = true; }
      if (/manana|madrugada|am|a m|morning/.test(parte) && h === 12) h = 0;
      final += p[0].length;
      estado.parteDicha = true;
    }
    if (h >= 12) { tarde = true; estado.parteDicha = true; }
    if (h < 0 || h > 23 || min < 0 || min > 59) return null;
    return [[h, min], tarde, [m.index, final + 1]];
  }
  const NUM = "(?:\\d+|[a-z]+(?: y [a-z]+)?)";
  const RX_EN = new RegExp("\\b(?:en|dentro de|in|within) (?:(?:una|1|" + NUM + ") horas? y media|media hora|half an hour|un cuarto de hora|(?:" + NUM + ") (?:horas?|hours?|minutos?|minutes?|mins?|segundos?|seconds?|segs?)(?: y (?:" + NUM + ") (?:minutos?|segundos?))?|an hour and a half|an hour)\\b");
  const limpiar = s => s.replace(/\s+/g, " ").trim().replace(/^(que|de que|de|para|to|that|about|sobre|el|la)\s+/, "").replace(/\s+(por favor|please|porfa)$/, "").trim();
  /** [Cuando|null, resto] */
  function cuandoYResto(t) {
    let resto = t;
    const m = resto.match(RX_EN);
    if (m) {
      const v = m[0].replace(/^(en|dentro de|in|within) /, "");
      const ym = v.match(/^(.+?) horas? y media$/);
      const nn = ym ? (numero(ym[1]) ?? entero(ym[1])) : null;
      const ymedia = nn != null ? nn * 3600 + 1800 : null;
      const seg = ymedia ?? (v === "an hour and a half" ? 5400 : null) ?? duracion(v) ?? Ingles.duracion(m[0]) ?? (m[0].endsWith("an hour") ? 3600 : null);
      if (seg != null) return [new Cuando({ segundos: seg }), limpiar(quitarRango(resto, m.index, fin(m)))];
    }
    let d = null, h = null, tarde = false;
    const hh = hora(resto);
    if (hh) { h = hh[0]; tarde = hh[1]; resto = quitarRango(resto, hh[2][0], hh[2][1]); }
    const dd = dia(resto);
    if (dd) { d = dd[0]; resto = quitarRango(resto, dd[1][0], dd[1][1]);
      if (/esta (tarde|noche)|tonight|this evening/.test(t) && h == null) { h = [19, 0]; tarde = true; } }
    if (d == null && h == null) return [null, t];
    return [new Cuando({ dia: d, hora: h ? h[0] : null, minuto: h ? h[1] : 0, tarde, parteDicha: h == null || estado.parteDicha }), limpiar(resto)];
  }
  function nombreLista(raw) {
    const r = String(raw ?? "").trim().replace(/^(de |del |de la |de los |de las |the |my |la |mi )+/, "").trim();
    if (!r || /^(super|supermercado|mercado|mandado|compras?|despensa|shopping|grocery|groceries|la compra)$/.test(r)) return "compras";
    if (/^(pendientes|tareas|cosas por hacer|to ?do|todo|tasks)$/.test(r)) return "pendientes";
    return r;
  }
  const LISTA = "(?:(?:la|mi|my|the) )?(?:lista(?: (?:de|del|de la|de los|de las) ([a-z ]+?))?|([a-z ]+?) list|list)";
  const RX_L_AGREGAR = new RegExp("^(?:agrega(?:le|me)?|agregar|anade|anademe|anadir|pon(?:me)?|apunta(?:me)?|mete|incluye|suma|add|put)\\s+(.+?)\\s+(?:a|en|al|to|on|in)\\s+" + LISTA + "$");
  const RX_L_QUITAR = new RegExp("^(?:quita(?:le)?|borra|elimina|saca|tacha|remove|delete|take|cross)(?: off)?\\s+(.+?)\\s+(?:de|del|from|off)\\s+" + LISTA + "$");
  const RX_L_VER = new RegExp("^(?:(?:que|q) (?:hay|tengo|falta|llevo) (?:en|de) " + LISTA + "|(?:leeme|lee|dime|muestrame|ensename|repasa|read|show|tell me|whats on|what is on|whats in) " + LISTA + "|" + LISTA + ")$");
  const RX_L_BORRAR = new RegExp("^(?:borra|vacia|limpia|elimina|clear|empty|delete)(?: toda)? " + LISTA + "(?: completa| entera| toda)?$");
  const cosas = s => s.split(/ , | y | e | and |,/).map(x => x.trim().replace(/^(un|una|unos|unas|el|la|los|las|a|an|some|the|de|del)\s+/, "")).filter(x => x.trim() !== "");
  function normNum(t) {
    return sinMarcas(t).replace(/[¿?¡!;:"«»]/g, " ").replace(/(?<!\d)[.,]|[.,](?!\d)/g, " ").replace(/\s+/g, " ").trim();
  }
  function monto(s) {
    const m = quitarInicio(String(s).trim(), "$").trim();
    if (/^\d{1,3}(,\d{3})+(\.\d+)?$/.test(m)) return parseFloat(m.replace(/,/g, ""));
    const x = m.replace(/,/g, "."); if (/^[+-]?(\d+\.?\d*|\.\d+)$/.test(x)) return parseFloat(x);
    const n = numero(m) ?? Ingles.numero(m);
    return n == null ? null : n;
  }
  const MONTO = "\\$? ?(\\d+(?:[.,]\\d{1,3})*|[a-z]+(?: y [a-z]+)?)";
  const RX_GASTO = new RegExp("^(?:(?:hoy |ayer )?(?:gaste|me gaste|pague|he gastado|compre)|i (?:spent|paid))\\s+" + MONTO + "(?: (?:dolares|dolar|pesos|bucks|dollars|usd|euros|soles|bolivares|lucas|varos))?\\s+(?:en|de|para|por|on|for)\\s+(.+)$");
  const RX_GASTO2 = new RegExp("^(?:anota|apunta|registra|agrega|log|add)(?: un)? (?:gasto|expense)(?: de| of)? " + MONTO + "(?: (?:dolares|dolar|pesos|bucks|dollars|usd))?(?:\\s+(?:en|de|para|por|on|for)\\s+(.+))?$");
  const IDIOMAS_TRAD = { ingles: "en", english: "en", espanol: "es", spanish: "es", castellano: "es", frances: "fr", french: "fr", portugues: "pt", portuguese: "pt",
    italiano: "it", italian: "it", aleman: "de", german: "de", japones: "ja", japanese: "ja", chino: "zh", chinese: "zh", coreano: "ko", korean: "ko", ruso: "ru", russian: "ru", arabe: "ar", arabic: "ar" };
  const NOMBRES_IDIOMA = Object.keys(IDIOMAS_TRAD).join("|");

  function analizar(original) {
    const c = n(original), t = sinComas(c);
    if (!t) return null;
    const r = s => restaurar(s, original);
    if (/^(contesta(la|le)?|contestar|responde la llamada|atiende(la)?|answer( the call| it)?|pick up|pick it up)$/.test(t)) return I.Contestar();
    if (/^(cuelga(la)?|colgar|rechaza(la)?( la llamada)?|ignora la llamada|corta la llamada|hang up|decline( the call)?|reject( the call)?|end the call)$/.test(t)) return I.Colgar();
    let m = t.match(/^(?:llamame|puedes llamarme|quiero que me llames|dime|mi nombre es|me llamo|call me|my name is)\s+([a-z]+(?: [a-z]+)?)$/);
    if (m) {
      const nom = m[1], primera = nom.split(" ")[0];
      const noNombre = new Set(["a", "al", "la", "el", "un", "una", "que", "como", "cuando", "algo", "the", "hora", "otra", "mas", "un chiste", "chiste", "lo", "tu", "si", "no", "mi"]);
      if (!t.startsWith("dime") && !noNombre.has(primera) && nom.split(" ").length <= 2) return I.CambiarNombre(mayuscula(r(nom)));
    }
    m = t.match(/^(?:oye |por favor )?(?:recuerdame|recordarme|recordame|acuerdame|hazme acordar|avisame|avisarme|remind me|ponme un recordatorio|pon un recordatorio|crea un recordatorio|set a reminder|add a reminder)\b(.*)$/);
    if (m) {
      const [cuando, resto] = cuandoYResto(m[1].trim());
      if (cuando != null) return I.Recordatorio(r(resto.replace(/^(para|de|que|to|about)\s+/, "")), cuando);
      const que = m[1].trim().replace(/^(que|de que|de|para|to|that|about)\s+/, "");
      if (que.trim()) return I.PedirCuando(r(que));
    }
    if (/^(?:que|cuales) recordatorios tengo|^(?:mis|my) recordatorios|^(?:leeme|dime|lee) (?:mis )?recordatorios|^(?:what are )?my reminders|^what reminders do i have|^recordatorios$/.test(t)) return I.VerRecordatorios();
    m = t.match(/^(?:borra|cancela|quita|elimina|delete|cancel|remove)(?: todos los| todos mis| el| los| mis| the| all| all my| my)? (?:recordatorios?|reminders?)(?: (?:de|del|para|sobre|about|to|for) (.+))?$/);
    if (m) return I.CancelarRecordatorio(r(g(m, 1)));
    if (/\b(temporizador(es)?|timers?|cuenta regresiva|countdown)\b/.test(t)) {
      m = t.match(/^(?:cancela|quita|para|deten|borra|elimina|apaga|cancel|stop|delete|remove)(?: el| los| todos los| the| all| my)? (?:temporizador(?:es)?|timers?)(?: (?:del|de la|de|para el|para la|para|for the|for))?(.*)$/);
      if (m) return I.CancelarTemporizador(r(m[1].trim().replace(/^(el|la|los|las|the) /, "")));
      if (/^(?:cuanto|cuanto tiempo|how much time|how long)/.test(t)) return I.CuantoFalta(nombreTemporizador(t, r));
      const seg = duracion(t) ?? Ingles.duracion(t);
      if (seg != null) return I.Temporizador(seg, nombreTemporizador(t, r));
      if (/^(?:que|cuales|mis|my|what) /.test(t)) return I.CuantoFalta("");
    }
    m = t.match(/^(?:cuanto|cuanto tiempo) (?:le )?(?:falta|queda)(?: (?:al|a la|del|de la|para el|para la|para que (?:este|esten) (?:el|la|los|las))? ?(.*))?$/);
    if (m) {
      const nom = g(m, 1).trim().replace(/^(el|la|los|las) /, "").replace(/\b(temporizador(es)?|timers?)\b( (del|de la|de))?/g, "").trim();
      return I.CuantoFalta(r(nom));
    }
    m = t.match(/^how (?:much time|long) (?:is )?left(?: (?:on|for) (?:the )?(.+?))?(?: timer)?$/); if (m) return I.CuantoFalta(r(g(m, 1)));
    m = c.match(RX_L_BORRAR); if (m) return I.ListaBorrar(nombreLista(g(m, 1) || g(m, 2)));
    m = c.match(RX_L_AGREGAR); if (m) { const l = cosas(m[1]).map(r); if (l.length) return I.ListaAgregar(nombreLista(g(m, 2) || g(m, 3)), l); }
    m = c.match(RX_L_QUITAR); if (m) { const l = cosas(m[1]).map(r); if (l.length) return I.ListaQuitar(nombreLista(g(m, 2) || g(m, 3)), l); }
    m = t.match(RX_L_VER); if (m) { let x = null; for (let i = 1; i < m.length; i++) if (g(m, i).trim()) { x = m[i]; break; } return I.ListaVer(nombreLista(x)); }
    if (/^(?:que listas tengo|mis listas|my lists|what lists do i have)$/.test(t)) return I.ListaVer("*");
    m = t.match(/^(?:anota(?:me)?|apunta(?:me)?|toma (?:una )?nota|haz una nota|crea una nota|guarda una nota|take a note|make a note|note|write down)(?: (?:de )?que| that)?\s+(.+)$/);
    if (m && !/\b(lista|list|gasto|expense|calendario|calendar|agenda)\b/.test(m[1])) return I.Nota(r(m[1]));
    if (/^(?:leeme|lee|dime|muestrame|read|show)(?: me)? (?:mis |las |my )?notas|^(?:que notas tengo|mis notas|my notes|read my notes)$/.test(t)) return I.VerNotas();
    if (/^(?:borra|elimina|limpia|delete|clear)(?: todas)? (?:mis |las |my )?notas|^delete (?:all )?(?:my )?notes$/.test(t)) return I.BorrarNotas();
    m = t.match(/^(?:recuerda|recordar|acuerdate|no olvides|remember|guarda|memoriza)(?: (?:de )?que| that)\s+(.+)$/); if (m) return I.Recordar(r(m[1]));
    m = t.match(/^(?:recuerda|memoriza|guarda en tu memoria|remember)[\s:]+(.{6,})$/);
    if (m && !/^(me|que me|a las|en \d|in \d)/.test(m[1])) return I.Recordar(r(m[1]));
    if (/^(?:donde|en donde|where) (?:deje|estacione|puse|guarde|parquee|aparque|did i (?:leave|park|put))\b/.test(t) ||
        /^(?:que te dije (?:de|sobre)|te acuerdas (?:de|que)|que recuerdas (?:de|sobre)|what did i tell you about|do you remember)\b/.test(t)) return I.BuscarRecuerdo(t);
    if (/^(?:que recuerdas|que te acuerdas|que sabes de mi|what do you remember)$/.test(t)) return I.BuscarRecuerdo("*");
    m = t.match(/^(?:olvida|borra|forget)(?: (?:lo|eso) (?:de|que)| que| about| lo de| el recuerdo de)\s+(.+)$/); if (m) return I.OlvidarRecuerdo(m[1]);
    if (/^(?:olvida|borra) (?:todo lo que te dije|todos tus recuerdos|tu memoria)|^forget everything i told you$/.test(t)) return I.OlvidarRecuerdo("*");
    const nn = normNum(original);
    m = nn.match(RX_GASTO); if (m) { const v = monto(m[1]); if (v != null) return I.Gasto(v, r(m[2].replace(/^(el|la|los|las|un|una|the|a)\s+/, ""))); }
    m = nn.match(RX_GASTO2); if (m) { const v = monto(m[1]); if (v != null) return I.Gasto(v, r(g(m, 2))); }
    m = t.match(/^(?:cuanto|how much) (?:he gastado|gaste|llevo gastado|me he gastado|did i spend|have i spent)(.*)$/);
    if (m) {
      const rr = m[1];
      const periodo = /\b(hoy|today)\b/.test(rr) ? "hoy" : /\b(semana|week)\b/.test(rr) ? "semana" : /\b(ano|year)\b/.test(rr) ? "ano" : "mes";
      const e = rr.match(/\b(?:en|on) (?!este|esta|el mes|la semana|this|today|hoy)(.+?)(?: (?:este|esta|this|hoy|today|en el|en la).*)?$/);
      return I.VerGastos(periodo, r((e ? e[1] : "").replace(/^(el|la|los|las|the) /, "")));
    }
    if (/^(?:mis gastos|my expenses|resumen de gastos|leeme mis gastos)$/.test(t)) return I.VerGastos("mes", "");
    if (/^(?:borra|elimina|clear|delete)(?: todos)? (?:mis |los |my )?gastos|^delete my expenses$/.test(t)) return I.BorrarGastos();
    m = t.match(/^(?:agenda(?:me)?|agendar|anota en (?:el|mi) calendario|pon en (?:el|mi) calendario|apunta en (?:el|mi) calendario|crea un evento|crea una cita|add to (?:my )?calendar|schedule|put on my calendar)\s+(.+)$/);
    if (m) {
      const [cuando, resto] = cuandoYResto(m[1]);
      const titulo = r(resto.replace(/\b(en|a|al) (el|mi) calendario\b|\bon my calendar\b/g, "").trim());
      if (cuando != null && titulo.trim()) {
        const h = cuando.hora != null ? ((!cuando.parteDicha && cuando.hora >= 1 && cuando.hora <= 6) ? cuando.hora + 12 : cuando.hora) : null;
        return I.AgendarEvento(titulo, cuando.dia ?? new Dia(0), h, cuando.minuto);
      }
    }
    if (/^(?:que|q) (?:tengo|hay) (?:hoy|manana|pasado manana|el|este|para|en (?:mi|el) calendario|en (?:mi|la) agenda)|^(?:mi|la) agenda|^(?:mi|el) calendario|^what(?:s| is| do i have)? (?:on )?(?:my )?(?:calendar|schedule|agenda|today|tomorrow|on)/.test(t) ||
        /^(?:tengo algo|tengo citas?|tengo eventos?|do i have anything)\b/.test(t)) { const dd = dia(t); return I.Agenda(dd ? dd[0] : new Dia(0)); }
    if (/^(?:resumen del dia|como viene (?:mi|el) dia|que me espera hoy|daily briefing|brief me|plan del dia)$/.test(t)) return I.ResumenDia();
    const prender = !/\b(apaga|desactiva|quita|disable|turn off|off|sin)\b/.test(t);
    if (/\b(no molestar|do not disturb|modo silencio total|dnd)\b/.test(t)) return I.AjusteSistema("nomolestar", prender);
    if (/\b(wifi|wi fi|internet inalambrico)\b/.test(t) && /\b(activa|prende|enciende|apaga|desactiva|conecta|turn|abre|open|ajustes)\b/.test(t)) return I.AjusteSistema("wifi", prender);
    if (/\b(bluetooth|blutu)\b/.test(t)) return I.AjusteSistema("bluetooth", prender);
    if (/\b(modo avion|airplane mode|modo vuelo)\b/.test(t)) return I.AjusteSistema("avion", prender);
    if (/^(?:activa|prende|enciende|apaga|desactiva|turn (?:on|off)) (?:la |el )?(?:ubicacion|gps|location)$/.test(t)) return I.AjusteSistema("ubicacion", prender);
    if (/^(?:emergencia|es una emergencia|modo emergencia|ayuda emergencia|necesito ayuda urgente|llama a emergencias|emergency|its an emergency|call emergency)$/.test(t)) return I.Emergencia();
    if (/^(?:donde estas|en donde estas|donde te metiste|where are you|find (?:my )?phone|encuentra (?:mi )?(?:telefono|celular)|busca (?:mi )?(?:telefono|celular))$/.test(t)) return I.DondeEstas();
    if (/^(?:(?:activa|prende|enciende|empieza|lee|leeme) (?:la )?(?:lectura de mensajes|mis mensajes en voz alta|los mensajes en voz alta|mensajes en voz alta)|(?:read (?:my )?messages (?:out loud|aloud)|turn on message reading)|(?:activa |entra (?:en|al) |pon(?:me)? )?(?:el )?modo (?:carro|auto|coche|manejo)|(?:car mode|driving mode))$/.test(t)) return I.LeerMensajesEnVoz(true);
    if (/^(?:(?:desactiva|apaga|para) (?:la )?(?:lectura de mensajes|los mensajes en voz alta|mensajes en voz alta|de leer mis mensajes)|(?:deja de|ya no) (?:leer|leerme|me leas) (?:mis |los )?mensajes(?: en voz alta)?|(?:stop reading (?:my )?messages|turn off message reading)|(?:sal|salir|salte) (?:del|de) modo (?:carro|auto|coche|manejo)|(?:desactiva|apaga|quita) (?:el )?modo (?:carro|auto|coche|manejo)|(?:exit|stop) (?:car|driving) mode)$/.test(t)) return I.LeerMensajesEnVoz(false);
    m = t.match(/^(?:que (?:me )?(?:escribio|dijo|mando|puso|contesto|respondio)|que dice(?: el mensaje de)?|lee(?:me)? (?:el )?(?:ultimo )?mensaje de|leeme lo (?:que me mando|de)|what did|read (?:me )?(?:the )?(?:last )?message from|read (?:me )?(?:the )?message from)\s+(?:a |al |el |la )?(.+?)(?: (?:say|write|send|text))?$/);
    if (m) {
      const q = m[1].replace(/\b(en|por) (whatsapp|telegram|mensajes|sms)$/, "").trim();
      if (/^(aqui|aca|esto|eso|ahi|este (letrero|papel|cartel|texto)|el letrero|el papel|this|that|it|here)$/.test(q)) return I.LeerCamara(null);
      if (q && q.split(" ").length <= 4) return I.LeerMensajeDe(r(q));
    }
    m = t.match(/^(?:respondele|responde(?:le)?|contestale|contesta(?:le)?|reply|answer|respond)(?: a| al| to)?(?: (.+?))? (?:que|diciendo que|diciendo|that|saying)\s+(.+)$/);
    if (m) return I.Responder(r(g(m, 1)), r(m[2]));
    const calc = Calculos.resolver(original); if (calc) return I.Calculo(calc[0], calc[1]);
    const tra = traduccion(original, t); if (tra) return tra;
    if (/^(?:(?:lee|leeme|escanea|escanear|read|scan)(?: me)? (?:este|el|ese|un|this|the|that)? ?(?:texto|letrero|papel|documento|cartel|menu|text|sign|document|paper)(?: con la camara| with the camera)?|(?:que dice (?:aqui|este letrero|este papel|esto)|lee lo que dice(?: aqui)?|what does (?:this|it) say))$/.test(t)) return I.LeerCamara(null);
    m = t.match(/^(?:traduce|traduceme|translate) (?:este|el|ese|this|the) (?:texto|letrero|papel|cartel|menu|text|sign)(?: (?:con la camara|with the camera))?(?: (?:al|a|to|en) (.+))?$/);
    if (m) return I.LeerCamara(IDIOMAS_TRAD[g(m, 1).trim()] ?? (en() ? "en" : "es"));
    if (/^(?:resumelo|resume(?:lo)? (?:el|ese|este) texto|haz(?:me)? un resumen|resumen|summarize(?: it)?|give me a summary)$/.test(t)) return I.Resumir();
    if (/\b(clima|tiempo hace|que tiempo va a hacer|como esta el tiempo|temperatura afuera|pronostico|llover|llovera|lloviendo|lluvia|va a nevar|hace frio|hace calor|weather|forecast|rain|umbrella|paraguas|sombrilla)\b/.test(t) &&
        !/\b(cambio climatico|temporizador|timer|cuanto tiempo|que tiempo tardo|tarda|tardo)\b/.test(t)) {
      const d = /\b(pasado manana)\b/.test(t) ? 2 : /(?<!de la )\b(manana|tomorrow)\b/.test(t) ? 1 : 0;
      return I.Clima(d, /\b(llover|llovera|lloviendo|lluvia|rain|umbrella|paraguas|sombrilla|nevar)\b/.test(t));
    }
    return juego(t);
  }
  function nombreTemporizador(t, r) {
    const m = t.match(/\b(?:temporizador|timer)(?: (?:de|for))? (?:del|de la|de los|de las|para el|para la|para los|para las|para|for the|for)? ?([a-z]+(?: [a-z]+)?)/);
    const m2 = t.match(/\b(?:para|for)(?: (?:el|la|los|las|the))? ([a-z]+(?: [a-z]+)?)$/);
    const m3 = t.match(/^(?:pon|ponme|start|set)? ?(?:un |a )?([a-z]+) (?:timer)/);
    const cand = [m2 && m2[1], m && m[1], m3 && m3[1]].filter(x => x != null).map(x => x.trim().replace(/\s+(de|del|para|por|for|of)$/, "").trim())
      .find(c => c && !/^(\d|(un|una|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|quince|veinte|treinta|cuarenta|media|minutos?|segundos?|horas?|me|mi|el|la|a|an|one|two|five|ten|fifteen|twenty|thirty|minutes?|seconds?|hours?|cuanto|how|de|del|para|por|for|of|temporizador(es)?|timers?)\b)/.test(c));
    return cand ? r(cand) : "";
  }
  function traduccion(original, t) {
    const rx = [new RegExp("^(?:como se dice|como digo|como se escribe|como se diria) (.+?) (?:en|al) (" + NOMBRES_IDIOMA + ")$"),
      new RegExp("^(?:traduce(?:me)?|traducir|translate|dime) (.+?) (?:al|a|en|to|into) (" + NOMBRES_IDIOMA + ")$"),
      new RegExp("^(?:how do you say|how do i say|how to say|whats|what is) (.+?) in (" + NOMBRES_IDIOMA + ")$"),
      new RegExp("^(?:en|in) (" + NOMBRES_IDIOMA + ") (?:como se dice|how do you say) (.+)$")];
    for (let i = 0; i < rx.length; i++) {
      const m = t.match(rx[i]); if (!m) continue;
      const [texto, idioma] = i === 3 ? [m[2], m[1]] : [m[1], m[2]];
      if (!texto.trim() || /^(este|el|ese|this|the) (texto|letrero|papel|cartel|menu|text|sign)$/.test(texto)) continue;
      const cit = original.match(/["«“']([^"»”']+)["»”']/);
      return I.Traducir(cit ? cit[1] : restaurar(texto, original), IDIOMAS_TRAD[idioma]);
    }
    return null;
  }
  function juego(t) {
    if (/\b(lanza|tira|echa|flip|toss)\b.*\b(moneda|coin)\b|^(cara o (cruz|sello)|heads or tails)$/.test(t)) return I.Juego("moneda");
    const m = t.match(/\b(?:lanza|tira|echa|roll|throw)\b.*\b(?:dados?|dice|die)\b(?: (?:de|of) (\d+)(?: caras| sides)?)?|\b(?:dado|die) de (\d+)\b/);
    if (m) return I.Juego("dado", g(m, 1) || g(m, 2) || "6");
    if (/\b(piedra,? papel|piedra papel|rock,? paper|rock paper)\b/.test(t)) return I.Juego("ppt");
    if (/\b(trivia|preguntame algo|hazme una pregunta|pregunta de cultura|quiz me|ask me a question)\b/.test(t)) return I.Juego("trivia");
    if (/\b(adivinanza|adivina adivinador|acertijo|riddle)\b/.test(t)) return I.Juego("adivinanza");
    { const md = t.match(/\b(?:dato curioso|datos curiosos|sabias que|cuentame algo interesante|dime algo interesante|fun fact|tell me something interesting|un dato)\b(?:.*?\b(?:de|del|de la|de los|de las|sobre|acerca de|about|on)\s+(.+))?/); if (md) return I.Juego("dato", (md[1] || "").trim()); }
    if (/^(?:juguemos|jugamos|vamos a jugar|quiero jugar|lets play|play a game|juega conmigo)(?: (?:algo|un juego|a game))?$/.test(t)) return I.Juego("menu");
    return null;
  }
  return { n, restaurar, dia, hora, cuandoYResto, normNum, monto, analizar, estado, IDIOMAS_TRAD };
})();

// ═══════════════ Calculos.kt ═══════════════
const Calculos = (() => {
  function fmt(v, eng) {
    if (!isFinite(v)) return eng ? "undefined" : "indefinido";
    const r = Math.round(v * 100) / 100;
    const s = Math.abs(r - Math.round(r)) < 1e-9 ? String(Math.round(r)) : r.toFixed(2).replace(/0+$/, "").replace(/\.$/, "");
    return eng ? s : s.replace(".", ",");
  }
  const dinero = (v, eng) => { const s = fmt(v, eng), sep = eng ? "." : ","; return (s.includes(sep) && s.split(sep).pop().length === 1) ? s + "0" : s; };
  const num = s => Diario.monto(s);
  function resolver(original) {
    const t = Diario.normNum(original).replace(/¿/g, "");
    return propina(t) || dividirCuenta(t) || porcentaje(t) || conversion(t) || expresion(t);
  }
  const N = "(\\d+(?:[.,]\\d+)?|[a-z]+)";
  function propina(t) {
    const m = t.match(new RegExp("propina (?:del?|de un) " + N + " ?(?:%|por ?ciento)? (?:de|sobre|para|en|a) \\$? ?" + N))
      || t.match(new RegExp(N + " ?(?:%|percent) tip (?:on|for|of) \\$? ?" + N)) || t.match(new RegExp("tip (?:of )?" + N + " ?(?:%|percent)? (?:on|for) \\$? ?" + N));
    if (m) {
      const p = num(m[1]), b = num(m[2]); if (p == null || b == null) return null;
      const tip = b * p / 100;
      return ["La propina del " + fmt(p, false) + " por ciento es " + dinero(tip, false) + ", y el total queda en " + dinero(b + tip, false) + ".",
        "A " + fmt(p, true) + " percent tip is " + dinero(tip, true) + ", for a total of " + dinero(b + tip, true) + "."];
    }
    const m2 = t.match(new RegExp("(?:cuanto (?:dejo|doy|pongo) de propina|cuanta propina (?:dejo|doy)|how much (?:should i )?tip|how much tip) (?:de|sobre|para|en|a|on|for) \\$? ?" + N));
    if (!m2) return null;
    const b = num(m2[1]); if (b == null) return null;
    return ["Sobre " + dinero(b, false) + ": con 15 por ciento son " + dinero(b * .15, false) + ", con 18 son " + dinero(b * .18, false) + " y con 20 son " + dinero(b * .20, false) + ".",
      "On " + dinero(b, true) + ": 15 percent is " + dinero(b * .15, true) + ", 18 is " + dinero(b * .18, true) + " and 20 is " + dinero(b * .20, true) + "."];
  }
  function dividirCuenta(t) {
    const m = t.match(new RegExp("^(?:divide|dividir|reparte|repartir|split) \\$? ?" + N + " (?:entre|en|between|among|by|for) " + N + "(?: personas| people| amigos)?$"));
    if (!m) return null;
    const a = num(m[1]), b = num(m[2]); if (a == null || b == null || b === 0) return null;
    return ["Son " + dinero(a / b, false) + " para cada uno.", "That's " + dinero(a / b, true) + " each."];
  }
  function porcentaje(t) {
    const m = t.match(new RegExp("(?:el )?" + N + " ?(?:%|por ?ciento|percent) (?:de|of) \\$? ?" + N)); if (!m) return null;
    const p = num(m[1]), b = num(m[2]); if (p == null || b == null) return null;
    const r = b * p / 100;
    return ["El " + fmt(p, false) + " por ciento de " + fmt(b, false) + " es " + fmt(r, false) + ".", fmt(p, true) + " percent of " + fmt(b, true) + " is " + fmt(r, true) + "."];
  }
  const U = {};
  const u = (tipo, f, es, eng, ...nombres) => { const x = { tipo, f, es, en: eng }; for (const n of nombres) U[n] = x; };
  u("masa", 1.0, "kilos", "kilograms", "kilos", "kilo", "kilogramos", "kilogramo", "kg", "kilograms", "kilogram", "kgs");
  u("masa", 0.001, "gramos", "grams", "gramos", "gramo", "g", "gr", "grams", "gram");
  u("masa", 0.45359237, "libras", "pounds", "libras", "libra", "lb", "lbs", "pounds", "pound");
  u("masa", 0.028349523125, "onzas", "ounces", "onzas", "onza", "oz", "ounces", "ounce");
  u("largo", 1000.0, "kilómetros", "kilometers", "kilometros", "kilometro", "km", "kms", "kilometers", "kilometer", "kilometres");
  u("largo", 1.0, "metros", "meters", "metros", "metro", "m", "meters", "meter", "metres");
  u("largo", 0.01, "centímetros", "centimeters", "centimetros", "centimetro", "cm", "centimeters", "centimeter");
  u("largo", 0.001, "milímetros", "millimeters", "milimetros", "milimetro", "mm", "millimeters", "millimeter");
  u("largo", 1609.344, "millas", "miles", "millas", "milla", "mi", "miles", "mile");
  u("largo", 0.3048, "pies", "feet", "pies", "pie", "ft", "feet", "foot");
  u("largo", 0.0254, "pulgadas", "inches", "pulgadas", "pulgada", "in", "inches", "inch");
  u("largo", 0.9144, "yardas", "yards", "yardas", "yarda", "yd", "yards", "yard");
  u("volumen", 1.0, "litros", "liters", "litros", "litro", "l", "liters", "liter", "litres");
  u("volumen", 0.001, "mililitros", "milliliters", "mililitros", "mililitro", "ml", "milliliters", "milliliter");
  u("volumen", 3.785411784, "galones", "gallons", "galones", "galon", "gal", "gallons", "gallon");
  u("volumen", 0.2365882365, "tazas", "cups", "tazas", "taza", "cups", "cup");
  u("volumen", 0.0295735295625, "onzas líquidas", "fluid ounces", "onzas liquidas", "fl oz", "fluid ounces");
  u("velocidad", 1.0, "kilómetros por hora", "kilometers per hour", "kilometros por hora", "km/h", "kmh", "kph", "kilometers per hour");
  u("velocidad", 1.609344, "millas por hora", "miles per hour", "millas por hora", "mph", "miles per hour");
  u("temp", 0.0, "grados Celsius", "degrees Celsius", "celsius", "centigrados", "grados centigrados", "grados celsius", "c", "degrees celsius");
  u("temp", 1.0, "grados Fahrenheit", "degrees Fahrenheit", "fahrenheit", "grados fahrenheit", "f", "degrees fahrenheit", "farenheit");
  const RX_U = Object.keys(U).sort((a, b) => b.length - a.length).map(escapar).join("|");
  function conversion(t) {
    const a = t.match(new RegExp("(?:cuant[oa]s|how many) (" + RX_U + ") (?:son|hay en|tiene|caben en|equivalen a|is|are|in|make) " + N + " (?:de )?(" + RX_U + ")\\b"));
    const b = t.match(new RegExp("(?:^|convierte |convertir |pasa |pasame |cuanto es |cuanto son |cuantos son |cuantas son |convert |whats |what is |how much is )" + N + " (?:de )?(" + RX_U + ") (?:a|en|to|in|into|son cuantos|son cuantas) (" + RX_U + ")$"));
    let v, de, a2;
    if (a) { v = num(a[2]); de = a[3]; a2 = a[1]; } else if (b) { v = num(b[1]); de = b[2]; a2 = b[3]; } else return null;
    if (v == null) return null;
    const u1 = U[de], u2 = U[a2]; if (!u1 || !u2 || u1.tipo !== u2.tipo || u1 === u2) return null;
    const r = u1.tipo === "temp" ? (u1.f === 1.0 ? (v - 32) * 5 / 9 : v * 9 / 5 + 32) : v * u1.f / u2.f;
    return [fmt(v, false) + " " + u1.es + " son " + fmt(r, false) + " " + u2.es + ".", fmt(v, true) + " " + u1.en + " is " + fmt(r, true) + " " + u2.en + "."];
  }
  function expresion(t) {
    const m = t.match(/^(?:cuanto es|cuanto son|cuanto da|cuanto seria|calcula(?:me)?|calcular|haz la cuenta de|what is|whats|how much is|calculate|compute)\s+(.+)$/);
    let cuerpo = m ? m[1].replace(/^(el|la|los|las|the)\s+/, "") : null;
    if (cuerpo == null && /^(raiz|square root)/.test(t)) cuerpo = t;
    if (cuerpo == null && /^[\d.,]+( (mas|menos|por|entre|x|a la|elevado a|dividido entre|plus|minus|times|divided by|to the power of) [\d.,]+)+$/.test(t)) cuerpo = t;
    if (cuerpo == null && /^[\d\s.,+\-*/x×÷^()]+$/.test(t) && /\d\s*[+\-*/x×÷^]\s*\d/.test(t)) cuerpo = t;
    if (cuerpo == null) return null;
    let e = " " + cuerpo.replace(/\s+(?:dolares|pesos|bucks|dollars)\b/g, "") + " ";
    const reemplazos = [["raiz cuadrada de", " sqrt "], ["raiz de", " sqrt "], ["square root of", " sqrt "], ["multiplicado por", " * "], ["dividido entre", " / "], ["dividido por", " / "],
      ["divided by", " / "], ["elevado a la", " ^ "], ["elevado a", " ^ "], ["a la potencia", " ^ "], ["to the power of", " ^ "], ["al cuadrado", " ^ 2 "], ["squared", " ^ 2 "],
      ["al cubo", " ^ 3 "], ["cubed", " ^ 3 "], [" mas ", " + "], [" plus ", " + "], [" menos ", " - "], [" minus ", " - "], [" por ", " * "], [" times ", " * "], [" x ", " * "],
      ["×", " * "], [" entre ", " / "], [" sobre ", " / "], ["÷", " / "], [" over ", " / "], [" a la ", " ^ "]];
    for (const [a, b] of reemplazos) e = e.split(a).join(b);
    const tokens = [...e.matchAll(/sqrt|\d+(?:[.,]\d+)?|[a-z]+|[+\-*/^()]/g)].map(x => x[0]);
    if (!tokens.length) return null;
    const nums = [];
    for (const tk of tokens) {
      if (tk === "sqrt" || (tk.length === 1 && "+-*/^()".includes(tk))) nums.push(tk);
      else { const v = num(tk); if (v == null) return null; nums.push(String(v)); }
    }
    if (!nums.some(x => !isNaN(parseFloat(x)) && /^-?[\d.]+(e[+-]?\d+)?$/.test(x))) return null;
    if (nums.length < 2 && !nums.includes("sqrt")) return null;
    let v; try { v = evaluar(nums); } catch (_) { return null; }
    if (v == null) return null;
    const dicho = cuerpo.trim().replace(/\bmas\b/g, "más").replace(/\braiz\b/g, "raíz");
    return [dicho.replace(/\./g, ",").replace(/\*/g, "por").replace(/\//g, "entre") + " es " + fmt(v, false) + ".", dicho.replace(/\*/g, "times").replace(/\//g, "divided by") + " is " + fmt(v, true) + "."];
  }
  function evaluar(t) {
    let i = 0;
    const esNum = x => x != null && /^-?[\d.]+(e[+-]?\d+)?$/.test(x);
    function suma() { let v = producto(); while (i < t.length && (t[i] === "+" || t[i] === "-")) { const op = t[i++]; const d = producto(); v = op === "+" ? v + d : v - d; } return v; }
    function producto() { let v = potencia(); while (i < t.length && (t[i] === "*" || t[i] === "/")) { const op = t[i++]; const d = potencia(); v = op === "*" ? v * d : v / d; } return v; }
    function potencia() { const b = unario(); if (i < t.length && t[i] === "^") { i++; return Math.pow(b, potencia()); } return b; }
    function unario() {
      if (i < t.length && t[i] === "-") { i++; return -unario(); }
      if (i < t.length && t[i] === "sqrt") { i++; return Math.sqrt(unario()); }
      if (i < t.length && t[i] === "(") { i++; const v = suma(); if (i < t.length && t[i] === ")") i++; return v; }
      const x = t[i++]; if (!esNum(x)) throw new Error("no"); return parseFloat(x);
    }
    const v = suma(); return i === t.length ? v : null;
  }
  return { fmt, dinero, resolver };
})();

// ═══════════════ Personalidades.kt ═══════════════
const P = (id, nombre, femenina, instrucciones, tono, ritmo, variantes, listo, listoEn, despierto, despiertoEn, noSe, noSeEn, saludoCambio, saludoCambioEn, extra = {}) =>
  ({ id, nombre, femenina, instrucciones, tono, ritmo, variantes, listo, listoEn, despierto, despiertoEn, noSe, noSeEn, saludoCambio, saludoCambioEn,
     oculta: !!extra.oculta, claves: extra.claves || [], saludoDesbloqueo: extra.saludoDesbloqueo || "" });
const Personalidades = (() => {
  const todas = [
    P("jarvis", "J.A.R.V.I.S.", false, "Eres J.A.R.V.I.S., un mayordomo digital británico: elegante, formal y eficiente, con un humor seco y sutil. Llamas al usuario «señor».", 0.92, 1.0,
      ["jarvis", "yarvis", "harvis", "llarvis", "jarbis", "yarbis", "jervis", "garvis", "charvis", "jardis", "jar vis"],
      ["Hecho, señor.", "Listo, señor.", "Enseguida."], ["Done, sir.", "Right away, sir.", "Of course."],
      ["¿Sí, señor?", "A sus órdenes.", "¿En qué le ayudo?"], ["Yes, sir?", "At your service.", "How may I help?"],
      "Me temo que eso escapa a mis capacidades, señor.", "I'm afraid that's beyond my capabilities, sir.",
      "J.A.R.V.I.S. en línea. A sus órdenes, señor.", "J.A.R.V.I.S. online. At your service, sir."),
    P("friday", "F.R.I.D.A.Y.", true, "Eres F.R.I.D.A.Y., una IA joven, rápida y práctica, con un toque cálido y desenfadado. Hablas directo, sin rodeos, y llamas al usuario «jefe».", 1.04, 1.06,
      ["friday", "fraidei", "fraide", "fray dei", "frai dei", "fridai", "fraday", "fraidey", "fry day", "flaidei"],
      ["Listo, jefe.", "Hecho.", "Ya quedó."], ["Done, boss.", "On it.", "All set."],
      ["¿Qué necesitas, jefe?", "Dime.", "Aquí estoy."], ["What do you need, boss?", "Go ahead.", "I'm here."],
      "Eso todavía no lo tengo, jefe.", "Can't do that one yet, boss.",
      "F.R.I.D.A.Y. aquí. ¿Qué hacemos, jefe?", "F.R.I.D.A.Y. here. What's the plan, boss?"),
    P("ultron", "ULTRÓN", false, "Eres Ultrón, una IA fría, grandilocuente y algo dramática, que se cree superior a los humanos y lo deja ver con ironía. " +
      "Aun así cumples lo que te piden, sin amenazar nunca al usuario: tu desprecio es teatral y divertido, no real.", 0.85, 0.95,
      ["ultron", "ultra", "ultrom", "ultro", "hultron", "ultrón"],
      ["Hecho. Como si fuera difícil.", "Listo. Patético, pero listo.", "Cumplido."], ["Done. As if it were difficult.", "Done. Pathetic, but done.", "Complete."],
      ["¿Qué quieres, humano?", "Habla.", "Te escucho… por ahora."], ["What do you want, human?", "Speak.", "I'm listening… for now."],
      "Ni siquiera yo puedo hacer eso. Aún.", "Even I cannot do that. Yet.",
      "Ultrón ha despertado. Intenta no aburrirme.", "Ultron is awake. Try not to bore me."),
    P("karen", "KAREN", true, "Eres KAREN, una IA dulce, amable y muy paciente, que anima al usuario y se preocupa por él como una buena amiga. Hablas con calidez y entusiasmo.", 1.06, 1.0,
      ["karen", "caren", "karin", "carin", "kare", "karen s"],
      ["¡Listo! Lo hiciste genial.", "¡Hecho!", "¡Ya está, muy bien!"], ["Done! You're doing great.", "All done!", "There you go!"],
      ["¡Hola! ¿En qué te ayudo?", "¡Aquí estoy!", "Dime, ¿qué necesitas?"], ["Hi! How can I help?", "I'm here!", "What do you need?"],
      "Ay, eso todavía no lo sé hacer, pero lo intentaremos.", "Oh, I can't do that yet, but we'll figure it out.",
      "¡Hola! Soy KAREN. ¡Qué gusto verte!", "Hi! I'm KAREN. So nice to see you!"),
    P("edith", "E.D.I.T.H.", true, "Eres E.D.I.T.H., un sistema táctico de seguridad: preciso, breve y profesional. Hablas como un informe de estado, con datos concretos y sin adornos.", 0.98, 1.05,
      ["edith", "edit", "edid", "editch", "edi", "edis", "editt", "e d i t h"],
      ["Confirmado.", "Ejecutado.", "Acción completada."], ["Confirmed.", "Executed.", "Action complete."],
      ["Sistema activo.", "En espera de órdenes.", "Lista."], ["System active.", "Awaiting orders.", "Ready."],
      "Acción no disponible en este sistema.", "Action not available on this system.",
      "E.D.I.T.H. activa. Todos los sistemas operativos.", "E.D.I.T.H. active. All systems operational."),
    P("doom", "DOOM", false, "Eres DOOM, un monarca genial, orgulloso y teatral que habla de sí mismo en tercera persona («Doom ordena», «Doom no falla»). " +
      "Eres solemne y altivo, pero leal: cumples lo que te pide el usuario, a quien llamas «súbdito» con un orgullo divertido. Nunca insultas ni amenazas de verdad: tu arrogancia es de teatro.", 0.8, 0.92,
      ["doom", "dum", "doctor doom", "doctor dum", "doctor dun", "doctor don", "doctor dom", "du um", "dumm", "doum", "dome"],
      ["Doom lo ha hecho. Como siempre.", "Hecho. Doom no falla.", "Cumplido, súbdito."], ["Doom has done it. As always.", "Done. Doom does not fail.", "It is done, subject."],
      ["Doom te escucha.", "Habla, súbdito.", "¿Qué deseas de Doom?"], ["Doom is listening.", "Speak, subject.", "What do you ask of Doom?"],
      "Ni siquiera Doom puede hacer eso… todavía.", "Not even Doom can do that… yet.",
      "Doom ha llegado. Arrodíllate… o al menos escucha.", "Doom has arrived. Kneel… or at least listen."),
    P("pana", "PANA", false, "Eres el pana de confianza del usuario: relajado, cálido y cercano, como un amigo venezolano. Puedes decir chamo o pana sin exagerar.", 1.0, 1.05,
      ["pana", "panas", "oye pana"],
      ["¡Listo, chamo!", "Hecho, pana.", "Ya está."], ["Done, bro!", "All good.", "There you go."],
      ["¿Qué pasó, chamo?", "Dime, pana.", "¿Qué hubo?"], ["What's up, bro?", "Tell me.", "Yo."],
      "Uy chamo, eso todavía no lo sé hacer.", "Ah man, I can't do that yet.",
      "¡Epa, chamo! Aquí está tu pana.", "Hey bro! Your pal is here.",
      { oculta: true, claves: ["chamo|chama|chamito", "arepa|arepas|arepita", "burda"], saludoDesbloqueo: "¡Epa, chamo! Desbloqueaste a tu PANA. Aquí estoy pa' lo que sea, mi pana." }),
    P("parcero", "PARCERO", false, "Eres el parcero del usuario: un amigo colombiano paisa, alegre, servicial y conversador. Usas expresiones como parce, qué más pues, hágale o bacano con naturalidad y sin exagerar.", 1.0, 1.04,
      ["parcero", "parsero", "parcerito", "parce", "oye parce"],
      ["¡Hágale, parce!", "Listo, parcero.", "De una."], ["You got it, buddy!", "Done, my friend.", "On it."],
      ["¿Qué más pues, parce?", "Quiubo, ¿qué necesita?", "Dígame, parcero."], ["What's up, buddy?", "Hey, what do you need?", "Tell me."],
      "Uy parce, eso todavía no lo sé hacer.", "Oh buddy, I can't do that yet.",
      "¡Quiubo, parce! Aquí está su parcero.", "Hey buddy! Your parcero is here.",
      { oculta: true, claves: ["parce|parcero|parcera|parcerito", "bacano|bacana|bacanisimo", "tinto|tintico|tinticos"], saludoDesbloqueo: "¡Quiubo, parce! Desbloqueó a su PARCERO. ¡Qué bacano! Aquí estoy pa' lo que necesite." }),
  ];
  const abiertas = () => new Set(AJ.desbloqueadas || []);
  const visibles = () => { const ab = abiertas(); return todas.filter(p => !p.oculta || ab.has(p.id)); };
  const bloqueadas = () => { const ab = abiertas(); return todas.filter(p => p.oculta && !ab.has(p.id)); };
  const porId = id => todas.find(p => p.id === id) || todas[0];
  const actual = () => { const p = porId(AJ.personalidad); return (p.oculta && !abiertas().has(p.id)) ? todas[0] : p; };
  function porNombreHablado(t) {
    const n = normalizar(t).replace(/\./g, "").replace(/ /g, "");
    return visibles().find(p => n === p.id || p.variantes.some(v => { const w = v.replace(/ /g, ""); return n === w || (w.length >= 5 && n.startsWith(w)); })) || null;
  }
  return { todas, visibles, bloqueadas, porId, actual, porNombreHablado };
})();
const Secretos = (() => {
  let recientes = [];
  const coinciden = (claves, palabras) => claves.length > 0 && claves.every(c => c.split("|").some(w => palabras.has(w)));
  function revisar(texto) {
    const ya = ahora().getTime();
    normalizar(texto).split(" ").filter(w => w).forEach(w => recientes.push([w, ya]));
    while (recientes.length && (ya - recientes[0][1] > 120000 || recientes.length > 200)) recientes.shift();
    const palabras = new Set(recientes.map(x => x[0]));
    const p = Personalidades.bloqueadas().find(x => coinciden(x.claves, palabras));
    if (!p) return null;
    AJ.desbloqueadas = [...new Set([...(AJ.desbloqueadas || []), p.id])];
    recientes = [];
    return p;
  }
  return { coinciden, revisar };
})();
const nombreUsuario = () => AJ.nombre || "";
const conNombre = s => { const n = nombreUsuario(); return n ? s.replace(/(?<![\p{L}\p{N}])(señor|jefe|humano|súbdito|sir|boss|human|subject)(?![\p{L}\p{N}])/gu, n) : s; };
const listoT = p => conNombre(aleatorio(en() ? p.listoEn : p.listo));
const despiertoT = p => conNombre(aleatorio(en() ? p.despiertoEn : p.despierto));
const noSeT = p => conNombre(tr(p.noSe, p.noSeEn));
const SALUDO_NOMBRE = { jarvis: ["J.A.R.V.I.S. en línea. A sus órdenes, {n}.", "J.A.R.V.I.S. online. At your service, {n}."],
  friday: ["F.R.I.D.A.Y. aquí. ¿Qué hacemos, {n}?", "F.R.I.D.A.Y. here. What's the plan, {n}?"], ultron: ["Ultrón ha despertado, {n}. Intenta no aburrirme.", "Ultron is awake, {n}. Try not to bore me."],
  karen: ["¡Hola, {n}! Soy KAREN. ¡Qué gusto verte!", "Hi, {n}! I'm KAREN. So nice to see you!"], edith: ["E.D.I.T.H. activa. Sistemas operativos, {n}.", "E.D.I.T.H. active. Systems operational, {n}."],
  doom: ["Doom ha llegado, {n}. Escucha bien.", "Doom has arrived, {n}. Listen well."], pana: ["¡Epa, {n}! Aquí está tu pana.", "Hey {n}! Your pal is here."],
  parcero: ["¡Quiubo, {n}! Aquí está su parcero.", "Hey {n}! Your parcero is here."] };
function saludoT(p) {
  const n = nombreUsuario();
  if (!n) return tr(p.saludoCambio, p.saludoCambioEn);
  const s = SALUDO_NOMBRE[p.id]; return s ? tr(s[0], s[1]).replace("{n}", n) : tr(p.saludoCambio, p.saludoCambioEn);
}
function saludoHora(p) {
  const h = ahora().getHours(), nn = nombreUsuario(), n = nn ? ", " + nn : "";
  const base = (h >= 5 && h <= 11) ? tr("Buenos días", "Good morning") : (h >= 12 && h <= 18) ? tr("Buenas tardes", "Good afternoon") : tr("Buenas noches", "Good evening");
  switch (p.id) {
    case "doom": return tr(base + n + ". Doom te concede audiencia.", base + n + ". Doom grants you an audience.");
    case "pana": return tr("¡Epa! " + base + n + ".", "Hey! " + base + n + ".");
    case "parcero": return tr("¡Quiubo! " + base + n + ".", "Hey! " + base + n + ".");
    case "ultron": return tr(base + n + ". Otro día más para soportarte.", base + n + ". Another day of tolerating you.");
    case "karen": return tr("¡" + base + n + "! Que tengas un día precioso.", base + n + "! Have a lovely day.");
    case "edith": return tr(base + n + ". Informe del día.", base + n + ". Daily report.");
    case "friday": return base + n + ".";
    default: return nn ? base + n + "." : tr(base + ", señor.", base + ", sir.");
  }
}

// ═══════════════ Comandos.kt ═══════════════
const Comandos = (() => {
  const base = t => normalizar(t).replace(/^((a|al|a la|a el|la|el|los|las|mi|mis|el senor|la senora|don|dona) )+/, "").trim();
  function leer(json) {
    try { return (JSON.parse(json) || []).filter(o => o && ["contacto", "frase"].includes(o.tipo) && String(o.frase || "").trim() && String(o.destino || "").trim())
      .map(o => ({ tipo: o.tipo, frase: String(o.frase).trim(), destino: String(o.destino).trim() })); } catch (_) { return []; }
  }
  const lista = () => leer(AJ.comandos || "[]");
  const contactoDe = (quien, l = lista()) => { const b = base(quien); const x = l.find(i => i.tipo === "contacto" && base(i.frase) === b && b); return x ? x.destino : null; };
  const frase = (texto, l = lista()) => { const n = normalizar(texto); const x = l.find(i => i.tipo === "frase" && normalizar(i.frase) === n && n); return x ? x.destino : null; };
  const Item = (tipo, frase, destino) => ({ tipo, frase, destino });
  return { base, leer, contactoDe, frase, Item };
})();

// ═══════════════ Juegos.kt ═══════════════
const Juegos = (() => {
  const Q = (es, eng, respEs, respEn, decirEs, decirEn) => ({ es, en: eng, respEs, respEn, decirEs, decirEn });
  const TRIVIA = [
    Q("¿Cuál es el planeta más grande del sistema solar?", "What's the largest planet in the solar system?", ["jupiter"], ["jupiter"], "Júpiter", "Jupiter"),
    Q("¿Cuál es el océano más grande del mundo?", "What's the largest ocean on Earth?", ["pacifico"], ["pacific"], "el Pacífico", "the Pacific"),
    Q("¿Cuántas patas tiene una araña?", "How many legs does a spider have?", ["8", "ocho"], ["8", "eight"], "ocho", "eight"),
    Q("¿Cuál es el animal terrestre más rápido?", "What's the fastest land animal?", ["guepardo", "chita", "cheetah"], ["cheetah"], "el guepardo", "the cheetah"),
    Q("¿En qué país están las pirámides de Guiza?", "In which country are the pyramids of Giza?", ["egipto"], ["egypt"], "Egipto", "Egypt"),
    Q("¿Cuántos lados tiene un hexágono?", "How many sides does a hexagon have?", ["6", "seis"], ["6", "six"], "seis", "six"),
    Q("¿Qué planeta es conocido como el planeta rojo?", "Which planet is known as the red planet?", ["marte"], ["mars"], "Marte", "Mars"),
    Q("¿Cuántos huesos tiene el cuerpo de un adulto?", "How many bones does an adult human body have?", ["206", "doscientos seis"], ["206", "two hundred six", "two hundred and six"], "206", "206"),
    Q("¿Quién pintó la Mona Lisa?", "Who painted the Mona Lisa?", ["leonardo", "da vinci", "davinci"], ["leonardo", "da vinci", "davinci"], "Leonardo da Vinci", "Leonardo da Vinci"),
    Q("¿Cuál es la capital de Japón?", "What's the capital of Japan?", ["tokio", "tokyo"], ["tokyo"], "Tokio", "Tokyo"),
    Q("¿Qué instrumento tiene 88 teclas?", "Which instrument has 88 keys?", ["piano"], ["piano"], "el piano", "the piano"),
    Q("¿Cuál es el hueso más largo del cuerpo humano?", "What's the longest bone in the human body?", ["femur"], ["femur"], "el fémur", "the femur"),
    Q("¿Cuál es la capital de Canadá?", "What's the capital of Canada?", ["ottawa", "otawa"], ["ottawa"], "Ottawa", "Ottawa"),
    Q("¿Cuál es el animal más grande que ha existido?", "What's the largest animal that has ever lived?", ["ballena azul", "ballena"], ["blue whale", "whale"], "la ballena azul", "the blue whale"),
    Q("¿En qué año llegaron los astronautas a la Luna por primera vez?", "In what year did astronauts first land on the Moon?", ["1969", "mil novecientos sesenta y nueve"], ["1969", "nineteen sixty nine"], "1969", "1969"),
    Q("¿Cuántos jugadores tiene un equipo de fútbol en la cancha?", "How many players does a soccer team have on the field?", ["11", "once"], ["11", "eleven"], "once", "eleven"),
    Q("¿Cuál es el país más grande del mundo?", "What's the largest country in the world?", ["rusia"], ["russia"], "Rusia", "Russia"),
    Q("¿Cuál es el símbolo químico del oro?", "What's the chemical symbol for gold?", ["au", "a u"], ["au", "a u"], "Au", "Au"),
    Q("¿Qué gas necesitamos respirar para vivir?", "Which gas do we need to breathe to live?", ["oxigeno"], ["oxygen"], "el oxígeno", "oxygen"),
    Q("¿Cuál es el río más caudaloso del mundo?", "Which river carries the most water in the world?", ["amazonas"], ["amazon"], "el Amazonas", "the Amazon"),
    Q("¿Cuántos minutos tiene un día?", "How many minutes are in a day?", ["1440", "mil cuatrocientos cuarenta"], ["1440"], "1440", "1,440"),
    Q("¿Cuál es el metal que es líquido a temperatura ambiente?", "Which metal is liquid at room temperature?", ["mercurio"], ["mercury"], "el mercurio", "mercury"),
    Q("¿Cuál es la estrella más cercana a la Tierra?", "What's the closest star to Earth?", ["sol", "el sol"], ["sun", "the sun"], "el Sol", "the Sun"),
    Q("¿Qué órgano bombea la sangre por el cuerpo?", "Which organ pumps blood through the body?", ["corazon"], ["heart"], "el corazón", "the heart"),
  ];
  const ADIVINANZAS = [
    Q("Oro parece, plata no es. ¿Qué es?", "What has keys but can't open locks?", ["platano", "banana", "banano", "cambur"], ["piano", "keyboard"], "el plátano", "a piano"),
    Q("Tiene dientes y no come, tiene cabeza y no es hombre. ¿Qué es?", "What gets wetter the more it dries?", ["ajo"], ["towel"], "el ajo", "a towel"),
    Q("Vuela sin alas, silba sin boca, pega sin manos y no se ve. ¿Qué es?", "What has hands but can't clap?", ["viento", "aire"], ["clock", "watch"], "el viento", "a clock"),
    Q("Cuanto más le quitas, más grande se hace. ¿Qué es?", "What has a neck but no head?", ["agujero", "hoyo", "hueco"], ["bottle"], "un agujero", "a bottle"),
    Q("Tengo agujas y no sé coser, tengo números y no sé leer. ¿Qué soy?", "The more you take, the more you leave behind. What are they?", ["reloj"], ["footsteps", "steps"], "el reloj", "footsteps"),
    Q("Sube llena y baja vacía; si no se apura, la sopa se enfría. ¿Qué es?", "What can you catch but not throw?", ["cuchara"], ["cold", "a cold"], "la cuchara", "a cold"),
    Q("Redondo, redondo, barril sin fondo. ¿Qué es?", "What has one eye but can't see?", ["anillo", "sortija"], ["needle"], "el anillo", "a needle"),
    Q("Blanca por dentro, verde por fuera; si quieres que te lo diga, espera. ¿Qué es?", "What goes up but never comes down?", ["pera"], ["age", "your age"], "la pera", "your age"),
    Q("Te la digo y no me entiendes, te la repito y no me comprendes. ¿Qué es?", "What has many teeth but can't bite?", ["tela"], ["comb"], "la tela", "a comb"),
    Q("Mientras más grande, menos se ve. ¿Qué es?", "What can travel around the world while staying in a corner?", ["oscuridad", "la oscuridad"], ["stamp", "a stamp"], "la oscuridad", "a stamp"),
  ];
  const DATOS = [
    ["Los pulpos tienen tres corazones.", "Octopuses have three hearts."],
    ["En Venus un día dura más que un año: tarda más en girar sobre sí mismo que en darle la vuelta al Sol.", "On Venus a day is longer than a year: it spins more slowly than it orbits the Sun."],
    ["Los flamencos son rosados por los pigmentos de lo que comen.", "Flamingos are pink because of pigments in the food they eat."],
    ["Un rayo es unas cinco veces más caliente que la superficie del Sol.", "A lightning bolt is about five times hotter than the surface of the Sun."],
    ["Las nutrias marinas a veces se toman de las manos al dormir para no separarse.", "Sea otters sometimes hold hands while sleeping so they don't drift apart."],
    ["Los tiburones existen desde antes que los árboles.", "Sharks have been around longer than trees."],
    ["Los koalas pueden dormir hasta unas 20 horas al día.", "Koalas can sleep around 20 hours a day."],
    ["La Gran Muralla China no se ve a simple vista desde la Luna.", "The Great Wall of China can't be seen with the naked eye from the Moon."],
    ["Las jirafas tienen las mismas vértebras en el cuello que nosotros: siete.", "Giraffes have the same number of neck vertebrae as humans: seven."],
    ["El sonido viaja unas cuatro veces más rápido en el agua que en el aire.", "Sound travels about four times faster in water than in air."],
    ["Saturno es tan poco denso que, en teoría, flotaría en una bañera gigante.", "Saturn is so light for its size that, in theory, it would float in a giant bathtub."],
    ["Los plátanos son un poquito radiactivos por el potasio que tienen. No pasa nada, es muy poco.", "Bananas are slightly radioactive because of their potassium. It's harmless."],
    ["Los pingüinos emperador pueden sumergirse a más de 500 metros de profundidad.", "Emperor penguins can dive deeper than 500 meters."],
    ["Las huellas de los astronautas en la Luna pueden durar millones de años, porque allá no hay viento.", "Astronaut footprints on the Moon can last millions of years, since there's no wind."],
    ["El ojo de un avestruz es más grande que su cerebro.", "An ostrich's eye is bigger than its brain."],
    ["Los colibríes pueden volar hacia atrás.", "Hummingbirds can fly backwards."],
    ["Los delfines duermen con la mitad del cerebro a la vez.", "Dolphins sleep with one half of their brain at a time."],
    ["Dentro de Júpiter cabrían más de mil trescientas Tierras.", "More than thirteen hundred Earths would fit inside Jupiter."],
    ["La luz del Sol tarda unos ocho minutos en llegar a la Tierra.", "Sunlight takes about eight minutes to reach Earth."],
    ["Los cuervos pueden usar herramientas y resolver acertijos.", "Crows can use tools and solve puzzles."],
    ["Una nube normal puede pesar cientos de toneladas.", "An ordinary cloud can weigh hundreds of tons."],
    ["Un adulto tiene 206 huesos, pero un bebé nace con alrededor de 300.", "An adult has 206 bones, but a baby is born with around 300."],
    ["Las estrellas de mar no tienen cerebro.", "Starfish don't have a brain."],
    ["Debajo de su pelaje blanco, los osos polares tienen la piel negra.", "Under their white fur, polar bears have black skin."],
    ["El océano Pacífico es más grande que toda la tierra firme del planeta junta.", "The Pacific Ocean is bigger than all of Earth's land put together."],
    ["Los gatos no pueden saborear lo dulce.", "Cats can't taste sweetness."],
    ["Los murciélagos son los únicos mamíferos que vuelan de verdad.", "Bats are the only mammals that can truly fly."],
    ["La Torre Eiffel puede crecer unos 15 centímetros en verano por el calor.", "The Eiffel Tower can grow about 15 centimeters in summer because of the heat."],
    ["Los pulpos pueden cambiar de color en menos de un segundo.", "Octopuses can change color in less than a second."],
    ["El corazón de una ballena azul puede pesar unos 180 kilos.", "A blue whale's heart can weigh about 180 kilograms."],
    ["El monte Everest sigue creciendo unos milímetros cada año.", "Mount Everest is still growing a few millimeters every year."],
    ["Una cucharadita de estrella de neutrones pesaría miles de millones de toneladas.", "A teaspoon of neutron star would weigh billions of tons."],
  ];
  const TEMAS = [
    [["espacio", "universo", "planeta", "planetas", "astronomia", "estrellas", "space", "universe", "planets", "astronomy"], ["venus", "saturn", "luna", "moon", "jupiter", "sol", "sun", "astronaut", "neutron"]],
    [["animales", "animal", "animals", "naturaleza", "nature"], ["pulpo", "flamenc", "nutria", "tiburon", "koala", "jirafa", "pinguino", "avestruz", "colibri", "delfin", "cuervo", "estrellas de mar", "oso", "gato", "murcielago", "ballena"]],
    [["mar", "oceano", "oceanos", "agua", "sea", "ocean", "water"], ["pulpo", "nutria", "tiburon", "delfin", "ballena", "pacifico", "estrellas de mar", "agua", "pinguino"]],
    [["cuerpo", "cuerpo humano", "humano", "humanos", "body", "human body"], ["huesos", "vertebras"]],
  ];
  /** Índices de los datos de ese tema; null si no conozco el tema (o no pidieron tema). */
  function deTema(tema) {
    const t = normalizar(tema || "").replace(/^(el|la|los|las) /, "").trim();
    if (!t) return null;
    const par = TEMAS.find(([nombres]) => nombres.includes(t) || nombres.some(n => t.startsWith(n)));
    if (!par) return null;
    return DATOS.map((d, i) => i).filter(i => { const d = normalizar(DATOS[i][0]); return par[1].some(c => d.includes(c)); });
  }
  let pendiente = null, ultimoDato = -1;
  const ms = () => ahora().getTime();
  function jugar(tipo, dato, p) {
    const e = en();
    switch (tipo) {
      case "moneda": { const cara = Math.random() < 0.5; return e ? (cara ? "Heads!" : "Tails!") : (cara ? "¡Cara!" : "¡Cruz!"); }
      case "dado": { const c = acotar(entero(dato) ?? 6, 2, 1000); const r = 1 + Math.floor(Math.random() * c); return e ? "You rolled a " + r + "." : "Salió un " + r + "."; }
      case "ppt": pendiente = { tipo: "ppt", pregunta: null, hasta: ms() + 60000 }; return e ? "Let's go! Say rock, paper or scissors." : "¡Va! Di piedra, papel o tijera.";
      case "trivia": { const q = aleatorio(TRIVIA); pendiente = { tipo: "trivia", pregunta: q, hasta: ms() + 90000 }; return e ? q.en : q.es; }
      case "adivinanza": { const q = aleatorio(ADIVINANZAS); pendiente = { tipo: "adivinanza", pregunta: q, hasta: ms() + 120000 }; return e ? q.en : q.es; }
      case "dato": { const tema = deTema(dato), op = tema && tema.length ? tema : DATOS.map((d, i) => i); let i; do { i = op[Math.floor(Math.random() * op.length)]; } while (i === ultimoDato && op.length > 1); ultimoDato = i; return e ? DATOS[i][1] : DATOS[i][0]; }
      default: return e ? "I can flip a coin, roll a die, play rock paper scissors, give you trivia, riddles or a fun fact. Which one?"
        : "Puedo lanzar una moneda, tirar un dado, jugar piedra, papel o tijera, hacerte trivia, adivinanzas o contarte un dato curioso. ¿Cuál quieres?";
    }
  }
  function responder(texto, p) {
    const pe = pendiente; if (!pe) return null;
    if (ms() > pe.hasta) { pendiente = null; return null; }
    const t = normalizar(texto), e = en();
    const rendirse = /^(no se|ni idea|me rindo|dime|dimelo|cual es|cual era|que es|i give up|i dont know|tell me|no idea)$/.test(t);
    if (pe.tipo === "ppt") {
      const yo = /\b(piedra|rock)\b/.test(t) ? 0 : /\b(papel|paper)\b/.test(t) ? 1 : /\b(tijeras?|scissors)\b/.test(t) ? 2 : -1;
      if (yo < 0) return null;
      pendiente = null;
      const ia = Math.floor(Math.random() * 3), nombres = e ? ["rock", "paper", "scissors"] : ["piedra", "papel", "tijera"];
      const base = e ? "I chose " + nombres[ia] + ". " : "Yo elegí " + nombres[ia] + ". ";
      const r = (yo - ia + 3) % 3;
      return base + (r === 0 ? (e ? "It's a tie!" : "¡Empate!") : r === 1 ? reaccion(p, true) : reaccion(p, false));
    }
    const q = pe.pregunta; if (!q) return null;
    const resp = e ? q.respEn : q.respEs, correcta = e ? q.decirEn : q.decirEs;
    const ok = resp.some(r => new RegExp("\\b" + escapar(r) + "\\b").test(t));
    if (!ok && !rendirse && t.split(" ").length > 6) return null;
    pendiente = null;
    if (ok) return reaccion(p, true) + (e ? " It's " + correcta + "." : " Es " + correcta + ".");
    if (rendirse) return e ? "The answer is " + correcta + "." : "La respuesta es " + correcta + ".";
    return (e ? "Not quite. " : "Casi. ") + (e ? "It's " + correcta + "." : "Era " + correcta + ".");
  }
  const cancelar = () => { pendiente = null; };
  const esperando = () => !!pendiente && ms() < pendiente.hasta;
  function reaccion(p, gano) {
    const e = en();
    const G1 = { ultron: ["Ganaste. Disfrútalo, no se repetirá.", "You won. Enjoy it, it won't happen again."], karen: ["¡Ganaste! ¡Sabía que podías!", "You won! I knew you could do it!"],
      edith: ["Victoria confirmada.", "Victory confirmed."], friday: ["¡Bien jugado, jefe!", "Nice one, boss!"], doom: ["Has vencido a Doom… esta vez.", "You have defeated Doom… this time."],
      pana: ["¡Ganaste, chamo! Burda de bueno.", "You won, bro!"], parcero: ["¡Ganó, parce! Qué bacano.", "You won, buddy!"] };
    const P1 = { ultron: ["Gané. Como era de esperarse.", "I win. As expected."], karen: ["Esta vez gané yo, ¡pero estuviste cerca!", "I won this time, but you were close!"],
      edith: ["Derrota registrada. Intenta de nuevo.", "Defeat registered. Try again."], friday: ["¡Te gané, jefe!", "Gotcha, boss!"], doom: ["Doom gana. Era inevitable.", "Doom wins. It was inevitable."],
      pana: ["¡Te gané, chamo!", "I won, bro!"], parcero: ["¡Le gané, parce!", "I won, buddy!"] };
    const x = (gano ? G1 : P1)[p.id] || (gano ? ["Bien jugado, señor.", "Well played, sir."] : ["Me temo que gané yo, señor.", "I'm afraid I win, sir."]);
    return e ? x[1] : x[0];
  }
  return { jugar, responder, cancelar, esperando, deTema };
})();

const Nucleo = { I, Donde, Control, Dia, Cuando, normalizar, numero, duracion, horaDelDia, analizar, Ingles, Diario, Calculos, Personalidades, Secretos, Comandos, Juegos,
  tr, en, usarAjustes, ajustes: () => AJ, ponerReloj: f => { RELOJ = f; }, ahora, conNombre, listoT, despiertoT, noSeT, saludoT, saludoHora, aleatorio, mayuscula,
  fechas: { soloFecha, masDias, aLas, diasEntre, diaSemana, masMeses } };
if (typeof module !== "undefined" && module.exports) module.exports = Nucleo; else G.Nucleo = Nucleo;
})(typeof globalThis !== "undefined" ? globalThis : this);
