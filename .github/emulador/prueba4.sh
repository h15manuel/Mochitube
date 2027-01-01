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
s am start -W -n $P/.MainActivity | grep TotalTime; sleep 12; cap inicio
adb emu redir add tcp:47821:47821; for x in 47802 47803; do adb emu redir add tcp:$x:$x; done
ajustes(){ s am start -n $P/.MainActivity >/dev/null; sleep 3; k 4 4 4; sleep 1; s am start -n $P/.MainActivity >/dev/null; sleep 3; t toca Ajustes; sleep 2.5; t ultimo "Conectar un celular"; sleep 2.5; }
ajustes; t ultimo "Conectar un celular"; sleep 3; cap conectar; (python3 $D/tubo.py vincular > "$O/vincular.txt" 2>&1 &); sleep 5; cap numero; t toca "Sí, es el mismo"; sleep 3; di "vincular: $(tail -1 "$O/vincular.txt")"; cap vinculado; k 4; sleep 2; cap dispositivos; t ver > "$O/textos-dispositivos.txt"
# la misma cuenta en el celular y en la tele
inicio(){ s am start -n $P/.MainActivity >/dev/null; sleep 3; k 4 4 4; sleep 1; s am start -n $P/.MainActivity >/dev/null; sleep 3; }
une(){ (python3 $D/tubo.py cuenta-unir "$@" > "$O/unir.txt" 2>&1 &); sleep 4; }
s appops set $P SYSTEM_ALERT_WINDOW allow; di "sin confirmar: $(m cuenta-ajena)"
inicio; une 042715 Nacho; cap numero-cuenta; t ver > "$O/textos-numero.txt"; k 20; k 23; sleep 2.5; di "OK apurado: $(tail -1 "$O/unir.txt")"
une 042715 Nacho; t toca "Sí, es el mismo"; sleep 2; cap cual-es; t ver > "$O/textos-cual.txt"; t toca "Es nueva aquí"; sleep 3; di "unir: $(cat "$O/unir.txt" | tr '\n' ' ' | sed 's/[0-9a-f-]\{36\}/GRUPO/')"
di "1ª vez: $(m cuenta-datos pone)"; inicio; t toca Tú; sleep 3; t toca "Cambiar de cuenta"; sleep 3; cap ventana-unida; t toca "Nacho de prueba"; sleep 8; t toca Tú; sleep 4; cap tu-unida; t ver > "$O/textos-tu.txt"
di "2ª vez: $(m cuenta-datos)"; k 3; sleep 7; di "con la app cerrada: $(m cuenta-datos)"; une 111222 Nacho; sleep 4; cap unir-desde-la-casa; di "desde la casa: $(ve)"; k 4; sleep 2; k 223; sleep 4; di "dormida: $(m cuenta-datos) | $(ve)"; k 224
di "un extraño: $(m extrano)"
s logcat -d | grep -vE 'sig=|token' | grep -E "MochiTube|AndroidRuntime|ANR in|$P" | tail -600 > "$O/log.txt"; di "caídas: $(grep -c 'FATAL EXCEPTION' "$O/log.txt")"
