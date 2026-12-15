#!/bin/bash
# Prueba, compila la versión firmada, guarda una copia en la carpeta de arriba (Jarvis-<versión>.apk)
# e instala en el teléfono conectado. Con varios teléfonos: ANDROID_SERIAL=<serie> scripts/instalar.sh
set -euo pipefail
cd "$(dirname "$0")/.."
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
[ -f firma.properties ] || { echo "Falta firma.properties (ver CLAUDE.md › Firma)"; exit 1; }
./gradlew testDebugUnitTest assembleRelease
VER=$(grep -m1 'versionName' app/build.gradle.kts | sed 's/.*"\(.*\)".*/\1/')
APK=app/build/outputs/apk/release/app-release.apk
cp "$APK" "../Jarvis-$VER.apk"
echo "Copia guardada: ../Jarvis-$VER.apk"
adb wait-for-device
echo "Instalando en: $(adb shell getprop ro.product.model | tr -d '\r')"
adb install -r "$APK" | tail -1
adb shell monkey -p com.jarvis.asistente -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
