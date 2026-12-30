package hu.fakotibor.kertmero

import java.text.Normalizer
import java.util.Locale

object Export {
    private fun color(c: Int?) = if (c == null) "none" else String.format("#%06X", c and 0xFFFFFF)
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    private fun n(x: Double) = String.format(Locale.US, "%.4f", x)

    fun items(items: List<Item>): String = items.joinToString("\n") { i ->
        when (i) {
            is Item.Poly -> "<${if (i.closed) "polygon" else "polyline"} points=\"${i.pts.joinToString(" ") { n(it.first) + "," + n(it.second) }}\" fill=\"${color(i.fill)}\" stroke=\"${color(i.stroke)}\" stroke-width=\"${n(i.width)}\"/>"
            is Item.Circle -> "<circle cx=\"${n(i.x)}\" cy=\"${n(i.y)}\" r=\"${n(i.r)}\" fill=\"${color(i.fill)}\" stroke=\"${color(i.stroke)}\" stroke-width=\"${n(i.width)}\"/>"
            is Item.Label -> "<text x=\"${n(i.x)}\" y=\"${n(i.y)}\" font-size=\"${n(i.size)}\" fill=\"${color(i.color)}\" font-family=\"sans-serif\" text-anchor=\"${if (i.center) "middle" else "start"}\"${if (i.bold) " font-weight=\"bold\"" else ""}>${esc(i.text)}</text>"
        }
    }

    /** Rajz 1:100 méretben, alatta elkülönítve az adatok, hogy semmi ne csússzon egymásra. */
    fun svg(scene: Scene, info: List<String>): String {
        val longest = info.maxOfOrNull { it.length } ?: 0
        val width = maxOf(scene.w, 12.0)
        val f = minOf(width / maxOf(longest * 0.55, 40.0), 0.45)
        val height = scene.h + (info.size + 2) * f * 1.5
        val text = info.mapIndexed { k, line ->
            Item.Label(scene.x + f, scene.y + scene.h + (k + 2) * f * 1.5, line, f, Drawing.BLACK, center = false)
        }
        val rule = Item.Poly(listOf(scene.x to scene.y + scene.h, scene.x + width to scene.y + scene.h), false, null, Drawing.BLACK, f / 10)
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"${n(width * 10)}mm\" height=\"${n(height * 10)}mm\" viewBox=\"${n(scene.x)} ${n(scene.y)} ${n(width)} ${n(height)}\">\n" +
            items(scene.items + rule + text) + "\n</svg>\n"
    }

    private fun ascii(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace("²", "2").replace(Regex("[^\\x20-\\x7E]"), "")

    fun dxf(p: Project): String {
        val o = StringBuilder()
        fun put(vararg v: Any) = v.forEach { o.append(if (it is Double) n(it) else it.toString()).append('\n') }
        fun text(layer: String, x: Double, y: Double, h: Double, t: String) =
            put(0, "TEXT", 8, layer, 10, x, 20, y, 30, 0.0, 40, h, 1, ascii(t))
        put(0, "SECTION", 2, "ENTITIES")
        for (s in p.shapes) {
            val layer = when (s.kind) { Kind.GARDEN -> "KERT"; Kind.EXCLUDED -> "KIZART"; else -> "EGYEB" }
            for (i in s.pts.indices) {
                if (i == s.pts.lastIndex && !s.closed) continue
                val a = s.pts[i]
                val b = s.pts[(i + 1) % s.pts.size]
                put(0, "LINE", 8, layer, 10, a.x, 20, -a.y, 30, a.h, 11, b.x, 21, -b.y, 31, b.h)
                text("MERETEK", (a.x + b.x) / 2, -(a.y + b.y) / 2, 0.2, num(Geometry.dist(a, b)) + " m")
            }
            if (s.closed) text("MERETEK", s.pts.sumOf { it.x } / s.pts.size, -s.pts.sumOf { it.y } / s.pts.size, 0.3,
                p.shapeTitle(s) + " " + num(Geometry.area(s.pts), 1) + " m2")
        }
        for (m in p.marks) {
            put(0, "CIRCLE", 8, "PONTOK", 10, m.p.x, 20, -m.p.y, 30, m.p.h, 40, 0.15)
            text("PONTOK", m.p.x + 0.2, -m.p.y, 0.2, m.name)
        }
        put(0, "ENDSEC", 0, "EOF")
        return o.toString()
    }

    /** Ajánlott fájlnév az ügyfélből, címből és dátumból. */
    fun fileName(p: Project): String = listOf(p.client, p.address, p.date)
        .filter { it.isNotBlank() }.joinToString("_")
        .replace(Regex("[^\\p{L}\\p{N}\\-_.]+"), "-").trim('-', '.').take(80)
        .ifEmpty { "kertmeres" }
}
