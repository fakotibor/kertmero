package hu.fakotibor.kertmero

import kotlin.math.*

/** Pont méterben: x, y = vízszintes sík, h = magasság. */
data class P(val x: Double, val y: Double, val h: Double = 0.0)

object Geometry {
    fun dist(a: P, b: P) = hypot(a.x - b.x, a.y - b.y)

    fun area(p: List<P>): Double {
        var s = 0.0
        for (i in p.indices) {
            val a = p[i]
            val b = p[(i + 1) % p.size]
            s += a.x * b.y - b.x * a.y
        }
        return abs(s) / 2
    }

    fun perimeter(p: List<P>, closed: Boolean): Double {
        var s = 0.0
        for (i in 0 until if (closed) p.size else p.size - 1) s += dist(p[i], p[(i + 1) % p.size])
        return s
    }

    /** A bot vége a világban: m = a kamera oszlopfolytonos 4x4 mátrixa, o = eltolás a kamerához képest. */
    fun tip(m: FloatArray, o: DoubleArray) = DoubleArray(3) { i ->
        m[12 + i] + m[i] * o[0] + m[4 + i] * o[1] + m[8 + i] * o[2]
    }

    private fun solve(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        val m = Array(n) { r -> DoubleArray(n + 1) { c -> if (c < n) a[r][c] else b[r] } }
        for (c in 0 until n) {
            var p = c
            for (r in c + 1 until n) if (abs(m[r][c]) > abs(m[p][c])) p = r
            val t = m[c]; m[c] = m[p]; m[p] = t
            if (abs(m[c][c]) < 1e-9) return null
            for (r in 0 until n) if (r != c) {
                val f = m[r][c] / m[c][c]
                for (k in c..n) m[r][k] -= f * m[c][k]
            }
        }
        return DoubleArray(n) { m[it][n] / m[it][it] }
    }

    class Pivot(val offset: DoubleArray, val rms: Double)

    /** Forgatáspontos kalibrálás: R_i*o - p = -c_i, legkisebb négyzetek. */
    fun pivot(samples: List<FloatArray>): Pivot? {
        val n = Array(6) { DoubleArray(6) }
        val v = DoubleArray(6)
        for (m in samples) for (i in 0..2) {
            val row = doubleArrayOf(m[i].toDouble(), m[4 + i].toDouble(), m[8 + i].toDouble(), 0.0, 0.0, 0.0)
            row[3 + i] = -1.0
            for (a in 0..5) {
                v[a] -= row[a] * m[12 + i]
                for (b in 0..5) n[a][b] += row[a] * row[b]
            }
        }
        val x = solve(n, v) ?: return null
        val o = x.copyOfRange(0, 3)
        var sum = 0.0
        for (m in samples) {
            val t = tip(m, o)
            for (i in 0..2) sum += (t[i] - x[3 + i]).pow(2)
        }
        return Pivot(o, sqrt(sum / samples.size))
    }

    /** Mekkora szöget zárt be a két legeltérőbb telefonállás (fok). */
    fun tiltSpread(samples: List<FloatArray>): Double {
        var worst = 0.0
        val step = max(1, samples.size / 100)
        for (i in samples.indices step step) for (j in i + step until samples.size step step) {
            val a = samples[i]
            val b = samples[j]
            var trace = 0.0
            for (c in 0..2) for (r in 0..2) trace += (a[c * 4 + r] * b[c * 4 + r]).toDouble()
            worst = max(worst, acos(((trace - 1) / 2).coerceIn(-1.0, 1.0)))
        }
        return Math.toDegrees(worst)
    }

    /** Két ismert pontból eltolás és forgatás: új mérés -> régi rajz. */
    fun alignment(qa: P, qb: P, pa: P, pb: P): (P) -> P {
        val a = atan2(pb.y - pa.y, pb.x - pa.x) - atan2(qb.y - qa.y, qb.x - qa.x)
        val c = cos(a)
        val s = sin(a)
        val qx = (qa.x + qb.x) / 2
        val qy = (qa.y + qb.y) / 2
        val px = (pa.x + pb.x) / 2
        val py = (pa.y + pb.y) / 2
        val dh = (pa.h + pb.h) / 2 - (qa.h + qb.h) / 2
        return { q -> P(px + c * (q.x - qx) - s * (q.y - qy), py + s * (q.x - qx) + c * (q.y - qy), q.h + dh) }
    }

    /** Lezárási hiba elosztása a megtett úttal arányosan. */
    fun adjust(pts: List<P>, end: P): List<P> {
        val first = pts.first()
        val walked = DoubleArray(pts.size)
        for (i in 1 until pts.size) walked[i] = walked[i - 1] + dist(pts[i - 1], pts[i])
        val total = walked.last() + dist(pts.last(), end)
        return pts.mapIndexed { i, p ->
            val k = walked[i] / total
            P(p.x - (end.x - first.x) * k, p.y - (end.y - first.y) * k, p.h - (end.h - first.h) * k)
        }
    }
}
