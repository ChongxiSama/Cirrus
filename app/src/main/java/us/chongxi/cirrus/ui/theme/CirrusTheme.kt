package us.chongxi.cirrus.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import java.util.Locale
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** The appearance choices offered in the Account tab. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** In-app language override; SYSTEM follows the device. */
enum class AppLanguage(val tag: String?) { SYSTEM(null), ZH("zh-CN"), EN("en") }

/** Small, local preferences that do not belong in the encrypted session. */
internal object AppSettings {
    private const val FILE = "cirrus_settings"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_LANGUAGE = "app_language"

    fun themeMode(context: Context): ThemeMode = runCatching {
        ThemeMode.valueOf(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_THEME, null).orEmpty())
    }.getOrDefault(ThemeMode.SYSTEM)

    fun setThemeMode(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_THEME, mode.name).apply()
    }

    fun language(context: Context): AppLanguage = runCatching {
        AppLanguage.valueOf(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_LANGUAGE, null).orEmpty())
    }.getOrDefault(AppLanguage.SYSTEM)

    fun setLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_LANGUAGE, language.name).apply()
        // The ViewModel and foreground service read application resources, so update them in
        // place; the activity is recreated separately to rebuild the UI.
        val app = context.applicationContext
        val configuration = Configuration(app.resources.configuration)
        val locale = language.tag?.let(Locale::forLanguageTag) ?: systemLocale()
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale)
        @Suppress("DEPRECATION")
        app.resources.updateConfiguration(configuration, app.resources.displayMetrics)
    }

    private fun systemLocale(): Locale {
        val locales = Resources.getSystem().configuration.locales
        return if (locales.isEmpty) Locale.getDefault() else locales[0]
    }

    /** Wraps the base context with the saved language so every resource lookup uses it. */
    fun localizedContext(context: Context): Context {
        val language = language(context).tag ?: return context
        val locale = Locale.forLanguageTag(language)
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale)
        return context.createConfigurationContext(configuration)
    }
}

/** Material You color, with the Material 3 Expressive theme providing its shape scale, emphasized
 *  type scale and spring-based motion scheme. */
@Composable
fun CirrusTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val target = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> expressiveLightColorScheme()
    }
    // A switch between light and dark re-maps every role; animating them keeps the screen from
    // flashing between two palettes. First composition starts at the target values.
    val colors = animateScheme(target)
    SystemBarIcons(dark)
    MaterialExpressiveTheme(colorScheme = colors, content = content)
}

@Composable
private fun animateScheme(target: ColorScheme): ColorScheme = target.copy(
    primary = animatedColor(target.primary),
    onPrimary = animatedColor(target.onPrimary),
    primaryContainer = animatedColor(target.primaryContainer),
    onPrimaryContainer = animatedColor(target.onPrimaryContainer),
    inversePrimary = animatedColor(target.inversePrimary),
    secondary = animatedColor(target.secondary),
    onSecondary = animatedColor(target.onSecondary),
    secondaryContainer = animatedColor(target.secondaryContainer),
    onSecondaryContainer = animatedColor(target.onSecondaryContainer),
    tertiary = animatedColor(target.tertiary),
    onTertiary = animatedColor(target.onTertiary),
    tertiaryContainer = animatedColor(target.tertiaryContainer),
    onTertiaryContainer = animatedColor(target.onTertiaryContainer),
    background = animatedColor(target.background),
    onBackground = animatedColor(target.onBackground),
    surface = animatedColor(target.surface),
    onSurface = animatedColor(target.onSurface),
    surfaceVariant = animatedColor(target.surfaceVariant),
    onSurfaceVariant = animatedColor(target.onSurfaceVariant),
    surfaceTint = animatedColor(target.surfaceTint),
    inverseSurface = animatedColor(target.inverseSurface),
    inverseOnSurface = animatedColor(target.inverseOnSurface),
    error = animatedColor(target.error),
    onError = animatedColor(target.onError),
    errorContainer = animatedColor(target.errorContainer),
    onErrorContainer = animatedColor(target.onErrorContainer),
    outline = animatedColor(target.outline),
    outlineVariant = animatedColor(target.outlineVariant),
    scrim = animatedColor(target.scrim),
    surfaceBright = animatedColor(target.surfaceBright),
    surfaceContainer = animatedColor(target.surfaceContainer),
    surfaceContainerHigh = animatedColor(target.surfaceContainerHigh),
    surfaceContainerHighest = animatedColor(target.surfaceContainerHighest),
    surfaceContainerLow = animatedColor(target.surfaceContainerLow),
    surfaceContainerLowest = animatedColor(target.surfaceContainerLowest),
    surfaceDim = animatedColor(target.surfaceDim),
    primaryFixed = animatedColor(target.primaryFixed),
    primaryFixedDim = animatedColor(target.primaryFixedDim),
    onPrimaryFixed = animatedColor(target.onPrimaryFixed),
    onPrimaryFixedVariant = animatedColor(target.onPrimaryFixedVariant),
    secondaryFixed = animatedColor(target.secondaryFixed),
    secondaryFixedDim = animatedColor(target.secondaryFixedDim),
    onSecondaryFixed = animatedColor(target.onSecondaryFixed),
    onSecondaryFixedVariant = animatedColor(target.onSecondaryFixedVariant),
    tertiaryFixed = animatedColor(target.tertiaryFixed),
    tertiaryFixedDim = animatedColor(target.tertiaryFixedDim),
    onTertiaryFixed = animatedColor(target.onTertiaryFixed),
    onTertiaryFixedVariant = animatedColor(target.onTertiaryFixedVariant),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun animatedColor(target: Color): Color =
    animateColorAsState(target, MotionScheme.expressive().defaultEffectsSpec(), label = "themeColor").value

/** `enableEdgeToEdge` only looks at the system theme; a forced in-app mode must own the icons. */
@Composable
private fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
