package hu.fakotibor.kertmero

enum class Kind(val label: String, val isArea: Boolean) {
    GARDEN("Kert körvonala", true),
    EXCLUDED("Nem öntözendő rész", true),
    VALVE("Szelepdoboz", false),
    CONTROLLER("Vezérlő", false),
    WATER("Vízcsatlakozás", false),
    SHAFT("Akna", false),
    SPRINKLER("Szórófej", false),
    POWER("Elektromos csatlakozás", false),
    TREE("Fa / bokor", false),
    OTHER_POINT("Egyéb pont…", false),
    OTHER_AREA("Egyéb terület…", true)
}

class Shape(
    val kind: Kind,
    val name: String,
    var pts: MutableList<P> = mutableListOf(),
    var closed: Boolean = false,
    var closureCm: Double? = null,
    var calibCm: Double = 0.0
)

class Mark(val kind: Kind, val name: String, val p: P, val calibCm: Double)

class Project(
    val id: String,
    var client: String = "",
    var address: String = "",
    var phone: String = "",
    var email: String = "",
    var surveyor: String = "",
    var note: String = "",
    var date: String = "",
    val shapes: MutableList<Shape> = mutableListOf(),
    val marks: MutableList<Mark> = mutableListOf()
) {
    fun allPoints(): List<P> = shapes.flatMap { it.pts } + marks.map { it.p }

    fun total(kind: Kind) = shapes.filter { it.kind == kind && it.closed }.sumOf { Geometry.area(it.pts) }

    /** A és B pont a mérés folytatásához. */
    fun refs(): Pair<P, P>? {
        val a = shapes.firstOrNull()?.pts?.firstOrNull() ?: marks.firstOrNull()?.p ?: return null
        val b = allPoints().maxByOrNull { Geometry.dist(a, it) } ?: return null
        return if (Geometry.dist(a, b) > 1) a to b else null
    }

    fun shapeTitle(s: Shape): String {
        val same = shapes.filter { it.kind == s.kind }
        val n = same.indexOf(s) + 1
        return when (s.kind) {
            Kind.GARDEN -> "$n. terület"
            Kind.EXCLUDED -> "K$n kizárt"
            else -> s.name
        }
    }
}

fun num(x: Double, decimals: Int = 2) = String.format(java.util.Locale.US, "%.${decimals}f", x).replace('.', ',')
