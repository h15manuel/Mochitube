#!/bin/bash
# Ronda 3 del 2/1/2027 en la tele: «Suscribirme» y lupa en la página del canal, «Seguir» y «Mezclar» en las listas.
APK=$1; O=$2; mkdir -p "$O"; P=com.mochi.tube; D=.github/emulador; R=$O/resultado.txt; n=0
s(){ timeout 60 adb shell "$@" </dev/null | tr -d '\r'; }
cap(){ n=$((n+1)); adb exec-out screencap -p > "$O/$(printf %02d $n)-$1.png"; t ver > "$O/$(printf %02d $n)-$1.txt"; }
di(){ echo "[$(date +%T)] $*" | tee -a "$R"; }
k(){ for x in "$@"; do s input keyevent "$x"; sleep 0.7; done; }
t(){ timeout 60 python3 $D/toca.py "$@"; }
inicio(){ s am force-stop $P; s am start -n $P/.MainActivity >/dev/null; sleep 9; }
foco(){ t enfocado; }
orden(){ timeout 60 python3 $D/tubo.py orden "$1" 2>&1 | tail -1; }
adb install -r "$APK" 2>&1 | tail -1; s pm path $P | grep -q package || { di "NO SE INSTALÓ: nada de lo que sigue vale"; exit 1; }; s settings put secure immersive_mode_confirmations confirmed; s logcat -c
# sin internet: la búsqueda lo dice y se puede reintentar
busca(){ t toca '¿Qué quieres ver?'; sleep 2; s input text "$1"; sleep 1; k 66; sleep 9; }
inicio; t toca Buscar; sleep 3; s svc wifi disable; s svc data disable; sleep 4; busca android; cap sin-red
di "dice que no responde: $(t hay 'YouTube no responde' >/dev/null && echo sí || echo NO) | dice que no encontró: $(t hay 'No encontré' >/dev/null && echo 'SÍ (mal)' || echo no) | foco: $(foco)"
k 23; sleep 8; cap reintento-sin-red; di "reintentar sin red sigue avisando: $(t hay 'YouTube no responde' >/dev/null && echo sí || echo NO) | texto conservado: $(t hay android >/dev/null && echo sí || echo NO)"
s svc wifi enable; s svc data enable; sleep 12; t hay Reintentar >/dev/null && { di "toco Reintentar con red"; k 23; sleep 9; }; cap con-red; di "con red hay resultados: $(t hay 'Lo que más se parece' >/dev/null && echo sí || echo NO) | foco: $(foco)"
s logcat -d | grep -vE 'sig=|token' | grep -E "MochiTube|AndroidRuntime|ANR in|$P" | tail -400 > "$O/log.txt"; di "caídas: $(grep -c 'FATAL EXCEPTION' "$O/log.txt")"
