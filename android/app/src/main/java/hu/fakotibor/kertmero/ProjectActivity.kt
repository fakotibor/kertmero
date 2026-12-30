package hu.fakotibor.kertmero

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

/** Egy mérés adatlapja, rajza, mentése és küldése. */
class ProjectActivity : Activity() {
    private lateinit var project: Project
    private lateinit var fields: List<Pair<EditText, (String) -> Unit>>
    private lateinit var plan: PlanView
    private lateinit var summary: android.widget.TextView
    private var deleted = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        title = "Mérés"
        project = Store.load(this, intent.getStringExtra("id")!!)
        val root = column()
        fun field(hint: String, value: String, type: Int, set: (String) -> Unit): Pair<EditText, (String) -> Unit> {
            val e = EditText(this)
            e.hint = hint
            e.setText(value)
            e.inputType = type
            root.addView(label(hint, 12f))
            root.addView(e)
            return e to set
        }
        val text = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        root.addView(button("Mérés indítása / folytatása (AR)") {
            keep()
            startActivity(Intent(this, MeasureActivity::class.java).putExtra("id", project.id))
        })
        plan = PlanView(this)
        root.addView(plan, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(320)))
        summary = label("")
        root.addView(summary)
        root.addView(button("Mentés (SVG + DXF + PDF)") { export(false) })
        root.addView(button("Küldés e-mailben") { export(true) })
        fields = listOf(
            field("Ügyfél neve", project.client, text) { project.client = it },
            field("Helyszín címe", project.address, text) { project.address = it },
            field("Telefonszám", project.phone, InputType.TYPE_CLASS_PHONE) { project.phone = it },
            field("E-mail cím", project.email, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS) { project.email = it },
            field("Mérést végezte", project.surveyor, text) { project.surveyor = it },
            field("Mérés dátuma", project.date, InputType.TYPE_CLASS_TEXT) { project.date = it },
            field("Megjegyzés", project.note, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE) { project.note = it })
        root.addView(button("Mérés törlése") {
            confirm("Végleg törlöd ezt a mérést? (A már elmentett fájlok megmaradnak.)") {
                deleted = true
                Store.delete(this, project.id)
                finish()
            }
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        // a mérőképernyő módosíthatta a pontokat
        project = Store.load(this, project.id)
        plan.project = project
        summary.text = "Kert: ${num(project.total(Kind.GARDEN), 1)} m², kizárt: ${num(project.total(Kind.EXCLUDED), 1)} m²"
    }

    override fun onPause() {
        super.onPause()
        if (!deleted) keep()
    }

    private fun keep() {
        fields.forEach { (e, set) -> set(e.text.toString().trim()) }
        Store.save(this, project)
    }

    private fun export(send: Boolean) {
        keep()
        if (project.allPoints().isEmpty()) {
            Toast.makeText(this, "Még nincs mért pont.", Toast.LENGTH_LONG).show()
            return
        }
        ask("Fájlnév", Export.fileName(project)) { typed ->
            val name = typed.replace(Regex("[/\\\\:*?\"<>|]"), "-").ifBlank { Export.fileName(project) }
            try {
                if (send) Files.email(this, project, name) else {
                    Files.save(this, project, name)
                    Toast.makeText(this, "Elmentve: Letöltések/Kertmero", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Nem sikerült: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
