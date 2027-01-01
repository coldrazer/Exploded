package com.lennie.exploded.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.lennie.exploded.domain.Depth
import com.lennie.exploded.domain.Language
import com.lennie.exploded.state.EnvironmentMode
import com.lennie.exploded.state.Preferences

/** Preferences that can travel with the user. Keep the installation identity out of backups. */
class Settings(context: Context) : TokenStore, Preferences {
    private val prefs: SharedPreferences = context.getSharedPreferences("exploded", Context.MODE_PRIVATE)

    private val identity = context.getSharedPreferences("exploded_install", Context.MODE_PRIVATE)

    init {
        // Upgrades retain their rate-limit identity without copying it into future backups.
        prefs.getString(KEY_TOKEN, null)?.let { previous ->
            if (!identity.contains(KEY_TOKEN)) identity.edit { putString(KEY_TOKEN, previous) }
            prefs.edit { remove(KEY_TOKEN) }
        }
    }

    override var awards: Set<String>
        get() = prefs.getStringSet("academy", emptySet()).orEmpty().toSet()
        set(value) = prefs.edit { putStringSet("academy", value) }

    override var solved: Set<String>
        get() = prefs.getStringSet("solved", emptySet()).orEmpty().toSet()
        set(value) = prefs.edit { putStringSet("solved", value) }

    override var onboardingSeen: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING, false)
        set(value) = prefs.edit { putBoolean(KEY_ONBOARDING, value) }

    override var muted: Boolean
        get() = prefs.getBoolean(KEY_MUTED, false)
        set(value) = prefs.edit { putBoolean(KEY_MUTED, value) }

    override var environment: EnvironmentMode
        get() = enumOr(prefs.getString("environment", null), EnvironmentMode.SUBJECT)
        set(value) = prefs.edit { putString("environment", value.name) }

    override var reducedMotion: Boolean
        get() = prefs.getBoolean(KEY_REDUCED_MOTION, false)
        set(value) = prefs.edit { putBoolean(KEY_REDUCED_MOTION, value) }

    override var depth: Depth
        get() = enumOr(prefs.getString(KEY_DEPTH, null), Depth.STUDENT)
        set(value) = prefs.edit { putString(KEY_DEPTH, value.name) }

    override var language: Language
        get() = enumOr(prefs.getString(KEY_LANGUAGE, null), Language.EN)
        set(value) = prefs.edit { putString(KEY_LANGUAGE, value.name) }

    override var colorblind: Boolean
        get() = prefs.getBoolean(KEY_COLORBLIND, false)
        set(value) = prefs.edit { putBoolean(KEY_COLORBLIND, value) }

    override var textScale: Float
        get() = prefs.getFloat(KEY_TEXT_SCALE, 1f).takeIf { it.isFinite() && it in 0.5f..2f } ?: 1f
        set(value) = prefs.edit { putFloat(KEY_TEXT_SCALE, value) }

    override var captions: Boolean
        get() = prefs.getBoolean(KEY_CAPTIONS, true)
        set(value) = prefs.edit { putBoolean(KEY_CAPTIONS, value) }

    override var labels: Boolean
        get() = prefs.getBoolean(KEY_LABELS, false)
        set(value) = prefs.edit { putBoolean(KEY_LABELS, value) }

    override fun token(): String? = identity.getString(KEY_TOKEN, null)

    override fun saveToken(token: String?) = identity.edit {
        if (token == null) remove(KEY_TOKEN) else putString(KEY_TOKEN, token)
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback

    private companion object {
        const val KEY_ONBOARDING = "onboarding_seen"
        const val KEY_MUTED = "muted"
        const val KEY_REDUCED_MOTION = "reduced_motion"
        const val KEY_DEPTH = "depth"
        const val KEY_LANGUAGE = "language"
        const val KEY_COLORBLIND = "colorblind"
        const val KEY_TEXT_SCALE = "text_scale"
        const val KEY_CAPTIONS = "captions"
        const val KEY_LABELS = "labels"
        const val KEY_TOKEN = "install_token"
    }
}
