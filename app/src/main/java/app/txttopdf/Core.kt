package app.txttopdf

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import java.util.Locale

/** One selected source file. */
data class SourceFile(val uri: Uri, val name: String)

enum class Mode { FILES, FOLDER }

/** A selectable UI language (the name is always shown in the language itself). */
data class AppLanguage(val tag: String, val nativeName: String)

object Languages {
    val all = listOf(
        AppLanguage("de", "Deutsch"),
        AppLanguage("en", "English"),
        AppLanguage("zh", "中文（普通话）"),
        AppLanguage("hi", "हिन्दी"),
        AppLanguage("es", "Español"),
        AppLanguage("fr", "Français"),
        AppLanguage("ar", "العربية"),
        AppLanguage("bn", "বাংলা"),
        AppLanguage("pt", "Português"),
        AppLanguage("ru", "Русский"),
        AppLanguage("ur", "اردو"),
    )

    fun byTag(tag: String): AppLanguage = all.firstOrNull { it.tag == tag } ?: all.first()

    fun locale(tag: String): Locale = when (tag) {
        "zh" -> Locale.SIMPLIFIED_CHINESE
        else -> Locale.forLanguageTag(tag)
    }
}

/** App settings (SharedPreferences). */
class Prefs(context: Context) {
    private val sp = context.applicationContext
        .getSharedPreferences("settings", Context.MODE_PRIVATE)

    var language: String
        get() = sp.getString(KEY_LANGUAGE, null) ?: BuildConfig.DEFAULT_LANGUAGE
        set(value) { sp.edit().putString(KEY_LANGUAGE, value).commit() }

    /** GitHub edition: has the language been chosen on the first start? */
    var languageChosen: Boolean
        get() = sp.getBoolean(KEY_LANGUAGE_CHOSEN, false)
        set(value) { sp.edit().putBoolean(KEY_LANGUAGE_CHOSEN, value).apply() }

    /** Debug log: minutes of logging after every app start (after the first 24 h). */
    var logMinutesAfterStart: Int
        get() = sp.getInt(KEY_LOG_MINUTES, LogPolicy.DEFAULT_MINUTES)
        set(value) { sp.edit().putInt(KEY_LOG_MINUTES, value.coerceIn(1, LogPolicy.MAX_MINUTES)).apply() }

    /** Debug log: log permanently. */
    var logPermanent: Boolean
        get() = sp.getBoolean(KEY_LOG_PERMANENT, false)
        set(value) { sp.edit().putBoolean(KEY_LOG_PERMANENT, value).apply() }

    companion object {
        private const val KEY_LANGUAGE = "language"
        private const val KEY_LANGUAGE_CHOSEN = "language_chosen"
        private const val KEY_LOG_MINUTES = "log_minutes_after_start"
        private const val KEY_LOG_PERMANENT = "log_permanent"
    }
}

/** Applies the language chosen in the app to a context. */
object LocaleHelper {
    fun wrap(base: Context): Context {
        val locale = Languages.locale(Prefs(base).language)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}

/**
 * When is the debug log active?
 * - during the first 24 hours after the first installation,
 * - afterwards only during the first [minutesAfterStart] minutes after each app start,
 * - always if [permanent] is set or it was activated manually for this session.
 */
data class LogPolicy(
    val installTime: Long,
    val appStartTime: Long,
    val minutesAfterStart: Int,
    val permanent: Boolean,
    val manual: Boolean,
) {
    /** End of the active period, [Long.MAX_VALUE] for "unlimited", or null if inactive. */
    fun activeUntil(now: Long): Long? {
        if (manual || permanent) return Long.MAX_VALUE
        val end = maxOf(
            installTime + FIRST_INSTALL_WINDOW_MS,
            appStartTime + minutesAfterStart.coerceAtLeast(1) * 60_000L
        )
        return if (now < end) end else null
    }

    fun isActive(now: Long): Boolean = activeUntil(now) != null

    companion object {
        const val FIRST_INSTALL_WINDOW_MS = 24L * 60 * 60 * 1000
        const val DEFAULT_MINUTES = 1
        const val MAX_MINUTES = 525_600 // one year
    }
}

object TimeFormat {
    /** 65_000 -> "1:05", 3_725_000 -> "1:02:05" */
    fun duration(ms: Long): String {
        val total = (ms.coerceAtLeast(0) + 500) / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.ROOT, "%d:%02d", m, s)
    }
}

object Eta {
    /** Estimated remaining time, or null while the estimate is not yet meaningful. */
    fun remainingMs(elapsedMs: Long, fraction: Float): Long? {
        if (fraction >= 1f) return 0L
        if (fraction < 0.01f || elapsedMs < 1_500) return null
        return (elapsedMs * (1f - fraction) / fraction).toLong()
    }

    /** Overall progress across files weighted by file size. */
    fun overall(sizes: List<Long>, index: Int, fileFraction: Float): Float {
        val weights = sizes.map { it.coerceAtLeast(1L) }
        val total = weights.sum().toDouble()
        if (total <= 0.0 || index !in weights.indices) return 0f
        val done = weights.take(index).sum() + weights[index] * fileFraction.coerceIn(0f, 1f)
        return (done / total).toFloat().coerceIn(0f, 1f)
    }
}
