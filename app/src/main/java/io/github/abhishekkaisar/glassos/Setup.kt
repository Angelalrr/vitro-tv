package io.github.abhishekkaisar.glassos

import android.Manifest
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextPaint
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.Locale

private const val REQ_HOME = 8

/**
 * First-run setup in a centred glass panel over the Top Shelf, driven with the D-pad: name (on-screen keyboard),
 * the apps on the top row, and one-tap permissions over the TV's own ADB. Kept short, like the Apple TV's: the
 * country follows the TV's region and the profile photo is optional, so both are single steps opened from Settings
 * ([open] with single = true), like the other steps there.
 */
class SetupView(private val home: HomeScreen) : FrameLayout(home.ctx) {
    enum class Step { WELCOME, NAME, PHOTO, COUNTRY, APPS, PERMISSIONS, HOME, DONE, TMDB_KEY, ABOUT, HIDDEN }

    /** Fire TV cannot change its home app, so the home step is for Android TV and Google TV only. */
    private val fireTv = Platform.isFireTv(context)
    private val flow = listOfNotNull(Step.WELCOME, Step.NAME, Step.APPS, Step.PERMISSIONS,
        if (fireTv) null else Step.HOME, Step.DONE)
    var isOpen = false
        private set
    private var step = Step.WELCOME
    private var single = false
    private var onClosed: (() -> Unit)? = null
    private val prefs get() = home.prefs
    private val ui = Handler(Looper.getMainLooper())

    private val scrim = View(context).apply { setBackgroundColor(0x8C000000.toInt()) }
    private val panelW = Backdrop.screenW * 64 / 100
    private val panelH = Backdrop.screenH * 88 / 100
    val panel = GlassBox(context, dp(40f)).apply {
        glass.tint = 0.10f; glass.dark = 0.34f; glass.sheen = 0.08f; shadowAlpha = 0.5f
    }
    private val title = TextView(context).apply {
        textSize = 30f; typeface = Fonts.medium; setTextColor(Color.WHITE); gravity = Gravity.CENTER
    }
    private val subtitle = TextView(context).apply {
        textSize = 15f; typeface = Fonts.regular; setTextColor(0xB3FFFFFF.toInt()); gravity = Gravity.CENTER
        setLineSpacing(0f, 1.15f)
    }
    private val body = FrameLayout(context).apply { clipChildren = false; clipToPadding = false }
    private val nav = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; clipChildren = false; clipToPadding = false }
    private val dots = Dots(context)

    // Values edited across steps, saved when setup finishes (or when a single step is confirmed).
    private var name = ""
    private var photo: File? = null
    private var photoCleared = false
    private var country = ""
    private val picked = ArrayList<String>()
    private val hidden = HashSet<String>()
    private var keyText = ""

    init {
        visibility = View.GONE
        clipChildren = false
        addView(scrim, LayoutParams(-1, -1))
        addView(panel, LayoutParams(panelW, panelH, Gravity.CENTER))
        panel.clipChildren = true
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        val pad = dpi(34f)
        col.setPadding(pad, dpi(26f), pad, dpi(22f))
        panel.addView(col, LayoutParams(-1, -1))
        col.addView(dots, LinearLayout.LayoutParams(-1, dpi(10f)))
        col.addView(title, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(10f) })
        col.addView(subtitle, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(6f) })
        col.addView(body, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dpi(14f); bottomMargin = dpi(10f) })
        col.addView(nav, LinearLayout.LayoutParams(-1, dpi(56f)))
    }

    // ---------- Opening, moving and closing ----------

    fun open(start: Step = Step.WELCOME, single: Boolean = false, onClosed: (() -> Unit)? = null) {
        this.single = single
        this.onClosed = onClosed
        name = prefs.name
        photo = null; photoCleared = false
        country = prefs.country.ifEmpty { suggestedCountry() }
        picked.clear()
        picked.addAll(prefs.dock ?: AppRepo.defaultDock(HomeShare.apps ?: emptyList()))
        keyText = prefs.tmdbKey
        hidden.clear()
        hidden.addAll(prefs.hidden)
        isOpen = true
        visibility = View.VISIBLE
        alpha = 0f
        animate().alpha(1f).setDuration(220).start()
        show(start)
    }

    private fun close() {
        if (!isOpen) return
        isOpen = false
        animate().alpha(0f).setDuration(180).withEndAction {
            visibility = View.GONE
            body.removeAllViews(); nav.removeAllViews()
        }.start()
        home.onSetupClosed()
        onClosed?.invoke()
        onClosed = null
    }

    /** Back: the previous step, or closes a single step without saving. The first step stays. */
    fun back() {
        if (single) { close(); return }
        val i = flow.indexOf(step)
        if (i > 0) show(flow[i - 1])
    }

    private fun next() {
        if (single) { save(step); close(); return }
        save(step)
        val i = flow.indexOf(step)
        if (i < flow.size - 1) show(flow[i + 1]) else finish()
    }

    private fun finish() {
        prefs.setupDone = true
        close()
        home.reloadProfile()
        home.refetchTopShelf()
    }

    private fun save(s: Step) {
        when (s) {
            Step.NAME -> { prefs.name = name.trim().take(24); home.reloadProfile() }
            Step.PHOTO -> {
                val f = photo
                if (f != null) Profile.savePhoto(context, f) else if (photoCleared) Profile.clearPhoto(context)
                home.reloadProfile()
            }
            Step.COUNTRY -> if (country != prefs.country) { prefs.country = country; if (single) home.refetchTopShelf() }
            Step.APPS -> if (picked.isNotEmpty()) { prefs.dock = picked.toList(); home.reloadProfile(); if (single) home.refetchTopShelf() }
            Step.TMDB_KEY -> { prefs.tmdbKey = keyText; home.refetchTopShelf() }
            Step.HIDDEN -> if (hidden != prefs.hidden) { prefs.hidden = hidden.toSet(); home.reloadDock() }
            else -> {}
        }
    }

    private fun show(s: Step) {
        step = s
        // Steps with a scrolling list clip to the body, or the list draws over the buttons; the others leave room
        // for focus scaling.
        body.clipChildren = s == Step.COUNTRY || s == Step.APPS || s == Step.HIDDEN
        body.removeAllViews()
        nav.removeAllViews()
        val i = flow.indexOf(s)
        dots.count = if (single || i < 0) 0 else flow.size
        dots.index = i
        dots.invalidate()
        when (s) {
            Step.WELCOME -> welcome()
            Step.NAME -> nameStep()
            Step.PHOTO -> photoStep()
            Step.COUNTRY -> countryStep()
            Step.APPS -> appsStep()
            Step.PERMISSIONS -> permissionsStep()
            Step.HOME -> homeStep()
            Step.DONE -> doneStep()
            Step.TMDB_KEY -> keyStep()
            Step.ABOUT -> aboutStep()
            Step.HIDDEN -> hiddenStep()
        }
        invalidateDeep(panel)
    }

    private fun navButton(label: String, primary: Boolean = false, click: () -> Unit): RowView {
        val b = RowView(context, label).apply {
            id = View.generateViewId()
            titleView.gravity = Gravity.CENTER
            titleView.textSize = 18f
            if (primary) titleView.typeface = Fonts.medium
            onClick = click
        }
        nav.addView(b, LinearLayout.LayoutParams(dpi(164f), dpi(46f)).apply { leftMargin = dpi(8f); rightMargin = dpi(8f) })
        return b
    }

    private fun continueLabel() = if (single) "Listo" else "Continuar"

    private fun text(t: String, size: Float = 16f, color: Int = 0xE6FFFFFF.toInt()) = TextView(context).apply {
        text = t; textSize = size; typeface = Fonts.regular; setTextColor(color); setLineSpacing(0f, 1.2f)
    }

    // ---------- Steps ----------

    private fun welcome() {
        title.text = "Te damos la bienvenida a Vitro TV"
        subtitle.text = "Una pantalla de inicio sencilla y elegante para tu televisor.\nCompleta estos pasos para empezar."
        // The launcher icon drawn large (docs/logo.svg): the 96 px icon itself is soft at this size.
        val logo = ImageView(context).apply { setImageResource(R.drawable.logo); scaleType = ImageView.ScaleType.FIT_CENTER }
        body.addView(logo, LayoutParams(dpi(120f), dpi(120f), Gravity.CENTER))
        navButton("Comenzar", primary = true) { next() }.requestFocus()
    }

    private fun nameStep() {
        title.text = "¿Cómo te llamas?"
        subtitle.text = "Este nombre aparecerá en tu perfil del Centro de Control."
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; clipChildren = false; clipToPadding = false }
        val field = Field(context, "Tu nombre")
        field.value = name
        box.addView(field, LinearLayout.LayoutParams(dpi(420f), dpi(46f)))
        val kb = Keyboard(context, digits = false) { k ->
            name = edit(name, k, 24)
            field.value = name
        }
        box.addView(kb, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dpi(12f) })
        body.addView(box, LayoutParams(-1, -2, Gravity.CENTER))
        if (!single) navButton("Atrás") { back() }
        val go = navButton(continueLabel(), primary = true) { next() }
        kb.firstKey()?.requestFocus()
        kb.downTo(go)
    }

    private fun keyStep() {
        title.text = "Clave de acceso de TMDB"
        subtitle.text = "Introduce tu clave de API v3 o token de lectura. Déjalo vacío para usar la clave incluida."
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; clipChildren = false; clipToPadding = false }
        val field = Field(context, "Clave de API")
        field.value = keyText
        field.small = true
        box.addView(field, LinearLayout.LayoutParams(dpi(520f), dpi(46f)))
        val kb = Keyboard(context, digits = true, capitalise = false) { k ->
            keyText = edit(keyText, k, 400, allowSpace = false)
            field.value = keyText
        }
        box.addView(kb, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dpi(12f) })
        body.addView(box, LayoutParams(-1, -2, Gravity.CENTER))
        navButton("Cancelar") { back() }
        val go = navButton("Guardar", primary = true) { next() }
        kb.firstKey()?.requestFocus()
        kb.downTo(go)
    }

    private fun edit(cur: String, k: String, max: Int, allowSpace: Boolean = true): String = when (k) {
        Keyboard.DEL -> cur.dropLast(1)
        Keyboard.CLEAR -> ""
        " " -> if (allowSpace && cur.isNotEmpty() && !cur.endsWith(" ")) (cur + " ").take(max) else cur
        else -> (cur + k).take(max)
    }

    private fun photoStep() {
        title.text = "Foto de perfil"
        subtitle.text = "Elige una imagen de la carpeta Pictures o conserva el avatar de Vitro TV."
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; clipChildren = false; clipToPadding = false }
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; clipChildren = false; clipToPadding = false
        }
        row.setPadding(dpi(16f), dpi(10f), dpi(16f), dpi(10f))
        scroll.addView(row, ViewGroup.LayoutParams(-2, -2))
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; clipChildren = false; clipToPadding = false }
        val preview = AvatarPreview(context, dpi(80f))
        box.addView(preview, LinearLayout.LayoutParams(dpi(80f), dpi(80f)))
        box.addView(scroll, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dpi(8f) })
        val note = text("", 13f, 0x99FFFFFF.toInt()).apply { gravity = Gravity.CENTER }
        box.addView(note, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(4f) })
        body.addView(box, LayoutParams(-1, -2, Gravity.CENTER))

        val size = dpi(96f)
        val thumbs = ArrayList<ThumbView>()
        val current = Profile.photoFile(context).takeIf { it.exists() && !photoCleared }
        fun choose(t: ThumbView, f: File?, bmp: Bitmap?) {
            thumbs.forEach { it.chosen = it === t }
            if (f == null) { photo = null; photoCleared = true } else { photo = f; photoCleared = false }
            preview.bitmap = bmp
        }
        val def = ThumbView(context, size, size, "default", "Avatar de Vitro TV").apply { id = View.generateViewId(); bitmap = Profile.silhouette(size) }
        def.onClick = { choose(def, null, null) }
        def.chosen = photo == null && current == null
        row.addView(def); thumbs.add(def)
        if (current != null && photo == null) {
            val bmp = android.graphics.BitmapFactory.decodeFile(current.path)
            preview.bitmap = bmp
            val cur = ThumbView(context, size, size, "current", "Actual").apply { id = View.generateViewId(); bitmap = bmp; chosen = true }
            cur.onClick = { thumbs.forEach { it.chosen = it === cur }; photo = null; photoCleared = false; preview.bitmap = bmp }
            row.addView(cur, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dpi(16f) }); thumbs.add(cur)
        }
        if (!Grants.storage(context)) {
            note.text = "Vitro TV necesita permiso de almacenamiento para ver tus fotos. Concédelo cuando se solicite o en Permisos."
            askStorage()
        } else {
            val files = pictures()
            if (files.isEmpty()) note.text = "No hay fotos en Pictures. Copia una imagen a esa carpeta del televisor para usarla."
            Thread {
                for (f in files) {
                    val b = WallpaperStore.decodeCrop(f, size, size) ?: continue
                    ui.post {
                        if (!isOpen || step != Step.PHOTO) return@post
                        val t = ThumbView(context, size, size, f.path, f.nameWithoutExtension).apply { id = View.generateViewId(); bitmap = b }
                        t.chosen = photo?.path == f.path
                        t.onClick = { choose(t, f, b) }
                        row.addView(t, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dpi(16f) }); thumbs.add(t)
                    }
                }
            }.start()
        }
        if (!single) navButton("Atrás") { back() }
        navButton(continueLabel(), primary = true) { next() }
        (thumbs.firstOrNull { it.chosen } ?: def).requestFocus()
    }

    /** Images in Pictures and its direct sub-folders, newest first, at most 40. */
    private fun pictures(): List<File> {
        val root = File(android.os.Environment.getExternalStorageDirectory(), "Pictures")
        val exts = setOf("jpg", "jpeg", "png", "webp")
        val out = ArrayList<File>()
        try {
            root.listFiles()?.forEach { f ->
                if (f.isFile && f.extension.lowercase() in exts) out.add(f)
                else if (f.isDirectory) f.listFiles()?.forEach { g -> if (g.isFile && g.extension.lowercase() in exts) out.add(g) }
            }
        } catch (e: Throwable) { }
        return out.sortedByDescending { it.lastModified() }.take(40)
    }

    private fun askStorage() {
        val a = context as? Activity ?: return
        if (Build.VERSION.SDK_INT >= 23) a.requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), 7)
    }

    /** Storage was granted or refused while setup was open. */
    fun onStoragePermission() { if (isOpen && step == Step.PHOTO && Grants.storage(context)) show(Step.PHOTO) }

    private fun countryStep() {
        title.text = "¿En qué país estás?"
        subtitle.text = "Se usa para mostrar contenido disponible en tu país."
        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; clipChildren = true }
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        list.setPadding(dpi(6f), dpi(4f), dpi(6f), dpi(4f))
        scroll.addView(list, ViewGroup.LayoutParams(-1, -2))
        body.addView(scroll, LayoutParams(dpi(520f), -1, Gravity.CENTER_HORIZONTAL))
        if (Build.VERSION.SDK_INT >= 23) scroll.setOnScrollChangeListener { _, _, _, _, _ -> invalidateDeep(list) }
        val rows = ArrayList<Pair<String, RowView>>()
        val suggested = suggestedCountry()
        val codes = Locale.getISOCountries().map { it to Locale("", it).displayCountry }.sortedBy { it.second }
        val ordered = listOfNotNull(codes.firstOrNull { it.first == suggested }) + codes.filter { it.first != suggested }
        for ((code, label) in ordered) {
            val r = RowView(context, label).apply { id = View.generateViewId() }
            r.valueView.text = if (code == country) "✓" else ""
            r.onClick = {
                country = code
                rows.forEach { (c, v) -> v.valueView.text = if (c == code) "✓" else "" }
                next()
            }
            list.addView(r, LinearLayout.LayoutParams(-1, dpi(46f)).apply { bottomMargin = dpi(4f) })
            rows.add(code to r)
        }
        if (!single) navButton("Atrás") { back() }
        navButton(continueLabel(), primary = true) { next() }
        val target = rows.firstOrNull { it.first == country }?.second ?: rows.firstOrNull()?.second
        target?.requestFocus()
    }

    private fun suggestedCountry(): String = Prefs.tvCountry()

    private fun appsStep() {
        title.text = "Elige tus aplicaciones"
        subtitle.text = "Selecciona hasta ${HomeScreen.COLS} aplicaciones para el dock. Puedes cambiarlas después."
        val apps = (allApps() ?: return appsLoading()).filter { it.pkg !in hidden }
        if (picked.isEmpty()) picked.addAll(AppRepo.defaultDock(apps))
        picked.retainAll(apps.map { it.pkg }.toSet())
        fun refreshCount() { subtitle.text = "Selecciona hasta ${HomeScreen.COLS} aplicaciones para el dock (${picked.size} elegidas). Puedes cambiarlas después." }
        refreshCount()
        val tiles = appGrid(apps, { it in picked }) { a, t ->
            if (a.pkg in picked) { picked.remove(a.pkg); t.chosen = false }
            else if (picked.size >= HomeScreen.COLS) Toast.makeText(context, "El dock admite ${HomeScreen.COLS} aplicaciones. Quita una antes.", Toast.LENGTH_SHORT).show()
            else { picked.add(a.pkg); t.chosen = true }
            refreshCount()
        }
        if (!single) navButton("Atrás") { back() }
        navButton(continueLabel(), primary = true) { next() }
        tiles.firstOrNull()?.requestFocus()
    }

    /** Settings > Hidden apps: ticked apps stay off the drawer, the top row and the top row picker. */
    private fun hiddenStep() {
        title.text = "Aplicaciones ocultas"
        val apps = allApps() ?: return appsLoading()
        fun refreshCount() {
            subtitle.text = if (hidden.isEmpty()) "Elige qué aplicaciones ocultar. Seguirán disponibles desde el contenido destacado."
                else "${hidden.size} ocultas. Vuelve a elegir una para mostrarla en Inicio."
        }
        refreshCount()
        // Hidden apps first, so the ones to bring back are at hand.
        val sorted = apps.filter { it.pkg in hidden } + apps.filter { it.pkg !in hidden }
        val tiles = appGrid(sorted, { it in hidden }) { a, t ->
            if (a.pkg !in hidden && apps.count { it.pkg !in hidden } <= 1) {
                Toast.makeText(context, "Debe quedar al menos una aplicación en Inicio.", Toast.LENGTH_SHORT).show()
                return@appGrid
            }
            if (!hidden.remove(a.pkg)) hidden.add(a.pkg)
            t.chosen = a.pkg in hidden
            refreshCount()
        }
        navButton("Listo", primary = true) { next() }
        tiles.firstOrNull()?.requestFocus()
    }

    /** Set while a step waits for the app list. */
    private var waitingForApps = false

    /**
     * The installed apps, or null while they are still loading: rendering every banner takes seconds on a slow stick,
     * so the home loads them off the UI thread and the step shows again once they are in.
     */
    private fun allApps(): List<AppEntry>? {
        HomeShare.apps?.let { return it }
        val s = step
        if (!waitingForApps) {
            waitingForApps = true
            home.whenAppsLoaded { waitingForApps = false; if (isOpen && step == s) show(s) }
        }
        return null
    }

    /** A step whose apps are not loaded yet: it says so, and comes back by itself once they are. */
    private fun appsLoading() {
        subtitle.text = "Cargando tus aplicaciones…"
        navButton(if (single) "Cerrar" else "Atrás") { back() }.requestFocus()
    }

    /** A scrolling grid of app thumbnails, five a row; [chosen] marks a tile, [click] runs on OK. */
    private fun appGrid(apps: List<AppEntry>, chosen: (String) -> Boolean, click: (AppEntry, ThumbView) -> Unit): List<ThumbView> {
        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; clipChildren = true; clipToPadding = false }
        val grid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        grid.setPadding(dpi(14f), dpi(14f), dpi(14f), dpi(14f))
        scroll.addView(grid, ViewGroup.LayoutParams(-1, -2))
        body.addView(scroll, LayoutParams(-1, -1))
        if (Build.VERSION.SDK_INT >= 23) scroll.setOnScrollChangeListener { _, _, _, _, _ -> invalidateDeep(grid) }
        val cols = 5
        val tw = (panelW - dpi(68f) - dpi(28f) - (cols - 1) * dpi(18f)) / cols
        val th = tw * 9 / 16
        val tiles = ArrayList<ThumbView>()
        var row: LinearLayout? = null
        apps.forEachIndexed { i, a ->
            if (i % cols == 0) {
                row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; clipChildren = false; clipToPadding = false }
                grid.addView(row, LinearLayout.LayoutParams(-1, -2).apply { if (i > 0) topMargin = dpi(10f) })
            }
            val t = ThumbView(context, tw, th, a.pkg, a.label).apply {
                id = View.generateViewId()
                bitmap = tileArt(a, tw, th)
                this.chosen = chosen(a.pkg)
            }
            t.onClick = { click(a, t) }
            row!!.addView(t, LinearLayout.LayoutParams(-2, -2).apply { if (i % cols > 0) leftMargin = dpi(18f) })
            tiles.add(t)
        }
        return tiles
    }

    /** The app's banner, or its icon centred on its own colour, at thumbnail size. */
    private fun tileArt(a: AppEntry, w: Int, h: Int): Bitmap? {
        val art = a.art ?: return null
        if (a.isBanner) return art
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(a.color)
        val s = h * 0.62f
        c.drawBitmap(art, null, RectF((w - s) / 2, (h - s) / 2, (w + s) / 2, (h + s) / 2), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return b
    }

    private var grantRows = ArrayList<Pair<Grants.Grant, RowView>>()
    private var granting = false
    /** Set while an attempt waits on the TV's prompt: Set Up again starts a new attempt (the prompt may have been cancelled). */
    private var waitingForPrompt = false
    private var attempt = 0

    private fun permissionsStep() {
        title.text = "Permisos"
        subtitle.text = "Vitro TV puede configurar algunos permisos mediante la conexión del propio televisor."
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        // The how-to, replaced by progress and results once Set Up is chosen.
        val status = text(howTo() + " La aplicación también funciona sin ellos, pero con menos funciones.",
            14f, 0xD9FFFFFF.toInt()).apply { gravity = Gravity.CENTER_HORIZONTAL }
        box.addView(status, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpi(10f) })
        grantRows = ArrayList()
        for (g in Grants.available(context)) {
            val r = RowView(context, g.title).apply { isFocusable = false; isClickable = false }
            r.titleView.textSize = 16f
            r.valueView.textSize = 15f
            box.addView(r, LinearLayout.LayoutParams(-1, dpi(34f)).apply { bottomMargin = dpi(3f) })
            grantRows.add(g to r)
        }
        body.addView(box, LayoutParams(-1, -2, Gravity.CENTER_VERTICAL))
        refreshGrants()
        if (!single) navButton("Atrás") { back() }
        val setUp = navButton("Configurar", primary = true) { runGrants(status) }
        navButton(if (single) "Cerrar" else "Omitir") { next() }
        if (Grants.allGranted(context)) status.text = "Todo listo: se concedieron todos los permisos."
        setUp.requestFocus()
    }

    private fun refreshGrants() {
        for ((g, r) in grantRows) {
            val ok = g.isGranted(context)
            r.valueView.text = if (ok) "✓  " + g.why else g.why
            r.valueView.setTextColor(if (ok) 0xFF7CE38B.toInt() else 0x99FFFFFF.toInt())
        }
    }

    private fun runGrants(status: TextView) {
        if (granting && !waitingForPrompt) return
        if (Grants.allGranted(context)) { status.text = "Todo listo: se concedieron todos los permisos."; return }
        granting = true
        waitingForPrompt = false
        val id = ++attempt
        val rooted = RootShell.available()
        status.text = if (rooted) "Permite Vitro TV cuando lo solicite el gestor root…" else "Conectando con el televisor…"
        Thread {
            var msg: String
            try {
                // A rooted TV grants with root, no ADB debugging needed; if root is refused, the TV's ADB is next.
                val root = if (rooted) try { RootShell.open() } catch (e: Throwable) { WLog.i("root: $e"); null } else null
                if (root != null) root.use { sh ->
                    if (id != attempt) return@Thread
                    ui.post { if (id == attempt) status.text = "Concediendo permisos con root…" }
                    msg = grantResult(Grants.run(context) { sh.shell(it) }, adb = false)
                } else {
                    if (rooted) ui.post { if (id == attempt) status.text = "No se permitió el acceso root. Conectando con el televisor…" }
                    AdbClient.connect(context, onPrompt = {
                        ui.post { if (id == attempt) { waitingForPrompt = true; status.text = "Elige «Permitir» en el aviso y marca «Permitir siempre»." } }
                    }).use { adb ->
                        prefs.adbBlockedBuild = ""
                        if (id != attempt) return@Thread
                        ui.post { if (id == attempt) { waitingForPrompt = false; status.text = "Conectado. Concediendo permisos…" } }
                        msg = grantResult(Grants.run(context) { adb.shell(it) }, adb = true)
                    }
                }
            } catch (e: Throwable) {
                WLog.i("adb: grants failed: $e")
                if (blockedOnFire(e)) prefs.adbBlockedBuild = Build.FINGERPRINT
                msg = adbError(e)
            }
            ui.post {
                if (id != attempt) return@post
                granting = false
                waitingForPrompt = false
                if (!isOpen) return@post
                status.text = msg
                refreshGrants()
                invalidateDeep(panel)
            }
        }.start()
    }

    /** What a grant run did, in words. */
    private fun grantResult(r: Grants.Result, adb: Boolean): String {
        val missing = r.ok.filterValues { !it }.keys.map { it.title }
        return if (missing.isEmpty()) "Todo listo: se concedieron todos los permisos." + if (adb) " Ya puedes desactivar la depuración ADB." else ""
        else "No se pudieron conceder estos permisos: ${missing.joinToString(", ")}. ${r.log.lineSequence().firstOrNull() ?: ""}"
    }

    /**
     * How to turn on ADB for the one-tap grants, for this platform. A rooted TV needs no ADB: Set Up asks for root.
     * A Fire TV whose ADB kept Vitro TV out before (and has not been updated since) gets the computer steps first.
     */
    private fun howTo(): String = when {
        RootShell.available() ->
            "Este televisor tiene acceso root: elige «Configurar» y permite Vitro TV cuando lo solicite el gestor root. No hace falta activar la depuración."
        fireTv && prefs.adbBlockedBuild == Build.FINGERPRINT ->
            "La última vez, este Fire TV bloqueó la conexión de Vitro TV. ${computerGrants()} También puedes elegir «Configurar» para intentarlo de nuevo."
        fireTv ->
            "Activa la depuración ADB en Ajustes > Mi Fire TV > Opciones para desarrolladores. Elige «Configurar» y luego «Permitir» " +
                "cuando el televisor pregunte «¿Permitir depuración USB?» (marca «Permitir siempre»)."
        else ->
            "Activa la depuración USB (o de red) en Ajustes > Preferencias del dispositivo > Opciones para desarrolladores. Elige «Configurar» " +
                "y luego «Permitir» cuando el televisor pregunte «¿Permitir depuración USB?» (marca «Permitir siempre»)."
    }

    /**
     * True on Fire TV for any failure but nothing listening on the port or no answer to the prompt. Fire OS builds that
     * block apps from the TV's own ADB (late Fire OS 6, 7.6.6.9 and later, 8.1.0.3 and later) accept the connection,
     * then close or refuse it in ways that differ between builds; turning debugging off and on does not help there.
     */
    private fun blockedOnFire(e: Throwable) =
        fireTv && e !is java.net.ConnectException && e !is java.net.SocketTimeoutException

    /** The way round a Fire TV that blocks its ADB. Fire OS 5 and 6 need their own notification access command. */
    private fun computerGrants() = "Ejecuta los comandos de permisos desde un ordenador" +
        (if (Build.VERSION.SDK_INT < 26) ", incluido el comando de notificaciones para Fire OS 5 y 6." else ".")

    /** A clear message for a failed connection to the TV's own ADB. */
    private fun adbError(e: Throwable): String = when (e) {
        is java.net.ConnectException -> if (fireTv)
            "No se pudo conectar. Activa la depuración ADB en Opciones para desarrolladores e inténtalo de nuevo. ¿No aparece esa opción? " +
                "Abre Ajustes > Mi Fire TV > Información y pulsa 7 veces OK sobre el nombre del dispositivo."
        else
            "El televisor rechazó la conexión. Activa la depuración USB o de red en Preferencias del dispositivo > " +
                "Opciones para desarrolladores (si no aparecen, pulsa 7 veces OK en Número de compilación, dentro de Información). " +
                "En Android 11 o posterior, la depuración inalámbrica usa otro puerto: ejecuta los comandos desde un ordenador."
        is java.net.SocketTimeoutException -> "El televisor no respondió al aviso. Inténtalo de nuevo y elige «Permitir»."
        is AdbClient.Closed -> if (fireTv)
            "Este Fire TV cerró la conexión de Vitro TV (${e.stage}). Algunas versiones recientes bloquean el uso de esta conexión. ${computerGrants()}"
        else
            "El televisor cerró la conexión (${e.stage}). Desactiva y vuelve a activar la depuración, o ejecuta los comandos desde un ordenador."
        // On Fire TV the same block, refused another way; the class name tells reports which way this build refuses.
        else -> if (fireTv)
            "Este Fire TV rechazó la conexión (${e.javaClass.simpleName}: ${e.message}). Algunas versiones recientes bloquean su uso. ${computerGrants()}"
        else
            "Se rechazó la conexión (${e.javaClass.simpleName}: ${e.message}). Desactiva y vuelve a activar la depuración, o ejecuta los comandos desde un ordenador."
    }

    // ---------- Home app (Android TV and Google TV) ----------

    /** How the next "Make Home" press tries: the system's own ways first, then ADB. */
    private var homeTries = 0

    private fun homeStep() {
        title.text = "Usa Vitro TV como pantalla de inicio"
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; clipChildren = false; clipToPadding = false }
        val status = text("", 15f, 0xD9FFFFFF.toInt()).apply { gravity = Gravity.CENTER_HORIZONTAL }
        homeStatus = status
        homeTries = 0
        box.addView(status, LinearLayout.LayoutParams(-1, -2))
        body.addView(box, LayoutParams(-1, -2, Gravity.CENTER_VERTICAL))
        if (!single) navButton("Atrás") { back() }
        val make = navButton("Elegir inicio", primary = true) { makeHome(status) }
        navButton(if (single) "Cerrar" else continueLabel()) { next() }
        refreshHome()
        make.requestFocus()
    }

    private var homeStatus: TextView? = null

    private fun refreshHome() {
        val status = homeStatus ?: return
        if (Platform.isDefaultHome(context)) {
            subtitle.text = "Listo: el botón Inicio abre Vitro TV."
            status.text = "✓  Vitro TV es la pantalla de inicio predeterminada."
            status.setTextColor(0xFF7CE38B.toInt())
        } else if (homeTries > 0) {
            subtitle.text = "El botón Inicio todavía abre la pantalla del televisor."
            status.text = "Elige «Elegir inicio» para probar otra opción. Si el televisor no lo permite, Vitro TV volverá a abrirse " +
                "después de Inicio (necesita Acceso de uso y Mostrar sobre otras aplicaciones)."
            status.setTextColor(0xD9FFFFFF.toInt())
        } else {
            subtitle.text = "Así, el botón Inicio abrirá Vitro TV directamente."
            status.text = "Elige «Elegir inicio» y selecciona Vitro TV (elige «Siempre» si se pregunta). Si el televisor no permite cambiar " +
                "la pantalla de inicio, Vitro TV volverá a abrirse después de Inicio (necesita Acceso de uso y Mostrar sobre otras aplicaciones)."
            status.setTextColor(0xD9FFFFFF.toInt())
        }
    }

    /** Back from the system's home picker: show whether it worked. */
    fun onReturned() { if (isOpen && step == Step.HOME) { refreshHome(); invalidateDeep(panel) } }

    private fun makeHome(status: TextView) {
        if (Platform.isDefaultHome(context)) { refreshHome(); return }
        val act = context as? Activity
        val n = homeTries++
        // 1. The system's role request (Android 10+), 2. the default-apps page, 3. the Home chooser, 4. ADB.
        if (n == 0 && act != null && Build.VERSION.SDK_INT >= 29) {
            val rm = context.getSystemService(android.app.role.RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
                try { act.startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), REQ_HOME); return } catch (e: Throwable) { }
            }
        }
        if (n <= 1) {
            val i = Platform.homeSettingsIntent(context)
            if (i != null) try {
                if (act == null) i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(i)
                Toast.makeText(context, "Elige Vitro TV como pantalla de inicio.", Toast.LENGTH_LONG).show()
                return
            } catch (e: Throwable) { }
            if (Platform.homeChooserAvailable(context)) try {
                context.startActivity(Platform.homeChooserIntent().addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                Toast.makeText(context, "Elige Vitro TV y después «Siempre».", Toast.LENGTH_LONG).show()
                return
            } catch (e: Throwable) { }
        }
        setHomeOverAdb(status)
    }

    /** `cmd package set-home-activity` over the TV's own ADB, for builds whose settings will not change the home app. */
    private fun setHomeOverAdb(status: TextView) {
        if (Build.VERSION.SDK_INT < 24) {
            status.text = "Esta versión de Android no permite cambiar la pantalla de inicio de esta forma. Vitro TV volverá a abrirse después de Inicio."
            return
        }
        if (granting) return
        granting = true
        val id = ++attempt
        status.text = "Configurando la pantalla de inicio…"
        Thread {
            val msg: String = try {
                AdbClient.connect(context, onPrompt = {
                    ui.post { if (id == attempt) status.text = "Elige «Permitir» en el aviso y marca «Permitir siempre»." }
                }).use { adb -> Grants.setHome(context) { adb.shell(it) } }
                if (Platform.isDefaultHome(context)) "" else
                    "Este televisor conserva su pantalla de inicio. Vitro TV volverá a abrirse después de Inicio (necesita Acceso de uso y Mostrar sobre otras aplicaciones)."
            } catch (e: Throwable) { adbError(e) }
            ui.post {
                granting = false
                if (!isOpen || id != attempt) return@post
                HomeWatcher.sync(context)
                if (msg.isEmpty()) refreshHome() else status.text = msg
                invalidateDeep(panel)
            }
        }.start()
    }

    private fun doneStep() {
        title.text = "Todo listo"
        subtitle.text = "Pulsa Menú para abrir el Centro de Control. Mantén OK sobre una aplicación para moverla.\nAñade una foto de perfil desde Centro de Control > Vitro TV."
        val av = AvatarPreview(context, dpi(110f))
        val f = Profile.photoFile(context)
        if (f.exists()) av.bitmap = android.graphics.BitmapFactory.decodeFile(f.path)
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        box.addView(av, LinearLayout.LayoutParams(dpi(110f), dpi(110f)))
        box.addView(TextView(context).apply {
            text = prefs.name.ifEmpty { "Te damos la bienvenida" }; textSize = 24f; typeface = Fonts.medium; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(12f) })
        body.addView(box, LayoutParams(-1, -2, Gravity.CENTER))
        navButton("Atrás") { back() }
        navButton("Empezar", primary = true) { finish() }.requestFocus()
    }

    private fun aboutStep() {
        title.text = "Acerca de Vitro TV"
        subtitle.text = "Versión ${BuildConfig.VERSION_NAME}. Software libre bajo la licencia GNU GPL v3."
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        box.addView(ImageView(context).apply { setImageResource(R.drawable.tmdb_logo); scaleType = ImageView.ScaleType.FIT_CENTER },
            LinearLayout.LayoutParams(dpi(150f), dpi(44f)))
        box.addView(text("Este producto utiliza la API de TMDB, pero TMDB no lo avala ni certifica.", 15f).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(12f) })
        box.addView(text("Contenido destacado: ${HeroRepo.sourceLabel(prefs.topShelf)}. Las portadas y la disponibilidad de reproducción se obtienen de sus respectivas fuentes.", 14f, 0xB3FFFFFF.toInt()).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(12f) })
        box.addView(text("Vitro TV no está afiliada ni cuenta con el respaldo de Google, Amazon o Apple. Android TV y Google TV son marcas de Google LLC; " +
            "Fire TV es una marca de Amazon.com, Inc.", 13f, 0x99FFFFFF.toInt()).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(12f) })
        body.addView(box, LayoutParams(-1, -2, Gravity.CENTER))
        navButton("Cerrar", primary = true) { close() }.requestFocus()
    }

    // ---------- Small views ----------

    /** Step dots at the top of the panel. */
    private class Dots(ctx: Context) : View(ctx) {
        var count = 0
        var index = 0
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            if (count <= 0) return
            val r = dp(3.5f)
            val gap = dp(14f)
            val start = width / 2f - (count - 1) * gap / 2
            for (i in 0 until count) {
                p.color = if (i == index) Color.WHITE else 0x4DFFFFFF
                c.drawCircle(start + i * gap, height / 2f, r, p)
            }
        }
    }

    /** A glass text field showing [value] with a caret, or [hint] when empty. */
    private class Field(ctx: Context, private val hint: String) : View(ctx) {
        var value = ""
            set(v) { field = v; invalidate() }
        var small = false
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val t = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.regular; color = Color.WHITE }
        override fun onDraw(c: Canvas) {
            rect.set(0f, 0f, width.toFloat(), height.toFloat())
            fill.color = 0x26FFFFFF
            c.drawRoundRect(rect, height / 2f, height / 2f, fill)
            t.textSize = dp(if (small) 15f else 22f)
            val pad = dp(22f)
            val empty = value.isEmpty()
            t.color = if (empty) 0x80FFFFFF.toInt() else Color.WHITE
            var s = if (empty) hint else value
            // Long values (API keys) show their end, where typing happens.
            while (!empty && t.measureText("$s|") > width - 2 * pad && s.length > 1) s = s.substring(1)
            val y = height / 2f - (t.ascent() + t.descent()) / 2
            c.drawText(s, pad, y, t)
            if (!empty) { t.color = 0xCCFFFFFF.toInt(); c.drawText("|", pad + t.measureText(s) + dp(1f), y, t) }
        }
    }

    /** The round avatar preview: the photo, or the glass silhouette. */
    private class AvatarPreview(ctx: Context, private val size: Int) : View(ctx) {
        var bitmap: Bitmap? = null
            set(v) { field = v; invalidate() }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val m = android.graphics.Matrix()
        override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(size, size)
        override fun onDraw(c: Canvas) {
            val r = size / 2f
            val b = bitmap
            if (b == null) { Profile.drawSilhouette(c, r, r, r); return }
            val sh = android.graphics.BitmapShader(b, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
            val sc = maxOf(size / b.width.toFloat(), size / b.height.toFloat())
            m.setScale(sc, sc); m.postTranslate((size - b.width * sc) / 2, (size - b.height * sc) / 2)
            sh.setLocalMatrix(m)
            p.shader = sh
            c.drawCircle(r, r, r, p)
        }
    }
}

/**
 * On-screen keyboard for the D-pad: letters (with Shift), optionally digits, space, delete and clear. Each key
 * turns white with dark text when focused, like the other glass buttons.
 */
class Keyboard(ctx: Context, digits: Boolean, private val capitalise: Boolean = true, private val onKey: (String) -> Unit) : LinearLayout(ctx) {
    private var shift = capitalise
    private val letterKeys = ArrayList<Key>()
    private val rows = ArrayList<List<Key>>()

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        val lines = ArrayList<List<String>>()
        lines.add("abcdefghijklm".map { it.toString() })
        lines.add("nopqrstuvwxyz".map { it.toString() })
        lines.add(if (digits) "1234567890-_.".map { it.toString() } else "1234567890-.'".map { it.toString() })
        for (l in lines) addRow(l.map { k -> Key(context, k, 1).also { if (k[0].isLetter()) letterKeys.add(it) } })
        addRow(listOf(Key(context, SHIFT, 2), Key(context, " ", 5, "space"), Key(context, DEL, 3, "delete"), Key(context, CLEAR, 3, "clear")))
        updateCase()
    }

    private fun addRow(keys: List<Key>) {
        val row = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER; clipChildren = false; clipToPadding = false }
        keys.forEachIndexed { i, k ->
            k.id = View.generateViewId()
            k.onClick = { press(k) }
            row.addView(k, LayoutParams(k.w, dpi(KEY), 0f).apply { if (i > 0) leftMargin = dpi(GAP) })
        }
        addView(row, LayoutParams(-2, -2).apply { if (rows.isNotEmpty()) topMargin = dpi(GAP) })
        rows.add(keys)
    }

    private fun press(k: Key) {
        when (k.value) {
            SHIFT -> { shift = !shift; updateCase(); return }
            else -> onKey(if (k.value.length == 1 && k.value[0].isLetter() && shift) k.value.uppercase() else k.value)
        }
        if (shift && k.value.length == 1 && k.value[0].isLetter()) { shift = false; updateCase() }
        if (k.value == " " && capitalise) { shift = true; updateCase() }
    }

    private fun updateCase() { letterKeys.forEach { it.label = if (shift) it.value.uppercase() else it.value } }

    fun firstKey(): View? = rows.firstOrNull()?.firstOrNull()

    /** Down from the last row moves to [v] (the Continue button). */
    fun downTo(v: View) { rows.lastOrNull()?.forEach { it.nextFocusDownId = v.id }; v.nextFocusUpId = rows.last()[1].id }

    class Key(ctx: Context, val value: String, units: Int, display: String? = null) : View(ctx) {
        val w = ctx.dpi(KEY * units + GAP * (units - 1))
        var label = display ?: if (value == SHIFT) "shift" else value
            set(v) { field = v; invalidate() }
        var onClick: (() -> Unit)? = null
        private val focus = FocusAnim(this, 1.12f) { invalidate() }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val t = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.medium; textAlign = Paint.Align.CENTER }
        init { isFocusable = true; isClickable = true; setOnClickListener { onClick?.invoke() } }
        override fun onFocusChanged(gained: Boolean, direction: Int, previous: Rect?) {
            super.onFocusChanged(gained, direction, previous); focus.set(gained)
        }
        override fun onDraw(c: Canvas) {
            val f = focus.amount
            rect.set(0f, 0f, width.toFloat(), height.toFloat())
            fill.color = alphaOf(Color.WHITE, 0.12f + 0.85f * f)
            c.drawRoundRect(rect, dp(10f), dp(10f), fill)
            t.textSize = dp(if (label.length > 1) 13f else 19f)
            t.color = lerpColor(Color.WHITE, 0xFF1C1C1E.toInt(), f)
            c.drawText(label, width / 2f, height / 2f - (t.ascent() + t.descent()) / 2, t)
        }
    }

    companion object {
        const val SHIFT = "\u0001shift"
        const val DEL = "\u0001del"
        const val CLEAR = "\u0001clear"
        private const val KEY = 36f
        private const val GAP = 5f
    }
}
