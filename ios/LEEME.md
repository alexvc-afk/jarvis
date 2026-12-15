# Jarvis para iPhone

La misma interfaz y las mismas funciones de Jarvis para Android y Mac, en un iPhone con iOS 26 o más nuevo.

## Cerebro

- **Apple Intelligence** en los iPhone que lo tienen (iPhone 15 Pro, serie 16 y más nuevos): ya viene en iOS, sin descargar nada.
- **Cerebros locales** (Qwen3 con llama.cpp) para cualquier iPhone, o si prefieres otro: se bajan una vez desde Panel › Módulos y funcionan sin internet.
  - Rápido (0.6B, 397 MB): cualquier iPhone.
  - Listo (1.7B, 1.1 GB): iPhone con 6 GB de RAM o más.
  - Experto (4B, 2.5 GB): iPhone con 8 GB de RAM o más.
- Jarvis mide la RAM del iPhone, le pone una gama (básica, media, alta o tope) y recomienda el cerebro.

## Compilar

Necesitas Xcode (con la licencia aceptada) y `llama.framework` de una versión de llama.cpp (`llama-bXXXX-xcframework.zip`):
copia `ios-arm64/llama.framework` a `~/jarvis-herramientas/llama/dispositivo/` y una copia con la plataforma cambiada a simulador
(`vtool -set-build-version 7 16.4 16.4 -replace`) a `~/jarvis-herramientas/llama/sim/`. Sin ese framework la app compila igual, sin cerebros locales.

```bash
bash ios/construir.sh          # simulador → ios/build/sim/Jarvis.app
bash ios/construir.sh iphone   # iPhone real → ios/build/iphone/Jarvis.app
```

Para instalarla en tu iPhone hay que firmarla con tu cuenta de Apple: define `JARVIS_IDENTIDAD` (tu certificado) y `JARVIS_PERFIL` (el perfil de aprovisionamiento) antes de `construir.sh iphone`.

Pruebas (con Node): `node ios/pruebas/ios.test.js` y `node ios/pruebas/ios.test.js sin-apple` (simula un iPhone sin Apple Intelligence).

## Carpetas

- `Fuentes/` — Swift: la ventana, voz, oídos, cerebros, avisos, calendario, linterna, contactos y música.
- `web/` — la interfaz (la misma de Android), `nucleo.js` (la lógica compartida), `ios.js` (el puente con Swift) y `legal.md` (Términos y Privacidad).

Autor: Alexander vc.

## Instalar en tu iPhone con Xcode

1. Arma `ios/Frameworks/llama.xcframework` con las dos copias de `llama.framework` (iPhone y simulador) o quita ese framework del proyecto.
2. Abre `ios/Jarvis.xcodeproj`, elige tu equipo (tu Apple ID) en Signing & Capabilities y cambia el identificador si ya está ocupado.
3. Conecta el iPhone, activa el Modo de desarrollador y dale ▶︎. En el iPhone: Ajustes › General › VPN y gestión de dispositivos › Confiar.
