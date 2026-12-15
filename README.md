# Jarvis

Asistente de voz para Android (y versiones para Mac e iPhone) que funciona **sin internet**, con IA que corre dentro del teléfono.

- Comandos rápidos sin IA: temporizadores, recordatorios, cuentas, listas, notas, gastos, rutinas.
- Charla con un cerebro local (modelos Qwen3 en formato LiteRT-LM, se descargan dentro de la app).
- Reconocimiento de voz offline (Vosk) y voz neuronal opcional (Kokoro).
- Varias personalidades con su propio holograma.
- Se adapta al teléfono: elige el cerebro, los núcleos y la memoria según la RAM.

## Descargar

- **Android:** baja el APK más reciente en [Releases](../../releases). Requiere Android 9 o más nuevo, con procesador de 64 bits (arm64).
- **iPhone:** todavía no hay descarga lista (hay que compilarla y firmarla con una cuenta de Apple); mira `ios/LEEME.md`.
- **Mac:** baja `Jarvis-Mac-….zip` en [Releases](../../releases) (Mac con chip Apple y macOS 26 o más nuevo). La primera vez ábrela con clic derecho › Abrir.

## Compilar

iPhone: `bash ios/construir.sh` (necesita Xcode; detalles en `ios/LEEME.md`). Pruebas: `node ios/pruebas/ios.test.js`.

Mac: `bash mac/construir.sh` (necesita las Command Line Tools de Apple). Pruebas: `node mac/pruebas/mac.test.js`.

Android:

```bash
cd android
./gradlew testDebugUnitTest assembleRelease
```

Necesitas JDK 21 y el Android SDK (platform 36). Para firmar el APK crea `android/firma.properties` con tu propia llave; ese archivo y la llave nunca se suben.

## Carpetas

- `android/` — la app de Android (Kotlin + interfaz web en `assets/web`).
- `mac/` — la versión para Mac (Swift).
- `ios/` — la versión para iPhone (Swift, con Apple Intelligence o cerebros locales Qwen3 con llama.cpp).
- `TERMINOS.md` — Términos y Condiciones y Política de Privacidad.

Autor: Alexander vc.
