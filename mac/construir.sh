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
# ── Motor de cerebros locales: llama.cpp (la parte de macOS del xcframework, universal Intel + chip M)
LLAMA_VER=b13418
FW_DIR="Frameworks.nosync"                       # .nosync: iCloud no lo sube; tampoco va a git
LLAMA_FW="$FW_DIR/llama.framework"
if [ ! -d "$LLAMA_FW" ] && [ -d "$HOME/jarvis-herramientas/llama/mac/llama.framework" ]; then FW_DIR="$HOME/jarvis-herramientas/llama/mac"; LLAMA_FW="$FW_DIR/llama.framework"; fi
if [ ! -d "$LLAMA_FW" ]; then
  mkdir -p "$FW_DIR"
  if [ -f "$FW_DIR/llama-mac-$LLAMA_VER.tgz" ]; then
    tar xzf "$FW_DIR/llama-mac-$LLAMA_VER.tgz" -C "$FW_DIR"
  else
    echo "== bajando llama.cpp $LLAMA_VER (una sola vez, ~80 MB)…"
    Z="$TMPB/llama.zip"; X="$TMPB/llama-x"
    if curl -fsSL -o "$Z" "https://github.com/ggml-org/llama.cpp/releases/download/$LLAMA_VER/llama-$LLAMA_VER-xcframework.zip"; then
      mkdir -p "$X"; ditto -x -k "$Z" "$X"
      F=$(find "$X" -type d -path '*macos-arm64_x86_64/llama.framework' | head -1)
      [ -n "$F" ] && ditto "$F" "$FW_DIR/llama.framework"
      rm -rf "$X" "$Z"
    fi
  fi
fi
LLAMA_FLAGS=()
if [ -d "$LLAMA_FW" ]; then
  LLAMA_FLAGS=(-F "$FW_DIR" -framework llama -Xlinker -rpath -Xlinker @executable_path/../Frameworks)
  echo "== cerebros locales: llama.cpp $LLAMA_VER"
else
  echo "== AVISO: no encontré llama.framework; la app sale sin cerebros locales"
fi

# App universal: chip M (arm64) + Intel (x86_64), desde macOS 15.
# En chip M, Apple Intelligence se enlaza «débil» (en macOS 15 no existe y la app igual abre). En la parte Intel ni se incluye.
MIN=15.0
: > build/compilar.log
ok=1
for arq in arm64 x86_64; do
  extra=""; [ "$arq" = arm64 ] && extra="-Xlinker -weak_framework -Xlinker FoundationModels"
  echo "--- $arq" >> build/compilar.log
  xcrun swiftc -O -swift-version 5 -target $arq-apple-macos$MIN -sdk "$SDK" $extra "${LLAMA_FLAGS[@]}" Fuentes/*.swift -o "$TMPB/Jarvis-$arq" >> build/compilar.log 2>&1 || ok=0
done
if [ $ok = 0 ]; then echo "== NO COMPILÓ"; grep -E "^--- |error:" -A3 build/compilar.log | head -120; exit 1; fi
lipo -create "$TMPB/Jarvis-arm64" "$TMPB/Jarvis-x86_64" -output "$T/Contents/MacOS/Jarvis"
rm -f "$TMPB/Jarvis-arm64" "$TMPB/Jarvis-x86_64"
echo "== arquitecturas: $(lipo -archs "$T/Contents/MacOS/Jarvis") · mínimo macOS $MIN"
echo "== Apple Intelligence en chip M: $(otool -arch arm64 -l "$T/Contents/MacOS/Jarvis" | grep -B2 FoundationModels | grep -o 'LC_LOAD_WEAK_DYLIB\|LC_LOAD_DYLIB' | sort -u | tr '\n' ' ')(debe decir WEAK)"
echo "== Apple Intelligence en Intel: $(otool -arch x86_64 -L "$T/Contents/MacOS/Jarvis" | grep -c FoundationModels) referencias (debe ser 0)"
echo "== avisos del compilador: $(grep -c "warning:" build/compilar.log)"
echo "== compilado en $(( $(date +%s) - inicio )) s"
ditto --noextattr --norsrc Info.plist "$T/Contents/Info.plist"
ditto --noextattr --norsrc web "$T/Contents/Resources/web"
iconutil -c icns AppIcon.iconset -o "$T/Contents/Resources/AppIcon.icns"
if [ -d "$LLAMA_FW" ]; then mkdir -p "$T/Contents/Frameworks"; ditto --noextattr --norsrc "$LLAMA_FW" "$T/Contents/Frameworks/llama.framework"; fi
xattr -cr "$T" 2>/dev/null
# Primero se firma el motor por dentro y después la app (así el «requisito» de la app no se le aplica al motor)
if [ -d "$T/Contents/Frameworks/llama.framework" ]; then codesign --force -s - "$T/Contents/Frameworks/llama.framework" 2>&1 | grep -v "replacing existing signature" || true; fi
codesign --force -s - -r='designated => identifier "com.jarvis.mac"' "$T" 2>&1 | grep -v "replacing existing signature" || true
codesign --verify --deep "$T" 2>&1 | head -3 && echo "== firma comprobada (temporal)"
rm -rf "$APP"; ditto --noextattr --norsrc "$T" "$APP"; rm -rf "$TMPB"
codesign --verify --deep "$APP" 2>&1 | head -3; echo "== firma en build: $?"
echo "== listo: $APP ($(du -sh "$APP" | cut -f1))"
# Zip para compartir o subir a Releases (ditto guarda bien los enlaces del motor y la firma)
VER_APP=$(/usr/libexec/PlistBuddy -c "Print CFBundleShortVersionString" Info.plist 2>/dev/null || echo "x")
ZIP="build/Jarvis-Mac-$VER_APP-universal.zip"; rm -f "$ZIP"
ditto -c -k --keepParent --norsrc --noextattr "$APP" "$ZIP" && echo "== zip para compartir: $ZIP ($(du -h "$ZIP" | cut -f1))"
B="$APP/Contents/MacOS/Jarvis"
echo "== oídos nuevos (macOS 26) sin enlace débil en Intel: $(nm -m -arch x86_64 "$B" | grep -E 'SpeechAnalyzer|SpeechTranscriber|AssetInventory|AnalyzerInput' | grep -v 'weak' | grep -c 'undefined') (debe ser 0)"
echo "== …y en chip M: $(nm -m -arch arm64 "$B" | grep -E 'SpeechAnalyzer|SpeechTranscriber|AssetInventory|AnalyzerInput|FoundationModels' | grep -v 'weak' | grep -c 'undefined') (debe ser 0)"
codesign -dv "$APP" 2>&1 | grep -E "Identifier|Signature" | head -3
grep -A2 "warning:" build/compilar.log | head -12
