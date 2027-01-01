package com.example.bot

import android.content.Context

/**
 * Persists user-selected Block Blast target package name and evaluates Foreground Guard matching.
 */
object BotPreferences {
    private const val PREFS_NAME = "blocksolver_v32_prefs"
    private const val KEY_TARGET_PACKAGE = "target_game_package"
    private const val KEY_BRAIN_JSON = "saved_brain_json"

    private val IGNORED_SYSTEM_TOKENS = listOf(
        "systemui",
        "launcher",
        "trebuchet",
        "miui.home",
        "sec.android.app.launcher",
        "inputmethod",
        "keyboard",
        "settings",
        "packageinstaller",
    )

    fun loadTargetPackage(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_TARGET_PACKAGE, "")?.trim().orEmpty()
    }

    fun saveTargetPackage(context: Context, packageName: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_TARGET_PACKAGE, packageName.trim()).apply()
    }

    fun loadSavedBrainJson(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_BRAIN_JSON, null)?.takeIf { it.isNotBlank() }
    }

    fun saveBrainJson(context: Context, jsonText: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_BRAIN_JSON, jsonText).apply()
    }

    fun clearSavedBrainJson(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_BRAIN_JSON).apply()
    }

    /**
     * Checks whether the current foreground package is allowed for auto-gestures.
     * - Always blocks blank, our own app package, system UI, keyboards, and launchers.
     * - If customPackage is configured, strictly matches that package name.
     * - Otherwise matches common Block Blast packages containing "block" or "blast".
     */
    fun isAllowedTargetPackage(
        foregroundPackage: String?,
        customPackage: String,
        selfPackage: String = "",
    ): Boolean {
        val pkg = foregroundPackage?.trim()?.lowercase().orEmpty()
        if (pkg.isEmpty()) return false
        if (selfPackage.isNotBlank() && pkg == selfPackage.trim().lowercase()) return false
        if (pkg == "com.aistudio.blocksolver.kvwqnz" || pkg == "com.example") return false
        if (IGNORED_SYSTEM_TOKENS.any { pkg.contains(it) }) return false

        val custom = customPackage.trim().lowercase()
        return if (custom.isNotEmpty()) {
            pkg == custom
        } else {
            pkg.contains("block") || pkg.contains("blast")
        }
    }

    /**
     * Returns true when a package looks like a non-system candidate worth suggesting to the user.
     */
    fun isCandidateGamePackage(pkg: String?, selfPackage: String): Boolean {
        val lower = pkg?.trim()?.lowercase().orEmpty()
        if (lower.isEmpty()) return false
        if (lower == selfPackage.trim().lowercase()) return false
        if (lower == "com.aistudio.blocksolver.kvwqnz" || lower == "com.example") return false
        if (IGNORED_SYSTEM_TOKENS.any { lower.contains(it) }) return false
        if (lower.startsWith("com.android.") || lower.startsWith("android")) return false
        return true
    }
}
