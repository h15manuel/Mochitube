#!/bin/bash
# Cuentas sin usuario, fecha de subida y comentarios en la tele.
APK=$1; O=$2; mkdir -p "$O"; P=com.mochi.tube; D=.github/emulador; R=$O/resultado.txt; export SIM=$PWD/sim.json; n=0; V=dQw4w9WgXcQ
s(){ timeout 60 adb shell "$@" </dev/null | tr -d '\r'; }
cap(){ n=$((n+1)); adb exec-out screencap -p > "$O/$(printf %02d $n)-$1.png"; }
di(){ echo "[$(date +%T)] $*" | tee -a "$R"; }
k(){ for x in "$@"; do s input keyevent "$x"; sleep 0.7; done; }
t(){ timeout 60 python3 $D/toca.py "$@"; }
m(){ timeout 90 python3 $D/tubo.py "$@" 2>&1 | tail -${L:-4}; }
ve(){ echo "$(s dumpsys window | grep -m1 mCurrentFocus | grep -q $P && echo ADELANTE || echo detrás), $(s dumpsys power | grep -m1 mWakefulness=)"; }
adb install -r "$APK" | tail -1; s settings put secure immersive_mode_confirmations confirmed; s logcat -c
s am start -W -n $P/.MainActivity | grep TotalTime; sleep 12; cap inicio
ver(){ s am start -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=$1" -p $P >/dev/null; sleep ${2:-9}; }
ver $V; cap video; k 19; sleep 1.5; cap controles; t ver > "$O/textos-reproductor.txt"; di "fecha: $(grep -E ' de [a-z]+|Subido|En vivo' "$O/textos-reproductor.txt" | head -2)"
t toca Comentarios; sleep 6; cap comentarios; k 20 20 20; sleep 1; cap comentarios-baja; k 23; sleep 1; cap comentario-abierto; k 4; sleep 1.5
t hay Suscribirme >/dev/null || k 23; t toca Suscribirme; sleep 2; cap suscrito; t hay Suscrito; di "se puede dar me gusta: $(t hay 'Me gusta' >/dev/null && echo SÍ || echo no)"; k 4 4 4; sleep 2
ver M7lc1UVf-VE 6; k 4 4 4; sleep 2; s am force-stop $P; s am start -n $P/.MainActivity >/dev/null; sleep 12; cap inicio-aprende
t toca Suscripciones; sleep 10; cap subs-local; t toca Tú; sleep 4; cap tu-local; t toca "Cambiar de cuenta"; sleep 2.5; cap cuentas; t ver > "$O/textos-cuentas.txt"
t toca "Crear una cuenta sin usuario"; sleep 2; cap nombre; t toca Nombre; sleep 1; s input text Familia; sleep 1; k 4; sleep 1; cap nombre-escrito; t ver > "$O/textos-nombre.txt"; t toca Crear; sleep 8; cap cuenta-nueva; t ver > "$O/textos-nueva.txt"
t toca Tú; sleep 3; cap tu-nueva; t toca "Cambiar de cuenta"; sleep 2.5; cap dos-cuentas; t toca Invitado; sleep 7; t toca Tú; sleep 3; cap de-vuelta
t toca "Cambiar de cuenta"; sleep 2.5; t toca Familia; sleep 5; t toca Tú; sleep 2; t toca "Cambiar de cuenta"; sleep 2; t toca "Borrar"; sleep 2; cap borrar; di "$([ -n "$(s pidof $P)" ] && echo viva || echo CAÍDA)"
s logcat -d | grep -vE 'sig=|token' | grep -E "MochiTube|AndroidRuntime|ANR in|$P" | tail -600 > "$O/log.txt"; di "caídas: $(grep -c 'FATAL EXCEPTION' "$O/log.txt")"
