#!/bin/bash
# Compila Jarvis para Mac con las herramientas de línea de comandos de Apple (no hace falta abrir Xcode).
set -e
cd "$(dirname "$0")"
export DEVELOPER_DIR=/Library/Developer/CommandLineTools
SDK=$(xcrun --sdk macosx --show-sdk-path)
APP=build/Jarvis.app
# Se arma y se firma en una carpeta temporal fuera del Escritorio (ahí macOS no le pega atributos extra)
TMPB=$(mktemp -d /tmp/jarvis-build.XXXXXX)
T="$TMPB/Jarvis.app"
mkdir -p "$T/Contents/MacOS" "$T/Contents/Resources"
echo "== compilando ($(xcrun swiftc --version 2>&1 | head -1 | sed 's/.*Apple Swift version //'))"
inicio=$(date +%s)
mkdir -p build
if ! xcrun swiftc -O -swift-version 5 -target arm64-apple-macos26.0 -sdk "$SDK" Fuentes/*.swift -o "$T/Contents/MacOS/Jarvis" > build/compilar.log 2>&1; then
  echo "== NO COMPILÓ"; grep -E "error:" -A3 build/compilar.log | head -120; exit 1
fi
echo "== avisos del compilador: $(grep -c "warning:" build/compilar.log)"
echo "== compilado en $(( $(date +%s) - inicio )) s"
ditto --noextattr --norsrc Info.plist "$T/Contents/Info.plist"
ditto --noextattr --norsrc web "$T/Contents/Resources/web"
iconutil -c icns AppIcon.iconset -o "$T/Contents/Resources/AppIcon.icns"
xattr -cr "$T" 2>/dev/null; codesign --force --deep -s - -r='designated => identifier "com.jarvis.mac"' "$T" 2>&1 | grep -v "replacing existing signature" || true
codesign --verify --deep "$T" 2>&1 | head -3 && echo "== firma comprobada (temporal)"
rm -rf "$APP"; ditto --noextattr --norsrc "$T" "$APP"; rm -rf "$TMPB"
codesign --verify --deep "$APP" 2>&1 | head -3; echo "== firma en build: $?"
echo "== listo: $APP ($(du -sh "$APP" | cut -f1))"
codesign -dv "$APP" 2>&1 | grep -E "Identifier|Signature" | head -3
grep -A2 "warning:" build/compilar.log | head -12
