package com.mochi.tube.ui

import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Imagenes
import com.mochi.tube.data.Yt
import com.mochi.tube.player.Reproductor
import com.mochi.tube.ui.tele.Formas
import com.mochi.tube.ui.tele.Tonos
import kotlinx.coroutines.launch

/** Secciones de Configuración: cada una es una tarjeta con su forma de color y su propia página. */
enum class SeccionAjustes(val grupo: String, val titulo: String, val icono: ImageVector, val forma: Shape, val tono: Color, val ancha: Boolean = false) {
    REPRODUCCION("Al ver un video", "Reproducción", AppIcons.Play, Formas.Sol, Tonos.Celeste, ancha = true),
    SPONSORBLOCK("Al ver un video", "SponsorBlock", AppIcons.Escudo, Formas.Trebol, Tonos.Verde),
    DATOS("Al ver un video", "Almacenamiento", AppIcons.Disco, Formas.Gema, Tonos.Violeta),
    DISPOSITIVOS("Tu tele", "Dispositivos", com.mochi.diseno.AppIcons.Tv, Formas.Galleta, Tonos.Azul, ancha = true),
    AVISOS("Tu app", "Notificaciones", AppIcons.Campana, Formas.Sol, Tonos.Violeta, ancha = true),
    PERSONALIZAR("Tu app", "Personalización", AppIcons.Paleta, Formas.Rafaga, Tonos.Rosa),
    CUENTA("Tu app", "Cuenta", AppIcons.User, Formas.Trebol, Tonos.Agua),
    ACERCA("Tu app", "Actualizar y créditos", AppIcons.Info, Formas.Rafaga, Tonos.Rojo, ancha = true),
}

/** Lo que encuentra «Buscar ajustes»: el nombre del ajuste, otras palabras con que se lo puede buscar y dónde está. */
private class Hallazgo(val titulo: String, val palabras: String, val seccion: SeccionAjustes)

private val Buscables = listOf(
    Hallazgo("Calidad en Wi‑Fi", "video resolucion 4k 1080 720 hd", SeccionAjustes.REPRODUCCION),
    Hallazgo("Calidad con datos móviles", "video resolucion 4g 5g internet", SeccionAjustes.REPRODUCCION),
    Hallazgo("Velocidad al empezar", "rapido lento", SeccionAjustes.REPRODUCCION),
    Hallazgo("HDR", "colores imagen bateria", SeccionAjustes.REPRODUCCION),
    Hallazgo("Formato nuevo de YouTube", "sabr calidad 360p cortes", SeccionAjustes.REPRODUCCION),
    Hallazgo("Modo ambiente", "luz colores fondo", SeccionAjustes.REPRODUCCION),
    Hallazgo("Audio original", "idioma doblaje sonido", SeccionAjustes.REPRODUCCION),
    Hallazgo("Cómo se ven los subtítulos", "tamaño letra fondo altura", SeccionAjustes.REPRODUCCION),
    Hallazgo("Volumen estable", "sonido parejo", SeccionAjustes.REPRODUCCION),
    Hallazgo("Subtítulos al empezar", "texto letras", SeccionAjustes.REPRODUCCION),
    Hallazgo("Gestos de brillo y volumen", "deslizar", SeccionAjustes.REPRODUCCION),
    Hallazgo("Deslizar para adelantar", "gestos retroceder", SeccionAjustes.REPRODUCCION),
    Hallazgo("Cuánto salta el doble toque", "segundos adelantar", SeccionAjustes.REPRODUCCION),
    Hallazgo("Reproducción automática", "siguiente solo autoplay", SeccionAjustes.REPRODUCCION),
    Hallazgo("Segundo plano", "pantalla apagada", SeccionAjustes.REPRODUCCION),
    Hallazgo("Ventana flotante", "pip ventanita", SeccionAjustes.REPRODUCCION),
    Hallazgo("Saltar patrocinios", "sponsorblock avisos anuncios intro", SeccionAjustes.SPONSORBLOCK),
    Hallazgo("Vaciar la caché", "espacio borrar memoria miniaturas", SeccionAjustes.DATOS),
    Hallazgo("Espacio máximo", "cache memoria mb gb", SeccionAjustes.DATOS),
    Hallazgo("Buffer", "carga se corta internet", SeccionAjustes.DATOS),
    Hallazgo("Latencia en los directos", "vivo stream", SeccionAjustes.DATOS),
    Hallazgo("Estadísticas en los directos", "vivo stream", SeccionAjustes.DATOS),
    Hallazgo("Conectar mi tele", "dispositivos aparatos encender tv ia inteligencia", SeccionAjustes.DISPOSITIVOS),
    Hallazgo("Notificaciones inteligentes", "avisos campanita videos nuevos canales", SeccionAjustes.AVISOS),
    Hallazgo("Resumen del día", "avisos notificaciones hora", SeccionAjustes.AVISOS),
    Hallazgo("Horario de silencio", "avisos notificaciones noche no molestar", SeccionAjustes.AVISOS),
    Hallazgo("Estilo de Inicio", "lista grilla personalizacion", SeccionAjustes.PERSONALIZAR),
    Hallazgo("Shorts en Recomendados", "inicio", SeccionAjustes.PERSONALIZAR),
    Hallazgo("Bordes de miniatura", "esquinas redondeado", SeccionAjustes.PERSONALIZAR),
    Hallazgo("Velocidad de animación", "movimiento", SeccionAjustes.PERSONALIZAR),
    Hallazgo("Cuenta de YouTube", "vincular entrar salir sesion", SeccionAjustes.CUENTA),
    Hallazgo("Buscar actualizaciones", "version nueva actualizar", SeccionAjustes.ACERCA),
    Hallazgo("Lo que no te recomiendo", "no me interesa ocultar canal bloquear perdonar", SeccionAjustes.PERSONALIZAR),
    Hallazgo("Versiones de prueba", "beta desarrollo", SeccionAjustes.ACERCA),
    Hallazgo("Créditos", "mochy music smarttube acerca", SeccionAjustes.ACERCA),
)

private fun sinTildes(t: String) = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace('‑', '-')

/** Portada de Configuración, como la de Mochy Music: título enorme, buscar, recomendaciones y las tarjetas por grupo. */
@Composable
fun AjustesScreen(onSeccion: (SeccionAjustes) -> Unit, onBack: () -> Unit) {
    var busca by rememberSaveable { mutableStateOf("") }
    PaginaMochy("Configuración", onBack, tono = Tonos.Azul) {
        CampoBuscar(busca) { busca = it }
        val q = sinTildes(busca.trim())
        if (q.isNotEmpty()) {
            val salen = Buscables.filter { h -> sinTildes("${h.titulo} ${h.palabras} ${h.seccion.titulo}").let { t -> q.split(' ').all { it in t } } }
            if (salen.isEmpty()) Nota("No encontré ningún ajuste con «${busca.trim()}».")
            else GrupoAjustes("Resultados") { salen.forEach { h -> FilaIr(null, h.titulo, sub = "Ajustes › ${h.seccion.titulo}") { onSeccion(h.seccion) } } }
            return@PaginaMochy
        }
        GrupoAjustes("Recomendaciones") {
            if (!Ajustes.sponsorBlock) Recomendado(AppIcons.Escudo, "Saltar patrocinios solo con SponsorBlock", "En SponsorBlock") { onSeccion(SeccionAjustes.SPONSORBLOCK) }
            else Recomendado(AppIcons.Grilla, "Cambiar el estilo de Inicio", "En Personalización") { onSeccion(SeccionAjustes.PERSONALIZAR) }
            Divisor(Modifier.padding(horizontal = 22.dp))
            Recomendado(AppIcons.Calidad, "Elegir una calidad aparte para datos móviles", "En Reproducción") { onSeccion(SeccionAjustes.REPRODUCCION) }
        }
        SeccionAjustes.entries.groupBy { it.grupo }.forEach { (grupo, suyas) ->
            Rotulo(grupo)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                suyas.filter { it.ancha && it != SeccionAjustes.ACERCA }.forEach { s -> TarjetaSeccion(s, Modifier.fillMaxWidth()) { onSeccion(s) } }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    suyas.filter { !it.ancha }.forEach { s -> TarjetaSeccion(s, Modifier.weight(1f)) { onSeccion(s) } }
                }
                if (SeccionAjustes.ACERCA in suyas) TarjetaSeccion(SeccionAjustes.ACERCA, Modifier.fillMaxWidth()) { onSeccion(SeccionAjustes.ACERCA) }
            }
        }
    }
}

/** Ícono y nombre abajo; en la esquina, la forma con su tono (Reproducción lleva barras de sonido). */
@Composable
private fun TarjetaSeccion(s: SeccionAjustes, modifier: Modifier, onClick: () -> Unit) = TarjetaMochy(modifier, radio = 28.dp, onClick = onClick) {
    Box(Modifier.fillMaxWidth().heightIn(min = 116.dp)) {
        if (s == SeccionAjustes.REPRODUCCION) Box(Modifier.align(Alignment.BottomEnd).padding(end = 24.dp).size(150.dp, 92.dp).drawBehind(barras(s.tono)))
        else Box(Modifier.align(Alignment.TopEnd).offset(x = 26.dp, y = (-22).dp).size(if (s.ancha) 132.dp else 104.dp).clip(s.forma).background(s.tono))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 12.dp, top = 40.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(s.icono, null, Modifier.size(22.dp), tint = Color.White)
            Text(s.titulo, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Barras que salen desde abajo, como la tarjeta ancha de Mochy Music. */
private fun barras(color: Color): androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
    val alturas = floatArrayOf(0.35f, 0.6f, 0.85f, 0.55f, 1f, 0.72f, 0.45f, 0.62f, 0.3f)
    val paso = size.width / alturas.size
    alturas.forEachIndexed { i, a ->
        val alto = size.height * a
        drawRoundRect(color, Offset(paso * i, size.height - alto), Size(paso * 0.58f, alto + paso), CornerRadius(paso))
    }
}

/** «Buscar ajustes»: cápsula gris, como la de Mochy Music. */
@Composable
private fun CampoBuscar(valor: String, onChange: (String) -> Unit) {
    val teclado = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    androidx.compose.foundation.text.BasicTextField(
        value = valor, onValueChange = onChange, singleLine = true,
        textStyle = androidx.compose.material3.LocalTextStyle.current.copy(color = Color.White, fontSize = 16.sp),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { teclado?.hide() }),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Buscar ajustes" },
        decorationBox = { campo ->
            Row(Modifier.fillMaxWidth().clip(CircleShape).background(Pal.CardStrong).heightIn(min = 54.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (valor.isEmpty()) Text("Buscar ajustes", color = Pal.Placeholder, fontSize = 16.sp)
                    campo()
                }
                if (valor.isNotEmpty()) Box(Modifier.size(44.dp).clip(CircleShape).clickable { onChange("") }.semantics { contentDescription = "Borrar" }, contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Close, null, Modifier.size(18.dp), tint = Pal.Muted)
                }
            }
        },
    )
}

/** Recomendación: ícono arriba, lo que hace y, chica, la ruta. */
@Composable
private fun Recomendado(icono: ImageVector, titulo: String, ruta: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxWidth().nacePagina().resaltado(src, 22.dp).clickable(src, null, onClick = onClick).padding(horizontal = 22.dp, vertical = 14.dp)) {
        Icon(icono, null, Modifier.size(22.dp), tint = Color.White)
        Text(titulo, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp, modifier = Modifier.padding(top = 10.dp))
        Text(ruta, fontSize = 12.5.sp, color = Pal.Muted, modifier = Modifier.padding(top = 2.dp))
    }
}

/** Una sección de Configuración: título grande, su tono arriba y bloques redondeados. */
@Composable
fun SeccionAjustesScreen(s: SeccionAjustes, onVincular: () -> Unit, onBack: () -> Unit, onSeccion: (SeccionAjustes) -> Unit = {}, onAvisos: () -> Unit = {}) {
    PaginaMochy(s.titulo, onBack, tono = s.tono) {
        when (s) {
            SeccionAjustes.CUENTA -> Cuenta(onVincular)
            SeccionAjustes.DISPOSITIVOS -> MochiTemaCelular { com.mochi.tube.ui.aparatos.DispositivosPagina() }
            SeccionAjustes.AVISOS -> Notificaciones(onVincular, onAvisos)
            SeccionAjustes.PERSONALIZAR -> Personalizar()
            SeccionAjustes.SPONSORBLOCK -> SponsorBlock()
            SeccionAjustes.DATOS -> Datos()
            SeccionAjustes.ACERCA -> Acerca()
            SeccionAjustes.REPRODUCCION -> Reproduccion(onSeccion)
        }
    }
}

/** Opciones en chips que bajan de línea (con letra grande no se esconden «1080p» ni «Máximo»). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun Opciones(titulo: String?, sub: String?, content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
        if (titulo != null) Text(titulo, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (sub != null) Text(sub, color = Pal.Muted, fontSize = 12.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
    }
}

/** Nota chica debajo de un grupo. */
@Composable
internal fun Nota(texto: String) = Text(texto, color = Pal.Muted, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp))

// ---------- Cuenta

@Composable
private fun Cuenta(onVincular: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { EstadoBiblio.cargar() }
    val c = EstadoBiblio.cuenta
    TarjetaMochy(Modifier.fillMaxWidth(), radio = 28.dp) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(78.dp).clip(CircleShape).background(Pal.CardStrong), contentAlignment = Alignment.Center) {
                if (c?.foto != null) RedImagen(c.foto, Modifier.fillMaxSize(), anchoMax = 240)
                else if (Yt.local) ImagenCuenta(com.mochi.tube.data.Locales.actual, Modifier.fillMaxSize())
                else Icon(AppIcons.User, null, Modifier.size(32.dp), tint = Pal.Muted)
            }
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                Text(if (Yt.local) (if (com.mochi.tube.data.Locales.actual.con.isEmpty()) "SOLO EN ESTE CELULAR" else "EN TUS APARATOS") else "CUENTA DE YOUTUBE", fontFamily = Mono, fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
                Text(c?.nombre ?: if (Yt.local) com.mochi.tube.data.Locales.actual.nombre else "Cargando…", fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(c?.email ?: "Vincula tu cuenta de YouTube para comentar y dar me gusta", color = Pal.Muted, fontSize = 12.5.sp)
            }
        }
        Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)) { GhostButton("Cambiar de cuenta", AppIcons.User, { Cuentas.abierta = true }) }
        Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            if (c == null) PrimaryButton("Vincular cuenta", AppIcons.User, onVincular)
            else GhostButton("Salir de la cuenta", null, {
                scope.launch {
                    toast(ctx, if (Cuentas.salir()) "Saliste de tu cuenta" else "No pude salir. Prueba de nuevo")
                }
            })
        }
    }
    Nota("La cuenta se vincula con un código en yt.be/activate, igual que en SmartTube. Mochi Tube nunca ve tu contraseña y la sesión queda guardada solo en este teléfono. Una cuenta sin usuario guarda tu historial, tus canales y tus videos para después solo aquí.")
}

// ---------- Reproducción

@Composable
private fun Reproduccion(onSeccion: (SeccionAjustes) -> Unit) {
    GrupoAjustes("Calidad de video") {
        Opciones("En Wi‑Fi", null) {
            listOf(0 to "Automática", 2160 to "4K", 1440 to "1440p", 1080 to "1080p", 720 to "720p", 480 to "480p", 360 to "360p").forEach { (h, t) ->
                Pill(t, Ajustes.calidadMax == h, { Ajustes.cambiarCalidad(h); Reproductor.aplicarPreferencias() })
            }
        }
        Divisor(Modifier.padding(horizontal = 18.dp))
        Opciones("Con datos móviles", "Se aplica desde el próximo video") {
            listOf(-1 to "Igual que en Wi‑Fi", 1080 to "1080p", 720 to "720p", 480 to "480p", 360 to "360p").forEach { (h, t) ->
                Pill(t, Ajustes.calidadMovil == h, { Ajustes.cambiarCalidadMovil(h); Reproductor.aplicarPreferencias() })
            }
        }
    }
    GrupoAjustes("Velocidad al empezar") {
        Opciones(null, null) {
            listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { v -> Pill(animacionTexto(v), Ajustes.velocidad == v, { Reproductor.velocidad(v) }) }
        }
    }
    GrupoAjustes("Mientras ves") {
        val ctx = LocalContext.current
        val tipos = remember { com.mochi.tube.player.Pantalla.tiposHdr(ctx) }
        if (tipos.isNotEmpty()) FilaInterruptorMochy(AppIcons.Sol, "HDR", "Tu pantalla admite ${tipos.joinToString(", ")}. Apagado gasta menos batería", Ajustes.hdr, Ajustes::cambiarHdr)
        FilaInterruptorMochy(AppIcons.Calidad, "Formato nuevo de YouTube", "Más calidad en los videos que solo vienen así. Apágalo si alguno se corta", Ajustes.sabr, Ajustes::cambiarSabr)
        FilaInterruptorMochy(AppIcons.Ambiente, "Modo ambiente", "Una luz con los colores del video detrás del reproductor", Ajustes.modoAmbiente, Ajustes::cambiarModoAmbiente)
        FilaInterruptorMochy(AppIcons.Audio, "Audio original", "El idioma del creador, sin doblajes automáticos", Ajustes.audioOriginal) { Ajustes.cambiarAudioOriginal(it); Reproductor.aplicarPreferencias() }
        if (Reproductor.admiteVolumenEstable) FilaInterruptorMochy(AppIcons.Estable, "Volumen estable", "Empareja las partes fuertes y las bajas", Ajustes.volumenEstable) { Ajustes.cambiarVolumenEstable(it); Reproductor.aplicarVolumenEstable() }
        FilaInterruptorMochy(AppIcons.Subtitulos, "Subtítulos al empezar", "En tu idioma, si el video los tiene", Ajustes.subtitulos) { Ajustes.cambiarSubtitulos(it); Reproductor.aplicarPreferencias() }
    }
    GrupoAjustes("Cómo se ven los subtítulos") {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) { MuestraSubtitulo(); Spacer(Modifier.height(12.dp)); OpcionesSubtitulos() }
    }
    GrupoAjustes("Control por gestos") {
        FilaInterruptorMochy(AppIcons.Sol, "Brillo y volumen", "En pantalla completa, desliza arriba o abajo por el borde izquierdo o derecho", Ajustes.gestosBrilloVolumen, Ajustes::cambiarGestosBrilloVolumen)
        FilaInterruptorMochy(AppIcons.Adelante, "Adelantar y retroceder", "Desliza a la derecha o a la izquierda sobre el video", Ajustes.gestosAdelantar, Ajustes::cambiarGestosAdelantar)
    }
    GrupoAjustes("Doble toque") {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text("Cuánto salta", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Doble toque a la izquierda o la derecha del video", color = Pal.Muted, fontSize = 12.5.sp, modifier = Modifier.padding(bottom = 12.dp))
            val saltos = listOf(5, 10, 15, 30)
            Segmentado(saltos.map { "$it s" }, saltos.indexOf(Ajustes.salto).coerceAtLeast(1), { Ajustes.cambiarSalto(saltos[it]) }, Modifier.fillMaxWidth())
        }
    }
    GrupoAjustes("Al terminar") {
        FilaInterruptorMochy(AppIcons.Skip, "Reproducción automática", "Sigue con el siguiente; tienes 5 segundos para cancelar", Ajustes.autoplay, Ajustes::cambiarAutoplay)
    }
    GrupoAjustes("Fuera de la app") {
        FilaInterruptorMochy(AppIcons.Luna, "Segundo plano", "Sigue sonando con la pantalla apagada o en otra app", Ajustes.segundoPlano, Ajustes::cambiarSegundoPlano)
        FilaInterruptorMochy(AppIcons.Pip, "Ventana flotante", "Al salir con un video sonando, queda en una ventanita", Ajustes.pipAlSalir, Ajustes::cambiarPip)
    }
    GrupoAjustes("Relacionado") {
        FilaIr(AppIcons.Escudo, "SponsorBlock", valor = if (Ajustes.sponsorBlock) "Activo" else "Apagado", onClick = { onSeccion(SeccionAjustes.SPONSORBLOCK) })
        FilaIr(AppIcons.Disco, "Almacenamiento", onClick = { onSeccion(SeccionAjustes.DATOS) })
        FilaIr(AppIcons.Paleta, "Personalización", onClick = { onSeccion(SeccionAjustes.PERSONALIZAR) })
    }
}

// ---------- Personalización (tarjetas con vista previa, como «Personalizar» de Mochy)

@Composable
private fun Personalizar() {
    var ocultos by remember { mutableStateOf(false) }
    if (ocultos) MochiTemaCelular { HojaOcultos { ocultos = false } }
    GrupoAjustes("Recomendaciones") { FilaIr(AppIcons.Close, "Lo que no te recomiendo", valor = com.mochi.tube.data.MisGustos.actuales.ocultos.size.let { if (it == 0) "Nada" else "$it" }, onClick = { ocultos = true }) }
    // Estilos de Inicio: carrusel de tarjetas con vista previa; la elegida lleva borde blanco.
    Rotulo("Estilos de Inicio")
    LazyRow(Modifier.sangrado(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 20.dp)) {
        val estilos = listOf("Mochyy", "Lista", "Grilla")
        items(estilos.size) { i ->
            val sel = Ajustes.estiloInicio == i
            val src = remember { MutableInteractionSource() }
            Box(
                Modifier.width(300.dp).height(190.dp).inclinar3D(5f, 0.97f).clip(RoundedCornerShape(30.dp)).background(Pal.Card)
                    .border(if (sel) 2.5.dp else 0.dp, if (sel) Color.White else Color.Transparent, RoundedCornerShape(30.dp))
                    .clickable(src, null) { Ajustes.cambiarEstiloInicio(i) }.semantics { contentDescription = "Estilo de Inicio ${estilos[i]}" },
            ) {
                Text("Inicio", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 22.dp, top = 20.dp))
                Text(estilos[i], fontSize = 38.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.05).em,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 22.dp, bottom = 18.dp))
                VistaPreviaInicio(i, Modifier.align(Alignment.CenterEnd).padding(top = 20.dp, bottom = 20.dp, end = 18.dp).width(120.dp).fillMaxHeight())
            }
        }
    }
    Text("desliza y toca uno para usarlo", fontSize = 11.5.sp, color = Pal.Muted, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
        modifier = Modifier.padding(start = 6.dp, top = 8.dp))
    Spacer(Modifier.height(14.dp))
    GrupoAjustes(null) {
        FilaInterruptorMochy(AppIcons.Shorts, "Shorts en Recomendados", "Estantes de 4 Shorts para ti entre los videos de Inicio", Ajustes.shortsEnInicio, Ajustes::cambiarShortsEnInicio)
    }
    Rotulo("Miniaturas")
    // Bordes de miniatura: número grande con el dibujo de la esquina y un deslizador.
    var esq by remember { mutableFloatStateOf(Ajustes.esquinas.toFloat()) }
    TarjetaMochy(Modifier.fillMaxWidth().height(180.dp), radio = 28.dp) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.align(Alignment.TopEnd).width(150.dp).height(110.dp).offset(y = 0.dp)
                .clip(RoundedCornerShape(bottomStart = esq.dp)).background(Color(0xFFD8D8DA)))
            Box(Modifier.align(Alignment.TopEnd).padding(top = 80.dp, end = 150.dp).size(60.dp).drawBehind {
                drawArc(Color.White, 90f, 90f, false, topLeft = Offset(0f, -size.height), size = Size(size.width * 2, size.height * 2), style = Stroke(6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
            })
            Row(Modifier.padding(start = 22.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Bordes de\nminiatura", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
                Icon(AppIcons.Refresh, "Volver a 25", Modifier.padding(start = 10.dp).size(20.dp).clip(CircleShape).clickable { esq = 25f; Ajustes.cambiarEsquinas(25) }, tint = Color.White)
            }
            Text("${esq.toInt()}dp", fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.04).em,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 22.dp, bottom = 18.dp))
        }
    }
    Spacer(Modifier.height(12.dp))
    TarjetaMochy(Modifier.fillMaxWidth(), radio = 26.dp) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 18.dp)) {
            Text("Ajustarlo", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            DeslizadorMochy(esq, 0f..40f, { esq = it }, pasos = 40, onFin = { Ajustes.cambiarEsquinas(esq.toInt()) })
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text("cuadrado", fontSize = 11.sp, color = Pal.Muted, modifier = Modifier.weight(1f))
                Text("más redondeado", fontSize = 11.sp, color = Pal.Muted)
            }
        }
    }
    Rotulo("Movimiento")
    // Velocidad de las animaciones (0,5× a 2×), con control segmentado.
    TarjetaMochy(Modifier.fillMaxWidth(), radio = 28.dp) {
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Velocidad de animación", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(animacionTexto(Ajustes.velAnim), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Text("Lo rápido que se mueven las cosas. Con las animaciones del teléfono apagadas, no se mueve nada.", color = Pal.Muted, fontSize = 12.5.sp,
                lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
            val vels = listOf(0.5f, 0.75f, 1f, 1.5f, 2f)
            Segmentado(vels.map { animacionTexto(it) }, vels.indexOf(Ajustes.velAnim).coerceAtLeast(2), { Ajustes.cambiarVelAnim(vels[it]) }, Modifier.fillMaxWidth())
        }
    }
}

private fun animacionTexto(v: Float) = (if (v % 1f == 0f) v.toInt().toString() else v.toString().replace('.', ',')) + "×"

/** Dibujito de cada estilo de Inicio (las vistas previas de Mochy). */
@Composable
private fun VistaPreviaInicio(estilo: Int, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFF2A2A2E)), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        when (estilo) {
            0 -> {
                Box(Modifier.fillMaxWidth().weight(1.4f).background(Brush.verticalGradient(listOf(Color(0xFF6A6A70), Color(0xFF2A2A2E))))) {
                    Column(Modifier.align(Alignment.BottomStart).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.width(54.dp).height(5.dp).clip(CircleShape).background(Color.White))
                        Box(Modifier.width(38.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.7f)))
                    }
                }
                Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(2) { Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(Color(0xFF45454A))) }
                }
            }
            1 -> {
                Spacer(Modifier.height(6.dp))
                repeat(4) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(34.dp).height(20.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF55555A)))
                        Column(Modifier.padding(start = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(Modifier.width(52.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
                            Box(Modifier.width(32.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.4f)))
                        }
                    }
                }
            }
            else -> {
                Spacer(Modifier.height(4.dp))
                repeat(3) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(2) { Box(Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFF4A4A50))) }
                    }
                }
            }
        }
    }
}

// ---------- SponsorBlock

@Composable
private fun SponsorBlock() {
    GrupoAjustes(null) {
        FilaInterruptorMochy(AppIcons.Escudo, "SponsorBlock", "Salta solas las partes que elijas; las demás aparecen con un botón «Saltar»", Ajustes.sponsorBlock, Ajustes::cambiarSponsorBlock)
    }
    AnimatedVisibility(Ajustes.sponsorBlock) {
        GrupoAjustes("Qué saltar solo") {
            Ajustes.categorias.toList().forEach { (k, nombre) ->
                // Las sub-opciones van en la píldora más clara de Mochy.
                FilaInterruptorMochy(null, nombre, null, k in Ajustes.saltar) { Ajustes.cambiarCategoria(k, it) }
            }
        }
    }
    Nota("Las partes las marca la comunidad de SponsorBlock (sponsor.ajay.app) y se piden en vivo cada vez que abres un video, así que siempre están al día. En la barra del video, en verde las que se saltan solas y en amarillo las que tienen botón.")
}

// ---------- Almacenamiento

@Composable
private fun Datos() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var video by remember { mutableLongStateOf(-1L) }
    var fotos by remember { mutableLongStateOf(-1L) }
    var cuenta by remember { mutableStateOf(0) }
    LaunchedEffect(cuenta) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            video = runCatching { Reproductor.cacheUsada() }.getOrDefault(0L)
            fotos = runCatching { Imagenes.espacio() }.getOrDefault(0L)
        }
    }
    fun mb(b: Long) = if (b < 0) "…" else Formatter.formatShortFileSize(ctx, b)
    val cacheInicial = remember { Ajustes.cacheMb }
    // Número grande con lo usado (como las tarjetas de Mochy) y «Vaciar».
    TarjetaMochy(Modifier.fillMaxWidth(), radio = 28.dp, color = Pal.Card) {
        Row(Modifier.padding(start = 24.dp, end = 20.dp, top = 22.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Espacio usado", color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(mb(if (video < 0 || fotos < 0) -1 else video + fotos), fontSize = 46.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.05).em, lineHeight = 50.sp)
                Text("Video ${mb(video)} · Miniaturas ${mb(fotos)}", color = Pal.Muted, fontSize = 12.5.sp)
            }
            BotonPildora("Vaciar", {
                scope.launch { Reproductor.borrarCache(); Imagenes.borrar(); cuenta++; toast(ctx, "Listo, vacié la caché") }
            })
        }
    }
    GrupoAjustes("Caché de video") {
        Opciones("Espacio máximo", "Guarda lo que ya viste para volver atrás o repetirlo sin bajarlo de nuevo. Lo más viejo se borra solo.") {
            listOf(0 to "Sin caché", 100 to "100 MB", 150 to "150 MB", 300 to "300 MB", 600 to "600 MB", 1000 to "1 GB").forEach { (v, t) ->
                Pill(t, Ajustes.cacheMb == v, { Ajustes.cambiarCache(v) })
            }
        }
        if (Ajustes.cacheMb != cacheInicial) Text("El nuevo tamaño se aplica la próxima vez que abras la app.", color = Color.White, fontSize = 12.5.sp,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 12.dp))
    }
    GrupoAjustes("Buffer") {
        val (min, max) = Ajustes.bufferSeg
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text("Cuánto video se adelanta", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("El video arranca apenas junta 1,5 s. Después mantiene al menos $min s cargados y guarda hasta $max s por delante.", color = Pal.Muted, fontSize = 12.5.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(12.dp))
            Segmentado(listOf("Mínimo", "Normal", "Amplio", "Máximo"), Ajustes.buffer, { Ajustes.cambiarBuffer(it) }, Modifier.fillMaxWidth())
            Text("Mínimo gasta menos datos; Máximo aguanta mejor una conexión que se corta. Se aplica desde el próximo video.", color = Pal.Muted,
                fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 10.dp))
        }
    }
    GrupoAjustes("Directos") {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text("Latencia con el streamer", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Qué tan cerca del vivo vas. En un directo, el buffer nunca puede ser más que la distancia al vivo: más cerca = menos video cargado por delante.",
                color = Pal.Muted, fontSize = 12.5.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(12.dp))
            Segmentado(listOf("Baja", "Normal", "Alta"), Ajustes.latenciaVivo, { Ajustes.cambiarLatenciaVivo(it); com.mochi.tube.player.Reproductor.aplicarLatencia() }, Modifier.fillMaxWidth())
            Text(when (Ajustes.latenciaVivo) {
                0 -> "Baja: lo más cerca posible (unos pocos segundos). Necesita buena conexión; si se corta seguido, usa Normal."
                2 -> "Alta: unos 30 s atrás, con todo eso cargado. Aguanta cortes de red largos."
                else -> "Normal: la distancia que pide YouTube para ese directo."
            }, color = Pal.Muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 10.dp))
        }
        FilaInterruptorMochy(null, "Estadísticas en los directos", "Recuadro con la latencia, el buffer y la conexión. También se abre manteniendo apretado «EN VIVO».",
            Ajustes.estadisticasVivo, Ajustes::cambiarEstadisticasVivo)
    }
}

// ---------- Acerca de

@Composable
private fun Acerca() {
    val ctx = LocalContext.current
    val version = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).let { "${it.versionName} (${androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(it)})" } }.getOrDefault("")
    }
    fun abrir(url: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    TarjetaMochy(Modifier.fillMaxWidth(), radio = 28.dp) {
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.align(Alignment.TopEnd).offset(x = 30.dp, y = (-26).dp).size(150.dp).clip(Formas.Rafaga).background(Tonos.Rojo))
            Column(Modifier.padding(24.dp)) {
                Icon(AppIcons.LogoLleno, null, Modifier.size(52.dp), tint = Color.White)
                Text("Mochi Tube", fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.05).em, modifier = Modifier.padding(top = 14.dp))
                Text("Versión $version", color = Pal.Muted, fontSize = 13.sp, fontFamily = Mono)
            }
        }
    }
    // Actualizaciones desde GitHub (h15manuel/Mochitube): se instalan encima, con la misma firma.
    val act = com.mochi.tube.data.Actualizador
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    GrupoAjustes("Actualizaciones") {
        val (titulo, sub) = when (act.estado) {
            com.mochi.tube.data.Actualizador.Estado.REVISANDO -> "Revisando…" to null
            com.mochi.tube.data.Actualizador.Estado.HAY -> "Actualizar a la compilación ${act.nueva?.build}" to (act.nueva?.let { if (it.prueba) "Versión de prueba · ${it.nombre}" else it.nombre })
            com.mochi.tube.data.Actualizador.Estado.BAJANDO -> "Bajando… ${(act.progreso * 100).toInt()} %" to null
            com.mochi.tube.data.Actualizador.Estado.INSTALANDO -> "Instalando…" to "Android te pide confirmar"
            com.mochi.tube.data.Actualizador.Estado.AL_DIA -> "Buscar actualizaciones" to "Estás al día"
            com.mochi.tube.data.Actualizador.Estado.ERROR -> "Buscar actualizaciones" to act.mensaje
            else -> "Buscar actualizaciones" to "Desde github.com/h15manuel/Mochitube"
        }
        FilaIr(AppIcons.Refresh, titulo, sub = sub) {
            alcance.launch { if (act.estado == com.mochi.tube.data.Actualizador.Estado.HAY) act.instalar(ctx) else act.revisar(ctx, forzar = true) }
        }
        FilaInterruptorMochy(AppIcons.Llave, "Versiones de prueba", "También las de la rama de desarrollo (antes de que salgan oficiales)",
            Ajustes.versionesPrueba) { Ajustes.cambiarVersionesPrueba(it); alcance.launch { act.revisar(ctx, forzar = true) } }
    }
    GrupoAjustes("Créditos") {
        // Crédito del diseño (lo pide Mochy Music para quien toma su trabajo).
        FilaIr(AppIcons.Paleta, "Diseño basado en Mochy Music", sub = "realidkroo · github.com/realidkroo/mochy-music") { abrir("https://github.com/realidkroo/mochy-music") }
        FilaIr(AppIcons.Play, "Motor de SmartTube", sub = "yuliskov · licencia MIT") { abrir("https://github.com/yuliskov/SmartTube") }
        FilaIr(AppIcons.Escudo, "SponsorBlock", sub = "sponsor.ajay.app") { abrir("https://sponsor.ajay.app") }
        FilaIr(AppIcons.NoMeGusta, "Return YouTube Dislike", sub = "returnyoutubedislike.com") { abrir("https://returnyoutubedislike.com") }
        FilaIr(com.mochi.diseno.AppIcons.Tv, "androidtvremote2", sub = "tronikos · cómo encender la tele · Apache 2.0") { abrir("https://github.com/tronikos/androidtvremote2") }
        FilaIr(AppIcons.Disco, "Media3 ExoPlayer", sub = "Google · Apache 2.0") { abrir("https://developer.android.com/media/media3") }
    }
    Nota("El aspecto, los gestos y las animaciones de esta versión siguen el diseño de Mochy Music, de realidkroo. ¡Gracias!")
}
