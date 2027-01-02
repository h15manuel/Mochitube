package com.mochi.tube.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em

/**
 * Colores al estilo de Mochy Music (realidkroo): negro puro, grises neutros y blanco. El color lo ponen solo las
 * miniaturas (fondo del reproductor, brillo del encabezado). Los nombres viejos se mantienen para no tocar cada pantalla.
 */
object Pal {
    val Bg = Color(0xFF000000)
    /** Tarjeta (ajustes, campo de búsqueda): #141416. */
    val Card = Color(0xFF141416)
    /** Tarjeta un poco más clara (hub, botones, chips elegidos): #1C1C1F. */
    val CardStrong = Color(0xFF1C1C1F)
    val Hub = Color(0xFF222225)
    /** Sub-opción abierta dentro de un grupo. */
    val SubPill = Color(0xFF282830)
    val Border = Color(0xFF232326)
    val Text = Color(0xFFFFFFFF)
    val Muted = Color(0xFF9A9AA0)
    val Placeholder = Color(0xFF77777D)
    /** Títulos de sección (blanco al 69 %). */
    val Seccion = Color(0xB0FFFFFF)
    /** Lo que antes era «vidrio» claro: botón principal blanco. */
    val Vidrio = Color(0xFFFFFFFF)
    /** El acento de Mochy es blanco (enlaces, progreso, lo elegido). */
    val Sakura = Color(0xFFFFFFFF)
    val Ok = Color(0xFF8BD88F)
    val Live = Color(0xFFFF5A5F)
    val Track = Color(0x4DFFFFFF)
    /** Vidrio de la barra y el mini reproductor: #131313 al 78 % (más opaco porque acá no hay desenfoque real detrás). */
    val Bar = Color(0xEB131313)
    /** Borde de 2 px blanco al 5 % del vidrio. */
    val Pelo = Color(0x0DFFFFFF)
    /** Píldora de la pestaña elegida y círculo de luz al apretar. */
    val Luz = Color(0x1AFFFFFF)
    val BotonAtras = Color(0xFF5E5E62)
    val Icono = Color(0xFF2A2A2E)
}

private val familias = HashMap<Int, androidx.compose.ui.text.font.FontFamily>()

/**
 * La letra redondeada de One UI (la que se ve en la barra de estado y en Mochy), leída del sistema. Es una fuente
 * variable: se arma una familia con todos los pesos. Null si el teléfono no la tiene (entonces, la normal).
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val LetraOneUI: androidx.compose.ui.text.font.FontFamily? by lazy {
    val f = java.io.File("/system/fonts/OneUISans-VF.ttf")
    if (android.os.Build.VERSION.SDK_INT < 26 || !f.canRead()) null
    else runCatching {
        androidx.compose.ui.text.font.FontFamily(listOf(300, 400, 500, 600, 700, 800).map { w ->
            androidx.compose.ui.text.font.Font(f, FontWeight(w), variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(w)))
        })
    }.getOrNull()
}

/** La letra del teléfono en el peso pedido. */
fun letraSistema(w: FontWeight): androidx.compose.ui.text.font.FontFamily = LetraOneUI ?: familias.getOrPut(w.weight) {
    val tf = if (android.os.Build.VERSION.SDK_INT >= 28) android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, w.weight, false)
    else android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, if (w.weight >= 600) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
    androidx.compose.ui.text.font.FontFamily(tf)
}

/** Espaciado apretado de Mochy (−0,05 em) en todo; los títulos grandes, en negrita. */
private val Apretado = (-0.04).em

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    // La letra que elegiste en el teléfono (Samsung la cambia en Typeface.DEFAULT), como hace Mochy con «System».
    // Una familia por peso: con la letra del sistema Compose no arma las negritas solo.
    fun t(size: Int, line: Int, w: FontWeight = FontWeight.SemiBold, ls: androidx.compose.ui.unit.TextUnit = Apretado) =
        TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = w, letterSpacing = ls, fontFamily = letraSistema(w))
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color.White,
            onPrimary = Color.Black,
            primaryContainer = Pal.CardStrong,
            onPrimaryContainer = Color.White,
            secondary = Color(0xFFB0B0B0),
            background = Pal.Bg,
            onBackground = Pal.Text,
            surface = Pal.Card,
            onSurface = Pal.Text,
            surfaceVariant = Pal.CardStrong,
            onSurfaceVariant = Pal.Muted,
            surfaceContainer = Pal.Card,
            surfaceContainerHigh = Pal.CardStrong,
            surfaceContainerLow = Pal.Card,
            secondaryContainer = Pal.CardStrong,
            onSecondaryContainer = Pal.Text,
            outline = Color(0x40FFFFFF),
            surfaceTint = Color.Black,
        ),
        typography = Typography(
            displaySmall = t(36, 42, FontWeight.Bold, (-0.05).em),
            headlineLarge = t(34, 40, FontWeight.Bold, (-0.05).em),
            headlineMedium = t(28, 34, FontWeight.Bold, (-0.05).em),
            headlineSmall = t(24, 30, FontWeight.Bold, (-0.05).em),
            titleLarge = t(20, 25, FontWeight.Bold),
            titleMedium = t(15, 20),
            titleSmall = t(14, 19),
            bodyLarge = t(15, 21),
            bodyMedium = t(14, 19),
            bodySmall = t(12, 16, FontWeight.Medium),
            labelLarge = t(14, 19),
            labelMedium = t(12, 16),
            labelSmall = t(11, 15),
        ),
    ) {
        CompositionLocalProvider(LocalContentColor provides Pal.Text) {
            androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.bodyLarge, content)
        }
    }
}

/** Fondo negro con un brillo suave del color de la miniatura actual (como el brillo del encabezado de Mochy). */
@Composable
fun Fondo(tint: Color, intensity: Float = 0.55f, content: @Composable BoxScope.() -> Unit) {
    val c by animateColorAsState(tint, tween(LocalMotion.current.ms(900)), label = "tint")
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Pal.Bg)
            .drawBehind {
                if (intensity > 0f) {
                    drawRect(Brush.radialGradient(listOf(c.copy(alpha = intensity * 0.55f), Color.Transparent), Offset(size.width * 0.2f, 0f), size.width * 1.1f))
                }
            },
        content = content,
    )
}

/** Íconos de trazo propios (mismo estilo que Mochi Guide). */
object AppIcons {
    private fun icon(name: String, vararg paths: String, filled: Boolean = false, hueco: Boolean = false): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    fill = if (filled) SolidColor(Color.White) else null,
                    stroke = if (filled) null else SolidColor(Color.White),
                    strokeLineWidth = 2.1f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                    pathFillType = if (hueco) androidx.compose.ui.graphics.PathFillType.EvenOdd else androidx.compose.ui.graphics.PathFillType.NonZero,
                )
            }
        }.build()

    val Home = icon("home", "M3 10.5L12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z")
    val Subs = icon("subs", "M5 6h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z", "M7 3h10", "M10 10v6l5-3z")
    val Search = icon("search", "M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14z", "M20 20l-3.5-3.5")
    val Library = icon("library", "M4 4h4v16H4zM10 4h4v16h-4zM16 5l3.5-1 2 15.5-3.5 1z")
    val Back = icon("back", "M15 5l-7 7 7 7")
    val Close = icon("close", "M6 6l12 12M18 6L6 18")
    val Play = icon("play", "M7 4v16l13-8z", filled = true)
    val Mezclar = icon("mezclar", "M2 18h1.4c1.3 0 2.5-.6 3.3-1.7l6.1-8.6c.7-1.1 2-1.7 3.3-1.7H22M18 2l4 4-4 4M2 6h1.9c1.5 0 2.9.9 3.6 2.2M22 18h-5.9c-1.3 0-2.6-.7-3.3-1.8l-.5-.8M18 14l4 4-4 4")
    val Pause = icon("pause", "M7 4h3v16H7zM14 4h3v16h-3z", filled = true)
    val Like = icon("like", "M7 11v9H4v-9zM7 11l4-8a2 2 0 0 1 3 2l-1 5h5.5a2 2 0 0 1 2 2.3l-1.2 6A2 2 0 0 1 17.3 20H7")
    val NoMeGusta = icon("nomegusta", "M17 13V4h3v9zM17 13l-4 8a2 2 0 0 1-3-2l1-5H5.5a2 2 0 0 1-2-2.3l1.2-6A2 2 0 0 1 6.7 4H17")
    val Guardar = icon("guardar", "M6 3h12v18l-6-4-6 4z")
    val GuardadoLleno = icon("guardadolleno", "M6 3h12v18l-6-4-6 4z", filled = true)
    val Share = icon("share", "M12 3v12", "M7 8l5-5 5 5", "M5 13v6a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-6")
    val Settings = icon("settings", "M4 7h10M18 7h2M4 17h4M12 17h8", "M16 5a2 2 0 1 0 0 4a2 2 0 1 0 0-4zM10 15a2 2 0 1 0 0 4a2 2 0 1 0 0-4z")
    val History = icon("history", "M4 12a8 8 0 1 0 2.34-5.66", "M4 4v5h5", "M12 8v4l3 2")
    val Repetir = icon("repetir", "M17 2l3 3-3 3", "M4 11V9a4 4 0 0 1 4-4h12", "M7 22l-3-3 3-3", "M20 13v2a4 4 0 0 1-4 4H4")
    val Refresh = icon("refresh", "M20 12a8 8 0 1 1-2.34-5.66", "M20 4v5h-5")
    val Skip = icon("skip", "M5 5l9 7-9 7z", "M18 5v14")
    val Chevron = icon("chevron", "M7 10l5 5 5-5")
    val Pip = icon("pip", "M4 5h16a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z", "M12 12h6v5h-6z")
    val User = icon("user", "M12 4a4 4 0 1 0 0 8a4 4 0 1 0 0-8z", "M4 21a8 8 0 0 1 16 0")
    val Atras = icon("atras", "M5 12a7.5 7.5 0 1 0 2.2-5.3", "M5 3.5v4h4")
    val Adelante = icon("adelante", "M19 12a7.5 7.5 0 1 1-2.2-5.3", "M19 3.5v4h-4")
    val Expandir = icon("expandir", "M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5")
    val Contraer = icon("contraer", "M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5")
    val Calidad = icon("calidad", "M4 6h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1z", "M7 10v4M10 10v4M7 12h3M13 10h2a2 2 0 0 1 0 4h-2z")
    val Velocidad = icon("velocidad", "M4 16a8 8 0 1 1 16 0", "M12 16l4-5")
    val Subtitulos = icon("subtitulos", "M4 6h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1z", "M7 12h4M13 12h4M7 15h7")
    val Audio = icon("audio", "M4 10v4h4l5 4V6L8 10z", "M16 9a4 4 0 0 1 0 6M18.5 6.5a7.5 7.5 0 0 1 0 11")
    val Ambiente = icon("ambiente", "M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6l1.4 1.4M17 17l1.4 1.4M5.6 18.4L7 17M17 7l1.4-1.4", "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8z")
    val Estable = icon("estable", "M3 12h3l2-5 3 10 3-8 2 3h5")
    val Disco = icon("disco", "M4 5h16v5H4zM4 14h16v5H4z", "M7 7.5h.01M7 16.5h.01")
    val Info = icon("info", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M12 11v5M12 8h.01")
    val Escudo = icon("escudo", "M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z", "M9 12l2 2 4-4")
    val Shorts = icon("shorts", "M14.5 3.5l-7 3.6a3.3 3.3 0 0 0 1.8 6.2", "M9.5 20.5l7-3.6a3.3 3.3 0 0 0-1.8-6.2", "M10.5 9.5v5l4-2.5z")
    val Corazon = icon("corazon", "M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z")
    val CorazonLleno = icon("corazonlleno", "M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z", filled = true)
    val Micro = icon("micro", "M12 3a3 3 0 0 0-3 3v6a3 3 0 0 0 6 0V6a3 3 0 0 0-3-3z", "M5 11a7 7 0 0 0 14 0M12 18v3")
    val Luna = icon("luna", "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z")
    val Sol = icon("sol", "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8z", "M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4")
    val Derecha = icon("derecha", "M10 6l6 6-6 6")
    val Candado = icon("candado", "M6 11h12a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-8a1 1 0 0 1 1-1z", "M8 11V8a4 4 0 0 1 8 0v3")
    val Completar = icon("completar", "M17 17L7 7", "M7 15V7h8")
    val Mas = icon("mas", "M5 12h.01M12 12h.01M19 12h.01")
    val Flecha = icon("flecha", "M5 12h14M13 6l6 6-6 6")
    val Chat = icon("chat", "M4 5h16v11H9l-5 4V5z")
    val Enviar = icon("enviar", "M4 12l16-8-6 16-3-7-7-1z")
    val Lista = icon("lista", "M4 6h16M4 12h16M4 18h10")
    val Campana = icon("campana", "M6 16v-5a6 6 0 0 1 12 0v5l1.5 2.5h-15z", "M10 21.5h4")
    val Reloj = icon("reloj", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M12 7v5l3 2")
    val Paleta = icon("paleta", "M12 3a9 9 0 0 0 0 18c1.5 0 2-1 2-2s-1-1.5-1-2.5 1-1.5 2-1.5h2a4 4 0 0 0 4-4c0-4.4-4-8-9-8z", "M7.5 11h.01M10 7.5h.01M14.5 7.5h.01")
    val Llave = icon("llave", "M15 3a6 6 0 0 0-5.6 8.2L3 17.6V21h3.4l1-1v-2h2v-2h2l1.4-1.4A6 6 0 1 0 15 3z", "M16.5 7.5h.01")
    val Grilla = icon("grilla", "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z")

    // Versión rellena de cada pestaña: la elegida se ve llena (como en Mochy).
    val HomeLleno = icon("homelleno", "M3 10.5L12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z", filled = true)
    val SubsLleno = icon("subslleno", "M5 6h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2zM10 10v6l5-3z", "M7 2.2h10v1.8H7z", filled = true, hueco = true)
    val SearchLleno = ImageVector.Builder("searchlleno", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(addPathNodes("M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14z"), stroke = SolidColor(Color.White), strokeLineWidth = 3.2f, strokeLineCap = StrokeCap.Round)
        addPath(addPathNodes("M20 20l-3.5-3.5"), stroke = SolidColor(Color.White), strokeLineWidth = 3.2f, strokeLineCap = StrokeCap.Round)
    }.build()
    val ShortsLleno = icon("shortslleno", "M15.6 2.9a3.6 3.6 0 0 1 1.7 6.8l-1.6.8 1 .1a3.6 3.6 0 0 1 .7 6.7l-8.5 4.4a3.6 3.6 0 0 1-3.3-6.4l1.6-.8-1-.1a3.6 3.6 0 0 1-.7-6.7l8.5-4.4c.5-.3 1-.4 1.6-.4zM10.3 9.3v5.4l4.2-2.7z", filled = true, hueco = true)
    /** Logo de Mochi Tube: pantalla redondeada con el play adentro. Hace de pestaña «Tú». */
    val Logo = icon("logo", "M6.5 5h11A3.5 3.5 0 0 1 21 8.5v7a3.5 3.5 0 0 1-3.5 3.5h-11A3.5 3.5 0 0 1 3 15.5v-7A3.5 3.5 0 0 1 6.5 5z", "M10.2 9.4v5.2a.6.6 0 0 0 .9.5l4-2.6a.6.6 0 0 0 0-1l-4-2.6a.6.6 0 0 0-.9.5z")
    val LogoLleno = icon("logolleno", "M6.5 4.5h11A4 4 0 0 1 21.5 8.5v7a4 4 0 0 1-4 4h-11a4 4 0 0 1-4-4v-7a4 4 0 0 1 4-4zM10.2 9.4v5.2a.6.6 0 0 0 .9.5l4-2.6a.6.6 0 0 0 0-1l-4-2.6a.6.6 0 0 0-.9.5z", filled = true, hueco = true)
    val PlayGrande = icon("playgrande", "M7 3.8c0-.9 1-1.5 1.8-1l11.5 7.9c.7.5.7 1.6 0 2.1L8.8 20.6c-.8.5-1.8-.1-1.8-1z", filled = true)
    val PausaGrande = icon("pausagrande", "M6 3.5h3.5a1 1 0 0 1 1 1v15a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-15a1 1 0 0 1 1-1zM14.5 3.5H18a1 1 0 0 1 1 1v15a1 1 0 0 1-1 1h-3.5a1 1 0 0 1-1-1v-15a1 1 0 0 1 1-1z", filled = true)
    val AnteriorLleno = icon("anteriorlleno", "M21 6.2c0-.8-.9-1.3-1.6-.8l-6.9 5c-.6.4-.6 1.2 0 1.6l6.9 5c.7.5 1.6 0 1.6-.8zM12 6.2c0-.8-.9-1.3-1.6-.8l-6.9 5c-.6.4-.6 1.2 0 1.6l6.9 5c.7.5 1.6 0 1.6-.8z", filled = true)
    val Azar = icon("azar", "M3 7h3.5c1.6 0 3 .8 3.9 2.1l3.2 5.8c.9 1.3 2.3 2.1 3.9 2.1H21", "M3 17h3.5c1.6 0 3-.8 3.9-2.1M13.6 9.1C14.5 7.8 15.9 7 17.5 7H21", "M18.5 4.5L21 7l-2.5 2.5M18.5 14.5L21 17l-2.5 2.5")
    val Nota = icon("notamusical", "M9 18V6l11-2v12", "M6.5 15.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5zM17.5 13.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z")
    val SiguienteLleno = icon("siguientelleno", "M3 6.2c0-.8.9-1.3 1.6-.8l6.9 5c.6.4.6 1.2 0 1.6l-6.9 5c-.7.5-1.6 0-1.6-.8zM12 6.2c0-.8.9-1.3 1.6-.8l6.9 5c.6.4.6 1.2 0 1.6l-6.9 5c-.7.5-1.6 0-1.6-.8z", filled = true)
}

/** Las piezas que se comparten con la tele, con la letra del teléfono como el resto de la app (la redonda queda para la tele). */
@Composable
fun MochiTemaCelular(content: @Composable () -> Unit) = com.mochi.diseno.MochiTema {
    fun TextStyle.mia() = copy(fontFamily = letraSistema(fontWeight ?: FontWeight.Normal), letterSpacing = Apretado)
    val t = MaterialTheme.typography
    MaterialTheme(colorScheme = MaterialTheme.colorScheme, shapes = MaterialTheme.shapes, typography = Typography(
        displayLarge = t.displayLarge.mia(), displayMedium = t.displayMedium.mia(), displaySmall = t.displaySmall.mia(),
        headlineLarge = t.headlineLarge.mia(), headlineMedium = t.headlineMedium.mia(), headlineSmall = t.headlineSmall.mia(),
        titleLarge = t.titleLarge.mia(), titleMedium = t.titleMedium.mia(), titleSmall = t.titleSmall.mia(),
        bodyLarge = t.bodyLarge.mia(), bodyMedium = t.bodyMedium.mia(), bodySmall = t.bodySmall.mia(),
        labelLarge = t.labelLarge.mia(), labelMedium = t.labelMedium.mia(), labelSmall = t.labelSmall.mia(),
    )) {
        // El alto de línea en proporción, como en MochiTema: sirve también para los textos que piden otro tamaño.
        CompositionLocalProvider(androidx.compose.material3.LocalTextStyle provides t.bodyLarge.mia().copy(lineHeight = 1.4.em), content = content)
    }
}
