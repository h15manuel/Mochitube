package com.mochi.tube.avisos

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mochi.tube.MainActivity
import com.mochi.tube.R
import com.mochi.tube.data.Aparato
import com.mochi.tube.data.Cola
import com.mochi.tube.data.Fila
import com.mochi.tube.data.Imagenes
import com.mochi.tube.data.Video
import com.mochi.tube.enlace.Dispositivos
import com.mochi.tube.player.Reproductor
import java.time.Instant
import java.time.ZoneId

/**
 * Notificaciones inteligentes (solo celular). Todo lo aprendido vive aquí, en el teléfono: no va a la IA ni al registro.
 * Qué avisar lo decide [Criterio]; cuándo mirar, [Revision].
 */
object Avisos {
    private const val CANAL_VIDEOS = "videos_nuevos"
    private const val CANAL_RESUMEN = "resumen_del_dia"
    const val ABRIR = "com.mochi.tube.AVISO_ABRIR"
    const val EN_TELE = "com.mochi.tube.AVISO_TELE"
    const val LISTA = "com.mochi.tube.AVISO_LISTA"
    private const val LLAVE = "llave"

    private lateinit var app: Context
    private lateinit var p: SharedPreferences

    var activo by mutableStateOf(false); private set
    var horario by mutableStateOf(Horario()); private set
    var estado by mutableStateOf(Estado()); private set
    /** Cambia al salir de la cuenta o apagar: una revisión que venía a medias ya no vale. */
    @Volatile var vuelta = 0; private set

    fun init(context: Context) {
        app = context.applicationContext
        p = app.getSharedPreferences("avisos", Context.MODE_PRIVATE)
        if (Aparato.esTele) return
        activo = p.getBoolean("activo", false)
        horario = Horario(p.getInt("resumen", 20).coerceAtMost(21), p.getInt("noche_desde", 23), p.getInt("noche_hasta", 8))
        estado = Criterio.deTexto(p.getString("estado", "").orEmpty())
        if (activo) Revision.programar(app)
    }

    @Synchronized fun cambiar(f: (Estado) -> Estado) {
        estado = f(estado)
        p.edit().putString("estado", Criterio.aTexto(estado)).apply()
    }

    // ---------- Ajustes ----------

    fun encender(si: Boolean) {
        if (Aparato.esTele) return
        synchronized(this) { vuelta++; activo = si }
        p.edit().putBoolean("activo", si).apply()
        if (si) { cambiar { Criterio.encender(it, System.currentTimeMillis(), horario) }; Revision.programar(app) }
        else { Revision.cancelar(app); quitarTodos() }
    }

    fun cambiarHorario(h: Horario) {
        horario = h
        p.edit().putInt("resumen", h.resumen).putInt("noche_desde", h.nocheDesde).putInt("noche_hasta", h.nocheHasta).apply()
    }

    fun ponerModo(canal: String, modo: Modo) = cambiar { e ->
        val k = Criterio.clave(canal)
        e.copy(canales = e.canales + (k to (e.canales[k] ?: Trato(canal)).copy(modo = modo)))
    }

    fun olvidar() = cambiar { Criterio.olvidar(it, System.currentTimeMillis()) }

    /** Al salir de la cuenta no queda nada de ella. El interruptor sigue como estaba. */
    fun borrarTodo() {
        if (!::p.isInitialized || Aparato.esTele) return
        synchronized(this) { vuelta++ }
        cambiar { Criterio.encender(Estado(), System.currentTimeMillis(), horario) }
        quitarTodos()
    }

    private fun quitarTodos() = NotificationManagerCompat.from(app).run {
        activeNotifications.filter { it.notification.channelId == CANAL_VIDEOS || it.notification.channelId == CANAL_RESUMEN }.forEach { cancel(it.tag, it.id) }
    }

    fun permitido(): Boolean = (Build.VERSION.SDK_INT < 33 || app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        NotificationManagerCompat.from(app).areNotificationsEnabled()

    // ---------- Mostrar ----------

    private fun canales() {
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL_VIDEOS, "Videos nuevos", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CANAL_RESUMEN, "Resumen del día", NotificationManager.IMPORTANCE_LOW))
    }

    private const val FIJO = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    private fun uri(id: String) = Uri.parse("mochiaviso:$id")

    /** La llave separa nuestros avisos de otra app que intente abrir la pantalla con las mismas palabras. */
    private fun llave(): String = p.getString(LLAVE, null) ?: java.util.UUID.randomUUID().toString().also { p.edit().putString(LLAVE, it).apply() }

    private fun pantalla(accion: String, id: String) = PendingIntent.getActivity(app, 0,
        Intent(app, MainActivity::class.java).setAction(accion).setData(uri(id)).putExtra(LLAVE, llave()), FIJO)

    private fun accion(cual: String, id: String) = PendingIntent.getBroadcast(app, 0, Intent(app, AccionAviso::class.java).setAction(cual).setData(uri(id)), FIJO)

    /** Las miniaturas 4:3 de YouTube traen una franja negra arriba y otra abajo. */
    private fun sinFranjas(b: android.graphics.Bitmap): android.graphics.Bitmap {
        val alto = b.width * 9 / 16
        return if (b.height <= alto + 2) b else android.graphics.Bitmap.createBitmap(b, 0, (b.height - alto) / 2, b.width, alto)
    }

    suspend fun mostrar(a: Aviso, porQue: String, vuelta: Int) {
        canales()
        val mini = Imagenes.cargar(a.mini ?: "https://i.ytimg.com/vi/${a.id}/mqdefault.jpg", 640)?.let(::sinFranjas)
        val foto = a.foto?.let { Imagenes.cargar(it, 128) }
        val b = NotificationCompat.Builder(app, CANAL_VIDEOS).setSmallIcon(R.drawable.ic_aviso)
            .setContentTitle(a.titulo).setContentText(if (a.vivo) "En vivo · ${a.canal}" else a.canal).setSubText(porQue)
            .setLargeIcon(foto ?: mini).setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            // En la pantalla de bloqueo privada no se lee qué ves.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(pantalla(ABRIR, a.id)).setDeleteIntent(accion(AccionAviso.DESCARTADO, a.id))
        if (mini != null) b.setStyle(NotificationCompat.BigPictureStyle().bigPicture(mini).setSummaryText(a.canal))
        // Cortos: con tres botones, el celular recorta los largos.
        if (Dispositivos.teles.isNotEmpty()) b.addAction(0, "En la tele", pantalla(EN_TELE, a.id))
        else b.addAction(0, "A la cola", accion(AccionAviso.COLA, a.id))
        b.addAction(0, "Más tarde", accion(AccionAviso.DESPUES, a.id))
        b.addAction(0, "Menos", accion(AccionAviso.MENOS, a.id))
        publicar(a.id, 1, b, vuelta)
    }

    fun mostrarResumen(l: List<Aviso>, vuelta: Int) {
        if (l.isEmpty()) return
        canales()
        val titulo = if (l.size == 1) "Un video nuevo" else "${l.size} videos nuevos"
        // Primero uno de cada canal: uno que publica mucho no tapa a los demás.
        val variado = l.distinctBy { Criterio.clave(it.canal) }.let { u -> u + (l - u.toSet()) }
        val estilo = NotificationCompat.InboxStyle().also { s -> variado.take(5).forEach { s.addLine("${it.canal}: ${it.titulo}") }; if (l.size > 5) s.setSummaryText("Y ${l.size - 5} más") }
        publicar("resumen", 2, NotificationCompat.Builder(app, CANAL_RESUMEN).setSmallIcon(R.drawable.ic_aviso).setContentTitle(titulo)
            .setContentText(l.map { it.canal }.distinct().joinToString(", ")).setStyle(estilo).setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(pantalla(LISTA, "resumen")), vuelta)
    }

    @android.annotation.SuppressLint("MissingPermission") // lo mira permitido()
    private fun publicar(marca: String, n: Int, b: NotificationCompat.Builder, de: Int) = synchronized(this) {
        // Bajar las imágenes toma tiempo: si entre medio saliste de la cuenta o los apagaste, no se muestra.
        if (de == vuelta && activo && permitido()) NotificationManagerCompat.from(app).notify(marca, n, b.build())
    }

    fun quitar(id: String) = NotificationManagerCompat.from(app).cancel(id, 1)

    // ---------- Lo que se toca ----------

    /** Qué aviso abrió la pantalla: la acción y el video. Null si no es de aquí (o es Android reabriendo la app desde Recientes). */
    fun deAviso(i: Intent): Pair<String, String>? {
        if (Aparato.esTele || i.action !in setOf(ABRIR, EN_TELE, LISTA)) return null
        if (i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0 || i.getStringExtra(LLAVE) != llave()) return null
        return i.action!! to i.data?.schemeSpecificPart.orEmpty()
    }

    fun buscar(id: String): Aviso? = estado.ultimos.firstOrNull { it.id == id }

    fun tocado(a: Aviso) = sumar(a) { it.copy(tocados = it.tocados + 1) }
    fun descartado(a: Aviso) = sumar(a) { it.copy(descartados = it.descartados + 1) }
    private fun sumar(a: Aviso, f: (Trato) -> Trato) = cambiar { e -> val k = Criterio.clave(a.canal); e.copy(canales = e.canales + (k to f(e.canales[k] ?: Trato(a.canal)))) }

    fun posponer(a: Aviso): Long {
        val cuando = Criterio.masTarde(System.currentTimeMillis(), horario)
        cambiar { e -> e.copy(esperan = e.esperan.filter { it.id != a.id } + a.copy(desde = cuando, pedido = true)) }
        return cuando
    }

    /** Con algo sonando va directo a la cola; si no, se guarda hasta que abras la app (Android puede cerrarla antes). */
    fun aLaCola(a: Aviso): Boolean {
        if (Reproductor.actual != null) { Cola.agregarAlFinal(video(a)); return true }
        cambiar { e -> e.copy(cola = (e.cola.filter { it.id != a.id } + a).takeLast(30)) }
        return false
    }

    fun entregarCola(salvo: String? = null) {
        val l = estado.cola
        if (l.isEmpty()) return
        cambiar { it.copy(cola = emptyList()) }
        l.forEach { if (it.id != salvo) Cola.agregarAlFinal(video(it)) }
    }

    /** «Tus avisos»: los últimos que llegaron. */
    fun fila(): Fila = Fila("Tus avisos", estado.ultimos.map(::video), null)

    private fun video(a: Aviso) = Video(a.id, a.titulo, a.canal, "", a.mini ?: "https://i.ytimg.com/vi/${a.id}/mqdefault.jpg", 0L, null,
        live = false, upcoming = false, shorts = false, watched = 0, channelId = null, playlistId = null, kind = Video.Kind.VIDEO, raw = null)
}

/** Los botones que no abren la app. No es público: solo le llegan los de nuestros avisos. */
class AccionAviso : BroadcastReceiver() {
    companion object {
        const val DESPUES = "com.mochi.tube.AVISO_DESPUES"
        const val MENOS = "com.mochi.tube.AVISO_MENOS"
        const val COLA = "com.mochi.tube.AVISO_COLA"
        const val DESCARTADO = "com.mochi.tube.AVISO_DESCARTADO"
    }

    override fun onReceive(c: Context, i: Intent) {
        val id = i.data?.schemeSpecificPart ?: return
        val a = Avisos.buscar(id)
        Avisos.quitar(id)
        if (a == null) return
        fun decir(t: String) = Toast.makeText(c, t, Toast.LENGTH_LONG).show()
        when (i.action) {
            DESCARTADO -> Avisos.descartado(a)
            MENOS -> { Avisos.ponerModo(a.canal, Modo.MENOS); decir("Menos avisos de ${a.canal}. Lo cambias en Configuración › Notificaciones") }
            COLA -> decir(if (Avisos.aLaCola(a)) "Agregado a la cola" else "Queda en la cola para cuando abras Mochi Tube")
            DESPUES -> {
                val t = Instant.ofEpochMilli(Avisos.posponer(a)).atZone(ZoneId.systemDefault())
                val manana = if (t.toLocalDate() != java.time.LocalDate.now()) "mañana " else ""
                decir("Te aviso de nuevo ${manana}cerca de las %d:%02d".format(t.hour, t.minute))
            }
        }
    }
}
