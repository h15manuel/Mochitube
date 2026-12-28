package com.mochi.tube

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Las reglas de Mochi Diseño que se pueden comprobar solas. Revisa las pantallas de la tele; cuando un archivo del teléfono
 * pase a Mochi Diseño, se agrega a [MIGRADOS].
 */
class ReglasTest {
    private val base = File("src/main/java/com/mochi/tube")
    private val pantallas = (listOf("ui/tele", "ui/aparatos").flatMap { d -> File(base, d).walkTopDown().filter { it.extension == "kt" }.toList() } + MIGRADOS.map { File(base, it) }).toList()

    private fun revisa(que: String, regla: Regex, archivos: List<File> = pantallas) {
        val faltas = archivos.flatMap { f ->
            f.readLines().withIndex().filter { (_, t) -> !t.trim().let { it.startsWith("*") || it.startsWith("//") || it.startsWith("/*") } && regla.containsMatchIn(t) }
                .map { (i, t) -> "${f.name}:${i + 1} ${t.trim().take(110)}" }
        }
        assertTrue("$que:\n" + faltas.joinToString("\n"), faltas.isEmpty())
    }

    @Test fun hayPantallas() = assertTrue(pantallas.size >= 4)
    @Test fun colores() = revisa("Colores sueltos (usa Pal)", Regex("""Color\(0x"""))
    @Test fun letras() = revisa("Tamaños sueltos (usa Letra)", Regex("""fontSize = [\d.]+\.sp"""))
    @Test fun esquinas() = revisa("Esquinas sueltas (usa Forma)", Regex("""RoundedCornerShape\(\d+(\.dp)?\)"""))
    @Test fun ventanas() = revisa("Usa Hoja, HojaMenu o HojaConfirmar", Regex("""(?<!\w)(AlertDialog|OutlinedTextField|DropdownMenu|DropdownMenuItem|ModalBottomSheet)\("""))

    /** Mochi Tube tiene que servirle a quien no tiene ninguna otra app de la casa. */
    @Test fun noDependeDeOtrasApps() = revisa("Mochi Tube no puede depender de otra app", Regex("""(?i)com\.mochi\.(twitch|player|puente)|mochi ?hija|mochi ?tv\b|_mochiplay"""),
        base.walkTopDown().filter { it.extension == "kt" || it.extension == "java" }.filter { it.name != "ProveedorIA.kt" }.toList())

    private companion object { val MIGRADOS = emptyList<String>() }
}
