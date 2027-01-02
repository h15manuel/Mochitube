package com.mochi.tube

import com.mochi.tube.ui.tele.sinFranjas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las franjas negras que algunos videos traen en su imagen no se ven en la portada de la tele. */
class FranjasTest {
    private val marco = 749f / 372f
    private fun con(franja: Int, abajo: Int = franja) = sinFranjas(640, 360, marco) { _, y -> if (y < franja || y >= 360 - abajo) 0xFF050505.toInt() else 0xFFB08040.toInt() }

    @Test fun sinFranjaNoCambia() = assertEquals(1f, con(0), 0f)
    @Test fun franjaFinaYaQuedaFuera() = assertEquals(1f, con(9), 0f)
    @Test fun franjaDeCine() { val s = con(45); assertTrue("$s", s > 1f && (640 / marco) / s <= 360 - 2 * 45) }
    @Test fun soloArribaNoEsFranja() = assertEquals(1f, con(45, 0), 0f)
    @Test fun todaOscuraNoCambia() = assertEquals(1f, sinFranjas(640, 360, marco) { _, _ -> 0xFF000000.toInt() }, 0f)
}
