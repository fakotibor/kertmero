package hu.fakotibor.kertmero

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.ScrollView

/** Kezdőképernyő: a mérések listája. */
class MainActivity : Activity() {
    override fun onResume() {
        super.onResume()
        title = "Kertmérő ${BuildConfig.VERSION_NAME}"
        val list = column()
        list.addView(button("+ Új mérés") { open(Store.create(this).id) })
        for (p in Store.list(this)) {
            val name = p.client.ifBlank { "Névtelen mérés" }
            list.addView(button("$name\n${p.date}  ${p.address}\n${num(p.total(Kind.GARDEN), 1)} m²") { open(p.id) })
        }
        setContentView(ScrollView(this).apply { addView(list) })
    }

    private fun open(id: String) = startActivity(Intent(this, ProjectActivity::class.java).putExtra("id", id))
}
