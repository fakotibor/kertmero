package hu.fakotibor.kertmero

import android.app.Activity
import android.app.AlertDialog
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

fun Activity.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun Activity.column() = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(12), dp(12), dp(12), dp(12))
}

fun Activity.label(text: String, size: Float = 16f) = TextView(this).apply {
    this.text = text
    textSize = size
    setPadding(0, dp(6), 0, dp(6))
}

fun Activity.button(text: String, action: () -> Unit) = Button(this).apply {
    this.text = text
    isAllCaps = false
    setOnClickListener { action() }
}

fun Activity.confirm(message: String, yes: () -> Unit) {
    AlertDialog.Builder(this).setMessage(message)
        .setPositiveButton("Igen") { _, _ -> yes() }
        .setNegativeButton("Mégse", null).show()
}

fun Activity.ask(title: String, value: String, ok: (String) -> Unit) {
    val input = EditText(this).apply { setText(value); setSingleLine() }
    AlertDialog.Builder(this).setTitle(title).setView(input)
        .setPositiveButton("Rendben") { _, _ -> ok(input.text.toString().trim()) }
        .setNegativeButton("Mégse", null).show()
}
