package com.mochi.tube

import com.mochi.tube.musica.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.Socket
import kotlin.random.Random

class MusicaTest {
    private val clave = "ab".repeat(32)

    // ---------- La firma ----------

    @Test fun laFirmaEsLaDeMochy() = assertEquals("fa5aca0d9153d28112f8fb63bbc77269d13031919706c1c66d0fd48bbaf0565a",
        Firma.firmar(clave, Firma.texto("get", "/hello", mapOf("tvPort" to "47803", "a" to "1", "s" to "x"), 1700000000000, "00112233445566778899aabb", ByteArray(0))))

    @Test fun losDosLlegenALaMismaClave() {
        val a = Firma.parNuevo(); val b = Firma.parNuevo()
        val x = Firma.acordar(a, Firma.publica(b), "123456", "cel", "tele")
        assertNotNull(x); assertEquals(64, x!!.length)
        assertEquals(x, Firma.acordar(b, Firma.publica(a), " 123456 ", "tele", "cel"))
        assertNotEquals(x, Firma.acordar(b, Firma.publica(a), "123457", "tele", "cel"))
        assertNull(Firma.acordar(a, "basura", "123456", "cel", "tele"))
    }

    private fun pedido(firma: String?, cuerpo: String = "{}", ruta: String = "/play") = Pedido("POST", ruta, emptyMap(), if (firma == null) emptyMap() else mapOf("x-mochy-auth" to firma), cuerpo.toByteArray(), "192.168.1.2")
    private fun firma(cuerpo: String = "{}", ruta: String = "/play", desfase: Long = 0) = Firma.cabecera("cel", clave, "POST", ruta, emptyMap(), cuerpo.toByteArray(), desfase)

    @Test fun elPorteroSoloDejaPasarAlVinculado() {
        val p = Portero(); val de = { id: String -> clave.takeIf { id == "cel" } }
        val buena = firma()
        assertEquals("cel", p.revisar(pedido(buena), de).id)
        assertEquals("replay", p.revisar(pedido(buena), de).motivo) // una copia de un pedido bueno
        assertEquals("signature", p.revisar(pedido(firma(), cuerpo = "{\"x\":1}"), de).motivo) // le cambiaron el cuerpo
        assertEquals("signature", p.revisar(pedido(firma(), ruta = "/control"), de).motivo)
        assertEquals("clock", p.revisar(pedido(firma(desfase = -11 * 60_000L)), de).motivo)
        assertEquals("unknown", p.revisar(pedido(firma()), { null }).motivo)
        for (mala in listOf(null, "", "v2", "v1 cel 1 2 3", "v2 cel ahora 00112233 ff", "v2 cel 1 2 3 4")) assertNull(p.revisar(pedido(mala), de).id)
    }

    // ---------- El servidor ----------

    private fun mandar(puerto: Int, texto: String): String = Socket("127.0.0.1", puerto).use { s ->
        s.soTimeout = 8_000
        runCatching { s.getOutputStream().write(texto.toByteArray()); s.getOutputStream().flush() }
        runCatching { s.getInputStream().readBytes().decodeToString() }.getOrDefault("")
    }

    @Test fun elServidorContestaYSeDefiende() {
        val p = Puerta("prueba", 1000, soloCasa = false) { Respuesta.json("${it.metodo} ${it.ruta} ${it.query["a"]} ${String(it.cuerpo)}") }
        val n = p.abrir(0)
        try {
            assertTrue(mandar(n, "POST /play%20x?a=1%262 HTTP/1.1\r\nContent-Length: 4\r\n\r\nhola").endsWith("\r\n\r\nPOST /play x 1&2 hola"))
            assertEquals("", mandar(n, "POST /play HTTP/1.1\r\nContent-Length: 999999999\r\n\r\n"))
            assertEquals("", mandar(n, "POST /play HTTP/1.1\r\nContent-Length: -5\r\n\r\n"))
            assertEquals("", mandar(n, "GET / HTTP/1.1\r\n" + "A: b\r\n".repeat(200) + "\r\n"))
            assertEquals("", mandar(n, "GET /" + "a".repeat(20_000) + " HTTP/1.1\r\n\r\n"))
            assertEquals("", mandar(n, "cualquier cosa\r\n\r\n"))
        } finally { p.cerrar() }
        assertEquals(-1, p.puerto)
    }

    @Test fun soloAtiendeALaCasa() {
        val p = Puerta("prueba", 1000) { Respuesta.json("{}") }
        val n = p.abrir(0)
        try { assertEquals("", mandar(n, "GET / HTTP/1.1\r\n\r\n")) } finally { p.cerrar() } // 127.0.0.1 no es otro aparato de la casa
        for (h in listOf("8.8.8.8", "google.com", "127.0.0.1")) assertTrue(h, runCatching { Linea.abrir(h, 80, "GET", "/") }.isFailure)
    }

    // ---------- La cola ----------

    private fun c(id: String) = Cancion(id, "T$id", listOf(Cancion.Artista(null, "A")), 100, null)
    private fun cola(vararg ids: String, desde: Int = 0) = ColaMusica(Random(7)).apply { poner(ids.map(::c), desde) }
    private fun ColaMusica.ids() = enOrden().first.map { it.id }

    @Test fun laColaAvanza() {
        val q = cola("a", "b", "c", desde = 1)
        assertEquals("b", q.actual?.id); assertEquals(2, q.sigue(true)); assertEquals(0, q.antes())
        q.ir(2); assertNull(q.sigue(true)); assertNull(q.sigue(false))
        q.repetir = ColaMusica.TODAS; assertEquals(0, q.sigue(true))
        q.repetir = ColaMusica.UNA; assertEquals(2, q.sigue(true)); assertNull(q.sigue(false)) // «siguiente» a mano sí avanza
        assertFalse(q.ir(9)); assertFalse(q.ir(-1))
    }

    @Test fun meterYQuitar() {
        val q = cola("a", "b", "c", desde = 1)
        q.ponerDespues(listOf(c("x"), c("y"))); assertEquals(listOf("a", "b", "x", "y", "c"), q.ids())
        q.ponerAlFinal(listOf(c("z"))); assertEquals(listOf("a", "b", "x", "y", "c", "z"), q.ids())
        assertFalse(q.quitar(1)); assertTrue(q.quitar(0)); assertEquals("b", q.actual?.id)
        assertEquals(listOf("b", "x", "y", "c", "z"), q.ids()); assertEquals(0, q.enOrden().second)
        val v = ColaMusica(); v.ponerAlFinal(listOf(c("a"))); assertEquals("a", v.actual?.id)
    }

    @Test fun alAzarPasaPorTodasUnaVez() {
        val q = cola("a", "b", "c", "d", "e", "f", desde = 3); q.cambiarAzar(true)
        val oidas = mutableListOf(q.actual!!.id)
        q.ponerDespues(listOf(c("x"))); assertEquals("x", q.canciones[q.sigue(false)!!].id)
        while (true) { q.ir(q.sigue(true) ?: break); oidas += q.actual!!.id }
        assertEquals("d", oidas.first()); assertEquals(setOf("a", "b", "c", "d", "e", "f", "x"), oidas.toSet()); assertEquals(7, oidas.size)
        q.cambiarAzar(false); assertEquals(listOf("a", "b", "c", "d", "x", "e", "f"), q.ids())
    }

    @Test fun unaColaGiganteSeRecortaAlrededorDeLaElegida() {
        val q = ColaMusica(); q.poner((0 until 2000).map { c("n$it") }, 1500)
        assertEquals(ColaMusica.TOPE, q.canciones.size); assertEquals("n1500", q.actual?.id)
        q.ponerAlFinal(listOf(c("mas"))); assertEquals(ColaMusica.TOPE, q.canciones.size)
        q.poner(emptyList(), 0); assertNull(q.actual); assertNull(q.sigue(true))
    }

    // ---------- Canciones y letra ----------

    @Test fun leeLasCanciones() {
        val x = Cancion.deJson(JSONObject("""{"id":"dQw4w9WgXcQ","title":"Hola\nmundo","duration":212,"thumbnailUrl":"https://lh3.googleusercontent.com/abc=w120-h120-l90-rj","artists":[{"id":null,"name":"Uno"},{"id":"UC1","name":"Dos"}],"album":{"id":"M","title":"Disco"}}"""))!!
        assertEquals("Holamundo", x.titulo); assertEquals("Uno, Dos", x.artista); assertTrue(x.deYoutube)
        assertEquals("https://lh3.googleusercontent.com/abc=w720-h720-l90-rj", x.caratula)
        assertEquals(x, Cancion.deJson(x.aJson()))
        assertFalse(c("LOCAL:/storage/emulated/0/a b.mp3").deYoutube); assertNull(Cancion.deJson(JSONObject("{}")))
        assertEquals(1, Cancion.lista(JSONArray("[1,\"x\",{\"id\":\"a\"}]")).size); assertTrue(Cancion.lista(null).isEmpty())
    }

    @Test fun leeLaLetra() {
        val v = Letras.leer("[ar:X]\n[00:10.50]Uno\n[00:05.1][01:00.123]Coro\n[00:20]\nsin marca")
        assertEquals(listOf(Verso(5100, "Coro"), Verso(10500, "Uno"), Verso(20000, ""), Verso(60123, "Coro")), v)
        assertEquals(-1, Letras.lugar(v, 0)); assertEquals(0, Letras.lugar(v, 5100)); assertEquals(1, Letras.lugar(v, 19_999)); assertEquals(3, Letras.lugar(v, 999_999))
        assertTrue(Letras.leer("[00:01.00]\n[00:02.00]").isEmpty())
        assertEquals("Canción", Letras.titulo("Canción (Official Video) [Remastered 2009]")); assertEquals("Hola (Adiós)", Letras.titulo("Hola (Adiós)"))
        val l = JSONArray("""[{"duration":200,"syncedLyrics":"lejos"},{"duration":181,"syncedLyrics":"cerca"},{"duration":180,"syncedLyrics":null}]""")
        assertEquals("cerca", Letras.mejor(l, 180)); assertNull(Letras.mejor(l, 300))
    }

    // ---------- El video oficial y su letra ----------

    @Test fun eligeElVideoOficial() {
        fun h(id: String, t: String, a: String, s: Int) = VideoOficial.Hallado(id, t, a, s)
        fun s(t: String, a: String, d: Int) = Cancion("x", t, listOf(Cancion.Artista(null, a)), d, null)
        val panda = listOf(h("b", "Nuestra aflicción", "PXNDX", 344), h("a", "Narcisista por Excelencia", "PXNDX", 231))
        assertEquals("a", VideoOficial.elegir(panda, s("Narcisista Por Excelencia", "Panda", 228))?.id) // el artista cambió de nombre
        assertNull(VideoOficial.elegir(panda, s("Narcisista Por Excelencia", "Otro", 100)))
        assertEquals("d", VideoOficial.elegir(listOf(h("c", "Numb", "Otra Banda", 187), h("d", "Numb (Official Video)", "Linkin Park", 187)), s("Numb", "Linkin Park", 185))?.id)
        assertEquals("n", VideoOficial.elegir(listOf(h("e", "Numb Encore", "Linkin Park", 205), h("n", "Numb", "Linkin Park", 187)), s("Numb", "Linkin Park", 187))?.id)
        assertNull(VideoOficial.elegir(listOf(h("c", "Días", "Esperón", 200)), s("Trébol", "Nasa Histoires", 200)))
        assertTrue(VideoOficial.esVideo(Cancion("dQw4w9WgXcQ", "a", emptyList(), 1, "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg")))
        val r = JSONObject("""{"x":[{"musicResponsiveListItemRenderer":{"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Usted"}]}}},{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"PXNDX"},{"text":" • "},{"text":"41 M de vistas"},{"text":" • "},{"text":"3:41"}]}}}],"o":{"videoId":"BZYn1ggxRe0","c":{"musicVideoType":"MUSIC_VIDEO_TYPE_OMV"}}}},{"musicResponsiveListItemRenderer":{"videoId":"AAAAAAAAAAA","musicVideoType":"MUSIC_VIDEO_TYPE_UGC"}}]}""")
        assertEquals(listOf(h("BZYn1ggxRe0", "Usted", "PXNDX", 221)), VideoOficial.leer(r))
    }

    private val versos = listOf("Que valioso fue tenerte en mi vida", "Justo en el momento que más necesitaría", "Y a pesar de haber fallado", "Y que más da si me vuelvo a enamorar", "Lo di todo por ti me siento feliz",
        "No me arrepiento de nada en realidad", "Porque los días que pasamos fueron mágicos", "Tomados de la mano caminando sin parar").mapIndexed { i, s -> Verso(20_000L + i * 6_000L, s) }
    /** Lo que se canta en el video, con un error de oído por verso. */
    private fun cantado(corre: (Int) -> Long) = versos.flatMapIndexed { i, v -> VideoOficial.llano(v.texto).split(' ').mapIndexed { j, w -> Calce.Palabra(v.ms + corre(i) + j * 350L, if (j == 2) "eh" else w) } }

    @Test fun laLetraSeCalzaConElVideo() {
        val quieto = Calce.calzar(versos, cantado { 0 })!!; quieto.zip(versos).forEach { (a, b) -> assertEquals(b.ms.toDouble(), a.ms.toDouble(), 800.0) }
        val intro = Calce.calzar(versos, cantado { 12_500 })!!; intro.zip(versos).forEach { (a, b) -> assertEquals(b.ms + 12_500.0, a.ms.toDouble(), 800.0) }
        val sinIntro = Calce.calzar(versos, cantado { -8_000 })!!; sinIntro.zip(versos).forEach { (a, b) -> assertEquals(b.ms - 8_000.0, a.ms.toDouble(), 800.0) }
        // Una escena de 30 segundos después del cuarto verso.
        val escena = Calce.calzar(versos, cantado { if (it < 4) 3_000 else 33_000 })!!
        escena.zip(versos).forEachIndexed { i, (a, b) -> assertEquals("verso $i", b.ms + (if (i < 4) 3_000.0 else 33_000.0), a.ms.toDouble(), 800.0) }
    }

    @Test fun elVideoSigueALaCancion() {
        val c = Calce.calzar(versos, cantado { if (it < 4) 3_000 else 33_000 })!!
        assertEquals(3_000.0, Calce.enElVideo(versos, c, 0).toDouble(), 800.0) // antes del primer verso
        assertEquals(33_000.0, Calce.enElVideo(versos, c, 30_000).toDouble(), 800.0)
        assertEquals(versos[5].ms + 34_000.0, Calce.enElVideo(versos, c, versos[5].ms + 1_000).toDouble(), 800.0) // después de la escena
        assertEquals(7L, Calce.enElVideo(versos, emptyList(), 7))
    }

    @Test fun siNoCalzaNoSeInventa() {
        assertNull(Calce.calzar(versos, emptyList()))
        assertNull(Calce.calzar(versos, (0 until 200).map { Calce.Palabra(it * 500L, listOf("hello", "from", "the", "other", "side")[it % 5]) }))
        assertEquals(listOf("que", "tal", "amigo"), Calce.palabras("""{"events":[{"tStartMs":1000,"segs":[{"utf8":"¡Qué"},{"utf8":" tal,","tOffsetMs":300},{"utf8":"\n"}]},{"tStartMs":2000,"segs":[{"utf8":"amigo"}]},{"tStartMs":5}]}""").map { it.texto })
        assertTrue(Calce.palabras("basura").isEmpty())
    }

    // ---------- Palabra por palabra y quién canta ----------

    @Test fun leeElTiempoDeCadaPalabra() {
        val v = Letras.leerTtml("""<tt><body><div><p begin="11.5" end="1:02.250" itunes:key="L1"><span begin="11.5" end="12.0">I&apos;m</span> <span begin="12.0" end="12.4">ti</span><span begin="12.4" end="13.1">red</span></p><p begin="5" end="7">Sola línea &amp; ya</p></div></body></tt>""")
        assertEquals(Verso(5000, "Sola línea & ya", emptyList(), 7000), v[0])
        assertEquals("I'm tired", v[1].texto); assertEquals(62_250, v[1].fin)
        assertEquals(listOf(Golpe(11_500, 12_000, "I'm"), Golpe(12_000, 13_100, "tired")), v[1].palabras)
        assertTrue(Letras.leerTtml("basura").isEmpty())
    }

    @Test fun reparteLasPalabrasYMarcaLoSinVoz() {
        val v = Letras.preparar(listOf(Verso(8_000, "uno dos"), Verso(10_000, "tres cuatro cinco"), Verso(12_000, ""), Verso(40_000, "fin")))
        assertEquals(listOf("", "uno dos", "tres cuatro cinco", "", "fin"), v.map { it.texto })
        assertEquals(0, v[0].ms); assertEquals(8_000, v[0].fin); assertEquals(40_000, v[3].fin)
        for (x in v.filter { it.texto.isNotEmpty() }) {
            assertEquals(x.ms, x.palabras.first().ms); assertEquals(x.fin, x.palabras.last().fin); assertEquals(x.texto, x.palabras.joinToString(" ") { it.texto })
            x.palabras.zipWithNext { a, b -> assertEquals(a.fin, b.ms) }; assertTrue(x.palabras.all { it.fin > it.ms })
        }
        assertTrue(v[1].fin <= 10_000); assertTrue(v[2].fin < 14_000) // no se estira por toda la parte sin voz
        assertTrue(Letras.preparar(emptyList()).isEmpty()); assertTrue(Letras.preparar(listOf(Verso(1, " "))).isEmpty())
    }

    @Test fun leeLosCreditosYElArtista() {
        val d = SobreLaCancion.creditos("Provided to YouTube by Symphonic Distribution\n\nTristella · Esperón\n\nReleased on: 2023-09-01\n\nProducer: Fernando Esperón\nComposer, Lyricist: Uno\nComposer, Lyricist: Dos\n\nAuto-generated by YouTube.")
        assertEquals(mapOf("fecha" to "2023-09-01", "Producer" to "Fernando Esperón", "Composer Lyricist" to "Uno, Dos"), d)
        assertTrue(SobreLaCancion.creditos("Mi video\nProducer: yo").isEmpty())
        val a = SobreLaCancion.artista(JSONObject("""{"header":{"musicImmersiveHeaderRenderer":{"title":{"runs":[{"text":"PXNDX"}]},"monthlyListenerCount":{"runs":[{"text":"3,49 M usuarios mensuales"}]},"description":{"runs":[{"text":"Es una banda."},{"text":"\n\nDe Wikipedia (link)"}]},"thumbnail":{"x":{"thumbnails":[{"url":"https://lh3.googleusercontent.com/a=w10-h10"},{"url":"https://lh3.googleusercontent.com/b=w540-h225-p-l90-rj"}]}}}}}"""))!!
        assertEquals("PXNDX", a.artista); assertEquals("Es una banda.", a.historia); assertEquals("3,49 M usuarios mensuales", a.oyentes); assertEquals("https://lh3.googleusercontent.com/b=w400-h400-p-l90-rj", a.foto)
        assertNull(SobreLaCancion.artista(JSONObject("{}")))
    }

    @Test fun losCorosYElJaponesNoSeMezclan() {
        val v = Letras.leerTtml("""<p begin="1" end="9"><span begin="1" end="2">hey</span><span ttm:role="x-bg"><span begin="2" end="3">(yeah)</span></span> <span begin="3" end="4">next</span></p><p begin="10" end="12"><span begin="10" end="11">君</span><span begin="11" end="12">が</span></p>""")
        assertEquals(listOf("hey", "(yeah)", "next"), v[0].palabras.map { it.texto })
        assertEquals("君が", v[1].texto); assertEquals(listOf(true, false), v[1].palabras.map { it.junta })
        val j = Letras.preparar(listOf(Verso(1_000, "君が 好き"), Verso(1_000, "me gustas"), Verso(4_000, "it&#x27;s")))
        assertEquals(listOf("君", "が", "好", "き"), j[0].palabras.map { it.texto }); assertEquals(listOf(true, false, true, false), j[0].palabras.map { it.junta })
        assertEquals(2, j.size)
        assertEquals("it's", Letras.leerTtml("<p begin=\"1\" end=\"2\">it&#x27;s</p>")[0].texto)
        assertTrue(Letras.leerTtml("<p ".repeat(200_000)).isEmpty()) // mal hecha: no se queda pegada
    }

    @Test fun unEnlaceDeYoutubeMusicEsUnaCancion() {
        val e = com.mochi.tube.data.Enlaces
        assertEquals("kXYiU_JCYtU", e.cancion("https://music.youtube.com/watch?v=kXYiU_JCYtU"))
        assertEquals("kXYiU_JCYtU", e.cancion("https://music.youtube.com/watch?list=RD1&v=kXYiU_JCYtU&si=x"))
        for (x in listOf("https://www.youtube.com/watch?v=kXYiU_JCYtU", "https://music.youtube.com.malo.cl/watch?v=kXYiU_JCYtU", "http://music.youtube.com/watch?v=kXYiU_JCYtU", "https://music.youtube.com/watch?v=corto")) assertNull(e.cancion(x))
        val o = JSONObject("""{"a":[{"playlistPanelVideoRenderer":{"videoId":"kXYiU_JCYtU","title":{"runs":[{"text":"Numb"}]},"lengthText":{"runs":[{"text":"3:08"}]},"thumbnail":{"thumbnails":[{"url":"https://a/1"},{"url":"https://a/2"}]},
            "longBylineText":{"runs":[{"text":"Linkin Park","navigationEndpoint":{"browseEndpoint":{"browseId":"UCxgN32UVVztKAQd2HkXzBtw"}}},{"text":" • "},{"text":"Meteora","navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_x"}}},{"text":" • "},{"text":"2003"}]}}}]}""")
        val c = Cancion.radio(o).single()
        assertEquals("Numb", c.titulo); assertEquals("Linkin Park", c.artista); assertEquals("UCxgN32UVVztKAQd2HkXzBtw", c.artistas[0].id); assertEquals(188, c.segundos); assertEquals("Meteora", c.album?.titulo); assertEquals("https://a/2", c.mini)
        assertTrue(Cancion.radio(JSONObject("{}")).isEmpty())
    }

    @Test fun elTituloSeBuscaSinSusAgregados() {
        for (x in listOf("Numb - Remastered 2011", "Numb – 2011 Remaster", "Numb — Official Video", "Numb (Official Video)", "Numb - En Vivo", "Numb - Live at Wembley")) assertEquals("Numb", Letras.titulo(x))
        for (x in listOf("Oasis - Live Forever", "Live and Let Die", "Anti-Hero", "Uno - Dos", "Remasterizado")) assertEquals(x, Letras.titulo(x))
    }

    @Test fun lasFranjasSeRecortan() {
        // Disco cuadrado en un video: negro arriba y abajo, café a los lados.
        fun foto(x: Int, y: Int) = if (y < 45 || y >= 315) 0x050505 else if (x < 105 || x >= 375) 0x4A4433 else if ((x / 9 + y / 7) % 2 == 0) 0xD0B080 else 0x101010
        val r = com.mochi.tube.musica.Franjas.sin(480, 360, ::foto)
        assertTrue(r[0] in 105..107 && r[1] in 45..47 && r[2] in 373..375 && r[3] in 313..315)
        // Sin franjas, o entera negra: se deja como está.
        assertEquals(listOf(0, 0, 480, 360), com.mochi.tube.musica.Franjas.sin(480, 360) { x, y -> (x * 7919 + y * 104729) and 0xFFFFFF or 0x404040 }.toList())
        assertEquals(listOf(0, 0, 480, 360), com.mochi.tube.musica.Franjas.sin(480, 360) { _, _ -> 0 }.toList())
        val c = Cancion("kXYiU_JCYtU", "a", emptyList(), 1, "https://i.ytimg.com/vi/kXYiU_JCYtU/hqdefault.jpg?x=1")
        assertEquals("https://i.ytimg.com/vi/kXYiU_JCYtU/mqdefault.jpg", c.miniatura)
        assertEquals("https://lh3.googleusercontent.com/a=w60-h60", c.copy(mini = "https://lh3.googleusercontent.com/a=w60-h60").miniatura)
    }

    @Test fun laCancionDelEnlaceRecibeSuNombreEnElMismoLugar() {
        val q = ColaMusica(); q.poner(listOf(Cancion("a", "", emptyList(), 1, null), Cancion("b", "B", emptyList(), 1, null)), 0)
        q.cambiar(0, Cancion("a", "A", emptyList(), 1, null)); q.cambiar(9, Cancion("x", "X", emptyList(), 1, null))
        assertEquals(listOf("A", "B"), q.canciones.map { it.titulo }); assertEquals(1, q.sigue(true)); assertEquals("A", q.actual?.titulo)
    }

    @Test fun elMeGustaLlevaLosDatosDeLaCancion() {
        val c = Cancion("kXYiU_JCYtU", "Numb", listOf(Cancion.Artista("UC1", "Linkin Park"), Cancion.Artista(null, "Otro")), 188, "https://a/1", album = Cancion.Album("MPRE1", "Meteora"))
        val o = c.cambioDeGusto(true, 5)
        assertEquals("kXYiU_JCYtU", o.getJSONArray("liked").getString(0)); assertFalse(o.has("unliked"))
        val s = o.getJSONObject("rows").getJSONArray("song").getJSONObject(0)
        assertEquals("Numb", s.getString("title")); assertEquals(false, s.getBoolean("liked")); assertEquals("Meteora", s.getString("albumName"))
        assertEquals(1, o.getJSONObject("rows").getJSONArray("artist").length()); assertEquals("UC1", o.getJSONObject("rows").getJSONArray("song_artist_map").getJSONObject(0).getString("artistId"))
        val n = c.cambioDeGusto(false, 5); assertEquals(1, n.getJSONArray("unliked").length()); assertFalse(n.has("rows"))
    }
}
