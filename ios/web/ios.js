/* Jarvis para iPhone · puente entre la interfaz (index.html, la misma del teléfono Android), la lógica (nucleo.js)
   y lo nativo de iOS (Swift): voz, oídos, cerebro (Apple Intelligence o un modelo local), apps, linterna, música, avisos y calendario.
   La interfaz cree que habla con "JarvisNativo" como en Android; aquí ese objeto lo arma este archivo.
   Nace de mac.js: lo que cambia es lo propio del iPhone. */
(function () {
"use strict";
const NU = window.Nucleo;
const { I, Dia, Cuando, normalizar, tr, en, Personalidades, Juegos, Comandos, Secretos, Diario } = NU;
const VERSION = "1.0.0";
const TERMINOS_VERSION = 1;   // súbelo si los Términos cambian de forma importante: la app los vuelve a pedir
const INI = window.MAC_INICIO || {};

// ══════ Puente con Swift ══════
let sigId = 1;
const esperas = new Map();
function nativo(m, a = {}) {
  return new Promise(res => {
    const id = sigId++; esperas.set(id, res);
    try { window.webkit.messageHandlers.mac.postMessage({ id, m, a }); }
    catch (e) { esperas.delete(id); res({ error: "sin puente: " + e }); }
  });
}
function suelto(m, a = {}) { try { window.webkit.messageHandlers.mac.postMessage({ id: 0, m, a }); } catch (e) {} }
window.alMac = (id, r) => { const f = esperas.get(id); if (f) { esperas.delete(id); f(r || {}); } };
const emitir = o => { try { window.alEvento && window.alEvento(o); } catch (e) { console.error(e); } };
const estado = (e, detalle) => emitir(detalle ? { tipo: "estado", estado: e, detalle } : { tipo: "estado", estado: e });
const registro = (...x) => suelto("registro", { texto: x.map(v => typeof v === "string" ? v : JSON.stringify(v)).join(" ") });

// ══════ Lo que se guarda (ajustes y día a día) ══════
const AJ = Object.assign({
  personalidad: "jarvis", siempre: false, tipoVoz: "sistema", velocidad: 1, burbuja: false, idioma: "es-US", reconocimiento: "auto", palabraPropia: "",
  vozPorIA: {}, tema: "auto", appMensajes: "auto", appMusica: "auto", estilo: "hud", desbloqueadas: [], nombre: "", avatar: false, sencillo: false,
  anunciarLlamadas: false, leerMensajes: false, avisosBateria: false, sonidoIA: true, emergenciaNumero: "911", contactoConfianza: "", clima: true, ciudad: "",
  unidades: "auto", procesador: "auto", pocaMemoria: false, comandos: "[]", iniciarConSesion: false, ciudadCache: null,
  largoRespuesta: "normal", memoriaCharla: "normal", terminos: 0, terminosFecha: 0, cerebro: "auto",
}, INI.ajustes || {});
NU.usarAjustes(AJ);
const D = Object.assign({ avisos: [], sigId: 100, listas: {}, notas: [], recuerdos: [], gastos: [], lugares: [], rutinas: null }, INI.diario || {});
let guardarT = null;
function guardar() { clearTimeout(guardarT); guardarT = setTimeout(() => suelto("guardar", { estado: JSON.stringify({ ajustes: AJ, diario: D }) }), 250); }

// Lo que dice el sistema (se actualiza solo)
const SIS = { permisos: { microfono: false, voz: false, notificaciones_app: false, calendario: false }, cerebro: { disponible: false, motivo: "" },
  voces: [], bateria: null, ram: 4, nucleos: 0, modelo: "", version: "", locales: { modelos: [], motor: false }, ...(INI.sistema || {}) };
const terminosOk = () => (AJ.terminos || 0) >= TERMINOS_VERSION;
/** Largo de las respuestas y memoria de la charla (lo mismo que en el teléfono). */
const LARGO = { corta: { frases: "1 frase corta", max: 1 }, normal: { frases: "1 a 3 frases cortas", max: 3 }, larga: { frases: "hasta 6 frases", max: 6 } };
const TURNOS = { poca: 4, normal: 12, mucha: 24 };
const largo = () => LARGO[AJ.largoRespuesta] || LARGO.normal;
const turnosMax = () => TURNOS[AJ.memoriaCharla] || TURNOS.normal;
async function actualizarSistema() {
  const r = await nativo("sistema", { idioma: AJ.idioma });
  if (r && !r.error) { Object.assign(SIS, r); emitir({ tipo: "permisos", ...SIS.permisos }); }
}

/** Gama del iPhone por su RAM y cerebro recomendado. */
function gamaIPhone() {
  const ram = SIS.ram || 4;
  const g = ram < 5 ? ["basica", "gama básica"] : ram < 7 ? ["media", "gama media"] : ram < 11 ? ["alta", "gama alta"] : ["tope", "tope de gama"];
  const local = { basica: "cerebro_ligero", media: "cerebro_ligero", alta: "cerebro_mejor", tope: "cerebro_experto" }[g[0]];
  return { gama: g[0], gamaNombre: g[1], cerebro: SIS.cerebro.disponible || SIS.cerebro.motivo === "apagado" || SIS.cerebro.motivo === "descargando" ? "cerebro_apple" : local, local };
}
const modelosLocales = () => (SIS.locales && SIS.locales.modelos) || [];
const localListo = id => modelosLocales().some(m => m.id === id && m.listo);
/** El cerebro que se usa: el elegido si está listo; si no, Apple Intelligence; si no, el local más grande listo. */
function cerebroActivo() {
  const e = AJ.cerebro;
  if (e === "cerebro_apple" && SIS.cerebro.disponible) return "cerebro_apple";
  if (e && e !== "auto" && localListo(e)) return e;
  if (SIS.cerebro.disponible) return "cerebro_apple";
  const ram = SIS.ram || 4;
  const l = modelosLocales().filter(m => m.listo).sort((a, b) => b.mb - a.mb);
  return (l.find(m => ram >= (m.ramMinima || 0)) || l[0] || {}).id || "";
}
const cerebroListo = () => !!cerebroActivo();
function ajustesJson() {
  const p = Personalidades.actual();
  return Object.assign({}, AJ, { personalidad: p.id, palabra: AJ.palabraPropia || p.id, vozSistema: (AJ.vozPorIA || {})[p.id] || "",
    secretas: Personalidades.bloqueadas().length, comandos: undefined, vozPorIA: undefined, ciudadCache: undefined,
    terminosOk: terminosOk(), terminosVersion: TERMINOS_VERSION,
    equipo: Object.assign({ ram: SIS.ram || 0, nucleos: SIS.nucleos || 0, modelo: SIS.modelo || "iPhone", chip: "", procesador: "auto", hilos: 0, soltar: false, hilosUsados: 0, soltando: false }, gamaIPhone()) });
}
const avisarAjustes = () => emitir(Object.assign({ tipo: "ajustes" }, ajustesJson()));

// ══════ Fechas y horas dichas ══════
const F = NU.fechas;
function horaDicha(h, m) {
  if (en()) { const hh = h % 12 === 0 ? 12 : h % 12; return hh + (m ? ":" + String(m).padStart(2, "0") : "") + (h < 12 ? " a.m." : " p.m."); }
  const hh = h % 12 === 0 ? 12 : h % 12;
  const parte = h <= 5 ? "de la madrugada" : h <= 11 ? "de la mañana" : h <= 18 ? "de la tarde" : "de la noche";
  const min = m === 0 ? "" : m === 15 ? " y cuarto" : m === 30 ? " y media" : " y " + m;
  return (hh === 1 ? "la 1" : "las " + hh) + min + " " + parte;
}
const DIAS_ES = ["domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"], DIAS_EN = ["Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"];
const MESES_ES = ["enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"];
const MESES_EN = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"];
function diaDicho(d) {
  const n = F.diasEntre(NU.ahora(), d);
  if (n === 0) return tr("hoy", "today"); if (n === 1) return tr("mañana", "tomorrow"); if (n === 2) return tr("pasado mañana", "the day after tomorrow");
  if (n >= 3 && n <= 6) return en() ? "on " + DIAS_EN[d.getDay()] : "el " + DIAS_ES[d.getDay()];
  return en() ? "on " + MESES_EN[d.getMonth()] + " " + d.getDate() : "el " + d.getDate() + " de " + MESES_ES[d.getMonth()];
}
const cuandoDicho = d => en() ? diaDicho(d) + " at " + horaDicha(d.getHours(), d.getMinutes()) : diaDicho(d) + " a " + horaDicha(d.getHours(), d.getMinutes());
function duracionTexto(seg) {
  const h = Math.floor(seg / 3600), m = Math.floor((seg % 3600) / 60), s = seg % 60;
  if (en()) return [h ? h + " hour" + (h > 1 ? "s" : "") : null, m ? m + " minute" + (m > 1 ? "s" : "") : null, s ? s + " second" + (s > 1 ? "s" : "") : null].filter(Boolean).join(" and ");
  return [h ? h + (h === 1 ? " hora" : " horas") : null, m ? m + (m === 1 ? " minuto" : " minutos") : null, s ? s + (s === 1 ? " segundo" : " segundos") : null].filter(Boolean).join(" y ");
}
function restante(ms) {
  const s = Math.max(0, Math.floor(ms / 1000));
  if (s < 60) return en() ? s + " seconds" : s + " segundos";
  const h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60), ss = s % 60;
  return duracionTexto(h * 3600 + m * 60 + (h === 0 && m < 5 ? ss : 0));
}
const enumerar = l => l.length === 0 ? "" : l.length === 1 ? l[0] : l.slice(0, -1).join(", ") + tr(" y ", " and ") + l[l.length - 1];
const coincide = (a, b) => { const x = normalizar(a), y = normalizar(b); return !!y && (x.includes(y) || (y.includes(x) && !!x)); };
const dinero = v => NU.Calculos.dinero(v, en());

// ══════ Memoria (lo de tu día a día, solo en este iPhone) ══════
const Memoria = {
  avisos: () => [...D.avisos].sort((a, b) => a.cuando - b.cuando),
  agregarAviso(tipo, texto, cuando) { const id = ++D.sigId; const a = { id, tipo, texto, cuando, creado: Date.now() }; D.avisos.push(a); guardar(); return a; },
  quitarAviso(id) { D.avisos = D.avisos.filter(a => a.id !== id); guardar(); },
  rutinasPorDefecto: () => en() ? [
      { frase: "good morning", pasos: ["saluda", "what time is it", "daily briefing", "weather today"], bt: "", activa: true },
      { frase: "good night", pasos: ["saluda", "what do i have tomorrow"], bt: "", activa: true },
      { frase: "music mode", pasos: ["play music", "volume to 60"], bt: "", activa: true }]
    : [{ frase: "buenos días", pasos: ["saluda", "qué hora es", "resumen del día", "clima de hoy"], bt: "", activa: true },
      { frase: "buenas noches", pasos: ["saluda", "qué tengo mañana"], bt: "", activa: true },
      { frase: "modo música", pasos: ["pon música", "sube el volumen al 60"], bt: "", activa: true }],
  rutinas: () => D.rutinas || Memoria.rutinasPorDefecto(),
  rutinaDe(texto) {
    const n = normalizar(texto).replace(/^(activa |inicia |pon |empieza |start |run )?(la |el |mi )?(rutina )?/, "").trim();
    if (!n) return null;
    return Memoria.rutinas().find(r => r.activa !== false && r.pasos && r.pasos.length && normalizar(r.frase) === n) || null;
  },
  VACIAS: new Set(["de", "del", "la", "el", "los", "las", "lo", "que", "en", "y", "a", "al", "un", "una", "unos", "unas", "mi", "mis", "me", "te", "tu", "su", "se", "es", "son", "esta",
    "donde", "cual", "cuales", "como", "cuando", "quien", "dije", "dijiste", "sobre", "acuerdas", "recuerdas", "por", "para", "con", "o", "what", "where", "did", "i", "the", "my", "an",
    "is", "are", "of", "to", "in", "on", "you", "tell", "told", "about", "remember", "do", "it", "that"]),
  raices: t => new Set(normalizar(t).split(" ").filter(w => w.length > 1 && !Memoria.VACIAS.has(w)).map(w => w.length > 5 ? w.slice(0, 5) : w)),
  buscarRecuerdo(pregunta) {
    const q = Memoria.raices(pregunta); if (!q.size) return null;
    let mejor = null;
    D.recuerdos.forEach((r, i) => { const n = [...Memoria.raices(r.texto)].filter(x => q.has(x)).length; if (n > 0 && (!mejor || n > mejor[1] || (n === mejor[1] && i > mejor[2]))) mejor = [r, n, i]; });
    return mejor ? [mejor[0], mejor[1]] : null;
  },
  lugar(dicho) {
    const base = t => normalizar(t).replace(/^((a|al|a la|a el|la|el|mi|my|the|to|hasta|hacia) )+/, "").trim();
    const b = base(dicho); if (!b) return null;
    return D.lugares.find(l => base(l.nombre) === b) || D.lugares.find(l => { const n = base(l.nombre); return n.length >= 3 && (b === n + " de " + n || (b.startsWith(n + " ") && b.split(" ").length <= 2)); }) || null;
  },
  json() {
    return { ahora: Date.now(), avisos: Memoria.avisos(), listas: D.listas, notas: [...D.notas].reverse(), recuerdos: [...D.recuerdos].reverse(),
      gastos: [...D.gastos].reverse().slice(0, 100), lugares: D.lugares, rutinas: Memoria.rutinas() };
  },
};

// ══════ Avisos: recordatorios, temporizadores y alarmas (los programa iOS) ══════
function programarAviso(a) {
  const p = Personalidades.actual();
  const titulo = a.tipo === "temporizador" ? tr("Temporizador", "Timer") + (a.texto ? " · " + a.texto : "") : a.tipo === "alarma" ? tr("Alarma", "Alarm") : tr("Recordatorio", "Reminder");
  const cuerpo = a.tipo === "temporizador" ? tr("¡Se acabó el tiempo!", "Time's up!") : (a.texto || (a.tipo === "alarma" ? tr("Es la hora.", "It's time.") : tr("Tienes algo pendiente.", "You have something pending.")));
  suelto("avisoProgramar", { id: a.id, cuando: a.cuando, titulo: p.nombre + " · " + titulo, texto: cuerpo, tipo: a.tipo });
}
function cancelarAviso(id) { Memoria.quitarAviso(id); suelto("avisoCancelar", { id }); emitir({ tipo: "diario" }); }
function avisoLlego(id) {
  const a = D.avisos.find(x => x.id === id); if (!a) return;
  Memoria.quitarAviso(id); emitir({ tipo: "diario" });
  const p = Personalidades.actual();
  const nom = NU.conNombre(en() ? "sir" : "señor");
  let t;
  if (a.tipo === "temporizador") t = a.texto ? tr("Se acabó el temporizador de " + a.texto + ".", "The " + a.texto + " timer is done.") : tr("Se acabó el tiempo.", "Time's up.");
  else if (a.tipo === "alarma") t = tr("Es la hora" + (a.texto ? ": " + a.texto : "") + ".", "It's time" + (a.texto ? ": " + a.texto : "") + ".");
  else t = tr("Te recuerdo: ", "Reminder: ") + (a.texto || tr("tenías algo pendiente", "you had something pending")) + ".";
  if (p.id === "jarvis" || p.id === "friday") t = (p.id === "jarvis" ? (AJ.nombre || nom) : (AJ.nombre || tr("Jefe", "Boss"))) + ", " + t[0].toLowerCase() + t.slice(1);
  Asistente.anunciar(t);
}

// ══════ Voz (sale por las voces del iPhone) ══════
let colaHabla = Promise.resolve(), hablando = 0, generacion = 0;
function vozDe(p, idioma) {
  return { idioma: idioma || AJ.idioma, femenina: p.femenina, tono: p.tono, ritmo: p.ritmo * (+AJ.velocidad || 1), voz: idioma ? "" : ((AJ.vozPorIA || {})[p.id] || ""), ia: p.id };
}
function decir(texto, idioma) {
  const g = generacion;
  const t = limpiarParaHablar(texto); if (!t) return colaHabla;
  colaHabla = colaHabla.then(async () => {
    if (g !== generacion) return;
    hablando++; estado("hablando");
    try { await nativo("hablar", Object.assign({ texto: t }, vozDe(Personalidades.actual(), idioma))); }
    finally { hablando--; }
  });
  return colaHabla;
}
function callar() { generacion++; colaHabla = Promise.resolve(); suelto("callar"); }
function limpiarParaHablar(t) {
  return String(t || "").replace(/\\n|\\t/g, " ").replace(/[*_#`>]+/g, "").replace(/[\u{1F000}-\u{1FAFF}\u{2600}-\u{27BF}\u{2B00}-\u{2BFF}\u{FE0F}\u{200D}]/gu, "")
    .replace(/https?:\/\/\S+/g, tr("el enlace", "the link")).replace(/\s+/g, " ").trim();
}

// ══════ Cerebro: Apple Intelligence o un modelo local (en tu iPhone, sin internet) ══════
let turnosCerebro = 0, claveCerebro = "";
function instrucciones(p) {
  const idioma = AJ.idioma.startsWith("en") ? "inglés" : AJ.idioma.startsWith("pt") ? "portugués" : AJ.idioma.startsWith("fr") ? "francés" : AJ.idioma.startsWith("it") ? "italiano" : AJ.idioma.startsWith("de") ? "alemán" : "español";
  const ya = NU.ahora(), h = ya.getHours();
  const parte = h >= 5 && h <= 11 ? "la mañana" : h <= 18 && h >= 12 ? "la tarde" : "la noche";
  const hoy = DIAS_ES[ya.getDay()] + " " + ya.getDate() + " de " + MESES_ES[ya.getMonth()] + " de " + ya.getFullYear();
  return p.instrucciones + " Te llamas " + p.nombre + ". Eres un asistente de voz dentro de un iPhone. Hoy es " + hoy + ". " +
    "Responde en el idioma en que te hablen (normalmente " + idioma + "), en " + largo().frases + " naturales para decirse en voz alta: sin listas, sin emojis, sin markdown. " +
    "No digas tu propio nombre al final. No puedes ver la pantalla ni la cámara, ni crear imágenes: si te lo piden, dilo. Si no sabes algo, dilo con honestidad; no inventes datos." +
    (AJ.nombre ? " El usuario se llama " + AJ.nombre + "; llámalo así de vez en cuando." : " No sabes cómo se llama el usuario: no le inventes un nombre.") +
    " Ahora es de " + parte + " (son las " + h + ":" + String(ya.getMinutes()).padStart(2, "0") + "). Si saludas, saluda según eso.";
}
let pedidosCerebro = new Map(), sigCerebro = 1;
/** Pregunta al cerebro. alFrase recibe cada frase completa en cuanto está (para empezar a hablar antes). */
async function preguntarCerebro(texto, p, alFrase, sistemaPropio) {
  const h = NU.ahora().getHours(), franja = h >= 5 && h <= 11 ? 0 : h <= 18 && h >= 12 ? 1 : 2;
  const clave = sistemaPropio ? "suelto-" + Date.now() : [p.id, AJ.idioma, AJ.nombre, franja, AJ.largoRespuesta].join("|");
  const nueva = clave !== claveCerebro || turnosCerebro >= turnosMax();
  if (!sistemaPropio) { if (nueva) { claveCerebro = clave; turnosCerebro = 0; } turnosCerebro++; }
  const id = sigCerebro++;
  let dicho = 0;
  const partir = (txt, final) => {
    if (!alFrase) return;
    const resto = txt.slice(dicho);
    const rx = /[^.!?…]*[.!?…]+(?=\s|$)/g; let m, hasta = 0;
    while ((m = rx.exec(resto))) { const f = resto.slice(hasta, m.index + m[0].length).trim(); if (f.length >= 12 || (final && f)) { alFrase(f); hasta = m.index + m[0].length; } }
    if (final && resto.slice(hasta).trim()) { alFrase(resto.slice(hasta).trim()); hasta = resto.length; }
    dicho += hasta;
  };
  pedidosCerebro.set(id, t => partir(limpiarRespuesta(t), false));
  const activo = cerebroActivo();
  const tokens = { corta: 120, normal: 320, larga: 640 }[AJ.largoRespuesta] || 320;
  const r = await nativo("cerebro", { id, texto, sistema: sistemaPropio || instrucciones(p), clave: sistemaPropio ? clave : claveCerebro, nueva: !!sistemaPropio || nueva,
    motor: activo === "cerebro_apple" ? "apple" : "local", preferido: activo, tokens });
  pedidosCerebro.delete(id);
  if (r.error) return { error: r.error, codigo: r.codigo };
  const final = limpiarRespuesta(r.texto || "");
  partir(final, true);
  return { texto: final };
}
function limpiarRespuesta(t) {
  return String(t || "").replace(/\*\*?|__|#+ /g, "").replace(/^\s*[-•]\s+/gm, "").replace(/[\u{1F000}-\u{1FAFF}\u{2600}-\u{27BF}\u{FE0F}\u{200D}]/gu, "").replace(/\n+/g, " ").replace(/\s+/g, " ").trim();
}
const olvidarCerebro = () => { claveCerebro = ""; turnosCerebro = 0; suelto("cerebroOlvidar"); };
function sinCerebro() {
  const m = SIS.cerebro.motivo;
  if (m === "no_compatible" || !m) return tr("Para platicar de todo necesito un cerebro. Este iPhone no tiene Apple Intelligence, pero puedes bajar un cerebro local en Panel › Módulos: funciona sin internet.", "To chat about anything I need a brain. This iPhone has no Apple Intelligence, but you can download a local brain in Panel › Modules: it works offline.");
  if (m === "apagado") return tr("Para platicar uso Apple Intelligence, pero está apagado. Actívalo en Ajustes › Apple Intelligence y Siri, o baja un cerebro local en Panel › Módulos.", "I chat using Apple Intelligence, but it's off. Turn it on in Settings › Apple Intelligence & Siri, or download a local brain in Panel › Modules.");
  if (m === "descargando") return tr("Apple Intelligence todavía se está descargando en tu iPhone. En un rato ya podemos platicar.", "Apple Intelligence is still downloading on your iPhone. We can chat soon.");
  return tr("Para platicar de todo necesito Apple Intelligence o un cerebro local. Bájalo en Panel › Módulos.", "To chat about anything I need Apple Intelligence or a local brain. Download one in Panel › Modules.");
}

// ══════ Clima (Open-Meteo, gratis) ══════
async function obtenerJSON(url) {
  try { const r = await fetch(url); if (r.ok) return await r.json(); } catch (e) {}
  const r = await nativo("obtener", { url }); if (r.error) throw new Error(r.error); return JSON.parse(r.texto);
}
async function clima(dia, lluvia) {
  if (!AJ.clima) return tr("El clima está apagado. Actívalo en Panel › Tú y tu día › Clima.", "Weather is off. Turn it on in Panel › You & your day › Weather.");
  if (!AJ.ciudad) return tr("Dime tu ciudad para el clima: escríbela en Panel › Tú y tu día.", "Tell me your city for the weather: type it in Panel › You & your day.");
  try {
    let lg = AJ.ciudadCache && AJ.ciudadCache.ciudad === AJ.ciudad ? AJ.ciudadCache : null;
    if (!lg) {
      const g = await obtenerJSON("https://geocoding-api.open-meteo.com/v1/search?count=1&language=" + (en() ? "en" : "es") + "&name=" + encodeURIComponent(AJ.ciudad));
      const o = g.results && g.results[0]; if (!o) return tr("No encontré la ciudad «" + AJ.ciudad + "».", "I couldn't find «" + AJ.ciudad + "».");
      lg = AJ.ciudadCache = { ciudad: AJ.ciudad, lat: o.latitude, lon: o.longitude, nombre: o.name, pais: o.country_code || "" }; guardar();
    }
    const f = AJ.unidades === "f" || (AJ.unidades === "auto" && ["US", "LR", "MM", "BS", "BZ", "KY", "PW"].includes(String(lg.pais).toUpperCase()));
    const r = await obtenerJSON("https://api.open-meteo.com/v1/forecast?latitude=" + lg.lat + "&longitude=" + lg.lon + "&current=temperature_2m,weather_code&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=3" + (f ? "&temperature_unit=fahrenheit" : ""));
    const d = r.daily, max = Math.round(d.temperature_2m_max[dia]), min = Math.round(d.temperature_2m_min[dia]), prob = (d.precipitation_probability_max || [])[dia] || 0, code = d.weather_code[dia];
    const cielo = c => c === 0 ? tr("cielo despejado", "clear skies") : c <= 2 ? tr("algo nublado", "partly cloudy") : c === 3 ? tr("nublado", "overcast") : [45, 48].includes(c) ? tr("con neblina", "foggy")
      : c >= 51 && c <= 57 ? tr("llovizna", "drizzle") : (c >= 61 && c <= 67) || (c >= 80 && c <= 82) ? tr("lluvia", "rain") : (c >= 71 && c <= 77) || c === 85 || c === 86 ? tr("nieve", "snow") : c >= 95 ? tr("tormentas", "thunderstorms") : tr("tiempo variable", "mixed weather");
    const cuando = dia === 0 ? tr("Hoy", "Today") : dia === 1 ? tr("Mañana", "Tomorrow") : tr("Pasado mañana", "The day after tomorrow");
    const ya = dia === 0 && r.current ? tr(" Ahora hace " + Math.round(r.current.temperature_2m) + " grados.", " It's " + Math.round(r.current.temperature_2m) + " degrees right now.") : "";
    const ll = prob >= 60 ? tr(" Probabilidad de lluvia de " + prob + " por ciento: lleva paraguas.", " " + prob + " percent chance of rain: take an umbrella.")
      : prob >= 30 ? tr(" Puede llover, " + prob + " por ciento.", " It might rain, " + prob + " percent.") : lluvia ? tr(" No parece que vaya a llover.", " It doesn't look like rain.") : "";
    return tr(cuando + " en " + lg.nombre + ": " + cielo(code) + ", máxima de " + max + " y mínima de " + min + "." + ya + ll,
      cuando + " in " + lg.nombre + ": " + cielo(code) + ", high of " + max + " and low of " + min + "." + ya + ll);
  } catch (e) { return tr("No pude ver el clima. Revisa tu internet.", "I couldn't get the weather. Check your internet."); }
}

// ══════ Lo que hace cada orden (como Cerebro.kt + Diarias.kt, versión iPhone) ══════
const R = (texto, ok = true, accion = "", extra = {}) => Object.assign({ texto, ok, accion }, extra);
let recordarPendiente = null;
const AYUDA = "En tu iPhone abro apps y páginas, llamo y dejo mensajes listos, prendo la linterna, controlo la música, el volumen y el brillo, te digo la hora, la batería y el clima. Para tu día: recordatorios («recuérdame mañana a las 8 llamar al doctor»), " +
  "temporizadores con nombre («temporizador del arroz de 15 minutos»), alarmas, listas («agrega leche a la lista del súper»), notas, «recuerda que estacioné en el nivel 3», gastos, tu calendario y rutinas como «buenos días». " +
  "También cuentas y conversiones, traducciones, juegos y datos curiosos. Copia un texto y di «resúmelo». Y con Apple Intelligence o un cerebro local platicamos de lo que quieras. Para hablarme, toca el orbe.";
const AYUDA_EN = "On your iPhone I open apps and websites, make calls, prepare messages, turn on the flashlight, control music, volume and brightness, and tell you the time, battery and weather. For your day: reminders, named timers, alarms, lists, notes, «remember that…», expenses, " +
  "your calendar and routines like «good morning». Also math and conversions, translations, games and fun facts. Copy some text and say «summarize it». And with Apple Intelligence or a local brain we can chat about anything. Tap the orb to talk to me.";
const SOLO_TELEFONO = () => tr("Eso lo hago en Android; en el iPhone Apple no me deja.", "I do that on Android; Apple doesn't allow it on iPhone.");

async function procesar(texto, alFrase, enRutina = false) {
  if (!enRutina) { const s = Secretos.revisar(texto); if (s) { AJ.personalidad = s.id; olvidarCerebro(); guardar(); return R(tr(s.saludoDesbloqueo, s.saludoCambioEn), true, "desbloqueo"); } }
  const p = Personalidades.actual();
  if (!enRutina) {
    const ru = Memoria.rutinaDe(texto);
    if (ru) {
      const partes = [];
      for (const paso of ru.pasos) {
        let dicho = "";
        if (["saluda", "saludo", "greet", "say hello"].includes(normalizar(paso))) dicho = NU.saludoHora(p);
        else { try { const r = await procesar(paso, null, true); dicho = r.ok ? r.texto : ""; } catch (e) { dicho = ""; } }
        if (dicho) partes.push(dicho);
      }
      return R(partes.join(" ") || NU.listoT(p), true, "rutina");
    }
  }
  const listo = NU.listoT(p);
  if (!enRutina) { const c = completarCuando(texto); if (c) return R(c, true, "diario"); }
  const orden = Comandos.frase(texto) || texto;
  const i = NU.analizar(orden);
  if (Juegos.esperando()) { if (i.tipo === "Charla") { const j = Juegos.responder(orden, p); if (j) return R(j, true, "juego"); } else Juegos.cancelar(); }
  switch (i.tipo) {
    case "Linterna": { const r = await nativo("linterna", { encender: i.encender }); SIS.linterna = !r.error && i.encender;
      return r.error ? R(tr("Este iPhone no tiene linterna.", "This iPhone has no flashlight."), false) : R(i.encender ? tr("Linterna encendida.", "Flashlight on.") : tr("Linterna apagada.", "Flashlight off."), true, "linterna"); }
    case "Volumen": { const r = await nativo("volumen", i); return r.error ? R(tr("No pude cambiar el volumen.", "I couldn't change the volume."), false) : R(i.silencio ? tr("Silenciado.", "Muted.") : tr("Volumen al " + r.nivel + " por ciento.", "Volume at " + r.nivel + " percent."), true, "volumen"); }
    case "Brillo": { if (i.automatico) return R(tr("El brillo automático lo cambias en Ajustes › Accesibilidad › Pantalla y tamaño del texto.", "Auto-brightness is in Settings › Accessibility › Display & Text Size."), false);
      const r = await nativo("brillo", i); return r.error ? R(tr("No pude cambiar el brillo.", "I couldn't change the brightness."), false) : R(tr("Brillo al " + r.nivel + " por ciento.", "Brightness at " + r.nivel + " percent."), true, "brillo"); }
    case "Hora": { const a = NU.ahora(), h = a.getHours(), m = a.getMinutes(); if (en()) return R("It's " + horaDicha(h, m) + ".");
      const hh = h % 12 === 0 ? 12 : h % 12, parte = h <= 5 ? "de la madrugada" : h <= 11 ? "de la mañana" : h <= 18 ? "de la tarde" : "de la noche";
      const min = m === 0 ? "en punto" : m === 15 ? "y cuarto" : m === 30 ? "y media" : "y " + m; return R((hh === 1 ? "Es la una " : "Son las " + hh + " ") + min + " " + parte + "."); }
    case "Fecha": { const a = NU.ahora(); return R(en() ? "Today is " + DIAS_EN[a.getDay()] + ", " + MESES_EN[a.getMonth()] + " " + a.getDate() + ", " + a.getFullYear() + "."
      : "Hoy es " + DIAS_ES[a.getDay()] + " " + a.getDate() + " de " + MESES_ES[a.getMonth()] + " de " + a.getFullYear() + "."); }
    case "Bateria": { const b = await nativo("bateria"); if (!b || b.nivel == null) return R(tr("No pude leer la batería.", "I couldn't read the battery."), false);
      return R(tr("Tienes " + b.nivel + " por ciento de batería" + (b.cargando ? ", y se está cargando." : "."), "You have " + b.nivel + " percent battery" + (b.cargando ? ", and it's charging." : "."))); }
    case "Temporizador": return R(listo + " " + temporizador(i.segundos, i.mensaje), true, "diario");
    case "Alarma": return R(listo + " " + alarma(i.hora, i.minuto, i.mensaje), true, "diario");
    case "AbrirApp": return abrirApp(i.nombre);
    case "Llamar": return llamar(i.quien);
    case "Mensaje": return mensaje(i.quien, i.texto, i.via);
    case "Reproducir": return reproducir(i);
    case "Buscar": return buscar(i.consulta, i.donde);
    case "Musica": { const r = await nativo("musica", { control: i.control, app: AJ.appMusica }); if (r.error) return R(tr("No encontré una app de música abierta. Abre Música o Spotify.", "I couldn't find a music app. Open Music or Spotify."), false);
      return R({ PAUSA: tr("Pausado.", "Paused."), SEGUIR: tr("Dale.", "Playing."), SIGUIENTE: tr("Siguiente.", "Next."), ANTERIOR: tr("Anterior.", "Previous.") }[i.control], true, "musica"); }
    case "Notificaciones": return R(SOLO_TELEFONO(), false);
    case "Ayuda": return R(tr(AYUDA, AYUDA_EN));
    case "Silenciar": AJ.siempre = false; guardar(); suelto("vigilia", { activa: false }); return R(tr("Me quedo en silencio. Toca el orbe cuando me necesites.", "Going quiet. Tap the orb when you need me."), true, "silenciar");
    case "Olvidar": olvidarCerebro(); return R(tr("Listo, empezamos de cero.", "Done, fresh start."));
    case "CambiarIA": AJ.personalidad = i.id; olvidarCerebro(); guardar(); return R(NU.saludoT(Personalidades.porId(i.id)), true, "cambio_ia");
    case "Camara": return R(tr("Abre la cámara desde la pantalla bloqueada o el Centro de control: Apple no deja que otra app la abra.", "Open the camera from the Lock Screen or Control Center: Apple doesn't let other apps open it."), false);
    case "CambiarIdioma": AJ.idioma = i.codigo; olvidarCerebro(); guardar();
      return R({ en: "Done, I'll speak English from now on.", pt: "Pronto, agora falo português.", fr: "C'est fait, je parle français maintenant.", it: "Fatto, ora parlo italiano.", de: "Erledigt, ich spreche jetzt Deutsch." }[i.codigo.slice(0, 2)] || "Listo, ahora te hablo en español.", true, "ajustes");
    case "Recordatorio": return R(recordatorio(i.texto, i.cuando), true, "diario");
    case "PedirCuando": recordarPendiente = [i.texto, Date.now() + 90000];
      return R(tr("¿Cuándo te recuerdo «" + i.texto + "»? Por ejemplo: «mañana a las 9» o «en 2 horas».", "When should I remind you to " + i.texto + "? For example: «tomorrow at 9» or «in 2 hours»."));
    case "VerRecordatorios": return R(verRecordatorios());
    case "CancelarRecordatorio": return R(cancelarRecordatorio(i.texto), true, "diario");
    case "CuantoFalta": return R(cuantoFalta(i.nombre));
    case "CancelarTemporizador": return R(cancelarTemporizador(i.nombre), true, "diario");
    case "ListaAgregar": return R(listaAgregar(i.lista, i.cosas), true, "diario");
    case "ListaVer": return R(listaVer(i.lista));
    case "ListaQuitar": return R(listaQuitar(i.lista, i.cosas), true, "diario");
    case "ListaBorrar": return R(listaBorrar(i.lista), true, "diario");
    case "Nota": D.notas.push({ texto: i.texto, t: Date.now() }); guardar(); return R(tr("Anotado: " + i.texto + ".", "Noted: " + i.texto + "."), true, "diario");
    case "VerNotas": { const l = D.notas; if (!l.length) return R(tr("No tienes notas. Di «anota que…».", "No notes yet. Say «take a note…»."));
      return R(tr("Tus notas: ", "Your notes: ") + l.slice(-5).reverse().map(x => x.texto).join(". ") + "." + (l.length > 5 ? tr(" Las demás están en el Panel.", " The rest are in the Panel.") : "")); }
    case "BorrarNotas": D.notas = []; guardar(); return R(tr("Borré todas tus notas.", "All notes deleted."), true, "diario");
    case "Recordar": D.recuerdos.push({ texto: i.texto, t: Date.now() }); guardar(); return R(tr("Lo recordaré: " + i.texto + ".", "I'll remember that: " + i.texto + "."), true, "diario");
    case "BuscarRecuerdo": {
      if (i.texto === "*") { const l = D.recuerdos; if (!l.length) return R(tr("Todavía no me has pedido que recuerde nada. Di «recuerda que…».", "You haven't asked me to remember anything yet. Say «remember that…»."));
        return R(tr("Me pediste recordar: ", "You asked me to remember: ") + l.slice(-5).reverse().map(x => x.texto).join(". ") + "."); }
      const r = Memoria.buscarRecuerdo(i.texto); return R(r ? tr("Me dijiste: " + r[0].texto + ".", "You told me: " + r[0].texto + ".") : tr("No me has dicho nada sobre eso.", "You haven't told me anything about that.")); }
    case "OlvidarRecuerdo": {
      if (i.texto === "*") { D.recuerdos = []; guardar(); return R(tr("Listo, olvidé todo lo que me pediste recordar.", "Done, I forgot everything you asked me to remember."), true, "diario"); }
      const r = Memoria.buscarRecuerdo(i.texto); if (!r) return R(tr("No tenía nada sobre eso.", "I had nothing about that."));
      D.recuerdos = D.recuerdos.filter(x => x !== r[0]); guardar(); return R(tr("Olvidado: " + r[0].texto + ".", "Forgotten: " + r[0].texto + "."), true, "diario"); }
    case "Gasto": return R(gasto(i.monto, i.concepto), true, "diario");
    case "VerGastos": return R(verGastos(i.periodo, i.concepto));
    case "BorrarGastos": D.gastos = []; guardar(); return R(tr("Borré tus gastos.", "Expenses cleared."), true, "diario");
    case "Agenda": return agenda(i.dia);
    case "AgendarEvento": return agendar(i.titulo, i.dia, i.hora, i.minuto);
    case "ResumenDia": return R(await resumenDia());
    case "AjusteSistema": return ajusteSistema(i.que, i.encender, enRutina);
    case "Emergencia": { const n = String(AJ.emergenciaNumero || "911").replace(/[^0-9+]/g, ""); suelto("abrirURL", { url: "tel:" + n });
      return R(tr("Llamando al " + n + ".", "Calling " + n + "."), true, "emergencia"); }
    case "DondeEstas": suelto("sonido", { veces: 3 }); suelto("vibrar");
      return R(NU.conNombre({ ultron: tr("Aquí. En tu iPhone, como siempre.", "Here. On your iPhone, as always."), karen: tr("¡Aquí estoy, en tu iPhone!", "Here I am, on your iPhone!"), edith: tr("Ubicación: tu iPhone. Emitiendo señal.", "Location: your iPhone. Emitting signal."),
        doom: tr("Doom está aquí. Doom siempre está aquí.", "Doom is here. Doom is always here."), pana: tr("¡Epa, aquí estoy, chamo!", "Over here, bro!"), parcero: tr("¡Acá estoy, parce!", "Over here, buddy!"),
        friday: tr("¡Aquí, jefe!", "Over here, boss!") }[p.id] || tr("Aquí estoy, señor.", "Over here, sir.")));
    case "LeerMensajesEnVoz": case "LeerMensajeDe": case "Responder": case "Contestar": case "Colgar": return R(SOLO_TELEFONO(), false);
    case "CambiarNombre": AJ.nombre = i.nombre; olvidarCerebro(); guardar();
      return R({ ultron: tr(i.nombre + ". Lo recordaré, aunque no prometo que me importe.", i.nombre + ". I'll remember it, though I won't promise to care."), karen: tr("¡Qué bonito nombre, " + i.nombre + "! Así te llamaré.", "What a lovely name, " + i.nombre + "! I'll call you that."),
        edith: tr("Identidad registrada: " + i.nombre + ".", "Identity registered: " + i.nombre + "."), doom: tr("Doom recordará tu nombre, " + i.nombre + ". Siéntete honrado.", "Doom will remember your name, " + i.nombre + ". Be honored."),
        pana: tr("¡Listo, " + i.nombre + "! Así te digo, chamo.", "Got it, " + i.nombre + "!"), parcero: tr("¡De una, " + i.nombre + "! Así le digo.", "You got it, " + i.nombre + "!"),
        friday: tr("Hecho, " + i.nombre + ".", "Done, " + i.nombre + ".") }[p.id] || tr("Como guste, " + i.nombre + ".", "As you wish, " + i.nombre + "."), true, "ajustes");
    case "Calculo": return R(tr(i.es, i.en));
    case "Traducir": return traducir(i.texto, i.idioma);
    case "LeerCamara": return R(tr("En el iPhone todavía no leo textos con la cámara, pero si copias el texto te lo resumo: di «resúmelo».", "I can't read text with the camera on iPhone yet, but copy the text and say «summarize it»."), false);
    case "Resumir": return resumir(p, alFrase);
    case "Clima": return R(await clima(i.dia, i.lluvia), AJ.clima && !!AJ.ciudad);
    case "Juego":
      if (i.juego === "dato" && i.dato && Juegos.deTema(i.dato) == null && cerebroListo()) return charlar(orden !== texto ? orden : texto, p, alFrase);
      return R(Juegos.jugar(i.juego, i.dato, p), true, "juego");
    case "Charla": return charlar(orden !== texto ? orden : i.texto, p, alFrase);
  }
  return R(NU.noSeT(p), false);
}

function completarCuando(texto) {
  if (!recordarPendiente) return null;
  const [que, hasta] = recordarPendiente;
  if (Date.now() > hasta) { recordarPendiente = null; return null; }
  const t = normalizar(texto);
  if (/^(no|nada|olvidalo|cancela|dejalo|never ?mind|cancel)$/.test(t)) { recordarPendiente = null; return tr("Va, no lo agendo.", "Okay, never mind."); }
  const [c, resto] = Diario.cuandoYResto(t);
  if (!c || resto.split(" ").length > 3) return null;
  recordarPendiente = null;
  return recordatorio(que, c);
}
function recordatorio(texto, c) {
  const t = c.momento(NU.ahora());
  const a = Memoria.agregarAviso("recordatorio", texto, t.getTime()); programarAviso(a); emitir({ tipo: "diario" });
  const que = texto ? ": " + texto : "";
  return c.segundos != null ? tr("Te aviso en " + duracionTexto(c.segundos) + que + ".", "I'll remind you in " + duracionTexto(c.segundos) + que + ".")
    : tr("Listo, te lo recuerdo " + cuandoDicho(t) + que + ".", "Got it, I'll remind you " + cuandoDicho(t) + que + ".");
}
function verRecordatorios() {
  const l = Memoria.avisos().filter(a => a.tipo === "recordatorio");
  if (!l.length) return tr("No tienes recordatorios pendientes.", "You have no pending reminders.");
  const lista = l.slice(0, 5).map(a => (a.texto || tr("algo pendiente", "something")) + ", " + cuandoDicho(new Date(a.cuando))).join(". ");
  return tr("Tienes " + l.length + (l.length === 1 ? " recordatorio: " : " recordatorios: ") + lista + ".", "You have " + l.length + " reminder" + (l.length === 1 ? "" : "s") + ": " + lista + ".");
}
function cancelarRecordatorio(texto) {
  const l = Memoria.avisos().filter(a => a.tipo === "recordatorio");
  if (!l.length) return tr("No tienes recordatorios.", "You have no reminders.");
  let obj;
  if (!texto) { if (l.length !== 1) return tr("Tienes " + l.length + ". ¿Cuál borro? Dime de qué era.", "You have " + l.length + ". Which one? Tell me what it was about."); obj = l; }
  else { obj = l.filter(a => coincide(a.texto, texto)); if (!obj.length) return tr("No encontré un recordatorio de " + texto + ".", "I couldn't find a reminder about " + texto + "."); }
  obj.forEach(a => cancelarAviso(a.id));
  return tr("Borré " + (obj.length > 1 ? obj.length + " recordatorios." : "el recordatorio."), (obj.length > 1 ? obj.length + " reminders" : "Reminder") + " deleted.");
}
const temporizadores = () => Memoria.avisos().filter(a => a.tipo === "temporizador" && a.cuando > Date.now() - 2000);
function temporizador(seg, nombre) {
  const a = Memoria.agregarAviso("temporizador", nombre, Date.now() + seg * 1000); programarAviso(a); emitir({ tipo: "diario" });
  const otros = temporizadores().length - 1;
  return tr("Temporizador" + (nombre ? " de " + nombre : "") + " de " + duracionTexto(seg) + " en marcha.", (nombre ? nombre + " timer" : "Timer") + " set for " + duracionTexto(seg) + ".") +
    (otros > 0 ? tr(" Ya llevas " + (otros + 1) + " temporizadores.", " You have " + (otros + 1) + " timers running.") : "");
}
function alarma(h, m, msg) {
  const ya = NU.ahora(); let t = F.aLas(ya, h, m); if (!(t > ya)) t = F.masDias(t, 1);
  const a = Memoria.agregarAviso("alarma", msg || "", t.getTime()); programarAviso(a); emitir({ tipo: "diario" });
  return tr("Alarma para " + cuandoDicho(t) + ". Te llega como notificación aunque cierres Jarvis.", "Alarm set for " + cuandoDicho(t) + ". It arrives as a notification even if Jarvis is closed.");
}
function cuantoFalta(nombre) {
  const l = temporizadores();
  if (!l.length) return tr("No tienes temporizadores en marcha.", "You have no timers running.");
  let el = nombre ? l.filter(a => coincide(a.texto, nombre)) : l;
  if (nombre && !el.length) return tr("No tengo un temporizador de " + nombre + ". ", "I don't have a " + nombre + " timer. ") + cuantoFalta("");
  return el.map(a => { const r = restante(a.cuando - Date.now()); return a.texto ? tr("Temporizador de " + a.texto + ": quedan " + r + ".", "The " + a.texto + " timer has " + r + " left.") : tr("Quedan " + r + ".", r + " left."); }).join(" ");
}
function cancelarTemporizador(nombre) {
  const l = temporizadores(); if (!l.length) return tr("No hay temporizadores en marcha.", "No timers running.");
  const obj = !nombre || /^(todos|all)$/.test(normalizar(nombre)) ? l : l.filter(a => coincide(a.texto, nombre));
  if (!obj.length) return tr("No encontré el temporizador de " + nombre + ".", "I couldn't find the " + nombre + " timer.");
  obj.forEach(a => cancelarAviso(a.id));
  return obj.length === 1 ? tr("Temporizador cancelado.", "Timer canceled.") : tr("Cancelé " + obj.length + " temporizadores.", "Canceled " + obj.length + " timers.");
}
const nombreLista = n => n === "compras" ? tr("la lista del súper", "your shopping list") : n === "pendientes" ? tr("tus pendientes", "your to-do list") : tr("la lista de " + n, "your " + n + " list");
function listaAgregar(lista, cosas) {
  const l = D.listas[lista] || (D.listas[lista] = []);
  const nuevas = cosas.filter(c => !l.some(x => normalizar(x) === normalizar(c)));
  l.push(...nuevas); guardar(); emitir({ tipo: "diario" });
  if (!nuevas.length) return tr("Eso ya estaba en " + nombreLista(lista) + ".", "That's already on " + nombreLista(lista) + ".");
  return tr("Agregué " + enumerar(nuevas) + " a " + nombreLista(lista) + ". Ya van " + l.length + ".", "Added " + enumerar(nuevas) + " to " + nombreLista(lista) + ". That's " + l.length + " items.");
}
function listaVer(lista) {
  const ks = Object.keys(D.listas);
  if (lista === "*") return !ks.length ? tr("No tienes listas todavía. Di «agrega leche a la lista del súper».", "No lists yet. Say «add milk to my shopping list».")
    : tr("Tienes estas listas: " + enumerar(ks.map(k => nombreLista(k).replace(/^la lista de /, "").replace(/^tus /, ""))) + ".", "Your lists: " + enumerar(ks) + ".");
  const l = D.listas[lista] || [];
  if (!l.length) return NU.mayuscula(nombreLista(lista)) + tr(" está vacía.", " is empty.");
  return tr("En " + nombreLista(lista) + " tienes: " + enumerar(l) + ".", "On " + nombreLista(lista) + ": " + enumerar(l) + ".");
}
function listaQuitar(lista, cosas) {
  const l = D.listas[lista]; if (!l) return tr("No tengo " + nombreLista(lista) + ".", "I don't have " + nombreLista(lista) + ".");
  const quitadas = l.filter(x => cosas.some(c => coincide(x, c)));
  if (!quitadas.length) return tr("No encontré " + enumerar(cosas) + " en " + nombreLista(lista) + ".", "I couldn't find " + enumerar(cosas) + " on " + nombreLista(lista) + ".");
  D.listas[lista] = l.filter(x => !quitadas.includes(x)); if (!D.listas[lista].length) delete D.listas[lista]; guardar(); emitir({ tipo: "diario" });
  return tr("Quité " + enumerar(quitadas) + ".", "Removed " + enumerar(quitadas) + ".") + (!D.listas[lista] ? tr(" La lista quedó vacía.", " The list is now empty.") : "");
}
function listaBorrar(lista) {
  if (!D.listas[lista]) return tr("No tengo " + nombreLista(lista) + ".", "I don't have " + nombreLista(lista) + ".");
  delete D.listas[lista]; guardar(); emitir({ tipo: "diario" }); return tr("Borré " + nombreLista(lista) + ".", "Cleared " + nombreLista(lista) + ".");
}
function totalDesde(desde, concepto) { const ms = desde.getTime(); return D.gastos.filter(g => g.t >= ms && (!concepto || coincide(g.texto, concepto))).reduce((s, g) => s + g.monto, 0); }
function gasto(monto, concepto) {
  D.gastos.push({ texto: concepto || tr("varios", "misc"), t: Date.now(), monto }); guardar(); emitir({ tipo: "diario" });
  const ya = NU.ahora(), mes = totalDesde(new Date(ya.getFullYear(), ya.getMonth(), 1), "");
  return tr("Anoté " + dinero(monto) + " en " + (concepto || "varios") + ". Este mes llevas " + dinero(mes) + ".", "Logged " + dinero(monto) + " for " + (concepto || "misc") + ". This month: " + dinero(mes) + ".");
}
function verGastos(periodo, concepto) {
  const hoy = F.soloFecha(NU.ahora());
  const [desde, txt] = periodo === "hoy" ? [hoy, tr("hoy", "today")] : periodo === "semana" ? [F.masDias(hoy, -(F.diaSemana(hoy) - 1)), tr("esta semana", "this week")]
    : periodo === "ano" ? [new Date(hoy.getFullYear(), 0, 1), tr("este año", "this year")] : [new Date(hoy.getFullYear(), hoy.getMonth(), 1), tr("este mes", "this month")];
  const total = totalDesde(desde, concepto), en_ = concepto ? tr(" en " + concepto, " on " + concepto) : "";
  if (total === 0) return tr("No tienes gastos" + en_ + " " + txt + ".", "No expenses" + en_ + " " + txt + ".");
  const grupos = {};
  D.gastos.filter(g => g.t >= desde.getTime()).forEach(g => { const k = normalizar(g.texto); grupos[k] = grupos[k] || [0, g.texto]; grupos[k][0] += g.monto; });
  const gs = Object.values(grupos);
  const top = !concepto && gs.length > 1 ? gs.sort((a, b) => b[0] - a[0]).slice(0, 2).map(x => x[1] + " " + dinero(x[0])).join(tr(" y ", " and ")) : "";
  return tr("Llevas " + dinero(total) + en_ + " " + txt + ".", "You've spent " + dinero(total) + en_ + " " + txt + ".") + (top ? tr(" Lo que más: " + top + ".", " Top: " + top + ".") : "");
}
async function eventos(d) {
  const ini = F.soloFecha(d).getTime(), fin = F.masDias(F.soloFecha(d), 1).getTime();
  const r = await nativo("eventos", { desde: ini, hasta: fin });
  return r.error ? null : (r.eventos || []);
}
async function agenda(dia) {
  const d = dia.fecha(NU.ahora());
  const cuando = diaDicho(d);
  const ini = F.soloFecha(d).getTime(), fin = F.masDias(F.soloFecha(d), 1).getTime();
  const recs = Memoria.avisos().filter(a => a.tipo === "recordatorio" && a.cuando >= ini && a.cuando < fin);
  const ev = await eventos(d);
  if (ev == null && !recs.length) return R(tr("Para leer tu calendario necesito permiso. Actívalo en Panel › Permisos › Calendario.", "I need calendar permission. Turn it on in Panel › Permissions › Calendar."), false);
  const partes = (ev || []).slice(0, 6).map(e => e.todoElDia ? e.titulo : e.titulo + tr(" a ", " at ") + horaDicha(new Date(e.inicio).getHours(), new Date(e.inicio).getMinutes()))
    .concat(recs.map(r => { const t = new Date(r.cuando); return tr("recordatorio: " + r.texto + " a " + horaDicha(t.getHours(), t.getMinutes()), "reminder: " + r.texto + " at " + horaDicha(t.getHours(), t.getMinutes())); }));
  if (!partes.length) return R(tr("No tienes nada " + cuando + ".", "Nothing " + cuando + ".").replace("nada el", "nada para el"));
  const n = partes.length;
  return R(tr(NU.mayuscula(cuando) + " tienes " + (n === 1 ? "una cosa" : n + " cosas") + ": " + enumerar(partes) + ".", NU.mayuscula(cuando) + " you have " + n + " thing" + (n === 1 ? "" : "s") + ": " + enumerar(partes) + "."));
}
async function agendar(titulo, dia, h, m) {
  const d = dia.fecha(NU.ahora());
  let ini = h != null ? F.aLas(d, h, m) : F.aLas(d, 9, 0);
  if (dia.semana != null && ini < NU.ahora()) ini = F.masDias(ini, 7);
  const r = await nativo("crearEvento", { titulo, inicio: ini.getTime(), fin: ini.getTime() + 3600000, todoElDia: h == null });
  if (r.error === "permiso") return R(tr("Para anotar en tu calendario necesito permiso. Actívalo en Panel › Permisos › Calendario.", "I need calendar permission. Turn it on in Panel › Permissions › Calendar."), false);
  if (r.error) return R(tr("No pude crear el evento.", "I couldn't create the event."), false);
  const cuando = h == null ? diaDicho(ini) : cuandoDicho(ini);
  return R(tr("Anoté «" + titulo + "» " + cuando + " en tu calendario.", "Added «" + titulo + "» " + cuando + " to your calendar."), true, "diario");
}
async function resumenDia() {
  const hoy = NU.ahora(), ini = F.soloFecha(hoy).getTime(), fin = F.masDias(F.soloFecha(hoy), 1).getTime(), partes = [];
  const ev = await eventos(hoy) || [];
  if (ev.length) partes.push(tr("En tu agenda: ", "On your calendar: ") + enumerar(ev.slice(0, 5).map(e => e.todoElDia ? e.titulo : e.titulo + tr(" a ", " at ") + horaDicha(new Date(e.inicio).getHours(), new Date(e.inicio).getMinutes()))) + ".");
  const recs = Memoria.avisos().filter(a => a.tipo === "recordatorio" && a.cuando >= ini && a.cuando < fin);
  if (recs.length) partes.push(tr("Recordatorios de hoy: ", "Today's reminders: ") + enumerar(recs.map(r => { const t = new Date(r.cuando); return (r.texto || tr("algo pendiente", "something")) + tr(" a ", " at ") + horaDicha(t.getHours(), t.getMinutes()); })) + ".");
  if (temporizadores().length) partes.push(cuantoFalta(""));
  const compras = D.listas.compras || []; if (compras.length) partes.push(tr("En la lista del súper tienes " + compras.length + (compras.length === 1 ? " cosa." : " cosas."), "Your shopping list has " + compras.length + " item" + (compras.length === 1 ? "." : "s.")));
  return partes.join(" ") || tr("No tienes pendientes para hoy.", "Nothing pending today.");
}
async function ajusteSistema(que, encender, enRutina) {
  if (enRutina) return R("", false);
  const nombre = { wifi: "el Wi-Fi", bluetooth: "el Bluetooth", nomolestar: tr("No molestar", "Do Not Disturb") }[que];
  if (!nombre) return R(tr("Ese ajuste no lo puedo cambiar en el iPhone.", "I can't change that setting on iPhone."), false);
  return R(tr("Apple no deja que una app cambie " + nombre + ": desliza desde la esquina de arriba a la derecha y usa el Centro de control.", "Apple doesn't let apps change " + nombre + ": swipe down from the top-right corner and use Control Center."), false);
}
/** Llamar: un número dicho, o un contacto por su nombre. */
async function buscarContacto(quien) {
  const num = String(quien).replace(/[^0-9+]/g, "");
  if (num.length >= 3 && num.length >= String(quien).replace(/\s/g, "").length - 2) return { numero: num, nombre: num };
  if (!SIS.permisos.contactos) { await nativo("pedirPermiso", { cual: "contactos" }); await actualizarSistema(); }
  const r = await nativo("contacto", { nombre: quien });
  return r.numero ? r : null;
}
async function llamar(quien) {
  const c = await buscarContacto(quien);
  if (!c) return R(tr("No encontré a «" + quien + "» en tus contactos.", "I couldn't find «" + quien + "» in your contacts."), false);
  suelto("abrirURL", { url: "tel:" + c.numero.replace(/[^0-9+]/g, "") });
  return R(tr("Llamando a " + c.nombre + ".", "Calling " + c.nombre + "."), true, "llamar");
}
async function mensaje(quien, texto, via) {
  const c = await buscarContacto(quien);
  if (!c) return R(tr("No encontré a «" + quien + "» en tus contactos.", "I couldn't find «" + quien + "» in your contacts."), false);
  const n = c.numero.replace(/[^0-9+]/g, ""), t = encodeURIComponent(texto || "");
  if (via === "whatsapp") { suelto("abrirURL", { url: "https://wa.me/" + n.replace("+", "") + (t ? "?text=" + t : "") }); }
  else if (via === "telegram") { suelto("abrirURL", { url: "tg://msg?to=" + n + (t ? "&text=" + t : "") }); }
  else suelto("abrirURL", { url: "sms:" + n + (t ? "&body=" + t : "") });
  return R(tr("Te dejé el mensaje listo para " + c.nombre + ": solo toca enviar.", "Your message to " + c.nombre + " is ready: just tap send."), true, "mensaje");
}
const SITIOS = { youtube: "https://www.youtube.com", google: "https://www.google.com", gmail: "https://mail.google.com", instagram: "https://www.instagram.com", tiktok: "https://www.tiktok.com",
  facebook: "https://www.facebook.com", netflix: "https://www.netflix.com", twitter: "https://x.com", x: "https://x.com", amazon: "https://www.amazon.com", wikipedia: "https://es.wikipedia.org",
  "youtube music": "https://music.youtube.com", chatgpt: "https://chatgpt.com", claude: "https://claude.ai", reddit: "https://www.reddit.com", twitch: "https://www.twitch.tv", linkedin: "https://www.linkedin.com",
  "google drive": "https://drive.google.com", drive: "https://drive.google.com", outlook: "https://outlook.live.com", disney: "https://www.disneyplus.com", "disney plus": "https://www.disneyplus.com" };
async function abrirApp(nombre) {
  const n = normalizar(nombre).replace(/^(la |el |app |aplicacion )+/, "").replace(/ (por favor|please)$/, "").trim();
  if (!n) return R(tr("¿Qué app abro?", "Which app should I open?"));
  const r = await nativo("abrirApp", { nombre: n });
  if (r.ok) return R(tr("Abriendo " + r.nombre + ".", "Opening " + r.nombre + "."), true, "app");
  const sitio = SITIOS[n] || SITIOS[n.replace(/\.(com|net|org)$/, "")];
  if (sitio) { suelto("abrirURL", { url: sitio }); return R(tr("Te abrí " + nombre + " en el navegador.", "Opened " + nombre + " in your browser."), true, "app"); }
  if (/^[a-z0-9-]+\.(com|net|org|io|ai|es|mx|co|ve|tv|app|dev)$/.test(n)) { suelto("abrirURL", { url: "https://" + n }); return R(tr("Te abrí " + n + ".", "Opened " + n + "."), true, "app"); }
  return R(tr("No pude abrir «" + nombre + "». Si la tienes, ábrela desde la pantalla de inicio: Apple solo me deja abrir algunas apps.", "I couldn't open «" + nombre + "». Apple only lets me open some apps."), false);
}
function urlBusqueda(q, donde) {
  const e = encodeURIComponent(q);
  switch (donde) {
    case "YOUTUBE": return "https://www.youtube.com/results?search_query=" + e;
    case "MAPS": { const l = Memoria.lugar(q); return "maps://?daddr=" + encodeURIComponent(l ? l.direccion : q); }
    case "SPOTIFY": return "spotify:search:" + e;
    case "APPLEMUSIC": return "music://music.apple.com/search?term=" + e;
    case "YTMUSIC": return "https://music.youtube.com/search?q=" + e;
    default: return "https://www.google.com/search?q=" + e;
  }
}
async function buscar(q, donde) {
  const r = await nativo("abrirURL", { url: urlBusqueda(q, donde) });
  const dnd = { YOUTUBE: "YouTube", MAPS: tr("Mapas", "Maps"), SPOTIFY: "Spotify", APPLEMUSIC: "Apple Music", YTMUSIC: "YouTube Music" }[donde];
  if (r.error) return R(tr("No pude abrir " + (dnd || "el navegador") + ".", "I couldn't open " + (dnd || "the browser") + "."), false);
  return R(donde === "MAPS" ? tr("Te muestro cómo llegar a " + q + ".", "Here's how to get to " + q + ".") : tr("Te busqué " + q + (dnd ? " en " + dnd : "") + ".", "Searched " + q + (dnd ? " on " + dnd : "") + "."));
}
async function reproducir(i) {
  const app = i.app || (AJ.appMusica !== "auto" ? AJ.appMusica : null) || "applemusic";
  const donde = app === "spotify" ? "SPOTIFY" : app === "youtubemusic" ? "YTMUSIC" : "APPLEMUSIC";
  const r = await nativo("reproducir", { consulta: i.consulta, genero: i.genero, app });
  if (r.ok) return R(tr("Poniendo " + i.consulta + ".", "Playing " + i.consulta + "."), true, "musica");
  await nativo("abrirURL", { url: urlBusqueda(i.consulta, donde) });
  return R(tr("Te busqué " + i.consulta + " en " + { SPOTIFY: "Spotify", YTMUSIC: "YouTube Music", APPLEMUSIC: "Apple Music" }[donde] + ": dale play a la que quieras.",
    "Found " + i.consulta + " on " + { SPOTIFY: "Spotify", YTMUSIC: "YouTube Music", APPLEMUSIC: "Apple Music" }[donde] + ": hit play on the one you want."), true, "musica");
}
const NOMBRES_IDIOMA = { en: ["inglés", "English"], es: ["español", "Spanish"], fr: ["francés", "French"], pt: ["portugués", "Portuguese"], it: ["italiano", "Italian"], de: ["alemán", "German"],
  ja: ["japonés", "Japanese"], zh: ["chino", "Chinese"], ko: ["coreano", "Korean"], ru: ["ruso", "Russian"], ar: ["árabe", "Arabic"] };
const VOZ_IDIOMA = { en: "en-US", es: "es-US", fr: "fr-FR", pt: "pt-BR", it: "it-IT", de: "de-DE", ja: "ja-JP", zh: "zh-CN", ko: "ko-KR", ru: "ru-RU", ar: "ar-SA" };
async function traducir(texto, idioma) {
  if (!cerebroListo()) return R(sinCerebro(), false);
  const nom = (NOMBRES_IDIOMA[idioma] || [idioma, idioma])[en() ? 1 : 0];
  const r = await preguntarCerebro(texto, Personalidades.actual(), null,
    "Eres un traductor. Traduce al " + (NOMBRES_IDIOMA[idioma] || [idioma])[0] + " el texto que te den. Responde solo con la traducción, sin comillas ni explicaciones.");
  if (r.error || !r.texto) return R(tr("No pude traducirlo.", "I couldn't translate it."), false);
  const t = r.texto.replace(/^["«“]|["»”]$/g, "");
  return R(tr("En " + nom + ": " + t, "In " + nom + ": " + t), true, "", { hablarEn: [VOZ_IDIOMA[idioma] || idioma, t], textoAntes: tr("En " + nom + " se dice:", "In " + nom + " you say:") });
}
async function resumir(p, alFrase) {
  const c = await nativo("portapapeles");
  const t = (c && c.texto || "").trim();
  if (t.length < 40) return R(tr("Copia primero un texto y dime «resúmelo».", "Copy some text first and say «summarize it»."), false);
  if (!cerebroListo()) return R(sinCerebro(), false);
  const r = await preguntarCerebro(t.slice(0, 6000), p, alFrase, tr("Resume el texto que te den en 2 o 3 frases cortas, sin inventar nada. Responde en español.", "Summarize the given text in 2 or 3 short sentences, without making anything up."));
  return r.error ? R(tr("No pude resumirlo.", "I couldn't summarize it."), false) : R(r.texto, true, "", { transmitido: !!alFrase });
}
function rapida(texto, p) {
  const t = normalizar(texto);
  if (/^(hola|buenas|buenos dias|buenas tardes|buenas noches|hey|hi|hello|que tal|que onda)( \w+)?$/.test(t)) return NU.despiertoT(p);
  if (/^(gracias|muchas gracias|thanks|thank you)( \w+)?$/.test(t)) return NU.conNombre(({ pana: tr("¡De nada, chamo!", "No problem, bro!"), ultron: tr("Naturalmente.", "Naturally."), doom: tr("Doom acepta tu gratitud.", "Doom accepts your gratitude."),
    karen: tr("¡Con mucho gusto!", "My pleasure!"), edith: tr("Entendido.", "Acknowledged."), friday: tr("Para eso estoy, jefe.", "Anytime, boss.") })[p.id] || tr("Un placer, señor.", "My pleasure, sir."));
  if (/^(como te llamas|quien eres|whats your name|who are you)$/.test(t)) return tr("Soy " + p.nombre + ", tu asistente personal.", "I'm " + p.nombre + ", your personal assistant.");
  if (/\b(que|lo que) (estoy viendo|veo|ves|hay en (mi|la) pantalla|tengo en (mi |la )?pantalla)\b|\b(puedes|podes) ver\b|\bves (esto|mi pantalla)\b|what (am i|im) (looking at|seeing)|what do you see|can you see/.test(t))
    return tr("Todavía no puedo ver tu pantalla. Si me lo describes, te ayudo.", "I can't see your screen yet. Describe it and I'll help.");
  if (/^(haz|hazme|crea|creame|dibuja|dibujame|genera|generame|draw|make|create|generate)( me)? (un |una |a |an )?(dibujo|imagen|ilustracion|drawing|image|picture)\b|^dibuja/.test(t))
    return tr("Todavía no puedo dibujar ni crear imágenes, pero te lo puedo describir con palabras.", "I can't draw or make images yet, but I can describe it in words.");
  if (/^(abre|abreme|abrir|open)$/.test(t)) return tr("¿Qué app abro?", "Which app should I open?");
  if (/^(busca|buscame|search|look up)$/.test(t)) return tr("¿Qué busco?", "What should I search for?");
  if (/^(pon|ponme|play)$/.test(t)) return tr("¿Qué te pongo?", "What should I play?");
  return null;
}
async function charlar(texto, p, alFrase) {
  if (!texto.trim()) return R(NU.despiertoT(p));
  const sinSaludo = normalizar(texto).replace(/^(hey|oye|ey|hola|ok|okay|hi|hello) /, "");
  if (sinSaludo.split(" ").length <= 4) { const otra = Personalidades.porNombreHablado(sinSaludo);
    if (otra) { if (otra.id === p.id) return R(NU.despiertoT(p)); AJ.personalidad = otra.id; olvidarCerebro(); guardar(); return R(NU.saludoT(otra), true, "cambio_ia"); } }
  const q = rapida(texto, p); if (q) return R(q);
  if (/^(donde|cual|cuales|que|cuando|quien|como|a que hora|where|what|when|who|which|how)\b/.test(normalizar(texto))) {
    const r = Memoria.buscarRecuerdo(texto); if (r && r[1] >= 2) return R(tr("Me dijiste: " + r[0].texto + ".", "You told me: " + r[0].texto + "."));
  }
  if (!cerebroListo()) { await actualizarSistema(); if (!cerebroListo()) return R(sinCerebro(), false, "sin_cerebro"); }
  estado("pensando");
  const r = await preguntarCerebro(texto, p, alFrase);
  if (r.error) {
    if (r.codigo === "seguridad") return R(tr("Prefiero no responder eso.", "I'd rather not answer that."), false);
    if (r.codigo === "contexto") { olvidarCerebro(); return charlar(texto, p, alFrase); }
    if (r.codigo === "idioma") return R(tr("Apple Intelligence todavía no entiende ese idioma.", "Apple Intelligence doesn't support that language yet."), false);
    registro("cerebro: " + r.error);
    return R(tr("No pude pensar eso ahora. Inténtalo de nuevo en un momento.", "I couldn't think that through right now. Please try again in a moment."), false);
  }
  return R(r.texto || NU.noSeT(p), true, "", { transmitido: !!alFrase });
}

// ══════ El asistente: escucha, piensa y habla ══════
let trabajo = 0, conversando = false, escuchandoAhora = false;
const Asistente = {
  async atender(texto, porVoz = false) {
    if (!terminosOk()) return;
    if (/^(prueba|probar|test) (de )?(los |mis )?(oidos|oido|microfono|ears|mic)\b/.test(NU.normalizar(texto))) { emitir({ tipo: "usuario", texto }); return Asistente.probarOidos(); }
    const mio = ++trabajo;
    callar();
    emitir({ tipo: "usuario", texto }); estado("pensando");
    const g = generacion;
    let transmitido = false;
    const alFrase = f => { transmitido = true; decir(f); };
    let r;
    try { r = await procesar(texto, alFrase); }
    catch (e) { console.error(e); registro("atender: " + (e && e.stack || e)); r = R(tr("Algo salió mal con eso. Inténtalo de nuevo, por favor.", "Something went wrong with that. Please try again."), false); }
    if (mio !== trabajo) return;
    if (r.accion === "desbloqueo") { avisarAjustes(); emitir({ tipo: "desbloqueo", id: AJ.personalidad }); }
    emitir({ tipo: "respuesta", texto: r.texto, ok: r.ok, accion: r.accion });
    if (["cambio_ia", "ajustes", "desbloqueo", "silenciar"].includes(r.accion)) avisarAjustes();
    if (r.accion === "diario") emitir({ tipo: "diario" });
    if (!transmitido) {
      if (r.hablarEn) { decir(r.textoAntes || r.texto); decir(r.hablarEn[1], r.hablarEn[0]); }
      else if (r.texto) decir(r.texto);
    }
    await colaHabla;
    if (mio !== trabajo || g !== generacion) return;
    // Conversación: si me hablaste por voz, te sigo escuchando un momento
    if (porVoz && conversando && r.accion !== "silenciar") { Asistente.escuchar(true); return; }
    estado("reposo");
  },
  // Prueba de oídos: Jarvis dice una frase en voz alta y se escucha a sí mismo
  async probarOidos() {
    ++trabajo; callar(); conversando = false;
    if (!SIS.permisos.microfono || !SIS.permisos.voz) { await nativo("pedirPermiso", { cual: "microfono" }); await actualizarSistema(); }
    emitir({ tipo: "respuesta", texto: tr("Prueba de oídos: voy a hablar y a escucharme a la vez. Sube un poco el volumen.", "Ear test: I'll talk and listen to myself. Turn the volume up a bit."), ok: true });
    escuchandoAhora = true; estado("escuchando");
    const oir = nativo("escuchar", { idioma: AJ.idioma, espera: 10 });
    await new Promise(r => setTimeout(r, 900));
    await nativo("hablar", Object.assign({ texto: tr("Uno, dos, tres. Probando los oídos de Jarvis.", "One, two, three. Testing Jarvis's ears.") }, vozDe(Personalidades.actual())));
    const r = await oir; escuchandoAhora = false;
    const d = await nativo("diagnosticoOido");
    registro("prueba de oídos → " + JSON.stringify(r) + " · " + JSON.stringify(d));
    const nivel = Math.round((d.nivelMax || 0) * 100);
    let txt;
    if (!d.bloques) txt = tr("No me llegó nada de audio del micrófono. Revisa el permiso en Ajustes › Jarvis › Micrófono.", "No audio reached me from the microphone. Check Settings › Jarvis › Microphone.");
    else if (nivel < 4) txt = tr("Me llega audio, pero casi en silencio (nivel " + nivel + "%). Quita la funda o lo que tape el micrófono.", "Audio arrives but almost silent (" + nivel + "%). Make sure nothing covers the microphone.");
    else if (r && r.texto) txt = tr("¡Mis oídos funcionan! Me oí decir: «" + r.texto + "». Por los parlantes no sale exacto; con tu voz es mucho mejor.", "My ears work! I heard myself say: «" + r.texto + "». Through the speakers it's not exact; with your voice it's much better.");
    else txt = tr("Me llega audio (nivel " + nivel + "%) pero no entendí palabras" + (r && r.error && r.error !== "silencio" ? ": " + r.error : "") + ". Motor " + d.motor + ".", "Audio arrives (" + nivel + "%) but I got no words. Engine " + d.motor + ".");
    emitir({ tipo: "respuesta", texto: txt, ok: true }); decir(txt).then(() => { if (!hablando) estado("reposo"); });
  },
  async escuchar(seguimiento = false) {
    if (escuchandoAhora) return;
    if (!SIS.permisos.microfono || !SIS.permisos.voz) {
      await nativo("pedirPermiso", { cual: "microfono" }); await actualizarSistema();
      if (!SIS.permisos.microfono || !SIS.permisos.voz) { emitir({ tipo: "aviso", texto: tr("Necesito el micrófono y el reconocimiento de voz: actívalos en Panel › Permisos.", "I need the microphone and speech recognition: turn them on in Panel › Permissions.") }); estado("reposo"); return; }
    }
    callar(); ++trabajo;
    escuchandoAhora = true; conversando = true;
    estado("escuchando");
    if (AJ.sonidoIA && !seguimiento) suelto("sonidoIA", { ia: Personalidades.actual().id });
    const r = await nativo("escuchar", { idioma: AJ.idioma, espera: seguimiento ? 6 : 8 });
    escuchandoAhora = false;
    registro("escuchar → " + JSON.stringify(r) + " · permisos " + JSON.stringify(SIS.permisos));
    const t = (r && r.texto || "").trim();
    if (!t) { conversando = false; estado("reposo"); if (r && r.error && r.error !== "silencio") emitir({ tipo: "aviso", texto: tr("No te escuché bien: ", "I didn't catch that: ") + r.error }); return; }
    Asistente.atender(t, true);
  },
  anunciar(texto, idioma) {
    emitir({ tipo: "respuesta", texto, ok: true, accion: "aviso" });
    if (!escuchandoAhora) decir(texto, idioma).then(() => { if (!hablando && !escuchandoAhora) estado("reposo"); });
  },
  detener() { ++trabajo; callar(); suelto("dejarDeEscuchar"); escuchandoAhora = false; conversando = false; suelto("pararAlarma"); estado("reposo"); },
};

// ══════ Lo que avisa Swift ══════
window.alNativo = (tipo, d = {}) => {
  switch (tipo) {
    case "parcial": emitir({ tipo: "parcial", texto: d.texto }); break;
    case "nivel": emitir({ tipo: "nivel", v: d.v }); break;
    case "cerebro": { const f = pedidosCerebro.get(d.id); if (f) f(d.texto || ""); break; }
    case "aviso": avisoLlego(d.id); break;
    case "atajo":
      if (escuchandoAhora) { suelto("terminarEscucha"); }
      else Asistente.escuchar();
      break;
    case "despertar": {
      const resto = (d.resto || "").trim();
      if (resto.split(" ").filter(Boolean).length >= 2) Asistente.atender(resto, true); else Asistente.escuchar();
      break;
    }
    case "oidoPreparando": emitir({ tipo: "aviso", texto: d.texto }); break;
    case "descarga":
      if (d.fin) { actualizarSistema().then(() => emitir({ tipo: "descarga", modulo: d.modulo, fin: true, listo: d.listo, mensaje: d.mensaje })); }
      else emitir({ tipo: "descarga", modulo: d.modulo, progreso: d.total > 0 ? Math.round(d.hecho * 100 / d.total) : -1, mb: Math.round(d.hecho / 1e6) });
      break;
    case "sistema": Object.assign(SIS, d); emitir({ tipo: "permisos", ...SIS.permisos }); break;
    case "volver": if (window.alVolver) window.alVolver(); actualizarSistema(); break;
  }
};

// ══════ El objeto que la interfaz cree que es Android ══════
function bajar(id) {
  if (id === "oidos") return nativo("pedirPermiso", { cual: "voz" }).then(actualizarSistema).then(() => emitir({ tipo: "descarga", modulo: id, fin: true, listo: SIS.permisos.voz, mensaje: SIS.permisos.voz ? "Listo." : "Falta el permiso." }));
  if (id === "cerebro_apple") { emitir({ tipo: "descarga", modulo: id, fin: true, listo: SIS.cerebro.disponible,
      mensaje: SIS.cerebro.motivo === "no_compatible" ? "Este iPhone no tiene Apple Intelligence: baja un cerebro local." : "Actívalo en Ajustes › Apple Intelligence y Siri." }); return; }
  if (id.startsWith("cerebro")) {
    if (!(SIS.locales && SIS.locales.motor)) { emitir({ tipo: "descarga", modulo: id, fin: true, listo: false, mensaje: "Esta versión no trae el motor de cerebros locales." }); return; }
    AJ.cerebro = id; guardar(); suelto("bajarModelo", { id }); return;
  }
  if (id === "voz") { suelto("abrirAjustes", { panel: "app" }); return; }
}
window.JarvisNativo = {
  plataforma: "ios",
  estado: () => {
    const modulos = { oidos: { nombre: "Oídos", detalle: "Reconocimiento de voz del iPhone", mb: 0, listo: !!(SIS.permisos.voz && SIS.permisos.microfono), descargando: false } };
    if (SIS.cerebro.motivo !== "no_compatible" || SIS.cerebro.disponible)
      modulos.cerebro_apple = { nombre: "Cerebro Apple", detalle: "Apple Intelligence · incluido en iOS", mb: 0, listo: !!SIS.cerebro.disponible, descargando: false };
    if (SIS.locales && SIS.locales.motor) for (const m of modelosLocales()) modulos[m.id] = { nombre: m.nombre, detalle: m.detalle, mb: m.mb, listo: !!m.listo, descargando: !!m.descargando };
    const act = cerebroActivo();
    return JSON.stringify({ version: VERSION, plataforma: "ios", bateria: SIS.bateria, ram: SIS.ram, linterna: !!SIS.linterna, modulos,
      permisos: Object.assign({}, SIS.permisos), ajustes: ajustesJson(),
      cerebro: { archivo: act ? act + "--" + (act === "cerebro_apple" ? "apple-intelligence" : "qwen3") : "", procesador: act === "cerebro_apple" ? "Apple" : act ? "Metal" : "" } });
  },
  voces: () => JSON.stringify((SIS.voces || []).filter(v => v.idioma && v.idioma.slice(0, 2) === AJ.idioma.slice(0, 2)).map(v => ({ nombre: v.id, pais: v.etiqueta, calidad: v.calidad, enLinea: false }))),
  saludar() { decir(NU.saludoT(Personalidades.actual())).then(() => { if (!hablando) estado("reposo"); }); },
  tema() {},
  comandos: () => AJ.comandos || "[]",
  guardarComandos(j) { AJ.comandos = j; guardar(); },
  probarContacto: () => JSON.stringify({ ok: false, motivo: "ios" }),
  sistemaOscuro: () => !matchMedia("(prefers-color-scheme: light)").matches,
  enviar(t) { if (String(t).trim()) Asistente.atender(String(t).trim(), false); },
  escucharUnaVez() { Asistente.escuchar(); },
  aceptarTerminos() { AJ.terminos = TERMINOS_VERSION; AJ.terminosFecha = Date.now(); guardar(); avisarAjustes();
    if (AJ.siempre) suelto("vigilia", { activa: true, palabras: palabrasDespertar(), idioma: AJ.idioma }); },
  salir() { Asistente.detener(); suelto("salir"); },
  setSiempre(v) { AJ.siempre = !!v; guardar(); if (!terminosOk()) return; suelto("vigilia", { activa: AJ.siempre, palabras: palabrasDespertar(), idioma: AJ.idioma }); },
  detener() { Asistente.detener(); },
  finalizar() { Asistente.detener(); olvidarCerebro(); },
  decir(t) { decir(t).then(() => { if (!hablando) estado("reposo"); }); },
  accion(n, v) {
    if (n === "volumen") nativo("volumen", { subir: v !== "-" }).then(r => emitir({ tipo: "accion", nombre: n, texto: r.error ? "No pude cambiar el volumen." : "Volumen " + r.nivel + "%" }));
    else if (n === "brillo") nativo("brillo", { subir: v !== "-" }).then(r => emitir({ tipo: "accion", nombre: n, texto: r.error ? "No pude cambiar el brillo." : "Brillo " + r.nivel + "%" }));
    else if (n === "linterna") { const on = !SIS.linterna; nativo("linterna", { encender: on }).then(r => { if (!r.error) SIS.linterna = on; emitir({ tipo: "accion", nombre: n, texto: r.error ? "Este iPhone no tiene linterna." : on ? "Linterna encendida." : "Linterna apagada." }); if (window.refrescar) window.refrescar(); }); }
    else if (n === "vibrar") { suelto("vibrar"); emitir({ tipo: "accion", nombre: n, texto: "Bzz." }); }
    else emitir({ tipo: "accion", nombre: n, texto: "Eso no se puede en el iPhone." });
  },
  ajuste(k, v) {
    const val = v === "true" ? true : v === "false" ? false : v;
    if (k === "vozSistema") { AJ.vozPorIA = Object.assign({}, AJ.vozPorIA, { [Personalidades.actual().id]: val }); }
    else if (k === "palabra") AJ.palabraPropia = val;
    else if (k === "velocidad") AJ.velocidad = +val;
    else AJ[k] = val;
    if (k === "recomendado") { AJ.largoRespuesta = "normal"; AJ.memoriaCharla = "normal"; AJ.cerebro = "auto"; olvidarCerebro(); guardar(); avisarAjustes(); return; }
    if (k === "personalidad" || k === "idioma" || k === "nombre" || k === "largoRespuesta" || k === "memoriaCharla") olvidarCerebro();
    if (k === "idioma") actualizarSistema();

    if (["personalidad", "palabra", "idioma"].includes(k) && AJ.siempre) suelto("vigilia", { activa: true, palabras: palabrasDespertar(), idioma: AJ.idioma });
    guardar();
  },
  descargar: bajar,
  cancelarDescarga(id) { suelto("cancelarModelo", { id }); },
  borrar(id) { if (id === "cerebro_apple" || id === "oidos") return; suelto("borrarModelo", { id }); if (AJ.cerebro === id) AJ.cerebro = "auto";
    const m = modelosLocales().find(x => x.id === id); if (m) m.listo = false; olvidarCerebro(); guardar(); setTimeout(actualizarSistema, 300); },
  usarCerebro(id) { AJ.cerebro = id; olvidarCerebro(); guardar(); avisarAjustes(); },
  importarCerebro() {}, probarVozNeuronal() {},
  notificaciones: () => "[]",
  diario: () => JSON.stringify(Memoria.json()),
  guardarDiario(k, j) { try { const v = JSON.parse(j); if (k === "rutinas") D.rutinas = v; else D[k] = v; guardar(); } catch (e) {} },
  borrarAviso(id) { cancelarAviso(+id); },
  dispositivosBT: () => "[]", traductor: () => "[]", descargarTraductor() {}, enviarRespuesta: () => false, descartarRespuesta() {},
  pedirPermiso(n) { nativo("pedirPermiso", { cual: n }).then(actualizarSistema).then(() => { if (window.revisarBienvenida) window.revisarBienvenida(); }); },
};
function palabrasDespertar() {
  const p = Personalidades.actual();
  return AJ.palabraPropia ? [normalizar(AJ.palabraPropia)] : [p.id, ...p.variantes.map(v => normalizar(v))];
}

// ══════ Arranque ══════
function limpiarAvisosViejos() {
  const ya = Date.now(), viejos = D.avisos.filter(a => a.cuando < ya - 60000);
  if (viejos.length) { D.avisos = D.avisos.filter(a => a.cuando >= ya - 60000); guardar(); }
  D.avisos.forEach(programarAviso);
}
window.addEventListener("DOMContentLoaded", () => {
  try { parcheInterfaz(); } catch (e) { registro("parche: " + e.stack); }

});
window.addEventListener("error", e => registro("JS: " + e.message + " @" + (e.filename || "").split("/").pop() + ":" + e.lineno));
window.addEventListener("load", () => {
  limpiarAvisosViejos();
  actualizarSistema().then(() => { if (window.refrescar) window.refrescar(); if (window.revisarBienvenida) window.revisarBienvenida(); });
  if (AJ.siempre && terminosOk()) suelto("vigilia", { activa: true, palabras: palabrasDespertar(), idioma: AJ.idioma });
  setInterval(actualizarSistema, 60000);
});

/* La interfaz es la del teléfono Android: aquí se esconde lo que no aplica en el iPhone y se cambian algunos textos. */
function parcheInterfaz() {
  document.documentElement.dataset.plataforma = "ios";
  const fila = sel => { const e = document.querySelector(sel); return e ? (e.closest(".fila2") || e) : null; };
  const esconder = e => { if (e) e.style.display = "none"; };
  ["#selProc", "#txtTraductor", "#bImportar", "#swBurbuja", "#swLlamadas", "#swLeerMsj", "#swBateria", "#selHilos", "#selSoltar"].forEach(s => esconder(fila(s)));
  const fe = document.querySelector("#filaEquipo b"); if (fe) fe.textContent = "Tu iPhone";
  const mc = fila("#selMemCharla"); if (mc) { mc.classList.remove("avanzado"); const s = mc.querySelector(".txt span"); if (s) s.textContent = "Cuántas preguntas recuerda antes de empezar de nuevo."; }
  window.pintarEquipo = function () {
    const e = document.getElementById("txtEquipo"); if (!e) return;
    const g = gamaIPhone();
    const est = SIS.cerebro.disponible ? "lista" : ({ apagado: "apagada (actívala en Ajustes)", no_compatible: "no la tiene este iPhone", descargando: "descargándose" })[SIS.cerebro.motivo] || "no disponible";
    const nom = { cerebro_apple: "Apple Intelligence", cerebro_ligero: "Cerebro rápido (Qwen3 0.6B)", cerebro_mejor: "Cerebro listo (Qwen3 1.7B)", cerebro_experto: "Cerebro experto (Qwen3 4B)" };
    const act = cerebroActivo();
    e.textContent = (SIS.modelo ? SIS.modelo + " · " : "") + (SIS.ram ? SIS.ram.toFixed(1) + " GB de RAM" : "") + (SIS.nucleos ? ", " + SIS.nucleos + " núcleos" : "") + " (" + g.gamaNombre + "). " +
      "Apple Intelligence: " + est + ". Recomendado: " + nom[g.cerebro] + (g.cerebro === "cerebro_apple" ? "" : "") + ". En uso: " + (act ? nom[act] : "ninguno") + ".";
  };
  window.cargarLegal = async function () {
    if (window.cargarLegal.listo) return;
    const caja = document.getElementById("legalTexto");
    const r = await nativo("legal");
    if (r && r.texto) { caja.innerHTML = window.mdAHtml(r.texto); window.cargarLegal.listo = true; }
    else caja.textContent = "No pude cargar el texto. Cierra y vuelve a abrir Jarvis.";
  };
  // La pantalla de Términos pudo abrirse antes de este parche: vuelve a cargar el texto desde Swift
  const ter = document.getElementById("terminos"); if (ter && !ter.classList.contains("oculto")) window.cargarLegal();
  for (const id of ["selRecon", "selAppMsj"]) { const e = document.getElementById(id); if (e) { esconder(e); esconder(e.previousElementSibling); if (id === "selAppMsj") esconder(e.nextElementSibling); } }
  const seg = document.getElementById("segVoz"); if (seg) { esconder(seg); esconder(seg.previousElementSibling); }
  esconder(document.getElementById("notaConfianza"));
  const notif = document.getElementById("btnNotif"); if (notif) esconder(notif.closest(".tarjeta"));
  const tel = document.querySelector("#tLinterna"); if (tel) { const h = tel.closest(".tarjeta").querySelector("h3"); if (h) h.textContent = "iPhone"; }
  const sw = fila("#swSiempre"); if (sw) { const s = sw.querySelector(".txt span"); if (s) s.textContent = "Te oye cuando dices su nombre mientras Jarvis está abierto (el micrófono queda encendido)."; }
  const clima = fila("#swClima"); if (clima) { const s = clima.querySelector(".txt span"); if (s) s.textContent = "Con Open-Meteo, gratis. Escribe tu ciudad abajo."; }
  const vtxt = (id, html) => { const e = document.querySelector(id); if (e) e.innerHTML = html; };
  vtxt("#paso1 .cuerpo b", "Permite el micrófono"); vtxt("#paso1 .cuerpo span", "Para escucharte cuando toques el orbe o digas «Jarvis».");
  vtxt("#paso2 .cuerpo b", "Permite el reconocimiento de voz"); vtxt("#paso2 .cuerpo span", "iOS convierte tu voz en texto, en tu iPhone.");
  const b2 = document.getElementById("bPaso2"); if (b2) b2.textContent = "Permitir";
  vtxt("#paso3 .cuerpo b", 'Cerebro para platicar <small style="color:var(--tenue)">(opcional)</small>');
  vtxt("#paso3 .cuerpo span", SIS.cerebro.motivo === "no_compatible" ? "Este iPhone no tiene Apple Intelligence: baja un cerebro local en Panel › Módulos (gratis, sin internet y privado)."
    : "Usa Apple Intelligence: gratis, sin internet y privado. Si está apagado, actívalo en Ajustes › Apple Intelligence y Siri.");
  // Permisos del iPhone
  try {
    PERMISOS.length = 0;
    PERMISOS.push(["microfono", "Micrófono", "Para escucharte."], ["voz", "Reconocimiento de voz", "Para entender lo que dices."],
      ["notificaciones_app", "Notificaciones", "Para tus recordatorios, temporizadores y alarmas."], ["calendario", "Calendario", "Para «¿qué tengo mañana?» y «agenda dentista el viernes»."], ["contactos", "Contactos", "Para «llama a mamá» o «mándale un mensaje a Ana»."]);
  } catch (e) { registro("PERMISOS: " + e); }
  // Módulos: lo incluido en iOS sin megas ni "Borrar"
  const pm = window.pintarModulos;
  if (pm) window.pintarModulos = function () { pm(); document.querySelectorAll("#listaModulos .fila2").forEach(f => {
    const s = f.querySelector(".txt span"); if (s && /(^|· )0[\s\u00a0]MB/.test(s.textContent)) { s.textContent = s.textContent.replace(/0[\s\u00a0]MB/, "incluido en iOS"); f.querySelectorAll("[data-borrar]").forEach(esconder); } }); };
  const rf = window.refrescar;
  if (rf) window.refrescar = function () { rf(); const c = document.getElementById("lecCerebro"); const a = cerebroActivo();
    if (c) c.textContent = a === "cerebro_apple" ? "APPLE" : a === "cerebro_ligero" ? "0.6B" : a === "cerebro_mejor" ? "1.7B" : a === "cerebro_experto" ? "4B" : "NINGUNO";
    const v = document.getElementById("version"); if (v) v.textContent = "Jarvis para iPhone v" + VERSION + " · gratis y privado"; };
  // Voces: con su nombre real
  const pv = window.pintarVoces;
  if (pv) window.pintarVoces = function () { pv(); const s = document.getElementById("selVozSis"); if (!s) return;
    const l = (SIS.voces || []).filter(v => v.idioma && v.idioma.slice(0, 2) === AJ.idioma.slice(0, 2));
    [...s.options].forEach((o, i) => { if (i > 0 && l[i - 1]) o.textContent = l[i - 1].etiqueta; }); };
}

})();
