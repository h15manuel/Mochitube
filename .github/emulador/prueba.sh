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
(timeout 1600 python3 $D/celular.py hola 1500 > "$O/saludos.txt" 2>&1 &) ; sleep 1
s appops set $P SYSTEM_ALERT_WINDOW allow
en(){ c control seek "{\"position\":$1}" >/dev/null; }
va(){ timeout 40 python3 $D/celular.py now 2>/dev/null | python3 -c 'import sys,json; t=sys.stdin.read(); j=json.loads(t[t.index("{"):]); print(j.get("song"), "suena" if j["playing"] else "NO suena", j["position"]//1000, "s, vienen", len(j["upNext"]))'; }
graba(){ timeout 40 adb shell screenrecord --time-limit $2 --bit-rate 8000000 /sdcard/l.mp4 </dev/null; adb pull /sdcard/l.mp4 "$O/$1.mp4" >/dev/null; }
di "mandar canción: $(c play 0)"; sleep 9; di "$(va)"; cap suena; en 20000; sleep 1.5; cap numb-20s; graba numb 14; en 60000; sleep 1; cap tras-saltar; di "$(va) $(mem)"
k 19; sleep 2; cap quien-canta; t ver > "$O/textos-info.txt"; k 4; sleep 1.2; cap atras-vuelve-a-la-letra; k 19; sleep 1; k 20; sleep 1.2; cap abajo-cierra-la-info; k 20; sleep 1.5; cap cola; k 4; sleep 1.2; cap cierra-cola
k 23; sleep 1.2; cap botones; k 22 22 22 22 22 22; sleep 0.6; cap ultimo-boton; k 21 21 21 21 21; k 23; sleep 1; di "tras OK dos veces: $(va)"
c jump 1 >/dev/null; sleep 6; en 45000; sleep 2; cap espanol; graba espanol 14; k 19; sleep 1.5; c jump 2 >/dev/null; sleep 3; cap cambia-con-info-abierta; sleep 3; en 40000; sleep 2; cap japones; di "$(va) $(vivo)"
c jump 3 >/dev/null; sleep 7; cap sin-letra; k 20; sleep 1; k 4; sleep 1; di "sin letra: $(va)"
c jump 4 >/dev/null; sleep 5; en 60000; sleep 2; cap queen; k 4; sleep 1; k 4; sleep 2; cap sigue-en-la-app; di "tras Atrás: $(va)"
k 3; sleep 3; di "desde la casa: $(c play 0)"; sleep 9; cap desde-casa; di "$(s dumpsys window | grep -m1 mCurrentFocus)"
s settings put system font_scale 1.3; sleep 4; en 30000; sleep 4; cap letra-grande; k 19; sleep 1.5; cap letra-grande-info; k 4; k 23; sleep 1; cap letra-grande-botones; s settings put system font_scale 1.0; sleep 3
c control shuffle '{"value":true}' >/dev/null; c control repeat '{"value":2}' >/dev/null; sleep 1; cap azar-y-repetir; c control play >/dev/null
# el foco sobre «Repetir» con sus tres nombres, y con letra grande
c jump 0 >/dev/null; sleep 6; c control repeat '{"value":1}' >/dev/null; c control pause >/dev/null; k 23; k 23; sleep 0.5; c control pause >/dev/null; k 22 22 22 22 22 22; sleep 0.6; cap foco-repetir-esta; k 23; sleep 0.6; cap foco-repetir-otra; s settings put system font_scale 1.3; sleep 5; k 22 22 22 22 22 22; sleep 0.6; cap foco-repetir-letra-grande; s settings put system font_scale 1.0; sleep 4
c control repeat '{"value":0}' >/dev/null; c control play >/dev/null
# la cola: ← a los botones y → de vuelta
k 20; sleep 1; k 21; sleep 0.6; cap cola-izquierda; k 22 22 22 22 22 22 22; sleep 0.6; cap cola-de-vuelta; k 4; sleep 1
k 23; sleep 0.8; k 22 22; k 23; sleep 2; cap corazon; k 23; sleep 1; cap corazon-otra-vez
# Inicio con música sonando, y el botón para volver
for i in 1 2 3; do k 4; sleep 1.5; cap "atras-$i"; done; di "en Inicio: $(va)"
# apagar la tele después de salir de la app
c play 0 >/dev/null; sleep 6; k 3; sleep 3; di "con otra app adelante: $(va)"; k 223; sleep 4; di "tele apagada: $(va)"; k 224; sleep 4; di "tele prendida: $(va)"; s am start -n $P/.MainActivity >/dev/null; sleep 3
c control repeat '{"value":2}' >/dev/null; c control shuffle '{"value":true}' >/dev/null
s am start -a android.intent.action.VIEW -d "https://music.youtube.com/watch?v=5qZQEq_C3vc" -p $P >/dev/null; sleep 1.2; cap enlace-recien; sleep 11; cap enlace-de-musica; di "enlace de YouTube Music: $(va)"; k 20; sleep 2; cap radio-que-sigue; k 4
# desde el celular: radio, repetir, me gusta en una canción de la radio
c play 0 >/dev/null; sleep 5; c control repeat '{"value":0}' >/dev/null; c control shuffle '{"value":false}' >/dev/null; c control radio >/dev/null; sleep 6; di "radio pedida: $(va)"
c control next >/dev/null; sleep 6; c control like '{"value":true}' >/dev/null; sleep 4; cap gusta-de-la-radio; di "me gusta de la radio: $(grep -c 'POST /changes firma BIEN' "$O/saludos.txt")"
c play 4 >/dev/null; sleep 5; c control repeat '{"value":2}' >/dev/null; sleep 1; c control repeat '{"value":0}' >/dev/null; sleep 6; di "apagar repetir en la última: $(va)"
# 12 minutos seguidos, cambiando de canción cada 40 s: la memoria no puede crecer
c play 0 >/dev/null; for m in $(seq 3); do sleep 36; c control next >/dev/null; [ $((m % 3)) = 0 ] && di "minuto $((m*2/3)): $(mem) $(va)"; done
sleep 2; di "final: $(vivo) $(mem)"
s logcat -d | grep -vE 'sig=|token' | grep -E "MochiTube|AndroidRuntime|ANR in|ExoPlayer|$P" | tail -500 > "$O/log.txt"; di "caídas: $(grep -c 'FATAL EXCEPTION' "$O/log.txt")"
