#!/bin/bash
# Mejoras del 2/1/2027 en la tele: subtítulos, volumen, ocultos, buscar desde el celular y micrófono solo si hay dictado.
APK=$1; O=$2; mkdir -p "$O"; P=com.mochi.tube; D=.github/emulador; R=$O/resultado.txt; n=0
s(){ timeout 60 adb shell "$@" </dev/null | tr -d '\r'; }
cap(){ n=$((n+1)); adb exec-out screencap -p > "$O/$(printf %02d $n)-$1.png"; }
di(){ echo "[$(date +%T)] $*" | tee -a "$R"; }
k(){ for x in "$@"; do s input keyevent "$x"; sleep 0.7; done; }
t(){ timeout 60 python3 $D/toca.py "$@"; }
inicio(){ s am force-stop $P; s am start -n $P/.MainActivity >/dev/null; sleep 9; }
ajustes(){ inicio; t toca Ajustes; sleep 2.5; }
adb install -r "$APK" | tail -1; s settings put secure immersive_mode_confirmations confirmed; s logcat -c
inicio; cap inicio; t ver > "$O/textos-inicio.txt"
ajustes; cap ajustes; di "audio: $(t ultimo 'Audio y subtítulos')"; sleep 2.5; cap audio; t ver > "$O/textos-audio.txt"
di "$(t toca 'Volumen estable')"; sleep 1; di "$(t toca 'Tamaño')"; sleep 1.5; cap tamano; di "$(t toca 'Grandes')"; sleep 1.5; di "$(t toca 'Fondo')"; sleep 1; di "$(t toca 'Altura')"; sleep 1; cap audio-cambiado
inicio; t toca Ajustes; sleep 2.5; t ultimo 'Audio y subtítulos'; sleep 2.5; cap audio-guardado; for x in Grandes 'Sin fondo' 'Más arriba'; do di "tras cerrar, $x: $(t hay "$x" >/dev/null && echo sí || echo NO)"; done
ajustes; t ultimo 'Personalización'; sleep 2.5; cap personal; t toca 'Lo que no te recomiendo'; sleep 2; cap ocultos-vacio; k 4
inicio; t toca Buscar; sleep 2.5; cap buscar; di "micrófono sin dictado: $(t hay 'Buscar por voz' >/dev/null && echo 'SE VE (mal si no hay dictado)' || echo 'no se muestra') | dictado: $(s cmd package query-activities -a android.speech.action.RECOGNIZE_SPEECH | head -1)"
# buscar desde un celular conectado, y uno desconocido
adb emu redir add tcp:47821:47821; ajustes; t ultimo 'Conectar un celular'; sleep 2.5; t ultimo 'Conectar un celular'; sleep 3
(python3 $D/tubo.py vincular > "$O/vincular.txt" 2>&1 &); sleep 5; t toca 'Sí, es el mismo'; sleep 3; di "vincular: $(tail -1 "$O/vincular.txt")"
inicio; di "buscar: $(timeout 60 python3 $D/tubo.py orden '{"c":"buscar","texto":"  ranma ½ corazón  "}' 2>&1 | tail -1)"; sleep 3; cap busqueda-remota; di "llegó con tildes: $(t hay 'ranma ½ corazón' >/dev/null && echo sí || echo NO)"
k 3; sleep 6; di "con la app atrás: $(timeout 60 python3 $D/tubo.py orden '{"c":"buscar","texto":"no deberia"}' 2>&1 | tail -1)"
di "un extraño: $(timeout 60 python3 $D/tubo.py extrano 2>&1 | tail -1)"
# mantener OK sobre una tarjeta, si YouTube dio alguna
inicio; k 20 20; s input keyevent --longpress 23; sleep 2; cap menu; t ver > "$O/textos-menu.txt"
if t hay 'No me interesa' >/dev/null; then t toca 'No me interesa'; sleep 2; cap oculto; di "$(t toca Deshacer)"; sleep 2; cap deshecho; else di "menú: no salió (YouTube bloquea o --longpress no basta)"; fi
s logcat -d | grep -vE 'sig=|token' | grep -E "MochiTube|AndroidRuntime|ANR in|$P" | tail -400 > "$O/log.txt"; di "caídas: $(grep -c 'FATAL EXCEPTION' "$O/log.txt")"
