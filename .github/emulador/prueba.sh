#!/bin/bash
# Mochi Tube en una tele virtual con Android 11: vincular un celular simulado, mandar música, y mirar letra, quién canta y cola.
APK=$1; O=$2; mkdir -p "$O"; P=com.mochi.tube; D=.github/emulador; R=$O/resultado.txt; export SIM=$PWD/sim.json; n=0
s(){ timeout 60 adb shell "$@" </dev/null | tr -d '\r'; }
cap(){ n=$((n+1)); adb exec-out screencap -p > "$O/$(printf %02d $n)-$1.png"; }
di(){ echo "[$(date +%T)] $*" | tee -a "$R"; }
k(){ for x in "$@"; do s input keyevent "$x"; sleep 0.7; done; }
t(){ timeout 60 python3 $D/toca.py "$@"; }
c(){ timeout 40 python3 $D/celular.py "$@" 2>&1 | tail -3; }
vivo(){ [ -n "$(s pidof $P)" ] && echo viva || echo CAÍDA; }
mem(){ s dumpsys meminfo $P | grep -m1 -E '^ +TOTAL' | awk '{print int($2/1024)" MB"}'; }
adb install -r "$APK" | tail -1; s settings put secure immersive_mode_confirmations confirmed; s logcat -c
s am start -W -n $P/.MainActivity | grep -E 'TotalTime'; sleep 12; cap inicio; di "inicio: $(vivo)"; t ver > "$O/textos-inicio.txt"
for x in 47802 47803; do adb emu redir add tcp:$x:$x; done
if t toca Ajustes || t toca Configuración; then sleep 3; cap ajustes; t ver > "$O/textos-ajustes.txt"; fi
t toca "Conectar un celular" || t toca Dispositivos; sleep 3; cap dispositivos; t ver > "$O/textos-dispositivos.txt"
for i in 1 2 3 4; do t hay "Conectar Mochy Music" >/dev/null && break; k 20 20; done
t toca "Conectar Mochy Music"; sleep 3; cap codigo; COD=$(t codigo); di "código leído: $([ -n "$COD" ] && echo sí || echo NO)"
[ -n "$COD" ] || { t ver > "$O/textos-codigo.txt"; di "sin código no se puede seguir"; s logcat -d > "$O/log.txt"; exit 0; }
di "vincular: $(c vincular 127.0.0.1 "$COD" | tail -1)"; sleep 2; cap vinculado; k 4; sleep 1
di "pedidos falsos: $(c falso) | repetido: $(c repetido)"
(timeout 1500 python3 $D/celular.py hola 1400 > "$O/saludos.txt" 2>&1 &)
di "mandar canción con la app abierta: $(c play 3)"; for i in $(seq 12); do sleep 2; c now | grep -q '"playing": true' && break; done; di "estado: $(c now)"; cap suena
sleep 8; cap letra-1; di "vincha: $(vivo) $(mem)"
timeout 40 adb shell screenrecord --time-limit 25 --bit-rate 6000000 /sdcard/l.mp4 </dev/null; adb pull /sdcard/l.mp4 "$O/letra.mp4" >/dev/null; cap letra-2
k 19; sleep 2; cap quien-canta; t ver > "$O/textos-info.txt"; k 4; sleep 1.5; cap de-vuelta-a-la-letra
k 20; sleep 2; cap cola; k 4; sleep 1.5; cap tras-cola
k 23; sleep 1; cap botones-pausa; k 23; sleep 1
for a in next previous; do di "$a: $(c control $a)"; sleep 6; cap "$a"; done
c jump 1 >/dev/null; sleep 9; cap otra-cancion; k 19; sleep 1.5; cap otra-info; c jump 2 >/dev/null; sleep 2.5; cap cambia-con-info-abierta; di "tras cambiar con la info abierta: $(vivo)"; sleep 5; k 20; sleep 1.5; cap baja-tras-cambiar; k 4
k 4; sleep 1; k 4; sleep 2; cap atras-a-la-app; di "tras Atrás: $(vivo) $(c now | cut -c1-160)"
k 3; sleep 3; cap casa; di "mandar canción desde la casa de la tele: $(c play 0)"; sleep 10; cap desde-casa; di "$(s dumpsys window | grep -m1 mCurrentFocus)"
s settings put system font_scale 1.3; sleep 4; s am start -n $P/.MainActivity >/dev/null; sleep 4; c jump 3 >/dev/null; sleep 14; cap letra-grande; k 19; sleep 2; cap letra-grande-info; s settings put system font_scale 1.0
sleep 3; di "final: $(vivo) $(mem)"
s logcat -d | grep -vE 'sig=|token' | grep -E "MochiTube|AndroidRuntime|ANR in|ExoPlayer|$P" | tail -400 > "$O/log.txt"; di "caídas: $(grep -c 'FATAL EXCEPTION' "$O/log.txt")"
