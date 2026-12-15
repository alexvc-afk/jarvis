// Prueba del puente del iPhone sin iPhone: Swift se simula y se revisa que cada orden responda sin errores.
const vm = require("vm"), fs = require("fs");
const llamadas = [];
const SIN_APPLE = process.argv[2] === "sin-apple";   // simula un iPhone sin Apple Intelligence con un cerebro local bajado
const respuestas = {
  sistema: () => ({ permisos: { microfono: true, voz: true, notificaciones_app: true, calendario: true }, cerebro: SIN_APPLE ? { disponible: false, motivo: "no_compatible" } : { disponible: true, motivo: "" }, voces: [{ id: "com.apple.voice.premium.es-MX.Paulina", etiqueta: "Paulina (México) · premium", idioma: "es-MX", calidad: 3, genero: "f" }], bateria: { nivel: 77, cargando: false }, ram: 7.5, nucleos: 6, modelo: "iPhone 16 Pro",
    locales: { motor: true, modelos: [{ id: "cerebro_ligero", nombre: "Cerebro rápido", detalle: "Qwen3 0.6B", mb: 396, ramMinima: 0, listo: SIN_APPLE, descargando: false },
      { id: "cerebro_mejor", nombre: "Cerebro listo", detalle: "Qwen3 1.7B", mb: 1107, ramMinima: 5, listo: false, descargando: false }] } }),
  linterna: () => ({ ok: true }), brillo: a => ({ nivel: a.porcentaje ?? 40 }), contacto: a => /mam/.test(a.nombre) ? { nombre: "Mamá", numero: "+1 555 0100" } : { error: "no encontrado" },
  volumen: a => ({ nivel: a.porcentaje ?? 60 }), bateria: () => ({ nivel: 77, cargando: true }), abrirApp: a => a.nombre === "safari" ? { ok: true, nombre: "Safari" } : { ok: false },
  abrirURL: () => ({ ok: true }), musica: () => ({ ok: true }), reproducir: () => ({ ok: false }), hablar: () => ({ ok: true }),
  eventos: () => ({ eventos: [{ titulo: "Dentista", inicio: Date.now() + 3600e3, todoElDia: false }] }), crearEvento: () => ({ ok: true }),
  cerebro: a => { setTimeout(() => sb.alNativo("cerebro", { id: a.id, texto: "Hola. Soy tu asistente y" }), 1); return new Promise(r => setTimeout(() => r({ texto: "Hola. Soy tu asistente y estoy listo para ayudarte hoy. ¿Qué necesitas?" }), 5)); },
  portapapeles: () => ({ texto: "Este es un texto largo copiado al portapapeles para resumirlo con el cerebro de Apple." }), wifi: () => ({ ok: true }), pedirPermiso: () => ({ ok: true }),
};
const eventos = [];
const sb = { console, setTimeout, clearTimeout, setInterval: () => 0, Date, Math, JSON, Promise, Map, Set, encodeURIComponent, RegExp, String, Number, Array, Object, Error,
  fetch: async () => ({ json: async () => ({}) }), matchMedia: () => ({ matches: false }),
  addEventListener: () => {}, MAC_INICIO: { ajustes: { nombre: "", terminos: 1 }, diario: {} },
  alEvento: e => eventos.push(e),
  webkit: { messageHandlers: { mac: { postMessage: async msg => { llamadas.push(msg.m + " " + JSON.stringify(msg.a).slice(0, 400)); const f = respuestas[msg.m];
    const r = f ? await f(msg.a) : { ok: true }; if (msg.id) setTimeout(() => sb.alMac(msg.id, r), 0); } } } } };
sb.window = sb; sb.globalThis = sb;
vm.createContext(sb);
vm.runInContext(fs.readFileSync(__dirname + "/../web/nucleo.js", "utf8"), sb);
vm.runInContext(fs.readFileSync(__dirname + "/../web/ios.js", "utf8"), sb);
const N = sb.JarvisNativo;
const esperar = ms => new Promise(r => setTimeout(r, ms));
(async () => {
  let fallas = 0;
  const ordenes = ["¿qué hora es?", "qué día es hoy", "cuánta batería tengo", "pon un temporizador de 5 minutos para el arroz", "cuánto le falta al arroz", "cancela el temporizador del arroz",
    "agrega leche, huevos y pan a la lista del súper", "qué hay en la lista del súper", "quita los huevos de la lista", "anota que el código es 4417", "léeme mis notas",
    "recuerda que estacioné en el nivel 3", "¿dónde estacioné?", "gasté 20 en comida", "cuánto he gastado este mes", "recuérdame mañana a las 8 llamar al doctor", "qué recordatorios tengo",
    "recuérdame comprar pan", "mañana a las 9", "pon una alarma a las 7", "abre safari", "abre youtube", "abre una app que no existe", "pon el volumen al 40", "sube el volumen", "pausa la música",
    "busca recetas de arepas", "pon bad bunny en youtube", "cómo llego a walmart", "reproduce Bad Bunny", "cuánto es 15 por 8", "75 fahrenheit a celsius", "lanza una moneda", "trivia", "no sé",
    "qué tengo hoy", "agenda dentista el viernes a las 3", "resumen del día", "apaga el wifi", "activa no molestar", "llámame Carlos", "hola", "gracias", "cambia a friday", "¿por qué el cielo es azul?",
    "resúmelo", "¿cómo se dice buenos días en francés?", "qué puedes hacer", "prende la linterna", "llama a mamá", "manda un whatsapp a mamá que ya voy", "baja el brillo", "apaga la linterna", "emergencia", "dónde estás", "buenos días", "cambia a jarvis", "olvida esta conversación"];
  for (const o of ordenes) {
    const antes = eventos.length;
    N.enviar(o); await esperar(30);
    const r = eventos.slice(antes).filter(e => e.tipo === "respuesta").pop();
    if (!r) { fallas++; console.log("✗ sin respuesta:", o); continue; }
    console.log((r.ok ? "✓" : "·") + " " + o + "  →  " + r.texto);
    if (/undefined|NaN|\[object/.test(r.texto)) { fallas++; console.log("   ✗ texto raro"); }
  }
  const est = JSON.parse(N.estado()); if (!est.ajustes || est.plataforma !== "ios") { fallas++; console.log("✗ estado"); }
  // Lo nuevo de la 1.1: Términos, opciones del cerebro y datos por tema
  const chequeo = (ok, nombre) => { if (ok) console.log("✓ " + nombre); else { fallas++; console.log("✗ " + nombre); } };
  chequeo(est.ajustes.terminosOk === true && est.ajustes.terminosVersion === 1, "términos aceptados en el estado");
  chequeo(est.ajustes.equipo && est.ajustes.equipo.cerebro === (SIN_APPLE ? "cerebro_mejor" : "cerebro_apple") && est.ajustes.equipo.gama === "alta", "equipo del iPhone en los ajustes");
  chequeo(SIN_APPLE ? !est.modulos.cerebro_apple && est.modulos.cerebro_ligero.listo : est.modulos.cerebro_apple.nombre === "Cerebro Apple", "módulos según el iPhone");
  chequeo(est.cerebro.archivo.startsWith(SIN_APPLE ? "cerebro_ligero--" : "cerebro_apple--"), "cerebro en uso");
  chequeo(llamadas.some(l => l.startsWith("cerebro ") && l.includes(SIN_APPLE ? '"motor":"local"' : '"motor":"apple"')), "el cerebro va al motor correcto");
  chequeo(sb.Nucleo.Juegos.deTema("el espacio").length > 0 && sb.Nucleo.Juegos.deTema("los volcanes") === null && sb.Nucleo.Juegos.deTema("") === null, "datos curiosos por tema");
  for (let k = 0; k < 6; k++) { const a = eventos.length; N.enviar("dime un dato curioso del espacio"); await esperar(30);
    const r = eventos.slice(a).filter(e => e.tipo === "respuesta").pop();
    const d = sb.Nucleo.normalizar(r ? r.texto : ""); if (!/venus|saturn|luna|jupiter|sol|astronaut|neutron/.test(d)) { fallas++; console.log("✗ dato del espacio fuera de tema:", r && r.texto); break; } }
  { const a = llamadas.length; N.enviar("dime un dato curioso de los volcanes"); await esperar(40);
    chequeo(llamadas.slice(a).some(l => l.startsWith("cerebro ")), "dato de un tema desconocido va al cerebro"); }
  N.ajuste("largoRespuesta", "corta"); { const a = llamadas.length; N.enviar("¿por qué el mar es salado?"); await esperar(40);
    const c = llamadas.slice(a).find(l => l.startsWith("cerebro ")); chequeo(!!c, "con respuestas cortas el cerebro sigue contestando"); }
  N.ajuste("recomendado", "true"); chequeo(JSON.parse(N.estado()).ajustes.largoRespuesta === "normal", "usar lo recomendado");
  const dia = JSON.parse(N.diario()); console.log("diario:", Object.keys(dia).join(","), "avisos:", dia.avisos.length, "listas:", JSON.stringify(dia.listas));
  console.log("llamadas a Swift:", [...new Set(llamadas.map(l => l.split(" ")[0]))].join(", "));
  console.log(fallas ? "FALLAS: " + fallas : "TODO BIEN");
  process.exit(fallas ? 1 : 0);
})();
