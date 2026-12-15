#!/bin/bash
# Muestra el registro de Jarvis del teléfono conectado (tiempos, oídos, cerebro, voz y fallos).
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
adb logcat -v time JarvisTiempo:I CerebroLocal:V Escucha:V Asistente:V Voz:V Descargas:V Lector:V LectorTexto:V Traductor:V AndroidRuntime:E DEBUG:F '*:S'
