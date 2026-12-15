# Jarvis

Asistente de voz para Android (y una versión para Mac) que funciona **sin internet**, con IA que corre dentro del teléfono.

- Comandos rápidos sin IA: temporizadores, recordatorios, cuentas, listas, notas, gastos, rutinas.
- Charla con un cerebro local (modelos Qwen3 en formato LiteRT-LM, se descargan dentro de la app).
- Reconocimiento de voz offline (Vosk) y voz neuronal opcional (Kokoro).
- Varias personalidades con su propio holograma.
- Se adapta al teléfono: elige el cerebro, los núcleos y la memoria según la RAM.

## Descargar

Baja el APK más reciente en [Releases](../../releases). Requiere Android 9 o más nuevo, con procesador de 64 bits (arm64).

## Compilar

```bash
cd android
./gradlew testDebugUnitTest assembleRelease
```

Necesitas JDK 21 y el Android SDK (platform 36). Para firmar el APK crea `android/firma.properties` con tu propia llave; ese archivo y la llave nunca se suben.

## Carpetas

- `android/` — la app de Android (Kotlin + interfaz web en `assets/web`).
- `mac/` — la versión para Mac (Swift).
- `TERMINOS.md` — Términos y Condiciones y Política de Privacidad.

Autor: Alexander vc.
