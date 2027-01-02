package com.mochi.tube.ui.tele

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mochi.diseno.Accion
import com.mochi.diseno.AppIcons
import com.mochi.diseno.FocoSurface
import com.mochi.diseno.Forma
import com.mochi.diseno.HojaConfirmar
import com.mochi.diseno.HojaMenu
import com.mochi.diseno.Letra
import com.mochi.diseno.Pal
import com.mochi.diseno.ToggleRow
import com.mochi.diseno.coloresCampo
import com.mochi.diseno.filaFoco
import com.mochi.diseno.focusRing
import com.mochi.diseno.quedaEnLaFila
import com.mochi.diseno.tecladoConOk
import com.mochi.diseno.tecladoOpciones
import com.mochi.tube.data.Actualizador
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Yt
import com.mochi.tube.data.intentar
import com.mochi.tube.player.Reproductor
import com.mochi.tube.ui.EstadoBiblio
import com.mochi.tube.ui.EstadoInicio
import kotlinx.coroutines.launch
import com.mochi.tube.ui.AppIcons as Iconos

/** Los grupos de Ajustes: cada uno es una tarjeta con su forma de color y su propia página. Van de a cuatro por fila; [ancha] ocupa dos lugares. */
enum class GrupoAjustes(val seccion: String, val titulo: String, val icono: ImageVector, val forma: Shape, val tono: Color, val ancha: Boolean = false) {
    VER("Al ver un video", "Reproducción", AppIcons.Play, Formas.Galleta, Tonos.Rosa, ancha = true),
    SALTAR("Al ver un video", "Saltar lo que sobra", Iconos.Escudo, Formas.Trebol, Tonos.Azul),
    AUDIO("Al ver un video", "Audio y subtítulos", AppIcons.Sonido, Formas.Sol, Tonos.Rojo),
    CELULAR("Tu tele", "Conectar un celular", AppIcons.Antena, Formas.Galleta, Tonos.Celeste),
    PERSONAL("Tu tele", "Personalización", Iconos.Paleta, Formas.Rafaga, Tonos.Violeta),
    CUENTA("Tu tele", "Tu cuenta", Iconos.User, Formas.Gema, Tonos.Verde),
    VERSION("Tu tele", "Actualizar y créditos", AppIcons.Bajar, Formas.Rafaga, Tonos.Agua);

    val lugares get() = if (ancha) 2 else 1
}

private val Ancho = 1000.dp

@Composable
private fun Rotulo(t: String) = Text(t, color = Pal.Muted, fontWeight = FontWeight.SemiBold, fontSize = Letra.Detalle, modifier = Modifier.padding(start = 4.dp, top = 6.dp))

/** Centrado y con ancho de lectura, como en Mochi Play: nada estirado de lado a lado. */
@Composable
private fun Centro(content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxWidth().padding(horizontal = Margen), contentAlignment = Alignment.TopCenter) {
    Column(Modifier.widthIn(max = Ancho).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
internal fun AjustesPortada() = ListaTele(arriba = 28.dp, espacio = 10.dp) {
    item(key = "titulo") { Centro { BotonAtras { EstadoTele.atras() }; Text("Ajustes", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(vertical = 6.dp)) } }
    GrupoAjustes.entries.groupBy { it.seccion }.forEach { (seccion, suyos) ->
        item(key = "s-$seccion") { Centro { Rotulo(seccion) } }
        // Cuatro por fila: así caben todos en la pantalla, sin bajar.
        val filas = mutableListOf<MutableList<GrupoAjustes>>()
        suyos.forEach { g -> val u = filas.lastOrNull(); if (u == null || u.sumOf { it.lugares } + g.lugares > 4) filas += mutableListOf(g) else u += g }
        filas.forEach { fila ->
            item(key = fila.first().name) { Centro { Row(Modifier.quedaEnLaFila().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                fila.forEach { Tarjeta(it, Modifier.weight(it.lugares.toFloat()).fillMaxHeight()) }
                val libres = 4 - fila.sumOf { it.lugares }
                if (libres > 0) Spacer(Modifier.weight(libres.toFloat()))
            } } }
        }
    }
}

/** Ícono y nombre abajo; en la esquina, la forma con su tono. */
@Composable
private fun Tarjeta(g: GrupoAjustes, modifier: Modifier) = FocoSurface({ EstadoTele.entrar(PaginaTele.Grupo(g)) }, modifier.heightIn(min = 124.dp), shape = Forma.Tarjeta, color = Pal.Card) {
    Box(Modifier.fillMaxWidth().heightIn(min = 124.dp).clip(Forma.Tarjeta)) {
        Box(Modifier.align(Alignment.TopEnd).offset(x = 26.dp, y = (-22).dp).size(if (g.ancha) 132.dp else 104.dp).clip(g.forma).background(g.tono))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 12.dp, top = 56.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(g.icono, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(g.titulo, fontWeight = FontWeight.SemiBold, fontSize = Letra.Texto, maxLines = 2)
        }
    }
}

@Composable
private fun Bloque(titulo: String? = null, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (titulo != null) Rotulo(titulo)
    Column(Modifier.fillMaxWidth().clip(Forma.Tarjeta).background(Pal.Card).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun Raya() = Box(Modifier.fillMaxWidth().height(1.dp).background(Pal.Linea))

/** Dos columnas de bloques; en cada una se baja con ↓ y se cruza con → y ←. */
@Composable
private fun Columnas(izquierda: @Composable ColumnScope.() -> Unit, derecha: @Composable ColumnScope.() -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), content = izquierda)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), content = derecha)
}

/** Nombre, valor de ahora y una flecha: abre algo. */
@Composable
private fun FilaValor(titulo: String, detalle: String? = null, valor: String? = null, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().filaFoco(onClick).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Column(Modifier.weight(1f)) {
        Text(titulo, fontWeight = FontWeight.SemiBold, fontSize = Letra.Texto)
        if (detalle != null) Text(detalle, color = Pal.Muted, fontSize = Letra.Detalle)
    }
    if (valor != null) Text(valor, color = Pal.Muted, fontSize = Letra.Detalle)
    Icon(AppIcons.Chevron, contentDescription = null, tint = Pal.Muted, modifier = Modifier.size(18.dp).rotate(-90f))
}

@Composable
internal fun AjustesPagina(g: GrupoAjustes) = ListaTele(arriba = 28.dp, espacio = 12.dp) {
    item(key = "titulo") { Centro { BotonAtras { EstadoTele.atras() }; Text(g.titulo, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(vertical = 6.dp)) } }
    item(key = "cuerpo") { Centro { when (g) {
        GrupoAjustes.VER -> Ver()
        GrupoAjustes.SALTAR -> Saltar()
        GrupoAjustes.AUDIO -> Audio()
        GrupoAjustes.CELULAR -> { com.mochi.tube.ui.aparatos.DispositivosPagina(); MochyEnLaTele() }
        GrupoAjustes.PERSONAL -> Personal()
        GrupoAjustes.CUENTA -> Cuenta()
        GrupoAjustes.VERSION -> Version()
    } } }
}

@Composable
private fun Ver() {
    var hoja by remember { mutableStateOf("") }
    val calidades = listOf(0 to "Automática", 2160 to "4K", 1440 to "1440p", 1080 to "1080p", 720 to "720p", 480 to "480p")
    val saltos = listOf(5, 10, 15, 30)
    Columnas({
        Bloque("Imagen") {
            FilaValor("Calidad máxima", "Automática elige según tu internet", calidades.firstOrNull { it.first == Ajustes.calidadMax }?.second ?: "${Ajustes.calidadMax}p") { hoja = "calidad" }
            Raya(); ToggleRow("HDR", "Colores más vivos, si tu tele lo admite", Ajustes.hdr, onChange = Ajustes::cambiarHdr)
            Raya(); ToggleRow("Formato nuevo de YouTube", "Más calidad en los videos que solo vienen así. Apágalo si alguno se corta", Ajustes.sabr, onChange = Ajustes::cambiarSabr)
        }
    }, {
        Bloque("Con el control") {
            FilaValor("Izquierda y derecha", "Cuánto adelanta cada toque", "${Ajustes.salto} s") { hoja = "salto" }
            Raya(); ToggleRow("Seguir solo", "Al terminar, espera 5 segundos y pone el próximo", Ajustes.autoplay, onChange = Ajustes::cambiarAutoplay)
        }
    })
    if (hoja == "calidad") HojaMenu("Calidad máxima", calidades.map { (h, n) -> Accion(n, elegida = Ajustes.calidadMax == h) { Ajustes.cambiarCalidad(h); Reproductor.aplicarPreferencias(); hoja = "" } }) { hoja = "" }
    if (hoja == "salto") HojaMenu("Cuánto adelanta cada toque", saltos.map { s -> Accion("$s segundos", elegida = Ajustes.salto == s) { Ajustes.cambiarSalto(s); hoja = "" } }) { hoja = "" }
}

@Composable
private fun Saltar() {
    Bloque { ToggleRow("Saltar lo que sobra", "La gente marca los avisos y los patrocinios; la app se los salta sola (SponsorBlock)", Ajustes.sponsorBlock, onChange = Ajustes::cambiarSponsorBlock) }
    if (!Ajustes.sponsorBlock) return
    val todas = Ajustes.categorias.entries.toList(); val mitad = (todas.size + 1) / 2
    @Composable fun grupo(l: List<Map.Entry<String, String>>) = Bloque { l.forEachIndexed { i, (c, n) -> if (i > 0) Raya(); ToggleRow(n, null, c in Ajustes.saltar) { Ajustes.cambiarCategoria(c, it) } } }
    Rotulo("Qué se salta solo. Lo demás te lo ofrece con un botón")
    Columnas({ grupo(todas.take(mitad)) }, { grupo(todas.drop(mitad)) })
}

@Composable
private fun Audio() {
    var hoja by remember { mutableStateOf("") }
    val e = com.mochi.tube.ui.EstiloSubtitulos
    Columnas({
    Bloque("Sonido") {
        ToggleRow("Audio original", "En vez del doblaje automático", Ajustes.audioOriginal, onChange = Ajustes::cambiarAudioOriginal)
        if (Reproductor.admiteVolumenEstable) Raya()
        if (Reproductor.admiteVolumenEstable) ToggleRow("Volumen estable", "Empareja las partes fuertes y las bajas", Ajustes.volumenEstable) { Ajustes.cambiarVolumenEstable(it); Reproductor.aplicarVolumenEstable() }
    }
    // Al lado de las opciones, para verlas todas sin bajar.
    Bloque("Así se ven los subtítulos") { com.mochi.tube.ui.MuestraSubtitulo(Modifier.fillMaxWidth(0.72f).align(Alignment.CenterHorizontally)) }
}, {
        Bloque("Subtítulos") {
            ToggleRow("Subtítulos", "Mostrarlos cuando el video los tenga", Ajustes.subtitulos, onChange = Ajustes::cambiarSubtitulos)
            Raya(); FilaValor("Tamaño", null, e.TAMANOS[Ajustes.subTamano]) { hoja = "tamano" }
            Raya(); FilaValor("Fondo", null, e.FONDOS[Ajustes.subFondo]) { Ajustes.cambiarSubFondo(1 - Ajustes.subFondo) }
            Raya(); FilaValor("Altura", null, e.ALTURAS[Ajustes.subAltura]) { Ajustes.cambiarSubAltura(1 - Ajustes.subAltura) }
        }
    })
    if (hoja == "tamano") HojaMenu("Tamaño", e.TAMANOS.mapIndexed { i, n -> Accion(n, elegida = Ajustes.subTamano == i) { Ajustes.cambiarSubTamano(i); hoja = "" } }) { hoja = "" }
}

@Composable
private fun Personal() {
    var ocultos by remember { mutableStateOf(false) }
    if (ocultos) com.mochi.tube.ui.HojaOcultos { ocultos = false }
    var texto by remember { mutableStateOf(Ajustes.apodo) }
    Bloque("Inicio") {
        Text("¿Cómo te llamo?", fontWeight = FontWeight.SemiBold, fontSize = Letra.Texto)
        Text("El nombre con que te saluda Inicio. Si lo dejas vacío, uso el de tu cuenta", color = Pal.Muted, fontSize = Letra.Detalle)
        CampoTele(texto, "Tu apodo", { texto = it.replace('\n', ' ').take(24); Ajustes.cambiarApodo(texto) }, Modifier.padding(top = 6.dp))
    }
    Bloque("Recomendaciones") { FilaValor("Lo que no te recomiendo", "Videos y canales que elegiste no ver", com.mochi.tube.data.MisGustos.actuales.ocultos.size.let { if (it == 0) "Nada" else "$it" }) { ocultos = true } }
}

@Composable
private fun Cuenta() {
    val scope = rememberCoroutineScope()
    var salir by remember { mutableStateOf(false) }
    Bloque {
        FilaValor("Cambiar de cuenta", "Con tu usuario de YouTube o con una que vive solo en esta tele", EstadoBiblio.cuenta?.nombre ?: if (Yt.local) com.mochi.tube.data.Locales.actual.nombre else null) { com.mochi.tube.ui.Cuentas.abierta = true }
        Raya()
        if (Yt.conCuenta()) FilaValor("Salir de tu cuenta", "Estás con ${EstadoBiblio.cuenta?.nombre ?: "tu cuenta"}") { salir = true }
        else FilaValor("Entrar con tu cuenta de YouTube", "Con un código, sin escribir tu contraseña en la tele") { EstadoTele.entrar(PaginaTele.Cuenta) }
    }
    if (salir) HojaConfirmar("¿Salir de tu cuenta?", "Tus listas e historial siguen en YouTube.", "Salir", { salir = false }) {
        salir = false
        scope.launch { com.mochi.tube.ui.Cuentas.salir() }
    }
}

@Composable
private fun Version() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val a = Actualizador
    val estado = when (a.estado) {
        Actualizador.Estado.REVISANDO -> "Revisando…"
        Actualizador.Estado.AL_DIA -> "Tienes la última"
        Actualizador.Estado.HAY -> "Hay una nueva: aprieta OK para instalarla"
        Actualizador.Estado.BAJANDO -> "Bajando… ${(a.progreso * 100).toInt()} %"
        Actualizador.Estado.INSTALANDO -> "Abriendo el instalador…"
        Actualizador.Estado.ERROR -> a.mensaje
        Actualizador.Estado.NADA -> "Tienes la ${a.buildInstalado(ctx)}"
    }
    Columnas({
        Bloque("Versiones") {
            FilaValor(if (a.nueva != null) "Instalar la versión nueva" else "Buscar una versión nueva", estado) { scope.launch { if (a.nueva != null) a.instalar(ctx) else a.revisar(ctx, forzar = true) } }
            Raya(); ToggleRow("Versiones de prueba", "Llegan antes, pero pueden fallar", Ajustes.versionesPrueba, onChange = Ajustes::cambiarVersionesPrueba)
        }
    }, {
        Bloque("Gracias a") {
            Text("Mochy Music, de realidkroo: de ahí viene el diseño", fontSize = Letra.Detalle)
            Text("SmartTube, de yuliskov: el motor", fontSize = Letra.Detalle)
            Text("androidtvremote2, de tronikos: cómo encender la tele", fontSize = Letra.Detalle)
            Text("SponsorBlock, de Ajay Ramachandran, y Return YouTube Dislike", fontSize = Letra.Detalle)
        }
    })
}
