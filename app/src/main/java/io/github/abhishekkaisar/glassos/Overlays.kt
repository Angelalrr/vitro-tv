package io.github.abhishekkaisar.glassos

import android.graphics.Canvas
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.os.Build
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Right-hand glass settings panel. */
class SettingsView(private val act: HomeScreen) : FrameLayout(act.ctx) {
    var isOpen = false
        private set
    private val scrim = View(context).apply { setBackgroundColor(0x73000000) }
    private val panelW = dpi(410f)
    private val margin = dpi(26f)
    val panel = GlassBox(context, dp(36f)).apply {
        glass.tint = 0.10f
        glass.dark = 0.30f
        glass.sheen = 0.10f
        shadowAlpha = 0.5f
    }
    private val list = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = true
        clipToPadding = false
    }
    private val nameRow = RowView(context, "Nombre")
    private val photoRow = RowView(context, "Foto de perfil")
    private val countryRow = RowView(context, "País")
    private val shelfRow = RowView(context, "Contenido destacado")
    private val keyRow = RowView(context, "Clave de acceso")
    private val appsRow = RowView(context, "Aplicaciones del dock")
    private val hiddenRow = RowView(context, "Aplicaciones ocultas")
    private val permsRow = RowView(context, "Permisos")
    private val updatesRow = RowView(context, "Actualizaciones")
    private val appearanceTitle = TextView(context).apply {
        text = "Apariencia y Fondo"
        textSize = 17f
        typeface = Fonts.medium
        setTextColor(0xBFFFFFFF.toInt())
        setPadding(dpi(6f), dpi(12f), 0, dpi(4f))
    }
    private val heroModeRow = RowView(context, "Fondo superior")
    private val glassStyleRow = RowView(context, "Estilo del vidrio")
    private val dockSizeRow = RowView(context, "Tamaño de iconos")
    private val namesRow = RowView(context, "Nombres de aplicaciones")
    private val largeClockRow = RowView(context, "Reloj en grande")
    private val ambientTimeoutRow = RowView(context, "Modo ambiente tras")
    private val weatherCityRow = RowView(context, "Ciudad del clima")
    private val setupRow = RowView(context, "Volver a configurar")
    private val aboutRow = RowView(context, "Acerca de")
    private val uninstallRow = RowView(context, "Preparar desinstalación")
    private val soundRow = RowView(context, "Sonidos de selección")
    private val transparencyRow = RowView(context, "Reducir transparencia")
    private val editRow = RowView(context, "Editar dock")
    private val bgRow = RowView(context, "Fondo").apply { isFocusable = false; isClickable = false }
    private val allRow = RowView(context, "Mostrar todas las aplicaciones")
    private val replaceRow = RowView(context, "Replace ${Platform.name(context)} home")
    private val fireSettingsRow = RowView(context, "${Platform.name(context)} settings")
    private val fireHomeRow = RowView(context, "${Platform.name(context)} home")
    /** Android TV and Google TV: make Vitro TV the default home app. */
    private val homeAppRow = RowView(context, "Pantalla de inicio")
    private val scroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        isSmoothScrollingEnabled = true
    }
    private val thumbsRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; clipChildren = false; clipToPadding = false }
    private val thumbsScroll = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        isHorizontalFadingEdgeEnabled = false
        setFadingEdgeLength(0)
        clipChildren = true
        clipToPadding = false
        isFillViewport = false
        overScrollMode = View.OVER_SCROLL_NEVER
    }
    private val thumbs = ArrayList<ThumbView>()

    init {
        visibility = View.GONE
        clipChildren = false
        addView(scrim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(panel, LayoutParams(panelW, LayoutParams.MATCH_PARENT, Gravity.END).apply { setMargins(margin, margin, margin, margin) })
        val pad = dpi(22f)
        list.setPadding(pad, dpi(8f), pad, dpi(8f))
        scroll.addView(list, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // On API 25 a parent's clipChildren sets its children's clip, so the panel clips the scroll to its bounds,
        // inset from the rounded corners.
        panel.clipChildren = true
        panel.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
            topMargin = dpi(12f); bottomMargin = dpi(14f)
        })
        if (android.os.Build.VERSION.SDK_INT >= 23) scroll.setOnScrollChangeListener { _, _, _, _, _ -> invalidateDeep(list) }

        val title = TextView(context).apply {
            text = "Ajustes"
            textSize = 26f
            typeface = Fonts.medium
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(dpi(6f), 0, 0, dpi(8f))
        }
        list.addView(title)
        val rowLp = { LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpi(48f)).apply { bottomMargin = dpi(5f) } }
        list.addView(nameRow, rowLp())
        list.addView(photoRow, rowLp())
        list.addView(countryRow, rowLp())
        list.addView(shelfRow, rowLp())
        list.addView(keyRow, rowLp())
        list.addView(appearanceTitle)
        list.addView(heroModeRow, rowLp())
        list.addView(glassStyleRow, rowLp())
        list.addView(dockSizeRow, rowLp())
        list.addView(namesRow, rowLp())
        list.addView(largeClockRow, rowLp())
        list.addView(ambientTimeoutRow, rowLp())
        list.addView(weatherCityRow, rowLp())
        // Above Focus sounds, whose Down goes to the chosen background thumbnail.
        list.addView(transparencyRow, rowLp())
        list.addView(soundRow, rowLp())
        list.addView(bgRow, rowLp())
        val bgLabel = TextView(context).apply {
            text = "Fondo alternativo cuando no hay portadas"
            textSize = 15f
            typeface = Fonts.medium
            setTextColor(0x99FFFFFF.toInt())
            setPadding(dpi(20f), dpi(8f), 0, dpi(2f))
        }
        list.addView(bgLabel)
        thumbsScroll.setPadding(0, dpi(12f), 0, dpi(14f))
        thumbsRow.setPadding(dpi(18f), 0, dpi(18f), 0)
        thumbsScroll.addView(thumbsRow, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        list.addView(thumbsScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            leftMargin = -dpi(14f); rightMargin = -dpi(14f); bottomMargin = dpi(6f)
        })
        list.addView(editRow, rowLp())
        list.addView(appsRow, rowLp())
        list.addView(hiddenRow, rowLp())
        list.addView(allRow, rowLp())
        list.addView(replaceRow, rowLp())
        list.addView(permsRow, rowLp())
        list.addView(updatesRow, rowLp())
        if (!Platform.isFireTv(context)) list.addView(homeAppRow, rowLp())
        list.addView(fireSettingsRow, rowLp())
        if (Platform.stockHome(context) != null) list.addView(fireHomeRow, rowLp())
        list.addView(setupRow, rowLp())
        list.addView(uninstallRow, rowLp())
        list.addView(aboutRow, rowLp())

        fun step(row: View, s: SetupView.Step) { resumeRow = row; act.openSetup(s, single = true) }
        nameRow.onClick = { step(nameRow, SetupView.Step.NAME) }
        photoRow.onClick = { step(photoRow, SetupView.Step.PHOTO) }
        countryRow.onClick = { step(countryRow, SetupView.Step.COUNTRY) }
        keyRow.onClick = { step(keyRow, SetupView.Step.TMDB_KEY) }
        appsRow.onClick = { step(appsRow, SetupView.Step.APPS) }
        hiddenRow.onClick = { step(hiddenRow, SetupView.Step.HIDDEN) }
        permsRow.onClick = { step(permsRow, SetupView.Step.PERMISSIONS) }
        updatesRow.onClick = { resumeRow = updatesRow; close { act.openUpdates() } }
        homeAppRow.onClick = { step(homeAppRow, SetupView.Step.HOME) }
        setupRow.onClick = { resumeRow = setupRow; act.openSetup() }
        aboutRow.onClick = { step(aboutRow, SetupView.Step.ABOUT) }
        // Device admin blocks uninstalling; an app may always remove its own admin.
        uninstallRow.onClick = {
            Power.removeAdmin(context)
            act.setReplaceHome(false)
            updateValues()
            // Removing the admin lands a moment later; refresh the permissions count once it has.
            postDelayed({ if (isOpen) updateValues() }, 800)
            val msg = if (Platform.isFireTv(context) || !Platform.isDefaultHome(context)) "Device admin removed and ${Platform.name(context)} home restored. You can uninstall Vitro TV now."
                else "Device admin removed. Choose your old home in Settings > Apps > Default apps (or on Home), then uninstall Vitro TV."
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
        }
        shelfRow.onClick = {
            val ids = HeroRepo.SOURCES.map { it.first }
            act.setTopShelf(ids[(ids.indexOf(act.prefs.topShelf) + 1) % ids.size])
            updateValues()
        }
        soundRow.onClick = {
            act.prefs.sound = !act.prefs.sound
            updateValues()
        }
        transparencyRow.onClick = {
            act.setReduceTransparency(!act.prefs.reduceTransparency)
            updateValues()
        }
        heroModeRow.onClick = {
            val modes = listOf("posters", "scenes", "clock", "photos")
            act.setHeroMode(modes[(modes.indexOf(act.prefs.heroMode) + 1) % modes.size])
            updateValues()
        }
        glassStyleRow.onClick = {
            act.prefs.glassStyle = (act.prefs.glassStyle + 1) % 3
            act.applyAppearance()
            updateValues()
        }
        dockSizeRow.onClick = {
            act.prefs.dockScale = (act.prefs.dockScale + 1) % 3
            act.rebuildAppearance()
            updateValues()
        }
        namesRow.onClick = {
            act.prefs.showAppNames = !act.prefs.showAppNames
            act.rebuildAppearance()
            updateValues()
        }
        largeClockRow.onClick = {
            act.prefs.largeClock = !act.prefs.largeClock
            act.applyAppearance()
            updateValues()
        }
        ambientTimeoutRow.onClick = {
            val options = listOf(0, 1, 3, 5, 10)
            act.prefs.ambientTimeoutMinutes = options[(options.indexOf(act.prefs.ambientTimeoutMinutes).coerceAtLeast(0) + 1) % options.size]
            act.resetAmbientTimer()
            updateValues()
        }
        weatherCityRow.onClick = { chooseWeatherCity() }
        editRow.onClick = { close { act.enterEdit() } }
        allRow.onClick = { close { act.focusAllApps() } }
        replaceRow.onClick = {
            act.setReplaceHome(!act.prefs.replaceHome)
            updateValues()
        }
        fireSettingsRow.onClick = { close { act.openFireSettings() } }
        fireHomeRow.onClick = { close { act.openAmazonHome() } }
        for (r in listOf(fireSettingsRow, fireHomeRow, photoRow, appsRow, setupRow, aboutRow, updatesRow)) { r.valueView.text = "›"; r.valueView.textSize = 24f }
        allRow.valueView.text = "›"
        editRow.valueView.text = "›"
        allRow.valueView.textSize = 24f
        editRow.valueView.textSize = 24f
    }

    private fun updateValues() {
        soundRow.valueView.text = if (act.prefs.sound) "Activados" else "Desactivados"
        transparencyRow.valueView.text = if (act.prefs.reduceTransparency) "Activada" else "Desactivada"
        val hiddenCount = act.prefs.hidden.count { p -> HomeShare.apps?.any { it.pkg == p } ?: true }
        hiddenRow.valueView.text = if (hiddenCount == 0) "Ninguna" else "$hiddenCount"
        nameRow.valueView.text = act.prefs.name.ifEmpty { "Sin definir" }
        countryRow.valueView.text = java.util.Locale("", act.prefs.effectiveCountry).displayCountry
        shelfRow.valueView.text = HeroRepo.sourceLabel(act.prefs.topShelf)
        keyRow.valueView.text = when {
            act.prefs.tmdbKey.isNotEmpty() -> "Configurada"
            BuildConfig.TMDB_API_KEY.isNotEmpty() -> "Incluida"
            else -> "Sin definir"
        }
        val grants = Grants.available(context)
        permsRow.valueView.text = "${grants.count { it.isGranted(context) }} of ${grants.size}"
        bgRow.valueView.text = WallpaperStore.label(act.prefs.scene)
        // As the default home, Vitro TV opens on Home itself and the watcher never runs: there is nothing to replace.
        val isHome = Platform.isDefaultHome(context)
        replaceRow.available = !isHome
        replaceRow.valueView.text = if (isHome) "No es necesario" else if (act.prefs.replaceHome) "Activado" else "Desactivado"
        homeAppRow.valueView.text = if (isHome) "Vitro TV" else "Otra aplicación"
        heroModeRow.valueView.text = when (act.prefs.heroMode) {
            "scenes" -> "Escenas integradas"
            "clock" -> "Solo reloj"
            "photos" -> "Fotos locales"
            else -> "Portadas"
        }
        glassStyleRow.valueView.text = listOf("Cristal claro", "Cristal oscuro", "Sólido")[act.prefs.glassStyle]
        dockSizeRow.valueView.text = listOf("Pequeño", "Normal", "Grande")[act.prefs.dockScale]
        namesRow.valueView.text = if (act.prefs.showAppNames) "Mostrar" else "Ocultar"
        largeClockRow.valueView.text = if (act.prefs.largeClock) "Activado" else "Desactivado"
        ambientTimeoutRow.valueView.text = act.prefs.ambientTimeoutMinutes.let { if (it == 0) "Desactivado" else "$it min" }
        weatherCityRow.valueView.text = act.prefs.weatherCity.ifBlank { "Automática" }
    }

    private fun chooseWeatherCity() {
        val input = android.widget.EditText(context).apply {
            hint = "Escribe una ciudad"
            isSingleLine = true
        }
        android.app.AlertDialog.Builder(context)
            .setTitle("Ciudad del clima")
            .setView(input)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Buscar", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val query = input.text.toString().trim()
                        if (query.isBlank()) {
                            input.error = "Escribe una ciudad"
                            return@setOnClickListener
                        }
                        dialog.dismiss()
                        Weather.searchCity(query) { result ->
                            if (!isOpen) return@searchCity
                            result.onSuccess { cities ->
                                if (cities.isEmpty()) {
                                    android.widget.Toast.makeText(context, "No se encontraron ciudades.", android.widget.Toast.LENGTH_LONG).show()
                                    return@onSuccess
                                }
                                android.app.AlertDialog.Builder(context)
                                    .setTitle("Elige una ciudad")
                                    .setItems(cities.map { it.name }.toTypedArray()) { _, which ->
                                        Weather.setCity(context, cities[which]) { act.updateWeather(it) }
                                        updateValues()
                                    }
                                    .setNegativeButton("Cancelar", null)
                                    .show()
                            }.onFailure {
                                android.widget.Toast.makeText(context, "No se pudo buscar la ciudad.", android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
                dialog.show()
            }
    }

    fun refreshThumbs() {
        thumbsRow.removeAllViews()
        thumbs.clear()
        val ids = WallpaperStore.scenes.map { it.first } + listOf(HeroRepo.PHOTOS) + act.userImageIds()
        val tw = dpi(136f)
        val th = dpi(76f)
        val current = act.prefs.scene
        for ((i, id) in ids.withIndex()) {
            val t = ThumbView(context, tw, th, id, WallpaperStore.label(id))
            t.id = View.generateViewId()
            t.chosen = id == current
            t.onClick = {
                act.setWallpaper(id)
                thumbs.forEach { it.chosen = it.wallId == id }
                updateValues()
            }
            thumbsRow.addView(t, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                if (i > 0) leftMargin = dpi(16f)
            })
            thumbs.add(t)
        }
        act.loadThumbs(thumbs)
        val chosen = thumbs.firstOrNull { it.chosen } ?: thumbs.firstOrNull()
        soundRow.nextFocusDownId = chosen?.id ?: View.NO_ID
        editRow.nextFocusUpId = chosen?.id ?: View.NO_ID
        if (chosen != null) thumbsScroll.post { thumbsScroll.scrollTo((chosen.left - dpi(18f)).coerceAtLeast(0), 0) }
    }

    /** The row that opened a setup step; Settings comes back with it focused rather than at the top. */
    private var resumeRow: View? = null

    /** Focuses the row a setup step was opened from, or the first row. */
    private fun focusStart() {
        val r = resumeRow
        resumeRow = null
        if (r != null) { r.requestFocus(); return }
        scroll.scrollTo(0, 0)
        nameRow.requestFocus()
    }

    fun open(instant: Boolean = false) {
        if (isOpen) return
        isOpen = true
        updateValues()
        refreshThumbs()
        visibility = View.VISIBLE
        if (instant) {
            scrim.alpha = 1f
            panel.translationX = 0f
            focusStart()
            return
        }
        scrim.alpha = 0f
        scrim.animate().alpha(1f).setDuration(220).start()
        val off = (panelW + margin).toFloat()
        panel.translationX = off
        panel.animate().translationX(0f).setDuration(320)
            .setInterpolator(android.view.animation.DecelerateInterpolator(2f))
            .setUpdateListener { invalidateDeep(panel) }
            .withEndAction { invalidateDeep(panel) }
            .start()
        focusStart()
    }

    fun close(instant: Boolean = false, after: (() -> Unit)? = null) {
        if (!isOpen) return
        isOpen = false
        if (instant) {
            visibility = View.GONE
            act.onSettingsClosed()
            after?.invoke()
            return
        }
        val off = (panelW + margin).toFloat()
        scrim.animate().alpha(0f).setDuration(200).start()
        panel.animate().translationX(off).setDuration(220)
            .setInterpolator(android.view.animation.AccelerateInterpolator(1.5f))
            .setUpdateListener { invalidateDeep(panel) }
            .withEndAction {
                visibility = View.GONE
                act.onSettingsClosed()
                after?.invoke()
            }.start()
    }
}

/** A compact settings page for checking and installing app updates. */
class UpdatesView(private val act: HomeScreen) : FrameLayout(act.ctx) {
    var isOpen = false
        private set
    private var pendingRelease: Updater.Release? = null
    private var busy = false
    private val scrim = View(context).apply { setBackgroundColor(0x73000000) }
    private val panel = GlassBox(context, dp(36f)).apply {
        glass.tint = 0.10f
        glass.dark = 0.30f
        glass.sheen = 0.10f
        glass.cacheStatic = true
        shadowAlpha = 0.5f
        setPadding(dpi(32f), dpi(26f), dpi(32f), dpi(24f))
    }
    private val status = TextView(context).apply {
        textSize = 16f
        typeface = Fonts.regular
        setTextColor(0xBFFFFFFF.toInt())
        gravity = Gravity.CENTER
    }
    private val progress = android.widget.ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100
        visibility = View.GONE
    }
    private val searchButton = RowView(context, "Buscar actualizaciones")

    init {
        visibility = View.GONE
        addView(scrim, LayoutParams(-1, -1))
        addView(panel, LayoutParams(dpi(570f), LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        panel.addView(content, LayoutParams(-1, -2))
        content.addView(TextView(context).apply {
            text = "Actualizaciones"
            textSize = 27f
            typeface = Fonts.medium
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpi(20f) })
        content.addView(searchButton, LinearLayout.LayoutParams(-1, dpi(52f)).apply { bottomMargin = dpi(10f) })
        content.addView(progress, LinearLayout.LayoutParams(-1, dpi(5f)).apply { bottomMargin = dpi(10f) })
        content.addView(status, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpi(12f) })
        content.addView(TextView(context).apply {
            text = "Versión actual: v${BuildConfig.VERSION_NAME} (Compilación ${BuildConfig.VERSION_CODE})"
            textSize = 14f
            typeface = Fonts.regular
            setTextColor(0x99FFFFFF.toInt())
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2))
        searchButton.onClick = {
            if (!busy) {
                val available = pendingRelease
                if (available != null) startInstall(available) else search()
            }
        }
    }

    fun open() {
        if (isOpen) return
        isOpen = true
        visibility = View.VISIBLE
        searchButton.requestFocus()
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        visibility = View.GONE
        busy = false
        progress.visibility = View.GONE
        act.openSettings()
    }

    private fun search() {
        busy = true
        pendingRelease = null
        progress.visibility = View.GONE
        status.text = "Buscando actualizaciones…"
        Updater.check(onResult = { release ->
            busy = false
            if (isOpen) {
                if (release == null) {
                    status.text = "Ya tienes la versión más reciente"
                } else {
                    pendingRelease = release
                    status.text = "Versión ${release.version} disponible. Pulsa Buscar actualizaciones para instalarla."
                }
            }
        }, onError = {
            busy = false
            if (isOpen) status.text = "No se pudo buscar actualizaciones."
        })
    }

    private fun startInstall(release: Updater.Release) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            try {
                (context as? android.app.Activity)?.startActivity(Updater.unknownSourcesSettings(context))
                    ?: context.startActivity(Updater.unknownSourcesSettings(context).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                status.text = "Activa el permiso para Vitro TV y vuelve aquí para continuar."
            } catch (e: Exception) {
                WLog.i("could not open installation permission settings: $e")
                status.text = "No se pudieron abrir los ajustes del permiso de instalación."
            }
            return
        }
        busy = true
        searchButton.isFocusable = false
        progress.progress = 0
        progress.visibility = View.VISIBLE
        status.text = "Descargando… 0%"
        Updater.install(context, release, onProgress = { percent ->
            if (isOpen) {
                progress.progress = percent
                status.text = "Descargando… $percent%"
            }
        }, onStatus = { message ->
            if (isOpen) status.text = message
        }, onStarted = {
            busy = false
            pendingRelease = null
            searchButton.isFocusable = true
            progress.visibility = View.GONE
            if (isOpen) status.text = "Instalador del sistema abierto."
        }, onError = {
            busy = false
            searchButton.isFocusable = true
            progress.visibility = View.GONE
            if (isOpen) status.text = "No se pudo descargar o instalar la actualización."
        })
    }
}

/** Centred, D-pad navigable prompt shown when a newer version is found in the background. */
class UpdatePromptView(private val act: HomeScreen) : FrameLayout(act.ctx) {
    var isOpen = false
        private set
    private var release: Updater.Release? = null
    private var busy = false
    private val scrim = View(context).apply { setBackgroundColor(0x80000000.toInt()) }
    val panel = GlassBox(context, dp(32f)).apply {
        glass.tint = 0.10f
        glass.dark = 0.34f
        glass.sheen = 0.08f
        glass.cacheStatic = true
        shadowAlpha = 0.55f
        setPadding(dpi(34f), dpi(26f), dpi(34f), dpi(22f))
    }
    private val banner = TextView(context).apply {
        textSize = 16f
        typeface = Fonts.medium
        setTextColor(0xFFFFFFFF.toInt())
        gravity = Gravity.CENTER
        setPadding(dpi(18f), dpi(14f), dpi(18f), dpi(14f))
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(0x2EFFFFFF)
            cornerRadius = dpi(16f).toFloat()
            setStroke(dpi(1f), 0x38FFFFFF)
        }
    }
    private val title = TextView(context).apply {
        textSize = 27f
        typeface = Fonts.medium
        setTextColor(0xFFFFFFFF.toInt())
        gravity = Gravity.CENTER
    }
    private val status = TextView(context).apply {
        textSize = 16f
        typeface = Fonts.regular
        setTextColor(0xBFFFFFFF.toInt())
        gravity = Gravity.CENTER
        visibility = View.GONE
    }
    private val progress = android.widget.ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100
        visibility = View.GONE
    }
    private val installButton = RowView(context, "Actualizar")
    private val laterButton = RowView(context, "Más tarde")

    init {
        visibility = View.GONE
        addView(scrim, LayoutParams(-1, -1))
        addView(panel, LayoutParams(dpi(720f), LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        panel.addView(content, LayoutParams(-1, -2))
        content.addView(banner, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpi(20f) })
        content.addView(title, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpi(8f) })
        content.addView(status, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpi(8f) })
        content.addView(progress, LinearLayout.LayoutParams(-1, dpi(5f)).apply { bottomMargin = dpi(16f) })
        val buttons = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
        }
        buttons.addView(installButton, LinearLayout.LayoutParams(0, dpi(52f), 1f).apply { rightMargin = dpi(8f) })
        buttons.addView(laterButton, LinearLayout.LayoutParams(0, dpi(52f), 1f).apply { leftMargin = dpi(8f) })
        content.addView(buttons)
        installButton.id = View.generateViewId()
        laterButton.id = View.generateViewId()
        installButton.nextFocusRightId = laterButton.id
        laterButton.nextFocusLeftId = installButton.id
        installButton.nextFocusUpId = installButton.id
        installButton.nextFocusDownId = installButton.id
        laterButton.nextFocusUpId = laterButton.id
        laterButton.nextFocusDownId = laterButton.id
        installButton.onClick = { release?.let(::startInstall) }
        laterButton.onClick = { postpone() }
    }

    fun open(update: Updater.Release) {
        if (isOpen) return
        release = update
        isOpen = true
        val canInstall = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
        banner.text = if (canInstall) {
            "La instalación está lista. Vitro TV descargará la actualización y abrirá el instalador del sistema."
        } else {
            "Importante: Para instalar la actualización debes tener activada la opción 'Instalar aplicaciones desconocidas' para Vitro TV en los ajustes del sistema."
        }
        title.text = "Nueva actualización disponible\nVersión ${update.version}"
        status.visibility = View.GONE
        progress.visibility = View.GONE
        installButton.isFocusable = true
        laterButton.isFocusable = true
        visibility = View.VISIBLE
        installButton.requestFocus()
        invalidateDeep(panel)
    }

    fun closeForBack() = postpone()

    private fun postpone() {
        if (busy) return
        act.prefs.updatePostponedAt = System.currentTimeMillis()
        close()
    }

    private fun close() {
        isOpen = false
        visibility = View.GONE
        release = null
        act.onUpdatePromptClosed()
    }

    private fun startInstall(update: Updater.Release) {
        if (busy) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            try {
                (context as? android.app.Activity)?.startActivity(Updater.unknownSourcesSettings(context))
                    ?: context.startActivity(Updater.unknownSourcesSettings(context).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                status.text = "Activa el permiso para Vitro TV en los ajustes del sistema y vuelve para continuar."
                status.visibility = View.VISIBLE
            } catch (e: Exception) {
                WLog.i("could not open installation permission settings: $e")
                status.text = "No se pudieron abrir los ajustes del permiso de instalación."
                status.visibility = View.VISIBLE
            }
            return
        }
        busy = true
        status.text = "Descargando… 0%"
        status.visibility = View.VISIBLE
        progress.progress = 0
        progress.visibility = View.VISIBLE
        installButton.isFocusable = false
        laterButton.isFocusable = false
        Updater.install(context, update, onProgress = { percent ->
            if (isOpen) {
                progress.progress = percent
                status.text = "Descargando… $percent%"
            }
        }, onStatus = { message ->
            if (isOpen) status.text = message
        }, onStarted = {
            busy = false
            progress.visibility = View.GONE
            if (isOpen) status.text = "Instalador del sistema abierto."
        }, onError = {
            busy = false
            installButton.isFocusable = true
            laterButton.isFocusable = true
            progress.visibility = View.GONE
            if (isOpen) status.text = "No se pudo descargar o instalar la actualización."
        })
    }
}


/**
 * Options for the app being moved (Menu while it wiggles): a small glass card in the middle of the screen, in the
 * style of the settings rows. Each action closes the card first.
 */
class AppMenu(private val act: HomeScreen) : FrameLayout(act.ctx) {
    var isOpen = false
        private set
    private val scrim = View(context).apply { setBackgroundColor(0x59000000) }
    val panel = GlassBox(context, dp(30f)).apply {
        glass.tint = 0.10f
        glass.dark = 0.30f
        glass.sheen = 0.10f
        shadowAlpha = 0.5f
    }
    private val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
    private val title = TextView(context).apply {
        textSize = 22f
        typeface = Fonts.medium
        setTextColor(0xFFFFFFFF.toInt())
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
    private var onClosed: (() -> Unit)? = null

    init {
        visibility = View.GONE
        clipChildren = false
        addView(scrim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(panel, LayoutParams(dpi(380f), LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        val pad = dpi(18f)
        list.setPadding(pad, dpi(16f), pad, dpi(12f))
        panel.addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    /** Shows [items] (label to action) under [heading]; [closed] runs whenever the card closes, before any action. */
    fun open(heading: String, items: List<Pair<String, () -> Unit>>, closed: () -> Unit) {
        if (isOpen) return
        isOpen = true
        onClosed = closed
        list.removeAllViews()
        title.text = heading
        list.addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dpi(10f) })
        var first: View? = null
        for ((label, action) in items) {
            val row = RowView(context, label)
            row.titleView.gravity = Gravity.CENTER
            row.onClick = { close(); action() }
            list.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpi(48f)).apply { bottomMargin = dpi(5f) })
            if (first == null) first = row
        }
        visibility = View.VISIBLE
        alpha = 0f
        animate().alpha(1f).setDuration(160).withEndAction { invalidateDeep(panel) }.start()
        first?.requestFocus()
        invalidateDeep(panel)
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        animate().cancel()
        visibility = View.GONE
        val c = onClosed
        onClosed = null
        c?.invoke()
    }
}
