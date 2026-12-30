package hu.fakotibor.kertmero

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class GeometryTest {
    private fun project() = Project("t", client = "Teszt Elek", date = "2026-12-30").apply {
        shapes += Shape(Kind.GARDEN, "Kert", mutableListOf(P(0.0, 0.0), P(10.0, 0.0), P(10.0, 6.0), P(0.0, 6.0)), true)
        marks += Mark(Kind.VALVE, "Szelepdoboz", P(2.0, 2.0), 0.8)
    }

    @Test fun area() = assertEquals(60.0, Geometry.area(project().shapes[0].pts), 1e-9)

    @Test fun pivotFindsTip() {
        val o = doubleArrayOf(0.0, -1.1, 0.2)
        val target = doubleArrayOf(1.0, -1.4, 2.0)
        val samples = (0 until 300).map { k ->
            val a = 0.4 * sin(k / 17.0)
            val b = 0.4 * cos(k / 29.0)
            // forgatás x, majd z tengely körül
            val r = arrayOf(
                doubleArrayOf(cos(b), -sin(b) * cos(a), sin(b) * sin(a)),
                doubleArrayOf(sin(b), cos(b) * cos(a), -cos(b) * sin(a)),
                doubleArrayOf(0.0, sin(a), cos(a)))
            val m = FloatArray(16)
            for (i in 0..2) {
                for (j in 0..2) m[j * 4 + i] = r[i][j].toFloat()
                m[12 + i] = (target[i] - (0..2).sumOf { r[i][it] * o[it] }).toFloat()
            }
            m[15] = 1f
            m
        }
        val result = Geometry.pivot(samples)!!
        for (i in 0..2) assertEquals(o[i], result.offset[i], 0.01)
        assertTrue(result.rms < 0.005)
        assertTrue(Geometry.tiltSpread(samples) > 20)
    }

    @Test fun alignmentRestoresPoint() {
        fun moved(p: P) = P(cos(1.0) * p.x - sin(1.0) * p.y + 4, sin(1.0) * p.x + cos(1.0) * p.y - 7)
        val f = Geometry.alignment(moved(P(0.0, 0.0)), moved(P(10.0, 6.0)), P(0.0, 0.0), P(10.0, 6.0))
        val q = f(moved(P(10.0, 0.0)))
        assertEquals(10.0, q.x, 1e-9)
        assertEquals(0.0, q.y, 1e-9)
    }

    @Test fun exports() {
        val p = project()
        val svg = Export.svg(Drawing.build(p, false)!!, Drawing.info(p, "teszt"))
        assertTrue(svg.contains("Teszt Elek") && svg.contains("60,0 m²"))
        assertTrue(Export.dxf(p).trimEnd().endsWith("EOF"))
        assertEquals("Teszt-Elek_2026-12-30", Export.fileName(p))
    }
}
