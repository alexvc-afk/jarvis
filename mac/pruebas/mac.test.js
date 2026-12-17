// Prueba del puente de la Mac sin Mac: Swift se simula y se revisa que cada orden responda sin errores.
const vm = require("vm"), fs = require("fs");
const llamadas = [];
const respuestas = {
  sistema: () => ({ permisos: { microfono: true, voz: true, notificaciones_app: true, calendario: true }, cerebro: { disponible: true, motivo: "" }, voces: [{ id: "com.apple.voice.premium.es-MX.Paulina", etiqueta: "Paulina (México) · premium", idioma: "es-MX", calidad: 3, genero: "f" }], bateria: { nivel: 77, cargando: false }, ram: 8 }),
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
  webkit: { messageHandlers: { mac: { postMessage: async msg => { llamadas.push(msg.m + " " + JSON.stringify(msg.a).slice(0, 80)); const f = respuestas[msg.m];
    const r = f ? await f(msg.a) : { ok: true }; if (msg.id) setTimeout(() => sb.alMac(msg.id, r), 0); } } } } };
sb.window = sb; sb.globalThis = sb;
vm.createContext(sb);
vm.runInContext(fs.readFileSync(__dirname + "/../web/nucleo.js", "utf8"), sb);
vm.runInContext(fs.readFileSync(__dirname + "/../web/mac.js", "utf8"), sb);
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
    "resúmelo", "¿cómo se dice buenos días en francés?", "qué puedes hacer", "prende la linterna", "llama a mamá", "emergencia", "dónde estás", "buenos días", "cambia a jarvis", "olvida esta conversación"];
  for (const o of ordenes) {
    const antes = eventos.length;
    N.enviar(o); await esperar(30);
    const r = eventos.slice(antes).filter(e => e.tipo === "respuesta").pop();
    if (!r) { fallas++; console.log("✗ sin respuesta:", o); continue; }
    console.log((r.ok ? "✓" : "·") + " " + o + "  →  " + r.texto);
    if (/undefined|NaN|\[object/.test(r.texto)) { fallas++; console.log("   ✗ texto raro"); }
  }
  const est = JSON.parse(N.estado()); if (!est.ajustes || est.plataforma !== "mac") { fallas++; console.log("✗ estado"); }
  // Lo nuevo de la 1.1: Términos, opciones del cerebro y datos por tema
  const chequeo = (ok, nombre) => { if (ok) console.log("✓ " + nombre); else { fallas++; console.log("✗ " + nombre); } };
  chequeo(est.ajustes.terminosOk === true && est.ajustes.terminosVersion === 1, "términos aceptados en el estado");
  chequeo(est.ajustes.equipo && est.ajustes.equipo.cerebro === "cerebro_apple", "equipo de la Mac en los ajustes");
  chequeo(est.modulos.cerebro_apple.nombre === "Cerebro Apple" && !!est.modulos.cerebro_apple.detalle, "módulos con nombre corto y detalle");
  // Lo nuevo de la 1.2: interruptor del cerebro y cerebros locales (Mac Intel)
  const ultima = async (orden) => { const a = eventos.length; N.enviar(orden); await esperar(30); return (eventos.slice(a).filter(e => e.tipo === "respuesta").pop() || {}).texto || ""; };
  let motor = ""; const cerebroOriginal = respuestas.cerebro; respuestas.cerebro = a => { motor = a.motor + "/" + a.preferido; return cerebroOriginal(a); };
  chequeo(/apagué/.test(await ultima("apaga tu cerebro")), "apagar el cerebro por voz");
  motor = ""; chequeo(/cerebro apagado/.test(await ultima("¿por qué el mar es salado?")) && motor === "", "con el cerebro apagado solo hace comandos");
  chequeo(JSON.parse(N.estado()).cerebro.archivo === "", "apagado: ningún cerebro en uso");
  chequeo(/encendido/.test(await ultima("enciende tu cerebro")), "encender el cerebro por voz");
  const sistemaOriginal = respuestas.sistema, intel = modelos => () => Object.assign(sistemaOriginal(), { cerebro: { disponible: false, motivo: "intel" }, locales: { motor: true, modelos } });
  respuestas.sistema = intel([]); sb.alNativo("sistema", respuestas.sistema());
  chequeo(/Panel › Cerebro/.test(await ultima("¿por qué el mar es salado?")), "Intel sin cerebro local: dice dónde bajarlo");
  respuestas.sistema = intel([{ id: "cerebro_ligero", nombre: "Cerebro rápido", detalle: "Qwen3 0.6B", mb: 397, ramMinima: 0, listo: true, descargando: false }]); sb.alNativo("sistema", respuestas.sistema());
  const e2 = JSON.parse(N.estado());
  chequeo(!e2.modulos.cerebro_apple && e2.modulos.cerebro_ligero && e2.cerebro.archivo.startsWith("cerebro_ligero--") && e2.cerebro.procesador === "procesador", "Intel: módulos con el cerebro local y sin Apple");
  motor = ""; await ultima("¿por qué el mar es salado?"); chequeo(motor === "local/cerebro_ligero", "Intel: platica con el cerebro local (" + motor + ")");
  N.borrar("cerebro_ligero"); await esperar(10); chequeo(llamadas.some(l => l.startsWith("borrarModelo")), "borrar un cerebro local");
  respuestas.sistema = sistemaOriginal; sb.alNativo("sistema", sistemaOriginal()); respuestas.cerebro = cerebroOriginal;   // vuelve a la Mac con Apple Intelligence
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
