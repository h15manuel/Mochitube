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
busca(){ for i in $(seq 9); do s input keyevent 127; s input keyevent 19; sleep 1; t hay "$1" >/dev/null && return 0; sleep 3; done; di "no apareció: $1"; return 1; }
ver $V 11; busca Suscribirme && { cap controles; t ver > "$O/textos-reproductor.txt"; di "me gusta como botón: $(grep -cE '  (Me gusta|Te gusta)$' "$O/textos-reproductor.txt"), línea: $(grep -E 'me gusta' "$O/textos-reproductor.txt" | head -1 | cut -c20-)"; t toca Suscribirme; sleep 2; cap suscrito; }
busca Comentarios && { t toca Comentarios; sleep 7; cap comentarios; t ver > "$O/textos-comentarios.txt"; di "comentarios: $(wc -l < "$O/textos-comentarios.txt")"; k 20 20 20; sleep 1; cap comentarios-baja; k 23; sleep 1; cap comentario-abierto; }
k 4 4 4; sleep 2
inicio(){ k 4 4 4; s am start -n $P/.MainActivity >/dev/null; sleep 3; }
inicio; sleep 3; k 19 19; cap portada-barra; k 20; sleep 1; cap portada-ver; k 22; sleep 1; cap portada-mas; t ver > "$O/textos-portada1.txt"; k 22; sleep 2; cap portada-idea2; k 22; sleep 2; cap portada-idea3; t ver > "$O/textos-portada3.txt"; k 21 21; sleep 2; cap portada-atras; di "pasar ideas: $(cmp -s "$O/textos-portada1.txt" "$O/textos-portada3.txt" && echo REVISAR || echo cambia)"
k 20; sleep 2; cap fila-1; k 22; sleep 1; cap fila-2; k 20; sleep 2; cap fila-otra; k 20; sleep 2; cap fila-tercera
inicio; t toca Ajustes; sleep 3; k 20; sleep 1; cap ajustes-portada; k 20 23; sleep 2; k 20; sleep 1; cap ajustes-dentro; inicio; t toca Buscar; sleep 5; k 20; sleep 1; cap buscar-campo; k 20; sleep 1; cap buscar-abajo
inicio; t toca Suscripciones; sleep 8; cap subs-local; t toca Tú; sleep 4; cap tu-local; t ver > "$O/textos-tu.txt"
t toca "Cambiar de cuenta"; sleep 3; cap ventana; t ver > "$O/textos-ventana.txt"; t toca "Añadir una cuenta"; sleep 2.5; cap nueva; t toca Zorro; sleep 0.7; t toca Morado; sleep 0.7; cap nueva-zorro
t toca Nombre; sleep 1; s input text Familia; sleep 1; k 4; sleep 1; cap nueva-escrita; t toca Crear; sleep 7; t toca Tú; sleep 3; cap familia; t toca "Cambiar de cuenta"; sleep 3; cap ventana-dos
t toca "Administrar cuentas"; sleep 1.5; cap administrar; t toca "Familia"; sleep 2; cap opciones; t ver > "$O/textos-opciones.txt"; t toca "Poner una clave"; sleep 2; cap clave-nueva; k 8 11 9 14; sleep 2; cap clave-repite; k 8 11 9 14; sleep 2.5; cap clave-puesta
t toca Listo; sleep 1; t toca Invitado; sleep 8; t toca Tú; sleep 2; t toca "Cambiar de cuenta"; sleep 2.5; cap con-candado; t toca Familia; sleep 2; cap pide-clave; k 7 7 7 7; sleep 2; cap clave-mala; di "con clave mala: $(t hay 'Esa no es' >/dev/null && echo 'no entra' || echo REVISAR)"
k 7 7 7 7; sleep 1.5; k 7 7 7 7; sleep 1.5; k 7 7 7 7; sleep 1.5; cap olvide; k 7 7 7 7; sleep 2; cap muchos; di "tras 5: $(t ver | grep -i espera | cut -c20-)"; t toca "Olvidé la clave"; sleep 2; cap olvide-hoja; di "olvidé: $(t hay '¿Olvidaste la clave?' >/dev/null && echo 'pide esperar un día' || echo REVISAR)"; t toca "Pedir borrarla"; sleep 1.5; t toca "Olvidé la clave"; sleep 1.5; cap olvide-espera; di "pedido: $(t hay 'Todavía no se puede' >/dev/null && echo 'hay que esperar' || echo REVISAR)"; t toca Entendido; sleep 25; k 8 11 9 14; sleep 8; t toca Tú; sleep 2; cap entro; di "con la buena: $(t hay Familia >/dev/null && echo entra || echo REVISAR)"
s am force-stop $P; s am start -n $P/.MainActivity >/dev/null; sleep 9; cap al-abrir-con-clave; di "al abrir: $(t hay 'Quién va a ver' >/dev/null && echo pregunta || echo REVISAR)"; k 4; sleep 2; di "Atrás con clave: $(s dumpsys window | grep mCurrentFocus | grep -q $P && echo REVISAR || echo 'sale de la app')"
s am start -n $P/.MainActivity >/dev/null; sleep 3; t toca Familia; sleep 2; k 8 11 9 14; sleep 8; cap adentro
ver $V 11; busca Guardar && { t toca Guardar; sleep 2; cap guardar; t toca "Crear una lista"; sleep 2; t toca Nombre; sleep 1; s input text Favoritas; sleep 1; k 4; sleep 1; t toca Crear; sleep 2; busca Guardar; t toca Guardar; sleep 2; cap guardado; k 4; }; k 4 4 4; sleep 2
inicio; t toca Tú; sleep 4; cap listas; t ver > "$O/textos-listas.txt"; for i in 1 2 3 4 5 6; do t ver | grep "\*" | grep -q Favoritas && break; k 20; sleep 1; done; cap listas-abajo; k 23; sleep 4; cap lista-abierta; t toca Opciones; sleep 2; cap lista-opciones; k 4; sleep 1
for i in 1 2 3 4; do t ver | grep "\*" | grep -q Rick && break; k 20; sleep 1; done; cap foco-en-lista; s input keyevent --longpress 23; sleep 2; cap menu-en-lista; t ver > "$O/textos-menu.txt"; di "menú en la lista: $(t hay 'Quitar de «Favoritas»' >/dev/null && echo 'ofrece quitar' || echo REVISAR)"; t toca "Quitar de «Favoritas»"; sleep 2.5; cap lista-vacia; k 19; cap foco-tras-quitar; k 4; sleep 2; cap tu-despues
t toca "Crear una lista"; sleep 2; cap crear-desde-tu; k 4 4; sleep 1
di "$([ -n "$(s pidof $P)" ] && echo viva || echo CAÍDA)"
s logcat -d | grep -vE 'sig=|token' | grep -E "MochiTube|AndroidRuntime|ANR in|$P" | tail -600 > "$O/log.txt"; di "caídas: $(grep -c 'FATAL EXCEPTION' "$O/log.txt")"
