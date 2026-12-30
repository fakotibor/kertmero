package hu.fakotibor.kertmero

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.OutputStream

/** Mentés a Letöltések/Kertmero mappába és küldés e-mailben. */
object Files {
    private fun write(c: Context, name: String, mime: String, body: (OutputStream) -> Unit): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Kertmero")
        }
        val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("A fájl nem hozható létre")
        c.contentResolver.openOutputStream(uri)!!.use(body)
        return uri
    }

    /** 1. lap a rajz az A4-es lapra illesztve, a további lapok az adatok. */
    private fun pdf(scene: Scene, info: List<String>, title: String, out: OutputStream) {
        val doc = PdfDocument()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var number = 1
        fun newPage() = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, number++).create())

        val first = newPage()
        first.canvas.save()
        first.canvas.translate(28f, 28f)
        Painter.draw(first.canvas, scene, 539f, 786f)
        first.canvas.restore()
        doc.finishPage(first)

        var page = newPage()
        paint.textSize = 16f
        paint.isFakeBoldText = true
        page.canvas.drawText(title, 40f, 50f, paint)
        paint.textSize = 11f
        paint.isFakeBoldText = false
        var y = 80f
        for (line in info) {
            var rest = line
            do {
                var count = paint.breakText(rest, true, 515f, null)
                if (count < rest.length) rest.lastIndexOf(' ', count).let { if (it > 0) count = it }
                if (y > 800f) { doc.finishPage(page); page = newPage(); y = 50f }
                page.canvas.drawText(rest.substring(0, count), 40f, y, paint)
                y += 17f
                rest = rest.substring(count).trimStart()
            } while (rest.isNotEmpty())
        }
        doc.finishPage(page)
        doc.writeTo(out)
        doc.close()
    }

    fun save(c: Context, p: Project, name: String): ArrayList<Uri> {
        val scene = Drawing.build(p, false) ?: error("Nincs mit menteni")
        val info = Drawing.info(p, BuildConfig.VERSION_NAME)
        return arrayListOf(
            write(c, "$name.svg", "image/svg+xml") { it.write(Export.svg(scene, info).toByteArray()) },
            write(c, "$name.dxf", "application/octet-stream") { it.write(Export.dxf(p).toByteArray()) },
            write(c, "$name.pdf", "application/pdf") { pdf(scene, info, "Mérési adatlap", it) })
    }

    fun email(c: Context, p: Project, name: String) {
        val uris = save(c, p, name)
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_EMAIL, if (p.email.isBlank()) emptyArray<String>() else arrayOf(p.email))
            putExtra(Intent.EXTRA_SUBJECT, "Kertfelmérés: ${listOf(p.client, p.address).filter { it.isNotBlank() }.joinToString(", ")}")
            putExtra(Intent.EXTRA_TEXT, "Mellékelve a ${p.date} napján készült felmérés rajza.")
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            clipData = ClipData.newRawUri("", uris[0]).also { d -> uris.drop(1).forEach { d.addItem(ClipData.Item(it)) } }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        c.startActivity(Intent.createChooser(intent, "Küldés e-mailben"))
    }
}
