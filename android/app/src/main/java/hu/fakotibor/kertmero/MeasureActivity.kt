package hu.fakotibor.kertmero

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

private const val MAX_CALIB_RMS = 0.015 // 1,5 cm fölött újra kell kalibrálni
private const val MIN_TILT = 20.0

/** Mérés kameraképpel. */
class MeasureActivity : Activity(), GLSurfaceView.Renderer {
    private lateinit var project: Project
    private lateinit var view: GLSurfaceView
    private lateinit var message: TextView
    private lateinit var plan: PlanView
    private lateinit var spinner: Spinner
    private var session: Session? = null
    private var installRequested = false
    private val background = CameraBackground()
    private var width = 0
    private var height = 0
    private val main = Handler(Looper.getMainLooper())

    // a rajzoló szál tölti, a felület olvassa
    private val lock = Any()
    private val recent = ArrayDeque<Pair<Long, FloatArray>>()
    private var samples: MutableList<FloatArray>? = null

    private var offset: DoubleArray? = null
    private var calibCm = 0.0
    private var transform: ((P) -> P)? = null
    private var aligning: MutableList<P>? = null
    private var customName = ""

    private val kind get() = Kind.entries[spinner.selectedItemPosition]
    private val kindName get() = if (kind == Kind.OTHER_POINT || kind == Kind.OTHER_AREA) customName else kind.label

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        project = Store.load(this, intent.getStringExtra("id")!!)
        loadCalibration()

        view = GLSurfaceView(this)
        view.preserveEGLContextOnPause = true
        view.setEGLContextClientVersion(2)
        view.setRenderer(this)

        val white = Color.argb(225, 255, 255, 255)
        val top = column().apply { setBackgroundColor(white) }
        message = label("")
        plan = PlanView(this)
        top.addView(message)
        top.addView(plan, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(190)))

        val bottom = column().apply { setBackgroundColor(white) }
        spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, Kind.entries.map { it.label })
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
                if (kind == Kind.OTHER_POINT || kind == Kind.OTHER_AREA) ask("Mit mérsz?", customName) {
                    customName = it
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        bottom.addView(label("Mit mérsz?", 12f))
        bottom.addView(spinner)
        bottom.addView(button("PONT RÖGZÍTÉSE") { addPoint() })
        fun row(vararg buttons: View) = LinearLayout(this).also { r ->
            buttons.forEach { r.addView(it, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)) }
            bottom.addView(r)
        }
        row(button("Lezárás itt") { close(false) }, button("Visszaértem az 1. ponthoz") { close(true) })
        row(button("Ellenőrző mérés") { check() }, button("Visszavonás") { undo() })
        row(button("Kalibrálás") { calibrate() }, button("Kész") { finish() })

        val root = FrameLayout(this)
        root.addView(view)
        root.addView(top, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        root.addView(bottom, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        setContentView(root)

        if (project.allPoints().isNotEmpty()) {
            if (project.refs() == null) {
                Toast.makeText(this, "A folytatáshoz két, legalább 1 m-re lévő pont kell. Törölj, vagy kezdj új mérést.", Toast.LENGTH_LONG).show()
                finish()
                return
            }
            aligning = mutableListOf()
        }
        say(when {
            offset == null -> "Kezdd a kalibrálással."
            aligning != null -> "Folytatás: tedd a bot végét a rajz A pontjára, majd „Pont rögzítése”."
            else -> "Tartsd a bot végét az első pontra, a botot mozdulatlanul."
        })
        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
            return
        }
        try {
            if (session == null) {
                if (ArCoreApk.getInstance().requestInstall(this, !installRequested) == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    installRequested = true
                    return
                }
                session = Session(this).also {
                    val config = Config(it)
                    config.updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                    config.focusMode = Config.FocusMode.AUTO
                    it.configure(config)
                }
            }
            session!!.resume()
            view.onResume()
        } catch (e: Exception) {
            Toast.makeText(this, "Az AR nem indult el: ${e.javaClass.simpleName} ${e.message ?: ""}", Toast.LENGTH_LONG).show()
            session = null
            finish()
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        if (results.firstOrNull() != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "A méréshez kameraengedély kell.", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onPause() {
        super.onPause()
        view.onPause()
        session?.pause()
        synchronized(lock) { recent.clear() }
    }

    override fun onDestroy() {
        super.onDestroy()
        main.removeCallbacksAndMessages(null)
        session?.close()
        session = null
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) = background.create()

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w
        height = h
        GLES20.glViewport(0, 0, w, h)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        val s = session ?: return
        try {
            @Suppress("DEPRECATION")
            s.setDisplayGeometry(windowManager.defaultDisplay.rotation, width, height)
            s.setCameraTextureName(background.texture)
            val frame = s.update()
            background.draw(frame)
            val camera = frame.camera
            if (camera.trackingState != TrackingState.TRACKING) return
            val m = FloatArray(16)
            camera.pose.toMatrix(m, 0)
            synchronized(lock) {
                recent.addLast(SystemClock.elapsedRealtime() to m)
                while (recent.size > 15) recent.removeFirst()
                samples?.add(m)
            }
        } catch (e: Exception) {
            android.util.Log.w("Kertmero", e)
        }
    }

    private fun say(text: String) { message.text = text }

    private fun refresh() {
        plan.project = project
    }

    private fun buzz() {
        (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).vibrate(VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    /** A bot végének helye, ha van követés és a bot mozdulatlan. */
    private fun tipNow(): P? {
        val o = offset ?: run { say("Előbb kalibráld a botot."); return null }
        val now = SystemClock.elapsedRealtime()
        val tips = synchronized(lock) { recent.filter { now - it.first < 600 }.map { Geometry.tip(it.second, o) } }
        if (tips.size < 8) { say("Nincs követés. Mozgasd lassan a telefont."); return null }
        val mean = DoubleArray(3) { i -> tips.sumOf { it[i] } / tips.size }
        val spread = tips.maxOf { t -> Math.hypot(t[0] - mean[0], t[2] - mean[2]) }
        if (spread > 0.03) { say("A bot mozgott. Tartsd mozdulatlanul, és nyomd meg újra."); return null }
        // ARCore: x és z vízszintes, y felfelé mutat
        val p = P(mean[0], mean[2], mean[1])
        return transform?.invoke(p) ?: p
    }

    private fun addPoint() {
        val p = tipNow() ?: return
        val got = aligning
        if (got != null) {
            got.add(p)
            buzz()
            if (got.size < 2) { say("A pont megvan. Menj a B pontra, majd „Pont rögzítése”."); return }
            val (a, b) = project.refs()!!
            val diff = Math.abs(Geometry.dist(got[0], got[1]) - Geometry.dist(a, b))
            if (diff > 0.5) { got.clear(); say("Nem egyezik (${num(diff)} m). Kezdd újra az A ponttól."); return }
            transform = Geometry.alignment(got[0], got[1], a, b)
            aligning = null
            say("Illesztve (eltérés ${num(diff * 100, 0)} cm). Folytathatod a mérést.")
            return
        }
        val k = kind
        val name = kindName
        if (name.isBlank()) { ask("Mit mérsz?", "") { customName = it }; return }
        if (k.isArea) {
            val s = openShape() ?: Shape(k, name, calibCm = calibCm).also { project.shapes.add(it) }
            val last = s.pts.lastOrNull()
            s.pts.add(p)
            s.calibCm = maxOf(s.calibCm, calibCm)
            say("$name: ${s.pts.size}. pont" + if (last != null) ", az előzőtől ${num(Geometry.dist(last, p))} m." else " rögzítve.")
        } else {
            project.marks.add(Mark(k, name, p, calibCm))
            say("$name rögzítve.")
        }
        buzz()
        Store.save(this, project)
        refresh()
    }

    private fun openShape() = project.shapes.lastOrNull { it.kind == kind && it.name == kindName && !it.closed }

    private fun close(verify: Boolean) {
        if (aligning != null) { say("Előbb rögzítsd az A és B pontot."); return }
        val s = openShape()
        if (s == null || s.pts.size < 3) { say("Legalább 3 pont kell a kiválasztott területhez."); return }
        var text = "Lezárva ellenőrzés nélkül."
        if (verify) {
            val end = tipNow() ?: return
            val error = Geometry.dist(end, s.pts.first())
            if (error > 1) { say("Az eltérés ${num(error)} m. Tényleg a terület 1. pontján vagy?"); return }
            s.pts = Geometry.adjust(s.pts, end).toMutableList()
            s.closureCm = error * 100
            text = "Lezárva. Eltérés: ${num(error * 100, 0)} cm, elosztva a pontok között."
        }
        s.closed = true
        buzz()
        say(text)
        Store.save(this, project)
        refresh()
    }

    private fun check() {
        val p = tipNow() ?: return
        val nearest = project.allPoints().minByOrNull { Geometry.dist(it, p) } ?: run { say("Még nincs rögzített pont."); return }
        say("Ellenőrzés: a legközelebbi rögzített ponttól ${num(Geometry.dist(nearest, p) * 100, 0)} cm. A rajz nem változott.")
    }

    private fun undo() {
        aligning?.let { it.clear(); say("Kezdd újra az A ponttól."); return }
        if (kind.isArea) {
            val s = project.shapes.lastOrNull { it.kind == kind } ?: return
            if (s.closed) { s.closed = false; s.closureCm = null } else s.pts.removeAt(s.pts.lastIndex)
            if (s.pts.isEmpty()) project.shapes.remove(s)
        } else {
            val i = project.marks.indexOfLast { it.kind == kind }
            if (i >= 0) project.marks.removeAt(i)
        }
        say("Visszavonva.")
        Store.save(this, project)
        refresh()
    }

    private fun calibrate() {
        if (synchronized(lock) { samples != null }) return
        synchronized(lock) { samples = mutableListOf() }
        fun tick(left: Int) {
            if (left > 0) {
                say("Kalibrálás: $left mp. A bot vége maradjon EGY ponton, döntsd minden irányba.")
                main.postDelayed({ tick(left - 1) }, 1000)
            } else finishCalibration()
        }
        tick(15)
    }

    private fun finishCalibration() {
        val taken = synchronized(lock) { samples.also { samples = null } } ?: return
        val result = if (taken.size > 100) Geometry.pivot(taken) else null
        val problem = when {
            result == null -> "Kevés adat vagy elveszett a követés."
            Geometry.tiltSpread(taken) < MIN_TILT -> "Keveset döntötted a botot."
            result.rms > MAX_CALIB_RMS -> "Túl nagy a szórás: ${num(result.rms * 100, 1)} cm (legfeljebb ${num(MAX_CALIB_RMS * 100, 1)} cm lehet)."
            Math.sqrt(result.offset.sumOf { it * it }) > 2.5 -> "Irreális eredmény."
            else -> null
        }
        if (problem != null) {
            say("A kalibrálás nem sikerült: $problem")
            AlertDialog.Builder(this).setTitle("Kalibráld újra").setMessage(problem)
                .setPositiveButton("Újra") { _, _ -> calibrate() }
                .setNegativeButton("Később", null).show()
            return
        }
        offset = result!!.offset
        calibCm = result.rms * 100
        getSharedPreferences("app", Context.MODE_PRIVATE).edit()
            .putString("offset", offset!!.joinToString(";")).putFloat("calibCm", calibCm.toFloat()).apply()
        buzz()
        say("Kalibrálva. Szórás: ${num(calibCm, 1)} cm, a bot vége a kamerától ${num(Math.sqrt(offset!!.sumOf { it * it }))} m.")
    }

    private fun loadCalibration() {
        val prefs = getSharedPreferences("app", Context.MODE_PRIVATE)
        offset = prefs.getString("offset", null)?.split(";")?.map { it.toDouble() }?.toDoubleArray()
        calibCm = prefs.getFloat("calibCm", 0f).toDouble()
    }
}
