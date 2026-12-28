package com.mochi.tube.ui.tele

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import com.mochi.diseno.deHsl

/** Las formas de color de las tarjetas (galleta, trébol, sol…), iguales a las de Mochi Play. */
class FormaExpresiva(polygon: RoundedPolygon) : Shape {
    private val normal = polygon.normalized()
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = normal.toPath()
        path.transform(android.graphics.Matrix().apply { setScale(size.width, size.height) })
        return Outline.Generic(path.asComposePath())
    }
}

object Formas {
    val Galleta = FormaExpresiva(RoundedPolygon.star(9, innerRadius = 0.8f, rounding = CornerRounding(0.5f)))
    val Trebol = FormaExpresiva(RoundedPolygon.star(4, innerRadius = 0.25f, rounding = CornerRounding(0.42f)))
    val Sol = FormaExpresiva(RoundedPolygon.star(8, innerRadius = 0.78f, rounding = CornerRounding(0.15f)))
    val Rafaga = FormaExpresiva(RoundedPolygon.star(12, innerRadius = 0.82f, rounding = CornerRounding(0.35f)))
    val Gema = FormaExpresiva(RoundedPolygon(6, rounding = CornerRounding(0.25f)))
}

/** Tonos limpios sobre negro (nunca café), para tarjetas y categorías. */
object Tonos {
    private fun t(h: Float) = Color(deHsl(h, 0.45f, 0.30f))
    val Rosa = t(340f); val Rojo = t(355f); val Violeta = t(270f); val Azul = t(225f); val Celeste = t(198f); val Agua = t(165f); val Verde = t(128f)
}
