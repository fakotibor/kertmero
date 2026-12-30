package hu.fakotibor.kertmero

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A projektek a telefonon maradnak, projektenként egy JSON fájlban. */
object Store {
    private fun dir(c: Context) = File(c.filesDir, "projects").apply { mkdirs() }
    private fun file(c: Context, id: String) = File(dir(c), "$id.json")

    fun create(c: Context): Project {
        val prefs = c.getSharedPreferences("app", Context.MODE_PRIVATE)
        return Project(
            System.currentTimeMillis().toString(),
            surveyor = prefs.getString("surveyor", "") ?: "",
            date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        ).also { save(c, it) }
    }

    private fun point(p: P) = JSONArray().put(p.x).put(p.y).put(p.h)
    private fun point(a: JSONArray) = P(a.getDouble(0), a.getDouble(1), a.getDouble(2))
    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

    fun save(c: Context, p: Project) {
        val o = JSONObject()
            .put("client", p.client).put("address", p.address).put("phone", p.phone).put("email", p.email)
            .put("surveyor", p.surveyor).put("note", p.note).put("date", p.date)
        o.put("shapes", JSONArray(p.shapes.map { s ->
            JSONObject().put("kind", s.kind.name).put("name", s.name).put("closed", s.closed)
                .put("closureCm", s.closureCm ?: -1.0).put("calibCm", s.calibCm)
                .put("pts", JSONArray(s.pts.map { point(it) }))
        }))
        o.put("marks", JSONArray(p.marks.map { m ->
            JSONObject().put("kind", m.kind.name).put("name", m.name).put("p", point(m.p)).put("calibCm", m.calibCm)
        }))
        // előbb ideiglenes fájlba, hogy megszakadt mentés ne rontsa el a meglévőt
        val tmp = File(dir(c), "${p.id}.tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(file(c, p.id))
        c.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("surveyor", p.surveyor).apply()
    }

    fun load(c: Context, id: String): Project {
        val o = JSONObject(file(c, id).readText())
        val p = Project(id, o.optString("client"), o.optString("address"), o.optString("phone"), o.optString("email"),
            o.optString("surveyor"), o.optString("note"), o.optString("date"))
        for (s in o.getJSONArray("shapes").objects()) {
            val pts = s.getJSONArray("pts")
            p.shapes += Shape(Kind.valueOf(s.getString("kind")), s.getString("name"),
                (0 until pts.length()).map { point(pts.getJSONArray(it)) }.toMutableList(),
                s.getBoolean("closed"), s.getDouble("closureCm").takeIf { it >= 0 }, s.getDouble("calibCm"))
        }
        for (m in o.getJSONArray("marks").objects())
            p.marks += Mark(Kind.valueOf(m.getString("kind")), m.getString("name"), point(m.getJSONArray("p")), m.getDouble("calibCm"))
        return p
    }

    fun list(c: Context) = (dir(c).listFiles { f -> f.name.endsWith(".json") } ?: emptyArray())
        .map { load(c, it.name.removeSuffix(".json")) }.sortedByDescending { it.id }

    fun delete(c: Context, id: String) { file(c, id).delete() }
}
