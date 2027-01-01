#!/bin/bash
# Videos que manda el celular con la tele en otra app, dormida o sin permiso; cuentas sin usuario, fecha de subida y comentarios.
APK=$1; O=$2; mkdir -p "$O"; P=com.mochi.tube; D=.github/emulador; R=$O/resultado.txt; export SIM=$PWD/sim.json; n=0; V=dQw4w9WgXcQ
s(){ timeout 60 adb shell "$@" </dev/null | tr -d '\r'; }
cap(){ n=$((n+1)); adb exec-out screencap -p > "$O/$(printf %02d $n)-$1.png"; }
di(){ echo "[$(date +%T)] $*" | tee -a "$R"; }
k(){ for x in "$@"; do s input keyevent "$x"; sleep 0.7; done; }
t(){ timeout 60 python3 $D/toca.py "$@"; }
m(){ timeout 90 python3 $D/tubo.py "$@" 2>&1 | tail -${L:-4}; }
ve(){ echo "$(s dumpsys window | grep -m1 mCurrentFocus | grep -q $P && echo ADELANTE || echo detrás), $(s dumpsys power | grep -m1 mWakefulness=)"; }
adb install -r "$APK" | tail -1; s settings put secure immersive_mode_confirmations confirmed; s logcat -c
s am start -W -n $P/.MainActivity | grep TotalTime; sleep 14; cap inicio-sin-cuenta
adb emu redir add tcp:47821:47821; for x in 47802 47803; do adb emu redir add tcp:$x:$x; done
t toca Ajustes || t toca Configuración; sleep 3; t toca "Conectar un celular" || t toca Dispositivos; sleep 3
t toca "Conectar un celular"; sleep 3; cap conectar; (python3 $D/tubo.py vincular > "$O/vincular.txt" 2>&1 &); sleep 5; cap numero; t toca "Sí, es el mismo"; sleep 3; di "vincular: $(tail -1 "$O/vincular.txt")"; cap vinculado; k 4; sleep 2; cap dispositivos; t ver > "$O/textos-dispositivos.txt"
di "un extraño: $(m extrano)"
s appops set $P SYSTEM_ALERT_WINDOW deny; k 3; sleep 7; di "sin permiso, desde la casa: $(m abrir $V) | $(ve)"
s appops set $P SYSTEM_ALERT_WINDOW allow; di "la tele contesta de fondo: $(m estado) | $(ve)"; di "con permiso, desde la casa: $(m abrir $V) | $(ve)"; cap video-adelante
k 23; sleep 2; cap fecha; t ver > "$O/textos-reproductor.txt"; t toca Comentarios; sleep 6; cap comentarios; k 20 20; sleep 1; cap comentarios-baja; k 4; sleep 1
k 23; t toca Suscribirme; sleep 2; cap suscrito; k 4; k 4; sleep 2
k 3; sleep 7; k 223; sleep 4; di "dormida: $(ve)"; di "video a la tele dormida: $(m abrir M7lc1UVf-VE) | $(ve)"; cap dormida-video
k 3; sleep 7; di "seguir desde el celular: $(m orden '{"c":"sonar","si":true}') | $(ve)"; cap seguir
k 4; k 4; sleep 2; s am force-stop $P; s am start -n $P/.MainActivity >/dev/null; sleep 12; cap inicio-aprende
t toca Suscripciones; sleep 9; cap subs-local; t toca Tú; sleep 4; cap tu-local; t toca "Cambiar de cuenta"; sleep 3; cap cuentas; t ver > "$O/textos-cuentas.txt"
t toca "Crear una cuenta sin usuario"; sleep 2; s input text Familia; sleep 1; cap nombre; k 4; sleep 1; t toca Crear; sleep 7; cap cuenta-nueva; t ver > "$O/textos-nueva.txt"
t toca "Cambiar de cuenta"; sleep 2; cap dos-cuentas; t toca Invitado; sleep 6; cap de-vuelta; di "$(s pidof $P >/dev/null && echo viva || echo CAÍDA)"
# la música con la tele dormida
t toca Ajustes; sleep 3; t toca "Conectar un celular" || t toca Dispositivos; sleep 3
for i in 1 2 3 4; do t hay "Conectar Mochy Music" >/dev/null && break; k 20 20; done
t toca "Conectar Mochy Music"; sleep 3; COD=$(t codigo); [ -n "$COD" ] && di "Mochy: $(timeout 40 python3 $D/celular.py vincular 127.0.0.1 "$COD" 2>&1 | tail -1)"; k 4
(timeout 400 python3 $D/celular.py hola 380 > "$O/saludos.txt" 2>&1 &); k 3; sleep 7; k 223; sleep 4; di "dormida: $(ve)"; timeout 40 python3 $D/celular.py play 0 | tail -1; sleep 8; di "música a la tele dormida: $(ve)"; cap dormida-musica
k 3; sleep 2; k 223; sleep 3; adb reboot; adb wait-for-device; for i in $(seq 30); do [ "$(s getprop sys.boot_completed)" = 1 ] && break; sleep 3; done; sleep 25
for x in 47821 47803; do adb emu redir add tcp:$x:$x; done; di "recién prendida: $(m estado)"; di "video recién prendida: $(m abrir $V) | $(ve)"; cap tras-reiniciar
s dumpsys meminfo $P | grep -m1 TOTAL; s logcat -d | grep -vE 'sig=|token' | grep -E "MochiTube|AndroidRuntime|ANR in|$P" | tail -600 > "$O/log.txt"; di "caídas: $(grep -c 'FATAL EXCEPTION' "$O/log.txt")"
