#!/bin/bash
# Compila Jarvis para iPhone sin abrir Xcode: llama directo al compilador de Swift del toolchain de Xcode.
#   bash ios/construir.sh            → app para el simulador (build/sim/Jarvis.app)
#   bash ios/construir.sh iphone     → app para un iPhone real (build/iphone/Jarvis.app, firmada solo si hay un perfil)
# El motor de cerebros locales (llama.framework de llama.cpp) se busca en ~/jarvis-herramientas/llama/{sim,dispositivo}.
set -e
cd "$(dirname "$0")"
DESTINO=${1:-sim}
X=/Applications/Xcode.app/Contents/Developer
export DEVELOPER_DIR=$X
TC=$X/Toolchains/XcodeDefault.xctoolchain/usr/bin
if [ "$DESTINO" = "iphone" ]; then
  SDK=$X/Platforms/iPhoneOS.platform/Developer/SDKs/iPhoneOS.sdk; OBJ=arm64-apple-ios26.0; LLAMA=~/jarvis-herramientas/llama/dispositivo
else
  SDK=$X/Platforms/iPhoneSimulator.platform/Developer/SDKs/iPhoneSimulator.sdk; OBJ=arm64-apple-ios26.0-simulator; LLAMA=~/jarvis-herramientas/llama/sim
fi
# Se arma fuera del Escritorio (iCloud mete copias «… 2» y atributos que rompen la firma)
TMPB=$(mktemp -d /tmp/jarvis-ios.XXXXXX)
T="$TMPB/Jarvis.app"
mkdir -p "$T" build
FW=()
if [ -d "$LLAMA/llama.framework" ]; then
  FW=(-F "$LLAMA" -framework llama -Xlinker -rpath -Xlinker @executable_path/Frameworks)
  echo "== con cerebros locales (llama.cpp)"
else
  echo "== SIN cerebros locales: no encontré $LLAMA/llama.framework"
fi
echo "== compilando para $DESTINO ($($TC/swiftc --version 2>&1 | head -1 | sed 's/.*Apple Swift version //'))"
inicio=$(date +%s)
if ! $TC/swiftc -O -swift-version 5 -module-name Jarvis -parse-as-library -target $OBJ -sdk "$SDK" "${FW[@]}" Fuentes/*.swift -o "$T/Jarvis" > build/compilar-$DESTINO.log 2>&1; then
  echo "== NO COMPILÓ"; grep -E "error:" -A3 build/compilar-$DESTINO.log | head -120; exit 1
fi
echo "== avisos del compilador: $(grep -c "warning:" build/compilar-$DESTINO.log || true)"
echo "== compilado en $(( $(date +%s) - inicio )) s"
ditto --noextattr --norsrc Info.plist "$T/Info.plist"
/usr/libexec/PlistBuddy -c "Add :CFBundleSupportedPlatforms array" -c "Add :CFBundleSupportedPlatforms:0 string $([ "$DESTINO" = iphone ] && echo iPhoneOS || echo iPhoneSimulator)" "$T/Info.plist"
ditto --noextattr --norsrc web "$T/web"
ditto --noextattr --norsrc Icono "$T"
printf 'APPL????' > "$T/PkgInfo"
if [ ${#FW[@]} -gt 0 ]; then mkdir -p "$T/Frameworks"; ditto --noextattr --norsrc "$LLAMA/llama.framework" "$T/Frameworks/llama.framework"; rm -rf "$T/Frameworks/llama.framework/Headers" "$T/Frameworks/llama.framework/Modules"; fi
xattr -cr "$T" 2>/dev/null || true
if [ "$DESTINO" = "iphone" ]; then
  if [ -n "$JARVIS_IDENTIDAD" ] && [ -f "$JARVIS_PERFIL" ]; then
    cp "$JARVIS_PERFIL" "$T/embedded.mobileprovision"
    [ -d "$T/Frameworks/llama.framework" ] && codesign -f -s "$JARVIS_IDENTIDAD" "$T/Frameworks/llama.framework"
    codesign -f -s "$JARVIS_IDENTIDAD" --entitlements derechos.plist "$T"
    echo "== firmada con $JARVIS_IDENTIDAD"
  else
    echo "== sin firmar: para instalar en un iPhone hace falta una cuenta de Apple en Xcode (ver LEEME)"
  fi
else
  [ -d "$T/Frameworks/llama.framework" ] && codesign -f -s - "$T/Frameworks/llama.framework" 2>/dev/null
  codesign -f -s - "$T" 2>&1 | grep -v "replacing existing signature" || true
fi
mkdir -p build/$DESTINO; rm -rf build/$DESTINO/Jarvis.app; ditto --noextattr --norsrc "$T" build/$DESTINO/Jarvis.app; rm -rf "$TMPB"
echo "== listo: build/$DESTINO/Jarvis.app ($(du -sh build/$DESTINO/Jarvis.app | cut -f1))"
grep -A2 "warning:" build/compilar-$DESTINO.log | grep -v "deprecated" | head -12 || true
