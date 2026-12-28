package com.mochi.tube.avisos

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mochi.tube.data.Yt
import com.mochi.tube.data.intentar
import com.mochi.tube.enlace.Remoto
import com.mochi.tube.player.Reproductor
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

/** Mira tus suscripciones cada media hora, más o menos: Android elige el momento para no gastar batería. */
class Revision(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    companion object {
        private const val NOMBRE = "avisos"
        /** De cuántos videos nuevos se piden los datos por vez; los demás quedan para la próxima. */
        private const val POR_VEZ = 8

        fun programar(c: Context) = WorkManager.getInstance(c).enqueueUniquePeriodicWork(NOMBRE, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<Revision>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())

        fun cancelar(c: Context) { WorkManager.getInstance(c).cancelUniqueWork(NOMBRE) }
    }

    override suspend fun doWork(): Result {
        // Si falla (sin red, YouTube no responde), la próxima media hora se intenta de nuevo: no hace falta insistir.
        intentar { revisar() }.onFailure { Log.w("MochiTube", "Avisos: no se pudo revisar (${it.javaClass.simpleName})") }
        return Result.success()
    }

    private suspend fun revisar() {
        // Con la app recién levantada, la cuenta tarda unos segundos en aparecer.
        repeat(20) { if (!Yt.conCuenta()) delay(500) }
        if (!Avisos.activo || !Yt.conCuenta() || !Avisos.permitido()) return
        val vuelta = Avisos.vuelta
        val historial = Yt.historial()?.items.orEmpty().filter { it.id != null }
        val llego = Yt.novedades()
        val bandeja = llego.orEmpty()
        val antes = Avisos.estado
        // Sin la lista no hay primera revisión: después lo viejo parecería nuevo.
        val primera = !antes.estrenado || antes.conocidos.isEmpty()
        if (primera && bandeja.isEmpty()) return
        val vistos = historial.mapNotNull { it.id }.toSet()
        val mirados = historial.filter { !it.shorts && it.author.isNotBlank() }
            .associate { it.id!! to Mirado(Criterio.clave(it.author.substringBefore(" • ")), it.watched.coerceIn(0, 100)) }
        if (primera) {
            guardar(vuelta) { e -> Criterio.aprender(e, mirados).copy(estrenado = true, conocidos = (e.conocidos + bandeja.map { it.id }).distinct().takeLast(500)) }
            Log.i("MochiTube", "Avisos: primera revisión, ${bandeja.size} de antes")
            return
        }
        val revisados = mutableListOf<String>(); val nuevos = mutableListOf<Aviso>()
        val ahora = System.currentTimeMillis()
        var pedidos = 0; var apagados = 0; var sinDato = 0
        val porId = bandeja.associateBy { it.id }
        for (n in Criterio.nuevos(bandeja.map { it.id }, antes.conocidos.toSet()).mapNotNull { porId[it] }) {
            if (n.id in vistos || Criterio.viejo(n.info)) { revisados += n.id; continue }
            if (++pedidos > POR_VEZ) break
            val f = intentar { Yt.ficha(n.id) }.getOrNull() ?: continue
            revisados += n.id
            val apagada = Yt.campanitaApagada(f)
            if (apagada == null) sinDato++
            if (apagada == true) apagados++
            else nuevos += Aviso(n.id, f.title.ifBlank { n.titulo }, f.author, f.authorImage, n.mini, f.raw?.isLive == true, ahora)
        }
        val ocupado = Reproductor.reproduciendo || Remoto.fase == Remoto.Fase.ENVIANDO || (Remoto.fase == Remoto.Fase.REMOTO && Remoto.estado.sonando)
        var paso: Paso? = null
        guardar(vuelta) { e -> Criterio.paso(Criterio.aprender(e, mirados), nuevos, revisados, vistos, ahora, ocupado, Avisos.horario).also { paso = it }.estado }
        val r = paso ?: return
        Log.i("MochiTube", "Avisos: ${nuevos.size} nuevos, ${r.sueltos.size} al tiro, ${r.resumen.size} en el resumen, ${r.estado.esperan.size} esperan (campanita apagada $apagados, sin dato $sinDato)")
        r.sueltos.forEach { Avisos.mostrar(it, Criterio.porQue(r.estado, it), vuelta) }
        Avisos.mostrarResumen(r.resumen, vuelta)
    }

    /** Si entre medio saliste de la cuenta o apagaste los avisos, lo que traía esta revisión se bota. */
    private fun guardar(vuelta: Int, f: (Estado) -> Estado) = synchronized(Avisos) { if (Avisos.vuelta == vuelta && Avisos.activo) Avisos.cambiar(f) }
}
