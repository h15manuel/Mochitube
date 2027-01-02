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
adb emu redir add tcp:47821:47821; inicio; t toca Ajustes; sleep 2.5; t ultimo 'Conectar un celular'; sleep 2.5; t ultimo 'Conectar un celular'; sleep 3
(python3 $D/tubo.py vincular > "$O/vincular.txt" 2>&1 &); sleep 5; t toca 'Sí, es el mismo'; sleep 3; di "vincular: $(tail -1 "$O/vincular.txt")"
# una lista, solo con el control: se recorre fila por fila hasta dar con una
hallada=no
for q in "android basics in kotlin playlist" "python course full playlist"; do [ $hallada = si ] && break
  inicio; orden "{\"c\":\"buscar\",\"texto\":\"$q\"}"; sleep 8; k 20 20 20
  for fila in 1 2 3 4 5; do for i in 1 2 3 4 5; do x=$(foco); if echo "$x" | grep -qE '[0-9]+ (videos|lessons|episodes)'; then hallada=si; break 2; fi; k 22; done; k 22 20; done
done
di "lista con el control: $hallada | $x"; k 23; sleep 9; cap lista-control; di "al entrar, el foco va a: $(foco)"; k 22; di "a la derecha: $(foco)"; k 23; sleep 8; cap video; k 4; sleep 4; cap vuelta-control; di "al volver de un video: $(foco)"
s logcat -d | grep -vE 'sig=|token' | grep -E "MochiTube|AndroidRuntime|ANR in|$P" | tail -400 > "$O/log.txt"; di "caídas: $(grep -c 'FATAL EXCEPTION' "$O/log.txt")"
