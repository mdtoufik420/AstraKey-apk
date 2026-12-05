package com.example.prefs

import android.content.Context
import android.content.SharedPreferences

enum class AstraRgbTheme(
    val id: String,
    val label: String,
    val palette: IntArray,
    val accentHex: Long,
    val isStatic: Boolean = false,
) {
    COSMIC_NEBULA(
        id = "cosmic_nebula",
        label = "Cosmic Nebula",
        palette = intArrayOf(
            0xFF00F5D4.toInt(),
            0xFF7B2CBF.toInt(),
            0xFFFF006E.toInt(),
        ),
        accentHex = 0xFF00F5D4,
    ),
    CYBER_MATRIX(
        id = "cyber_matrix",
        label = "Cyber Matrix",
        palette = intArrayOf(
            0xFF00FF88.toInt(),
            0xFF00B86B.toInt(),
            0xFF14F195.toInt(),
        ),
        accentHex = 0xFF00FF88,
    ),
    SOLAR_SUPERNOVA(
        id = "solar_supernova",
        label = "Solar Ember",
        palette = intArrayOf(
            0xFFFF6B00.toInt(),
            0xFFFF9E00.toInt(),
            0xFFFF2E00.toInt(),
        ),
        accentHex = 0xFFFF6B00,
    ),
    STATIC_STARLIGHT(
        id = "static_starlight",
        label = "Arctic Starlight",
        palette = intArrayOf(
            0xFFE2F1FF.toInt(),
            0xFFA5D8FF.toInt(),
            0xFFF8FAFC.toInt(),
        ),
        accentHex = 0xFFF8FAFC,
        isStatic = true,
    );

    companion object {
        fun fromId(id: String?): AstraRgbTheme =
            entries.firstOrNull { it.id == id } ?: COSMIC_NEBULA
    }
}

enum class KeyboardLanguageMode(
    val id: String,
    val spaceLabel: String,
    val shortBadge: String,
) {
    ENGLISH_QWERTY(
        id = "english_qwerty",
        spaceLabel = "‹  English (US)  ›",
        shortBadge = "EN",
    ),
    BANGLA_AVRO(
        id = "bangla_avro",
        spaceLabel = "‹  বাংলা • অভ্র  ›",
        shortBadge = "অভ্র",
    ),
    BANGLA_PROBHAT(
        id = "bangla_probhat",
        spaceLabel = "‹  বাংলা • প্রভাত  ›",
        shortBadge = "প্রভাত",
    );

    fun next(step: Int): KeyboardLanguageMode {
        val all = entries
        val idx = ((ordinal + step) % all.size + all.size) % all.size
        return all[idx]
    }

    companion object {
        fun fromId(id: String?): KeyboardLanguageMode =
            entries.firstOrNull { it.id == id } ?: ENGLISH_QWERTY
    }
}

enum class OneHandedMode(val id: String, val label: String) {
    OFF("off", "Full"),
    LEFT("left", "Left"),
    RIGHT("right", "Right");

    fun next(): OneHandedMode = when (this) {
        OFF -> RIGHT
        RIGHT -> LEFT
        LEFT -> OFF
    }

    companion object {
        fun fromId(id: String?): OneHandedMode =
            entries.firstOrNull { it.id == id } ?: OFF
    }
}

enum class DisplayMode(val id: String, val label: String) {
    COSMIC_RGB("cosmic_rgb", "Cosmic Dark RGB"),
    E_INK_PAPER("e_ink_paper", "E-Ink Paper Day Mode");

    fun toggle(): DisplayMode = if (this == COSMIC_RGB) E_INK_PAPER else COSMIC_RGB

    companion object {
        fun fromId(id: String?): DisplayMode =
            entries.firstOrNull { it.id == id } ?: COSMIC_RGB
    }
}

enum class MechanicalSwitchProfile(
    val id: String,
    val label: String,
    val shortLabel: String,
    val feelLabel: String,
    val stemColorHex: Long,
    val hapticDurationMs: Long,
    val hapticAmplitude: Int,
) {
    MX_BLUE(
        id = "mx_blue",
        label = "Cherry MX Blue",
        shortLabel = "MX Blue",
        feelLabel = "Clicky • 50g",
        stemColorHex = 0xFF38BDF8,
        hapticDurationMs = 10L,
        hapticAmplitude = 230,
    ),
    MX_BROWN(
        id = "mx_brown",
        label = "Cherry MX Brown",
        shortLabel = "MX Brown",
        feelLabel = "Tactile • 45g",
        stemColorHex = 0xFFB45309,
        hapticDurationMs = 14L,
        hapticAmplitude = 175,
    ),
    MX_RED(
        id = "mx_red",
        label = "Cherry MX Red",
        shortLabel = "MX Red",
        feelLabel = "Linear • 45g",
        stemColorHex = 0xFFEF4444,
        hapticDurationMs = 8L,
        hapticAmplitude = 95,
    ),
    TYPEWRITER(
        id = "typewriter",
        label = "Vintage Typewriter",
        shortLabel = "Typewriter",
        feelLabel = "Striker • 65g",
        stemColorHex = 0xFFF59E0B,
        hapticDurationMs = 18L,
        hapticAmplitude = 255,
    );

    companion object {
        fun fromId(id: String?): MechanicalSwitchProfile =
            entries.firstOrNull { it.id == id } ?: MX_BROWN
    }
}

data class KeyboardSettings(
    val displayMode: DisplayMode = DisplayMode.COSMIC_RGB,
    val rgbTheme: AstraRgbTheme = AstraRgbTheme.COSMIC_NEBULA,
    val languageMode: KeyboardLanguageMode = KeyboardLanguageMode.ENGLISH_QWERTY,
    val oneHandedMode: OneHandedMode = OneHandedMode.OFF,
    val switchProfile: MechanicalSwitchProfile = MechanicalSwitchProfile.MX_BROWN,
    val soundEnabled: Boolean = true,
    val glowRadiusScale: Float = 1.25f,
    val animationSpeedScale: Float = 1.0f,
    val keyHeightScale: Float = 1.0f,
    val soundVolume: Float = 0.75f,
    val vibrationStrength: Float = 0.65f,
    val rgbRippleEnabled: Boolean = true,
    val wpmReactivityEnabled: Boolean = true,
    val wpmReactivityScale: Float = 1.0f,
    val showKeyPopups: Boolean = true,
    val showNumberRow: Boolean = true,
    val autoCapitalize: Boolean = true,
    val doubleSpacePeriod: Boolean = true,
)

object KeyboardPrefs {
    private const val PREFS_NAME = "astra_key_prefs"

    const val KEY_DISPLAY_MODE = "display_mode"
    const val KEY_RGB_THEME = "rgb_theme"
    const val KEY_LANGUAGE_MODE = "language_mode"
    const val KEY_ONE_HANDED = "one_handed_mode"
    const val KEY_SWITCH_PROFILE = "switch_profile"
    const val KEY_SOUND_ENABLED = "sound_enabled"
    const val KEY_GLOW_RADIUS = "glow_radius"
    const val KEY_ANIMATION_SPEED = "animation_speed"
    const val KEY_KEY_HEIGHT = "key_height"
    const val KEY_SOUND_VOLUME = "sound_volume"
    const val KEY_VIBRATION_STRENGTH = "vibration_strength"
    const val KEY_RGB_RIPPLE_ENABLED = "rgb_ripple_enabled"
    const val KEY_WPM_REACTIVITY_ENABLED = "wpm_reactivity_enabled"
    const val KEY_WPM_REACTIVITY_SCALE = "wpm_reactivity_scale"
    const val KEY_SHOW_POPUPS = "show_key_popups"
    const val KEY_SHOW_NUMBER_ROW = "show_number_row"
    const val KEY_AUTO_CAPITALIZE = "auto_capitalize"
    const val KEY_DOUBLE_SPACE_PERIOD = "double_space_period"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): KeyboardSettings {
        val sp = prefs(context)
        return KeyboardSettings(
            displayMode = DisplayMode.fromId(sp.getString(KEY_DISPLAY_MODE, DisplayMode.COSMIC_RGB.id)),
            rgbTheme = AstraRgbTheme.fromId(sp.getString(KEY_RGB_THEME, AstraRgbTheme.COSMIC_NEBULA.id)),
            languageMode = KeyboardLanguageMode.fromId(
                sp.getString(KEY_LANGUAGE_MODE, KeyboardLanguageMode.ENGLISH_QWERTY.id)
            ),
            oneHandedMode = OneHandedMode.fromId(sp.getString(KEY_ONE_HANDED, OneHandedMode.OFF.id)),
            switchProfile = MechanicalSwitchProfile.fromId(
                sp.getString(KEY_SWITCH_PROFILE, MechanicalSwitchProfile.MX_BROWN.id)
            ),
            soundEnabled = sp.getBoolean(KEY_SOUND_ENABLED, true),
            glowRadiusScale = sp.getFloat(KEY_GLOW_RADIUS, 1.25f).coerceIn(0.6f, 2.0f),
            animationSpeedScale = sp.getFloat(KEY_ANIMATION_SPEED, 1.0f).coerceIn(0.5f, 2.5f),
            keyHeightScale = sp.getFloat(KEY_KEY_HEIGHT, 1.0f).coerceIn(0.85f, 1.25f),
            soundVolume = sp.getFloat(KEY_SOUND_VOLUME, 0.75f).coerceIn(0f, 1f),
            vibrationStrength = sp.getFloat(KEY_VIBRATION_STRENGTH, 0.65f).coerceIn(0f, 1f),
            rgbRippleEnabled = sp.getBoolean(KEY_RGB_RIPPLE_ENABLED, true),
            wpmReactivityEnabled = sp.getBoolean(KEY_WPM_REACTIVITY_ENABLED, true),
            wpmReactivityScale = sp.getFloat(KEY_WPM_REACTIVITY_SCALE, 1.0f).coerceIn(0.5f, 2.0f),
            showKeyPopups = sp.getBoolean(KEY_SHOW_POPUPS, true),
            showNumberRow = sp.getBoolean(KEY_SHOW_NUMBER_ROW, true),
            autoCapitalize = sp.getBoolean(KEY_AUTO_CAPITALIZE, true),
            doubleSpacePeriod = sp.getBoolean(KEY_DOUBLE_SPACE_PERIOD, true),
        )
    }

    fun save(context: Context, settings: KeyboardSettings) {
        prefs(context).edit()
            .putString(KEY_DISPLAY_MODE, settings.displayMode.id)
            .putString(KEY_RGB_THEME, settings.rgbTheme.id)
            .putString(KEY_LANGUAGE_MODE, settings.languageMode.id)
            .putString(KEY_ONE_HANDED, settings.oneHandedMode.id)
            .putString(KEY_SWITCH_PROFILE, settings.switchProfile.id)
            .putBoolean(KEY_SOUND_ENABLED, settings.soundEnabled)
            .putFloat(KEY_GLOW_RADIUS, settings.glowRadiusScale.coerceIn(0.6f, 2.0f))
            .putFloat(KEY_ANIMATION_SPEED, settings.animationSpeedScale.coerceIn(0.5f, 2.5f))
            .putFloat(KEY_KEY_HEIGHT, settings.keyHeightScale.coerceIn(0.85f, 1.25f))
            .putFloat(KEY_SOUND_VOLUME, settings.soundVolume.coerceIn(0f, 1f))
            .putFloat(KEY_VIBRATION_STRENGTH, settings.vibrationStrength.coerceIn(0f, 1f))
            .putBoolean(KEY_RGB_RIPPLE_ENABLED, settings.rgbRippleEnabled)
            .putBoolean(KEY_WPM_REACTIVITY_ENABLED, settings.wpmReactivityEnabled)
            .putFloat(KEY_WPM_REACTIVITY_SCALE, settings.wpmReactivityScale.coerceIn(0.5f, 2.0f))
            .putBoolean(KEY_SHOW_POPUPS, settings.showKeyPopups)
            .putBoolean(KEY_SHOW_NUMBER_ROW, settings.showNumberRow)
            .putBoolean(KEY_AUTO_CAPITALIZE, settings.autoCapitalize)
            .putBoolean(KEY_DOUBLE_SPACE_PERIOD, settings.doubleSpacePeriod)
            .apply()
    }

    fun saveDisplayMode(context: Context, mode: DisplayMode) {
        prefs(context).edit().putString(KEY_DISPLAY_MODE, mode.id).apply()
    }

    fun saveLanguageMode(context: Context, mode: KeyboardLanguageMode) {
        prefs(context).edit().putString(KEY_LANGUAGE_MODE, mode.id).apply()
    }

    fun saveOneHandedMode(context: Context, mode: OneHandedMode) {
        prefs(context).edit().putString(KEY_ONE_HANDED, mode.id).apply()
    }

    fun reset(context: Context): KeyboardSettings {
        val defaults = KeyboardSettings()
        save(context, defaults)
        return defaults
    }
}
