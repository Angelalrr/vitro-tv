package io.github.abhishekkaisar.glassos

import android.content.Context

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("glass", Context.MODE_PRIVATE)

    var sound: Boolean
        get() = sp.getBoolean("sound", true)
        set(v) { sp.edit().putBoolean("sound", v).apply() }

    /** Settings > Reduce transparency: solid panels instead of glass ([GlassPainter.solid]). Off by default. */
    var reduceTransparency: Boolean
        get() = sp.getBoolean("reduceTransparency", false)
        set(v) { sp.edit().putBoolean("reduceTransparency", v).apply() }

    var glassStyle: Int
        get() = sp.getInt("glassStyle", 0).coerceIn(0, 2)
        set(v) { sp.edit().putInt("glassStyle", v.coerceIn(0, 2)).apply() }

    var dockScale: Int
        get() = sp.getInt("dockScale", 1).coerceIn(0, 2)
        set(v) { sp.edit().putInt("dockScale", v.coerceIn(0, 2)).apply() }

    var showAppNames: Boolean
        get() = sp.getBoolean("showAppNames", true)
        set(v) { sp.edit().putBoolean("showAppNames", v).apply() }

    var heroMode: String
        get() = sp.getString("heroMode", "posters") ?: "posters"
        set(v) { sp.edit().putString("heroMode", v).apply() }

    var largeClock: Boolean
        get() = sp.getBoolean("largeClock", false)
        set(v) { sp.edit().putBoolean("largeClock", v).apply() }

    var ambientTimeoutMinutes: Int
        get() = sp.getInt("ambientTimeoutMinutes", 5).coerceIn(0, 60)
        set(v) { sp.edit().putInt("ambientTimeoutMinutes", v.coerceIn(0, 60)).apply() }

    var nightDimmer: Int
        get() = sp.getInt("nightDimmer", 0).coerceIn(0, 3)
        set(v) { sp.edit().putInt("nightDimmer", v.coerceIn(0, 3)).apply() }

    var weatherCity: String
        get() = sp.getString("weatherCity", "") ?: ""
        set(v) { sp.edit().putString("weatherCity", v).apply() }

    var weatherLatitude: Double
        get() = java.lang.Double.longBitsToDouble(sp.getLong("weatherLatitude", java.lang.Double.doubleToRawLongBits(Double.NaN)))
        set(v) { sp.edit().putLong("weatherLatitude", java.lang.Double.doubleToRawLongBits(v)).apply() }

    var weatherLongitude: Double
        get() = java.lang.Double.longBitsToDouble(sp.getLong("weatherLongitude", java.lang.Double.doubleToRawLongBits(Double.NaN)))
        set(v) { sp.edit().putLong("weatherLongitude", java.lang.Double.doubleToRawLongBits(v)).apply() }

    var weatherCacheAt: Long
        get() = sp.getLong("weatherCacheAt", 0L)
        set(v) { sp.edit().putLong("weatherCacheAt", v).apply() }

    var weatherTemperature: Int
        get() = sp.getInt("weatherTemperature", Int.MIN_VALUE)
        set(v) { sp.edit().putInt("weatherTemperature", v).apply() }

    var weatherIcon: String
        get() = sp.getString("weatherIcon", "") ?: ""
        set(v) { sp.edit().putString("weatherIcon", v).apply() }

    var weatherDescription: String
        get() = sp.getString("weatherDescription", "") ?: ""
        set(v) { sp.edit().putString("weatherDescription", v).apply() }

    var weatherLocationAttempted: Boolean
        get() = sp.getBoolean("weatherLocationAttempted", false)
        set(v) { sp.edit().putBoolean("weatherLocationAttempted", v).apply() }

    /**
     * Fallback background, shown when the Top Shelf has no title art: a built-in scene (scene:..., default),
     * the user's own photos in Pictures/Glass (hero:photos) or one image (file:...).
     */
    var scene: String
        get() = sp.getString("fallback", DEFAULT_SCENE) ?: DEFAULT_SCENE
        set(v) { sp.edit().putString("fallback", v).apply() }

    /** Top Shelf source: one of [HeroRepo.SOURCES], [HeroRepo.SRC_TMDB] by default. */
    var topShelf: String
        get() = sp.getString("topShelf", if (BuildConfig.TMDB_API_KEY.isNotEmpty()) HeroRepo.SRC_TMDB else HeroRepo.SRC_APPLE)
            ?: if (BuildConfig.TMDB_API_KEY.isNotEmpty()) HeroRepo.SRC_TMDB else HeroRepo.SRC_APPLE
        set(v) { sp.edit().putString("topShelf", v).apply() }

    /** TMDB key entered in Settings; the build's own key (BuildConfig.TMDB_API_KEY) is used when this is empty. */
    var tmdbKey: String
        get() = sp.getString("tmdbKey", "") ?: ""
        set(v) { sp.edit().putString("tmdbKey", v.trim()).apply() }

    val effectiveTmdbKey: String get() = tmdbKey.ifEmpty { BuildConfig.TMDB_API_KEY }

    /** ISO 3166 country code for the Top Shelf region (streaming availability), once chosen in Settings. */
    var country: String
        get() = sp.getString("country", "") ?: ""
        set(v) { sp.edit().putString("country", v).apply() }

    /** The region in use: [country], or the TV's own until one is chosen (setup does not ask). */
    val effectiveCountry: String
        get() = country.ifEmpty { tvCountry() }.uppercase()

    var replaceHome: Boolean
        get() = sp.getBoolean("replaceHome", true)
        set(v) { sp.edit().putBoolean("replaceHome", v).apply() }

    var dock: List<String>?
        get() = sp.getString("dock", null)?.split(',')?.filter { it.isNotBlank() }
        set(v) { sp.edit().putString("dock", v?.joinToString(",")).apply() }

    /** The drawer's order once the user has moved an app (null: alphabetical). Apps not in it go at the end. */
    var order: List<String>?
        get() = sp.getString("order", null)?.split(',')?.filter { it.isNotBlank() }
        set(v) { sp.edit().putString("order", v?.joinToString(",")).apply() }

    /** Apps left out of the drawer, the top row and the top row picker (Settings > Hidden apps). */
    var hidden: Set<String>
        get() = sp.getString("hidden", null)?.split(',')?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
        set(v) { sp.edit().putString("hidden", v.joinToString(",")).apply() }

    var name: String
        get() = sp.getString("name", "") ?: ""
        set(v) { sp.edit().putString("name", v).apply() }

    var setupDone: Boolean
        get() = sp.getBoolean("setupDone", false)
        set(v) { sp.edit().putBoolean("setupDone", v).apply() }

    var updatePostponedAt: Long
        get() = sp.getLong("updatePostponedAt", 0L)
        set(v) { sp.edit().putLong("updatePostponedAt", v).apply() }

    var askedStorage: Boolean
        get() = sp.getBoolean("askedStorage", false)
        set(v) { sp.edit().putBoolean("askedStorage", v).apply() }

    /** Build.FINGERPRINT of a Fire OS build that kept Vitro TV out of its own ADB; setup then leads with a computer. */
    var adbBlockedBuild: String
        get() = sp.getString("adbBlockedBuild", "") ?: ""
        set(v) { sp.edit().putString("adbBlockedBuild", v).apply() }

    companion object {
        const val DEFAULT_SCENE = "scene:desert"

        /**
         * The TV's country from its locale, else US. Only a two-letter code is a country: a locale such as es-419
         * (Latin America) gives a UN region number, which TMDB's watch regions do not accept.
         */
        fun tvCountry(): String = java.util.Locale.getDefault().country
            .takeIf { it.length == 2 && it.all { c -> c.isLetter() } }?.uppercase() ?: "US"
    }
}
