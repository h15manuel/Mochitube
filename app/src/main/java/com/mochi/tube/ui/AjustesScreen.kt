package com.mochi.tube.ui

import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlinx.coroutines.launch

/** Secciones de Configuración (como en Mochy: una tarjeta por categoría y una página por sección). */
enum class SeccionAjustes(val titulo: String, val sub: String) {
    CUENTA("Cuenta", "Tu cuenta de YouTube"),
    DISPOSITIVOS("Dispositivos", "Conectar tu tele"),
    REPRODUCCION("Reproducción", "Calidad, audio, subtítulos, segundo plano"),
    PERSONALIZAR("Personalización", "Estilo de Inicio, bordes, animaciones"),
    SPONSORBLOCK("SponsorBlock", "Qué partes de los videos se saltan"),
    DATOS("Almacenamiento", "Buffer, caché y espacio usado"),
    ACERCA("Acerca de", "Versión y créditos"),
}

private fun SeccionAjustes.icono(): ImageVector = when (this) {
    SeccionAjustes.CUENTA -> AppIcons.User
    SeccionAjustes.DISPOSITIVOS -> com.mochi.diseno.AppIcons.Tv
    SeccionAjustes.REPRODUCCION -> AppIcons.Play
    SeccionAjustes.PERSONALIZAR -> AppIcons.Paleta
    SeccionAjustes.SPONSORBLOCK -> AppIcons.Escudo
    SeccionAjustes.DATOS -> AppIcons.Disco
    SeccionAjustes.ACERCA -> AppIcons.Info
}

/** Portada de Configuración: logo, título enorme, «Recomendado para ti», la tarjeta de Personalizar y una tarjeta por categoría. */
@Composable
fun AjustesScreen(onSeccion: (SeccionAjustes) -> Unit, onBack: () -> Unit) {
    PaginaMochy("Configuración", onBack) {
        // Recomendado para ti: dos atajos con su ruta.
        TarjetaMochy(Modifier.fillMaxWidth().appear(0), radio = 30.dp) {
            Text("Recomendado para ti", fontSize = 12.5.sp, color = Pal.Muted, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 22.dp, top = 18.dp, bottom = 4.dp))
            if (!Ajustes.sponsorBlock) Recomendado(AppIcons.Escudo, "Saltar patrocinios solo con SponsorBlock", "Ajustes › SponsorBlock") { onSeccion(SeccionAjustes.SPONSORBLOCK) }
            else Recomendado(AppIcons.Grilla, "Cambiar el estilo de Inicio", "Ajustes › Personalización") { onSeccion(SeccionAjustes.PERSONALIZAR) }
            Divisor(Modifier.padding(horizontal = 22.dp))
            Recomendado(AppIcons.Calidad, "Elegir una calidad aparte para datos móviles", "Ajustes › Reproducción") { onSeccion(SeccionAjustes.REPRODUCCION) }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(14.dp))
        // Tarjeta con ilustración (como «Tienda de Módulos» de Mochy).
        TarjetaMochy(Modifier.fillMaxWidth().height(150.dp).appear(1), radio = 30.dp, onClick = { onSeccion(SeccionAjustes.PERSONALIZAR) }) {
            Box(Modifier.fillMaxSize()) {
                Text("Aa", fontSize = 92.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.18f), letterSpacing = (-0.06).em,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 22.dp))
                Text("Aa", fontSize = 80.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB0B0B4), fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 34.dp, top = 18.dp))
                Column(Modifier.align(Alignment.CenterEnd).padding(end = 26.dp).width(150.dp)) {
                    Text("Personalizar Mochi Tube", fontSize = 21.sp, fontWeight = FontWeight.SemiBold, lineHeight = 25.sp)
                    Text("Inicio, bordes, animaciones", fontSize = 12.5.sp, color = Pal.Muted, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Divisor(Modifier.padding(vertical = 18.dp))
        // Personalización ya tiene su tarjeta grande arriba: no se repite en la lista.
        SeccionAjustes.entries.filter { it != SeccionAjustes.PERSONALIZAR }.forEachIndexed { i, s ->
            TarjetaMochy(Modifier.fillMaxWidth().padding(bottom = 10.dp).appear(i + 2), radio = 26.dp, onClick = { onSeccion(s) }) {
                Row(Modifier.heightIn(min = 76.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CirculoIcono(s.icono(), tam = 48.dp)
                    Text(s.titulo, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp).weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Recomendado(icono: ImageVector, titulo: String, ruta: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().resaltado(src, 22.dp).clickable(src, null, onClick = onClick).padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CirculoIcono(icono, tam = 46.dp)
        Column(Modifier.padding(start = 16.dp)) {
            Text(titulo, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp)
            Text(ruta, fontSize = 12.5.sp, color = Pal.Muted, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** Una sección de Configuración. Reproducción tiene su propio diseño (como Audio Lab en Mochy). */
@Composable
fun SeccionAjustesScreen(s: SeccionAjustes, onVincular: () -> Unit, onBack: () -> Unit, onSeccion: (SeccionAjustes) -> Unit = {}) {
    if (s == SeccionAjustes.REPRODUCCION) return Reproduccion(onBack, onSeccion)
    PaginaMochy(s.titulo, onBack) {
        when (s) {
            SeccionAjustes.CUENTA -> Cuenta(onVincular)
            SeccionAjustes.DISPOSITIVOS -> com.mochi.diseno.MochiTema { com.mochi.tube.ui.aparatos.DispositivosPagina() }
            SeccionAjustes.PERSONALIZAR -> Personalizar()
            SeccionAjustes.SPONSORBLOCK -> SponsorBlock()
            SeccionAjustes.DATOS -> Datos()
            SeccionAjustes.ACERCA -> Acerca()
            else -> {}
        }
    }
}

/** Opciones en chips que bajan de línea (con letra grande no se esconden «1080p» ni «Máximo»). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Opciones(titulo: String?, sub: String?, content: @Composable () -> Unit) {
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
private fun Nota(texto: String) = Text(texto, color = Pal.Muted, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp))

// ---------- Cuenta

@Composable
private fun Cuenta(onVincular: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { EstadoBiblio.cargar() }
    val c = EstadoBiblio.cuenta
    TarjetaMochy(Modifier.fillMaxWidth(), radio = 30.dp, color = Pal.Hub) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(78.dp).clip(CircleShape).background(Pal.CardStrong), contentAlignment = Alignment.Center) {
                if (c?.foto != null) RedImagen(c.foto, Modifier.fillMaxSize(), anchoMax = 240)
                else Icon(AppIcons.User, null, Modifier.size(32.dp), tint = Pal.Muted)
            }
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                Text("CUENTA DE YOUTUBE", fontFamily = Mono, fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
                Text(c?.nombre ?: "Sin cuenta", fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(c?.email ?: "Vincúlala para ver tu Inicio, suscripciones e historial", color = Pal.Muted, fontSize = 12.5.sp)
            }
        }
        Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            if (c == null) PrimaryButton("Vincular cuenta", AppIcons.User, onVincular)
            else GhostButton("Salir de la cuenta", null, {
                scope.launch {
                    Yt.salir(); EstadoBiblio.cargar(true); EstadoSubs.canales = emptyList()
                    EstadoInicio.cargar(true); toast(ctx, "Saliste de tu cuenta")
                }
            })
        }
    }
    Nota("La cuenta se vincula con un código en yt.be/activate, igual que en SmartTube. Mochi Tube nunca ve tu contraseña y la sesión queda guardada solo en este teléfono.")
}

// ---------- Reproducción (diseño propio, como Audio Lab)

/**
 * Reproducción con diseño propio, como Audio Lab en Mochy: fondo con grilla de puntos, título enorme en dos líneas y una
 * hoja negra de 40 dp con tarjetas grandes (estado con punto, título e ilustración de trazo gigante cortada en el borde)
 * que se abren al tocarlas. Debajo, los grupos de siempre.
 */
@Composable
private fun Reproduccion(onBack: () -> Unit, onSeccion: (SeccionAjustes) -> Unit) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize().background(Color(0xFF141416)).grillaPuntos(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxHeight().widthIn(max = 760.dp).fillMaxWidth().verticalScroll(scroll)) {
            Column(Modifier.statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 44.dp)) {
                BotonAtras(onBack, tam = 40.dp)
                Text("Repro-\nducción", fontSize = 56.sp, lineHeight = 58.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.05).em, modifier = Modifier.padding(top = 46.dp))
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)).background(Color.Black)
                    .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 200.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val calidad = when (Ajustes.calidadMax) { 0 -> "AUTOMÁTICA"; 2160 -> "4K"; else -> "${Ajustes.calidadMax}P" }
                val movil = if (Ajustes.calidadMovil < 0) "IGUAL CON DATOS" else "DATOS ${Ajustes.calidadMovil}P"
                TarjetaLab("$calidad · $movil", true, "Calidad de video", DibujoCalidad) {
                    Opciones("En Wi‑Fi", null) {
                        listOf(0 to "Automática", 2160 to "4K", 1440 to "1440p", 1080 to "1080p", 720 to "720p", 480 to "480p", 360 to "360p").forEach { (h, t) ->
                            Pill(t, Ajustes.calidadMax == h, { Ajustes.cambiarCalidad(h); Reproductor.aplicarPreferencias() })
                        }
                    }
                    Opciones("Con datos móviles", "Se aplica desde el próximo video") {
                        listOf(-1 to "Igual que en Wi‑Fi", 1080 to "1080p", 720 to "720p", 480 to "480p", 360 to "360p").forEach { (h, t) ->
                            Pill(t, Ajustes.calidadMovil == h, { Ajustes.cambiarCalidadMovil(h); Reproductor.aplicarPreferencias() })
                        }
                    }
                }
                TarjetaLab(if (Ajustes.sponsorBlock) "ACTIVO · ${Ajustes.saltar.size} CATEGORÍAS" else "APAGADO", Ajustes.sponsorBlock, "SponsorBlock", DibujoEscudo,
                    onClick = { onSeccion(SeccionAjustes.SPONSORBLOCK) })
                val vel = Ajustes.velocidad
                TarjetaLab("${if (vel % 1f == 0f) vel.toInt().toString() else vel.toString().replace('.', ',')}× AL EMPEZAR", vel != 1f, "Velocidad", DibujoOnda) {
                    Opciones(null, null) {
                        listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { v ->
                            Pill((if (v % 1f == 0f) v.toInt().toString() else v.toString().replace('.', ',')) + "×", Ajustes.velocidad == v, { Reproductor.velocidad(v) })
                        }
                    }
                }
                GrupoAjustes("Mientras ves") {
                    val ctx = LocalContext.current
                    val tipos = remember { com.mochi.tube.player.Pantalla.tiposHdr(ctx) }
                    if (tipos.isNotEmpty()) FilaInterruptorMochy(AppIcons.Sol, "HDR", "Tu pantalla admite ${tipos.joinToString(", ")}. Apagado gasta menos batería", Ajustes.hdr, Ajustes::cambiarHdr)
                    FilaInterruptorMochy(AppIcons.Ambiente, "Modo ambiente", "Una luz con los colores del video detrás del reproductor", Ajustes.modoAmbiente, Ajustes::cambiarModoAmbiente)
                    FilaInterruptorMochy(AppIcons.Audio, "Audio original", "El idioma del creador, sin doblajes automáticos", Ajustes.audioOriginal) { Ajustes.cambiarAudioOriginal(it); Reproductor.aplicarPreferencias() }
                    FilaInterruptorMochy(AppIcons.Estable, "Volumen estable", "Empareja las partes fuertes y las bajas", Ajustes.volumenEstable) { Ajustes.cambiarVolumenEstable(it); Reproductor.aplicarVolumenEstable() }
                    FilaInterruptorMochy(AppIcons.Subtitulos, "Subtítulos al empezar", "En tu idioma, si el video los tiene", Ajustes.subtitulos) { Ajustes.cambiarSubtitulos(it); Reproductor.aplicarPreferencias() }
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
                    FilaIr(AppIcons.Disco, "Almacenamiento", onClick = { onSeccion(SeccionAjustes.DATOS) })
                    FilaIr(AppIcons.Paleta, "Personalización", onClick = { onSeccion(SeccionAjustes.PERSONALIZAR) })
                }
            }
        }
        // Encabezado chico al bajar.
        val p by animateFloatAsState(if (scroll.value > 300) 1f else 0f, tween(300), label = "encab")
        if (p > 0.01f) Row(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color.Black, 0.75f to Color.Black.copy(alpha = 0.9f), 1f to Color.Transparent))
                .statusBarsPadding().padding(start = 20.dp, top = 14.dp, bottom = 20.dp).graphicsLayer { alpha = p },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BotonAtras(onBack)
            Text("Reproducción", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp))
        }
    }
}


/**
 * Tarjeta grande de Audio Lab: punto de estado (verde encendido, gris apagado) con su texto en mayúsculas, el título
 * grande y una ilustración de trazo gigante cortada en el borde derecho. Tocarla abre lo de adentro (o hace [onClick]).
 */
@Composable
private fun TarjetaLab(estado: String, encendido: Boolean, titulo: String, dibujo: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
                       onClick: (() -> Unit)? = null, contenido: (@Composable ColumnScope.() -> Unit)? = null) {
    var abierta by remember { mutableStateOf(false) }
    TarjetaMochy(Modifier.fillMaxWidth().animateContentSize(LocalMotion.current.bouncy()), radio = 34.dp, color = Color(0xFF1E1E21),
        onClick = onClick ?: { abierta = !abierta }) {
        Box(Modifier.fillMaxWidth().height(170.dp)) {
            Box(Modifier.align(Alignment.CenterEnd).offset(x = 30.dp).size(190.dp).drawBehind(dibujo))
            Column(Modifier.padding(start = 26.dp, top = 26.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(if (encendido) Color(0xFF8BD88F) else Color(0xFF6A6A70)))
                    Text(estado, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(start = 10.dp), maxLines = 1)
                }
            }
            Text(titulo, fontSize = 31.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.04).em, lineHeight = 34.sp,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 26.dp, bottom = 26.dp, end = 120.dp))
        }
        if (abierta && contenido != null) Column(Modifier.padding(bottom = 10.dp)) { contenido() }
    }
}

private val TrazoLab = Color(0xFF5E5E64)

/** Ilustración: pantalla con «HD». */
private val DibujoCalidad: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
    val s = Stroke(width = 9.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    drawRoundRect(TrazoLab, topLeft = Offset(size.width * 0.08f, size.height * 0.2f), size = Size(size.width * 0.95f, size.height * 0.62f), cornerRadius = CornerRadius(36.dp.toPx()), style = s)
    val y0 = size.height * 0.38f; val y1 = size.height * 0.64f; val x = size.width * 0.3f
    drawLine(TrazoLab, Offset(x, y0), Offset(x, y1), s.width, androidx.compose.ui.graphics.StrokeCap.Round)
    drawLine(TrazoLab, Offset(x + size.width * 0.16f, y0), Offset(x + size.width * 0.16f, y1), s.width, androidx.compose.ui.graphics.StrokeCap.Round)
    drawLine(TrazoLab, Offset(x, (y0 + y1) / 2), Offset(x + size.width * 0.16f, (y0 + y1) / 2), s.width, androidx.compose.ui.graphics.StrokeCap.Round)
    drawArc(TrazoLab, -90f, 180f, false, topLeft = Offset(x + size.width * 0.22f, y0), size = Size(size.width * 0.26f, y1 - y0), style = s)
}

/** Ilustración: escudo con tilde. */
private val DibujoEscudo: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
    val s = Stroke(width = 9.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    val w = size.width; val h = size.height
    val p = androidx.compose.ui.graphics.Path().apply {
        moveTo(w * 0.5f, h * 0.08f); lineTo(w * 0.9f, h * 0.22f); lineTo(w * 0.9f, h * 0.5f)
        cubicTo(w * 0.9f, h * 0.75f, w * 0.72f, h * 0.88f, w * 0.5f, h * 0.95f)
        cubicTo(w * 0.28f, h * 0.88f, w * 0.1f, h * 0.75f, w * 0.1f, h * 0.5f); lineTo(w * 0.1f, h * 0.22f); close()
    }
    drawPath(p, TrazoLab, style = s)
    val t = androidx.compose.ui.graphics.Path().apply { moveTo(w * 0.33f, h * 0.5f); lineTo(w * 0.46f, h * 0.63f); lineTo(w * 0.7f, h * 0.38f) }
    drawPath(t, TrazoLab, style = s)
}

/** Ilustración: onda de barras (como «Calidad de audio» en Mochy). */
private val DibujoOnda: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
    val alturas = floatArrayOf(0.3f, 0.55f, 0.85f, 0.5f, 0.7f, 0.95f, 0.6f, 0.4f, 0.75f, 0.45f, 0.25f)
    val paso = size.width / alturas.size
    alturas.forEachIndexed { i, a ->
        val x = paso * (i + 0.5f); val h = size.height * a * 0.8f
        drawLine(TrazoLab, Offset(x, size.height / 2 - h / 2), Offset(x, size.height / 2 + h / 2), 6.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

// ---------- Personalización (tarjetas con vista previa, como «Personalizar» de Mochy)

@Composable
private fun Personalizar() {
    // Estilos de Inicio: carrusel de tarjetas con vista previa; la elegida lleva borde blanco.
    Text("Estilos de Inicio", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp, bottom = 10.dp))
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
    Divisor(Modifier.padding(vertical = 18.dp))
    // Bordes de miniatura: número grande con el dibujo de la esquina y un deslizador.
    var esq by remember { mutableFloatStateOf(Ajustes.esquinas.toFloat()) }
    TarjetaMochy(Modifier.fillMaxWidth().height(180.dp), radio = 30.dp) {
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
    Divisor(Modifier.padding(vertical = 18.dp))
    // Velocidad de las animaciones (0,5× a 2×), con control segmentado.
    TarjetaMochy(Modifier.fillMaxWidth(), radio = 30.dp) {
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
    TarjetaMochy(Modifier.fillMaxWidth(), radio = 30.dp, color = Pal.Card) {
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
    TarjetaMochy(Modifier.fillMaxWidth(), radio = 30.dp, color = Pal.Hub) {
        Box(Modifier.fillMaxWidth().grillaPuntos()) {
            Icon(AppIcons.Logo, null, Modifier.align(Alignment.CenterEnd).offset(x = 40.dp).size(170.dp), tint = Color.White.copy(alpha = 0.06f))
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
        FilaIr(AppIcons.Disco, "Media3 ExoPlayer", sub = "Google · Apache 2.0") { abrir("https://developer.android.com/media/media3") }
    }
    Nota("El aspecto, los gestos y las animaciones de esta versión siguen el diseño de Mochy Music, de realidkroo. ¡Gracias!")
}
