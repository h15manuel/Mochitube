package com.mochi.tube.musica

import com.mochi.tube.enlace.Cercanos
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Un pedido tal como llegó. Las cabeceras van en minúsculas. */
internal class Pedido(val metodo: String, val ruta: String, val query: Map<String, String>, val cabeceras: Map<String, String>, val cuerpo: ByteArray, val de: String)

internal class Respuesta(val estado: Int, val cuerpo: ByteArray = ByteArray(0), val tipo: String = "text/plain; charset=utf-8", val cabeceras: Map<String, String> = emptyMap()) {
    companion object {
        fun json(s: String) = Respuesta(200, s.toByteArray(), "application/json; charset=utf-8")
        fun no(estado: Int, porQue: String = "") = Respuesta(estado, porQue.toByteArray())
    }
}

/** Leer pedidos y respuestas con topes: nada de lo que llega de la red puede llenar la memoria ni quedarse colgado. */
internal object Lectura {
    private const val LINEA = 8 * 1024
    private const val CABECERAS = 48

    fun linea(e: InputStream, hasta: Long): String? {
        val s = StringBuilder()
        while (true) {
            val b = e.read()
            if (b < 0) return if (s.isEmpty()) null else throw EOFException()
            if (b == '\n'.code) return s.toString().trimEnd('\r')
            if (s.length >= LINEA) throw IOException("línea muy larga")
            aTiempo(hasta)
            s.append(b.toChar())
        }
    }

    fun cabeceras(e: InputStream, hasta: Long): Map<String, String> {
        val m = HashMap<String, String>()
        repeat(CABECERAS + 1) {
            val l = linea(e, hasta) ?: throw EOFException()
            if (l.isEmpty()) return m
            val i = l.indexOf(':')
            if (i > 0) m[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
        }
        throw IOException("demasiadas cabeceras")
    }

    fun cuerpo(e: InputStream, largo: Long, tope: Int, hasta: Long): ByteArray {
        if (largo < 0 || largo > tope) throw IOException("cuerpo muy grande")
        val b = ByteArray(largo.toInt())
        var n = 0
        while (n < b.size) { aTiempo(hasta); val r = e.read(b, n, b.size - n); if (r < 0) throw EOFException(); n += r }
        return b
    }

    private fun aTiempo(hasta: Long) { if (System.nanoTime() > hasta) throw IOException("tardó demasiado") }
    fun dentroDe(ms: Long) = System.nanoTime() + ms * 1_000_000
}

/** El servidor chico de la tele: un pedido por conexión, solo de aparatos de la casa y pocos a la vez. */
internal class Puerta(private val nombre: String, private val tope: Int, private val soloCasa: Boolean = true, private val atender: (Pedido) -> Respuesta) {
    @Volatile private var servidor: ServerSocket? = null
    private var obreros: ThreadPoolExecutor? = null
    /** Conexiones abiertas de cada aparato: uno solo no puede ocuparlas todas. */
    private val abiertas = java.util.concurrent.ConcurrentHashMap<InetAddress, Int>()
    val puerto: Int get() = servidor?.takeIf { !it.isClosed }?.localPort ?: -1

    /** Usa el puerto de siempre si está libre; si no, cualquiera (el otro lado se entera por el anuncio o el saludo). */
    @Synchronized fun abrir(preferido: Int): Int {
        if (puerto > 0) return puerto
        val s = runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(preferido)) } }.getOrElse { ServerSocket(0) }
        val o = ThreadPoolExecutor(0, 8, 20, TimeUnit.SECONDS, SynchronousQueue()) { r -> Thread(r, nombre).apply { isDaemon = true } }
        servidor = s; obreros = o
        Thread({
            while (!s.isClosed) {
                val c = try { s.accept() } catch (e: IOException) { if (s.isClosed) break else { Thread.sleep(200); continue } }
                try { o.execute { conversar(c) } } catch (e: RejectedExecutionException) { runCatching { c.close() } }
            }
        }, "$nombre-puerta").apply { isDaemon = true }.start()
        return s.localPort
    }

    @Synchronized fun cerrar() { runCatching { servidor?.close() }; servidor = null; obreros?.shutdownNow(); obreros = null }

    private fun conversar(c: Socket) {
        val de = c.inetAddress
        if ((abiertas.merge(de, 1, Int::plus) ?: 1) > 3) { soltar(de); runCatching { c.close() }; return }
        try { contestar(c) } finally { soltar(de) }
    }

    private fun soltar(a: InetAddress) { abiertas.computeIfPresent(a) { _, n -> if (n <= 1) null else n - 1 } }

    private fun contestar(c: Socket) = c.use {
        runCatching {
            if (soloCasa && !Cercanos.deLaCasa(c.inetAddress)) return@use
            c.soTimeout = 5_000
            val hasta = Lectura.dentroDe(12_000)
            val e = BufferedInputStream(c.getInputStream())
            val p = (Lectura.linea(e, hasta) ?: return@use).split(' ')
            if (p.size != 3 || !p[2].startsWith("HTTP/1.")) return@use
            val cab = Lectura.cabeceras(e, hasta)
            val cuerpo = if ("transfer-encoding" in cab) throw IOException("formato no admitido") else Lectura.cuerpo(e, cab["content-length"]?.let { it.toLongOrNull() ?: -1 } ?: 0, tope, hasta)
            val pedido = Pedido(p[0].uppercase(), URLDecoder.decode(p[1].substringBefore('?').replace("+", "%2B"), "UTF-8"), Firma.leerQuery(p[1].substringAfter('?', "")), cab, cuerpo, c.inetAddress.hostAddress.orEmpty())
            val r = runCatching { atender(pedido) }.getOrElse { Respuesta.no(500) }
            val s = c.getOutputStream().buffered()
            s.write(buildString {
                append("HTTP/1.1 ${r.estado} ${if (r.estado == 200) "OK" else "No"}\r\nContent-Type: ${r.tipo}\r\nContent-Length: ${r.cuerpo.size}\r\nConnection: close\r\n")
                r.cabeceras.forEach { (k, v) -> append("$k: $v\r\n") }
                append("\r\n")
            }.toByteArray())
            s.write(r.cuerpo); s.flush()
        }
        Unit
    }
}

/**
 * Pedirle algo al celular. Va directo por un socket porque la app tiene prohibido el http sin cifrar hacia afuera, y esto solo sirve
 * para direcciones de la casa.
 */
internal object Linea {
    class Flujo(val estado: Int, val cabeceras: Map<String, String>, val datos: InputStream, private val s: Socket) : java.io.Closeable { override fun close() { runCatching { s.close() } } }

    fun abrir(host: String, puerto: Int, metodo: String, ruta: String, query: Map<String, String> = emptyMap(), cuerpo: ByteArray? = null, cabeceras: Map<String, String> = emptyMap(), espera: Int = 8_000): Flujo {
        // Solo números: un nombre haría una consulta a internet.
        if (!host.all { it.isDigit() || it == '.' }) throw IOException("dirección no válida")
        val a = InetAddress.getByName(host)
        if (!Cercanos.deLaCasa(a)) throw IOException("no es de la casa")
        val s = Socket()
        try {
            s.connect(InetSocketAddress(a, puerto), 4_000); s.soTimeout = espera
            val camino = ruta.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8") } + if (query.isEmpty()) "" else "?" + Firma.escribirQuery(query)
            val salida = s.getOutputStream().buffered()
            salida.write(buildString {
                append("$metodo $camino HTTP/1.1\r\nHost: $host:$puerto\r\nConnection: close\r\n")
                if (cuerpo != null) append("Content-Type: application/json; charset=utf-8\r\nContent-Length: ${cuerpo.size}\r\n")
                cabeceras.forEach { (k, v) -> append("$k: $v\r\n") }
                append("\r\n")
            }.toByteArray())
            cuerpo?.let { salida.write(it) }; salida.flush()
            val e = BufferedInputStream(s.getInputStream(), 32 * 1024)
            val hasta = Lectura.dentroDe(espera + 4_000L)
            val estado = Lectura.linea(e, hasta)?.split(' ')?.getOrNull(1)?.toIntOrNull() ?: throw IOException("respuesta rara")
            return Flujo(estado, Lectura.cabeceras(e, hasta), e, s)
        } catch (e: Throwable) { runCatching { s.close() }; throw e }
    }

    fun pedir(host: String, puerto: Int, metodo: String, ruta: String, query: Map<String, String> = emptyMap(), cuerpo: ByteArray? = null, cabeceras: Map<String, String> = emptyMap(), tope: Int = 1024 * 1024): Respuesta =
        abrir(host, puerto, metodo, ruta, query, cuerpo, cabeceras).use { f ->
            val largo = f.cabeceras["content-length"]?.toLongOrNull()
            val b = if (largo != null) Lectura.cuerpo(f.datos, largo, tope, Lectura.dentroDe(15_000)) else hastaElFinal(f.datos, tope)
            Respuesta(f.estado, b, f.cabeceras["content-type"].orEmpty(), f.cabeceras)
        }

    private fun hastaElFinal(e: InputStream, tope: Int): ByteArray {
        val o = java.io.ByteArrayOutputStream(); val b = ByteArray(16 * 1024); val hasta = Lectura.dentroDe(15_000)
        while (true) { val n = e.read(b); if (n < 0) return o.toByteArray(); if (o.size() + n > tope || System.nanoTime() > hasta) throw IOException("cuerpo muy grande"); o.write(b, 0, n) }
    }
}
