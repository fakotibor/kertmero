package hu.fakotibor.kertmero

import kotlin.math.*

sealed class Item {
    class Poly(val pts: List<Pair<Double, Double>>, val closed: Boolean, val fill: Int?, val stroke: Int?, val width: Double) : Item()
    class Circle(val x: Double, val y: Double, val r: Double, val fill: Int?, val stroke: Int?, val width: Double) : Item()
    class Label(val x: Double, val y: Double, val text: String, val size: Double, val color: Int, val bold: Boolean = false, val center: Boolean = true) : Item()
}

class Scene(val items: List<Item>, val x: Double, val y: Double, val w: Double, val h: Double)

object Drawing {
    const val BLACK = 0xFF222222.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    private const val GREEN = 0xFFCFE8C8.toInt()
    private const val GRAY = 0xFFC9C9C9.toInt()
    private const val YELLOW = 0xFFF5E6B3.toInt()
    private const val BLUE = 0xFF1565C0.toInt()
    private const val RED = 0xFFC62828.toInt()

    /** Jelölés egy pontszerű tárgyhoz; (x, y) a közepe, r a fél mérete. */
    fun symbol(kind: Kind, x: Double, y: Double, r: Double): List<Item> {
        val w = r / 6
        fun line(vararg c: Double, color: Int = BLUE) = Item.Poly(
            (c.indices step 2).map { x + c[it] * r to y + c[it + 1] * r }, false, null, color, w)
        fun poly(fill: Int?, color: Int, vararg c: Double) = Item.Poly(
            (c.indices step 2).map { x + c[it] * r to y + c[it + 1] * r }, true, fill, color, w)
        fun circle(k: Double, fill: Int?, color: Int = BLUE, dx: Double = 0.0, dy: Double = 0.0) =
            Item.Circle(x + dx * r, y + dy * r, k * r, fill, color, w)
        fun letter(t: String) = Item.Label(x, y + r * 0.45, t, r * 1.3, BLUE, true)
        return when (kind) {
            Kind.VALVE -> listOf(
                poly(WHITE, BLUE, -1.0, -1.0, 1.0, -1.0, 1.0, 1.0, -1.0, 1.0),
                poly(BLUE, BLUE, -0.7, -0.5, -0.7, 0.5, 0.7, -0.5, 0.7, 0.5))
            Kind.CONTROLLER -> listOf(poly(WHITE, BLUE, -1.0, -1.0, 1.0, -1.0, 1.0, 1.0, -1.0, 1.0), letter("V"))
            Kind.WATER -> listOf(circle(1.0, WHITE), poly(BLUE, BLUE, 0.0, -0.75, 0.45, 0.15, 0.3, 0.55, 0.0, 0.68, -0.3, 0.55, -0.45, 0.15))
            Kind.SHAFT -> listOf(circle(1.0, WHITE), circle(0.55, null))
            Kind.SPRINKLER -> listOf(circle(1.0, WHITE), circle(0.25, BLUE),
                line(0.0, -0.4, 0.0, -0.9), line(0.4, 0.0, 0.9, 0.0), line(0.0, 0.4, 0.0, 0.9), line(-0.4, 0.0, -0.9, 0.0))
            Kind.POWER -> listOf(circle(1.0, WHITE), circle(0.18, BLUE, dx = -0.35), circle(0.18, BLUE, dx = 0.35))
            Kind.TREE -> listOf(circle(1.1, 0xFF97C459.toInt(), 0xFF3B6D11.toInt()), circle(0.2, BLACK, BLACK))
            else -> listOf(poly(WHITE, BLUE, 0.0, -1.2, 1.2, 0.0, 0.0, 1.2, -1.2, 0.0), circle(0.25, BLUE))
        }
    }

    fun build(p: Project, showRefs: Boolean): Scene? {
        val all = p.allPoints()
        if (all.isEmpty()) return null
        val minX = all.minOf { it.x }
        val maxX = all.maxOf { it.x }
        val minY = all.minOf { it.y }
        val maxY = all.maxOf { it.y }
        val f = max(max(maxX - minX, maxY - minY), 4.0) / 50
        val pad = 4 * f
        val items = mutableListOf<Item>()
        val labels = mutableListOf<Item>()

        // kertek alul, a kizárt és egyéb területek fölöttük
        for (s in p.shapes.sortedBy { it.kind.ordinal }) {
            val pts = s.pts.map { it.x to it.y }
            val fill = if (!s.closed) null else when (s.kind) {
                Kind.GARDEN -> GREEN
                Kind.EXCLUDED -> GRAY
                else -> YELLOW
            }
            items += Item.Poly(pts, s.closed, fill, BLACK, f / 8)
            val cx = s.pts.sumOf { it.x } / s.pts.size
            val cy = s.pts.sumOf { it.y } / s.pts.size
            for (i in s.pts.indices) {
                val a = s.pts[i]
                items += Item.Circle(a.x, a.y, f / 5, BLACK, null, 0.0)
                if (i == s.pts.lastIndex && !s.closed) continue
                val b = s.pts[(i + 1) % s.pts.size]
                val len = Geometry.dist(a, b)
                if (len < 2 * f) continue // túl rövid oldalra nem fér ki a méret
                val mx = (a.x + b.x) / 2
                val my = (a.y + b.y) / 2
                var nx = -(b.y - a.y) / len
                var ny = (b.x - a.x) / len
                if (nx * (mx - cx) + ny * (my - cy) < 0) { nx = -nx; ny = -ny }
                labels += Item.Label(mx + nx * f * 1.4, my + ny * f + f * 0.35, num(len) + " m", f, BLACK)
            }
            if (s.closed) {
                labels += Item.Label(cx, cy, p.shapeTitle(s), f, BLACK, true)
                labels += Item.Label(cx, cy + f * 1.3, num(Geometry.area(s.pts), 1) + " m²", f, BLACK)
            }
        }
        for (m in p.marks) {
            items += symbol(m.kind, m.p.x, m.p.y, f * 0.8)
            labels += Item.Label(m.p.x, m.p.y - f * 1.3, m.name, f * 0.85, BLUE)
        }
        if (showRefs) p.refs()?.let { (a, b) ->
            labels += Item.Label(a.x + f, a.y - f * 0.5, "A", f * 1.5, RED, true)
            labels += Item.Label(b.x + f, b.y - f * 0.5, "B", f * 1.5, RED, true)
        }
        items += labels
        // lépték a rajz alatti külön sávban
        val sx = minX - pad + f
        val sy = maxY + pad + f
        items += Item.Poly(listOf(sx to sy, sx + 1 to sy), false, null, BLACK, f / 4)
        items += Item.Label(sx + 0.5, sy - f * 0.6, "1 m", f, BLACK)
        return Scene(items, minX - pad, minY - pad, maxX - minX + 2 * pad, maxY - minY + 2 * pad + 2 * f)
    }

    /** Az információs lap sorai. */
    fun info(p: Project, appVersion: String): List<String> {
        val out = mutableListOf(
            "Mérés dátuma: ${p.date}",
            "Ügyfél: ${p.client}",
            "Cím: ${p.address}",
            "Telefon: ${p.phone}",
            "E-mail: ${p.email}",
            "Mérést végezte: ${p.surveyor}",
            "Megjegyzés: ${p.note}",
            "",
            "Kert összesen: ${num(p.total(Kind.GARDEN), 1)} m²",
            "Öntözendő: ${num(max(0.0, p.total(Kind.GARDEN) - p.total(Kind.EXCLUDED)), 1)} m²",
            "")
        for (s in p.shapes.filter { it.closed }) {
            val closure = s.closureCm?.let { "eltérés záráskor ${num(it, 0)} cm" } ?: "zárás ellenőrzés nélkül"
            out += "${p.shapeTitle(s)}: ${num(Geometry.area(s.pts), 1)} m², kerület ${num(Geometry.perimeter(s.pts, true))} m, $closure"
        }
        if (p.marks.isNotEmpty()) {
            out += ""
            out += "Pontok: " + p.marks.groupBy { it.name }.map { "${it.key} (${it.value.size} db)" }.joinToString(", ")
        }
        val calib = p.shapes.map { it.calibCm } + p.marks.map { it.calibCm }
        if (calib.isNotEmpty()) {
            out += ""
            out += "Kalibrálási szórás: ${num(calib.min(), 1)} – ${num(calib.max(), 1)} cm"
        }
        val all = p.allPoints()
        if (all.isNotEmpty()) {
            val base = all.first().h
            out += "Magasság az 1. ponthoz képest (tájékoztató): ${num(all.minOf { it.h } - base)} … ${num(all.maxOf { it.h } - base)} m"
        }
        out += "Készült: Kertmérő $appVersion"
        return out
    }
}
