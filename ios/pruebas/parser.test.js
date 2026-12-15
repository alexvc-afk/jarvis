const N = require("../web/nucleo.js");
const { I, Donde, Control, Dia, Cuando, Secretos, Comandos, Diario } = N;
const Intenciones = { analizar: N.analizar, numero: N.numero };
const a = t => N.analizar(t), m = a;
const palabras = t => new Set(N.normalizar(t).split(" "));
let fallas = 0, total = 0, actual = "";
const igual = (x, y) => { if (x instanceof Date && y instanceof Date) return x.getTime() === y.getTime(); return JSON.stringify(x) === JSON.stringify(y); };
function eq(...args) { total++; const [msg, x, y] = args.length === 3 ? args : ["", args[0], args[1]];
  if (!igual(x, y)) { fallas++; console.log("✗ " + actual + (msg ? " [" + msg + "]" : "") + "\n    esperado: " + (x instanceof Date ? x.toString() : JSON.stringify(x)) + "\n    obtenido: " + (y instanceof Date ? y.toString() : JSON.stringify(y))); } }
function ok(c) { total++; if (!c) { fallas++; console.log("✗ " + actual + ": se esperaba verdadero"); console.trace(); } }
function no(c) { ok(!c); total; }
function nulo(x) { eq(null, x); }
function prueba(n, f) { actual = n; try { f(); } catch (e) { fallas++; total++; console.log("✗ " + n + " lanzó: " + e.stack.split("\n").slice(0, 3).join(" | ")); } }
prueba("linterna", () => {
  eq(I.Linterna(true), a("Prende la linterna"))
  eq(I.Linterna(true), a("enciende el flash por favor"))
  eq(I.Linterna(false), a("apaga la linterna"))
});
prueba("volumen", () => {
  eq(I.Volumen({subir: true}), a("súbele al volumen"))
  eq(I.Volumen({subir: false}), a("baja el volumen"))
  eq(I.Volumen({porcentaje: 50}), a("pon el volumen al 50%"))
  eq(I.Volumen({porcentaje: 30}), a("volumen a treinta por ciento"))
  eq(I.Volumen({porcentaje: 100}), a("volumen al máximo"))
  eq(I.Volumen({silencio: true}), a("silencia el sonido"))
});
prueba("brillo", () => {
  eq(I.Brillo({subir: true}), a("sube el brillo"))
  eq(I.Brillo({porcentaje: 20}), a("brillo al 20"))
  eq(I.Brillo({automatico: true}), a("pon el brillo automático"))
});
prueba("tiempo", () => {
  eq(I.Hora(), a("¿Qué hora es?"))
  eq(I.Fecha(), a("qué día es hoy"))
  eq(I.Bateria(), a("¿cuánta batería tengo?"))
});
prueba("temporizadores", () => {
  eq(300, a("pon un temporizador de cinco minutos").segundos)
  eq(1800, a("timer de media hora").segundos)
  eq(5400, a("temporizador de una hora y media").segundos)
  eq(90, a("cuenta 1 minuto y 30 segundos").segundos)
  const r = a("recuérdame en 10 minutos que saque la pizza")     // desde 0.8 es un recordatorio propio
  eq(600, r.cuando.segundos); eq("saque la pizza", r.texto)
  eq(2100, a("avísame en treinta y cinco minutos").cuando.segundos)
});
prueba("alarmas", () => {
  eq(I.Alarma(7, 0), a("pon una alarma a las 7"))
  eq(I.Alarma(6, 30), a("despiértame a las seis y media"))
  eq(I.Alarma(19, 15), a("alarma a las 7:15 de la noche"))
  eq(I.Alarma(21, 0), a("pon una alarma a las nueve de la noche"))
  eq(I.Alarma(5, 45), a("alarma a las cinco y cuarenta y cinco"))
});
prueba("apps", () => {
  eq(I.AbrirApp("whatsapp"), a("Abre WhatsApp"))
  eq(I.Camara(false), a("abre la cámara"))
  eq(I.AbrirApp("tiktok"), a("abre la app de TikTok"))
  eq(I.Llamar("mama"), a("llama a mamá"))
});
prueba("busquedas", () => {
  eq(I.Buscar("bad bunny", Donde.YOUTUBE), a("pon bad bunny en youtube"))
  eq(I.Buscar("como hacer arepas", Donde.GOOGLE), a("busca cómo hacer arepas"))
  eq(I.Buscar("walmart", Donde.MAPS), a("cómo llego a walmart"))
  eq(I.Musica(Control.SIGUIENTE), a("siguiente canción"))
  eq(I.Musica(Control.PAUSA), a("pausa la música"))
});
prueba("otros", () => {
  eq(I.Notificaciones(), a("léeme mis mensajes"))
  eq(I.Ayuda(), a("¿qué puedes hacer?"))
  ok(a("cuéntame un chiste").tipo === "Charla")
  ok(a("¿por qué el cielo es azul?").tipo === "Charla")
  ok(a("hola, ¿cómo estás?").tipo === "Charla")
});
prueba("numeros", () => {
  eq(35, Intenciones.numero("treinta y cinco"))
  eq(21, Intenciones.numero("veintiuno"))
  eq(12, Intenciones.numero("12"))
});
prueba("ingles", () => {
  eq(I.Linterna(true), a("Turn on the flashlight"))
  eq(I.Linterna(false), a("turn the torch off"))
  eq(I.Volumen({subir: true}), a("volume up"))
  eq(I.Volumen({porcentaje: 40}), a("set the volume to 40 percent"))
  eq(I.Hora(), a("What time is it?"))
  eq(I.Fecha(), a("what day is today"))
  eq(I.Bateria(), a("how much battery do I have"))
  eq(600, a("set a timer for ten minutes").segundos)
  eq(I.Alarma(7, 30, ""), a("set an alarm for 7:30 am"))
  eq(I.Alarma(18, 0, ""), a("wake me up at six pm"))
  eq(I.AbrirApp("whatsapp"), a("open WhatsApp"))
  eq(I.Llamar("mom"), a("call my mom"))
  eq(I.Buscar("lofi music", Donde.YOUTUBE), a("play lofi music on youtube"))
  eq(I.Musica(Control.SIGUIENTE), a("skip this song"))
  ok(a("tell me a joke").tipo === "Charla")
});
prueba("cambiarIA", () => {
  eq(I.CambiarIA("friday"), a("cambia a Friday"))
  eq(I.CambiarIA("ultron"), a("pon a Ultrón"))
  eq(I.CambiarIA("karen"), a("quiero hablar con Karen"))
  eq(I.CambiarIA("edith"), a("activa E.D.I.T.H."))
  eq(I.CambiarIA("jarvis"), a("switch to Jarvis"))
  eq(I.CambiarIA("friday"), a("cambia a fraidei"))
  eq(I.Brillo({subir: true}), a("pon el brillo más alto"))
  ok(a("pon el brillo medio").tipo !== "CambiarIA")
  eq(I.Buscar("bad bunny", Donde.YOUTUBE), a("pon bad bunny en youtube"))
});
prueba("camara", () => {
  for (const f of ["toma una foto", "tómame una selfie", "abre la cámara", "saca una foto desde la cámara", "take a picture", "open the camera"])
  eq(f, I.Camara(false), Intenciones.analizar(f))
  eq(I.Camara(true), Intenciones.analizar("graba un video"))
});
prueba("idioma", () => {
  const casos = {"cambia el inglés": "en-US", "cambia a inglés": "en-US", "háblame en inglés": "en-US", "habla en español": "es-US",
    "switch to spanish": "es-US", "speak spanish": "es-US", "en portugués": "pt-BR", "change language to french": "fr-FR", "ponte en italiano": "it-IT"}
  for (const [f, c] of Object.entries(casos)) eq(f, I.CambiarIdioma(c), Intenciones.analizar(f))
  ok(Intenciones.analizar("cambia a friday").tipo === "CambiarIA")
  ok(Intenciones.analizar("abre ajustes").tipo === "AbrirApp")
  ok(Intenciones.analizar("enciende la linterna").tipo === "Linterna")
});
prueba("pana", () => {
  const c = ["chamo|chama|chamito", "arepa|arepas|arepita", "burda"]
  ok(Secretos.coinciden(c, palabras("Oye chamo, qué burda de arepa")))
  ok(Secretos.coinciden(c, palabras("BURDA de arepas, chama")))
  no(Secretos.coinciden(c, palabras("chamo, qué arepa")))
});
prueba("parcero", () => {
  const c = ["parce|parcero|parcera|parcerito", "bacano|bacana|bacanisimo", "tinto|tintico|tinticos"]
  ok(Secretos.coinciden(c, palabras("Parcero, qué bacano un tintico")))
  no(Secretos.coinciden(c, palabras("qué bacano el vino tinto")))
  no(Secretos.coinciden([], palabras("parce bacano tinto")))
});
prueba("mensajesEspanol", () => {
  eq(I.Mensaje("mama", "ya voy en camino", null), m("Mándale a mamá que ya voy en camino"))
  eq(I.Mensaje("pedro", "llego tarde", "whatsapp"), m("envíale un whatsapp a Pedro diciendo que llego tarde"))
  eq(I.Mensaje("la viuda negra", "Te quiero mucho, ¿cenamos?", null), m("Escríbele a la Viuda Negra que Te quiero mucho, ¿cenamos?"))
  eq(I.Mensaje("papa", "ya llegué", "sms"), m("dile a papá por mensaje que ya llegué"))
  eq(I.Mensaje("ana", "", null), m("manda un mensaje a Ana"))
  ok(m("escribe un poema").tipo !== "Mensaje")
  ok(m("llama a mamá").tipo === "Llamar")
});
prueba("mensajesIngles", () => {
  eq(I.Mensaje("mom", "I'm on my way", null), m("text mom that I'm on my way"))
  eq(I.Mensaje("john", "see you at 8", "whatsapp"), m("send a message to John on whatsapp saying see you at 8"))
});
prueba("apodosYFrases", () => {
  const l = [Comandos.Item("contacto", "la Viuda Negra", "Mamá"), Comandos.Item("contacto", "Thanos", "Papá"),
  Comandos.Item("frase", "modo fiesta", "pon música")]
  eq("Mamá", Comandos.contactoDe("la viuda negra", l))
  eq("Mamá", Comandos.contactoDe("Viuda Negra", l))
  eq("Papá", Comandos.contactoDe("a Thanos", l))
  nulo(Comandos.contactoDe("mamá", l))
  eq("pon música", Comandos.frase("¡Modo fiesta!", l))
  nulo(Comandos.frase("modo fiesta ya", l))
  eq(I.Llamar("la viuda negra"), m("llama a la Viuda Negra"))
  eq(I.Llamar("thanos"), m("llamar a Thanos"))
});
prueba("reproducir", () => {
  eq(I.Reproducir("Gym 2025", "playlist", "spotify"), m("Abre Spotify y reproduce la playlist Gym 2025"))
  eq(I.Reproducir("Tusa", "cancion", "applemusic"), m("pon la canción Tusa en Apple Music"))
  eq(I.Reproducir("Bad Bunny", null, null), m("reproduce Bad Bunny"))
  eq(I.Reproducir("Today's Hits", "playlist", "applemusic"), m("abre apple music y pon la playlist Today's Hits"))
  eq(I.Reproducir("Chill Vibes", "playlist", "spotify"), m("play the playlist Chill Vibes on Spotify"))
  eq(I.Reproducir("Karol G", "artista", "youtubemusic"), m("ponme música de Karol G en YouTube Music"))
});
prueba("noRompeOtrosComandos", () => {
  for (const [frase, clase] of [["pon una alarma a las 6", "Alarma"], ["pon música", "Musica"], ["dale play", "Musica"], ["abre spotify", "AbrirApp"], ["pon el volumen al 50", "Volumen"]])
    eq(frase + " → " + JSON.stringify(m(frase)), clase, m(frase).tipo)
  no(m("pon a friday").tipo === "Reproducir")
  eq(I.Buscar("bad bunny", Donde.APPLEMUSIC), m("Busca Bad Bunny en Apple Music"))
  eq(I.Buscar("bad bunny", Donde.APPLEMUSIC), m("Busca en Apple music Bad Bunny"))
  eq(I.Buscar("feid", Donde.SPOTIFY), m("busca Feid en Spotify"))
});
prueba("recordatorios", () => {
  const r1 = a("Recuérdame mañana a las 8 llamar al doctor")
  eq("llamar al doctor", r1.texto); eq(new Dia(1), r1.cuando.dia); eq(8, r1.cuando.hora)
  const r2 = a("recuérdame en 20 minutos sacar la ropa")
  eq(1200, r2.cuando.segundos); eq("sacar la ropa", r2.texto)
  const r3 = a("Recuérdame sacar la basura el viernes a las 7 de la noche")
  eq("sacar la basura", r3.texto); eq(new Dia({semana: 5}), r3.cuando.dia); eq(19, r3.cuando.hora)
  const r4 = a("avísame a las 5 que llame a mamá")
  eq("llame a mamá", r4.texto); eq(5, r4.cuando.hora)
  const r5 = a("remind me to call mom tomorrow at 9 am")
  eq("call mom", r5.texto); eq(9, r5.cuando.hora); eq(new Dia(1), r5.cuando.dia)
  ok(a("¿qué recordatorios tengo?").tipo === "VerRecordatorios")
  eq(I.CancelarRecordatorio("doctor"), a("borra el recordatorio del doctor"))
});
prueba("momentos", () => {
  const ahora = new Date(2026, 11, 10, 15, 0)     // jueves 3 pm
  eq(new Date(2026, 11, 10, 17, 0), new Cuando({hora: 5}).momento(ahora))       // "a las 5" a las 3 pm = 5 pm
  eq(new Date(2026, 11, 11, 8, 0), new Cuando({dia: new Dia(1), hora: 8}).momento(ahora))
  eq(new Date(2026, 11, 11, 19, 0), new Cuando({dia: new Dia({semana: 5}), hora: 19}).momento(ahora))
  eq(new Date(2026, 11, 17, 9, 0), new Cuando({dia: new Dia({semana: 4}), hora: 9}).momento(ahora))   // jueves 9 am ya pasó: el próximo
});
prueba("temporizadores", () => {
  eq(I.Temporizador(900, "arroz"), a("temporizador del arroz de 15 minutos"))
  eq(I.Temporizador(2400, "ropa"), a("pon un temporizador de 40 minutos para la ropa"))
  eq(I.Temporizador(300, ""), a("temporizador de 5 minutos"))
  eq(I.CuantoFalta("arroz"), a("¿cuánto le falta al arroz?"))
  eq(I.CancelarTemporizador("arroz"), a("cancela el temporizador del arroz"))
});
prueba("listas", () => {
  eq(I.ListaAgregar("compras", ["leche", "huevos", "pan"]), a("agrega leche, huevos y pan a la lista del súper"))
  eq(I.ListaAgregar("compras", ["milk"]), a("add milk to my shopping list"))
  eq(I.ListaVer("compras"), a("¿qué hay en la lista del súper?"))
  eq(I.ListaQuitar("compras", ["huevos"]), a("quita los huevos de la lista"))
  eq(I.ListaBorrar("compras"), a("borra la lista del súper"))
  eq(I.ListaAgregar("pendientes", ["pagar la luz"]), a("agrega pagar la luz a la lista de pendientes"))
});
prueba("notasMemoriaGastos", () => {
  eq(I.Nota("el código del portón es 4417"), a("anota que el código del portón es 4417"))
  ok(a("léeme mis notas").tipo === "VerNotas")
  eq(I.Recordar("estacioné en el nivel 3"), a("recuerda que estacioné en el nivel 3"))
  ok(a("¿dónde estacioné?").tipo === "BuscarRecuerdo")
  eq(I.Gasto(35.5, "gasolina"), a("gasté 35.50 en gasolina"))
  eq(I.Gasto(20.0, "lunch"), a("I spent 20 dollars on lunch"))
  eq(I.VerGastos("mes", ""), a("¿cuánto he gastado este mes?"))
  eq(I.VerGastos("semana", "comida"), a("¿cuánto gasté en comida esta semana?"))
});
prueba("telefonoYSistema", () => {
  eq(I.Agenda(new Dia(1)), a("¿qué tengo mañana?"))
  const e = a("agenda dentista el viernes a las 3 de la tarde")
  eq("dentista", e.titulo); eq(15, e.hora)
  eq(I.AjusteSistema("nomolestar", true), a("activa no molestar"))
  eq(I.AjusteSistema("nomolestar", false), a("desactiva el no molestar"))
  ok(a("emergencia").tipo === "Emergencia")
  ok(a("¿dónde estás?").tipo === "DondeEstas")
  ok(a("contesta").tipo === "Contestar")
  ok(a("cuelga").tipo === "Colgar")
  eq(I.LeerMensajeDe("mamá"), a("¿qué me escribió mamá?"))
  eq(I.Responder("", "ya voy"), a("respóndele que ya voy"))
  eq(I.CambiarNombre("Carlos"), a("llámame Carlos"))
  eq(I.Llamar("mama"), a("llama a mamá"))           // no confundir con el nombre
  eq(I.LeerMensajesEnVoz(true), a("modo carro"))
});
prueba("calculos", () => {
  eq("15 por 8 es 120.", a("¿cuánto es 15 por 8?").es)
  ok(a("el 18% de 64").es.includes("11,52"))
  ok(a("propina del 18 por ciento de 64").es.includes("75,52"))
  ok(a("¿cuántos kilos son 150 libras?").es.includes("68,04"))
  ok(a("75 fahrenheit a celsius").es.includes("23,89"))
  ok(a("divide 90 entre 4").es.includes("22,50"))
  ok(a("what is 12 times 7").en.includes("84"))
  ok(a("cuánto es la raíz cuadrada de 81").es.includes(" 9"))
  ok(a("¿qué es el amor?").tipo === "Charla")
});
prueba("traduccionClimaJuegos", () => {
  eq(I.Traducir("tengo una cita médica", "en"), a("¿cómo se dice tengo una cita médica en inglés?"))
  eq(I.Traducir("thank you very much", "es"), a("traduce thank you very much al español"))
  eq(I.Clima(1, true), a("¿va a llover mañana?"))
  eq(I.Clima(0, false), a("¿qué clima hace?"))
  eq(I.Juego("moneda"), a("lanza una moneda"))
  eq(I.Juego("dado", "20"), a("tira un dado de 20"))
  eq(I.Juego("dato"), a("cuéntame un dato curioso"))
  ok(a("lee este texto").tipo === "LeerCamara")
});
prueba("noRompeLoAnterior", () => {
  ok(a("prende la linterna").tipo === "Linterna")
  ok(a("pon una alarma a las 7").tipo === "Alarma")
  ok(a("mándale a mamá que ya voy").tipo === "Mensaje")
  ok(a("reproduce Bad Bunny").tipo === "Reproducir")
  ok(a("¿qué hora es?").tipo === "Hora")
  ok(a("cuéntame un chiste").tipo === "Charla")
  nulo(Diario.analizar("hola cómo estás"))
});
prueba("arreglosDeLaRevision", () => {
  eq(I.Alarma(6, 30, ""), a("despiértame a las 6 y media"))
  eq(I.Alarma(19, 0, ""), a("pon una alarma para las 7 de la noche"))
  eq(I.Alarma(6, 0, "ir al gym"), a("pon una alarma a las 6 para ir al gym"))
  eq(I.Buscar("como cambiar una llanta", Donde.YOUTUBE), a("busca en youtube cómo cambiar una llanta"))
  eq(5400, a("avísame en una hora y media que revise el horno").cuando.segundos)
  eq("revise el horno", a("avísame en una hora y media que revise el horno").texto)
  eq(I.CancelarRecordatorio(""), a("cancela todos los recordatorios"))
  eq(I.CancelarTemporizador(""), a("quita todos los temporizadores"))
  eq(I.CuantoFalta(""), a("cuánto falta para el temporizador"))
  eq(I.PedirCuando("comprar pan"), a("recuérdame comprar pan"))
  ok(a("qué dice aquí").tipo === "LeerCamara")
  ok(a("qué tiempo tardo en aprender inglés").tipo === "Charla")
  eq(I.LeerMensajesEnVoz(false), a("deja de leer mis mensajes"))
  eq(I.ListaVer("compras"), a("what's on my shopping list"))
  ok(a("a qué fecha estamos").tipo === "Fecha")
  ok(a("2 a la 10").es.includes("1024"))
  const e = a("agenda dentista el viernes a las 3")
  eq(15, e.hora)
  const c = a("pon en mi calendario cumpleaños de mamá el 20")
  eq(20, c.dia.diaMes); eq("cumpleaños de mamá", c.titulo)
  const ahora = new Date(2026, 11, 10, 15, 0)
  eq(new Date(2026, 11, 11, 15, 0), new Cuando({dia: new Dia({semana: 5}), hora: 3, parteDicha: false}).momento(ahora))
  eq(new Date(2026, 11, 20, 9, 0), new Cuando({dia: new Dia({diaMes: 20})}).momento(ahora))
  eq(new Date(2027, 0, 3, 9, 0), new Cuando({dia: new Dia({diaMes: 3, mes: 1})}).momento(ahora))
});
console.log((fallas ? "FALLAS: " + fallas : "TODO BIEN") + " — " + total + " comprobaciones");
process.exit(fallas ? 1 : 0);
