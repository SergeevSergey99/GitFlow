package com.gitflow.android.data.settings

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import com.gitflow.android.data.storage.treeUriToFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.LinkedHashSet
import java.util.Locale

class AppSettingsManager(context: Context) {

    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private val _colorThemeFlow = MutableStateFlow(getColorTheme())
    val colorThemeFlow: StateFlow<String> = _colorThemeFlow.asStateFlow()

    private val _darkModeFlow = MutableStateFlow(getDarkMode())
    val darkModeFlow: StateFlow<String> = _darkModeFlow.asStateFlow()

    private val _graphPresetFlow = MutableStateFlow(getGraphPreset())
    val graphPresetFlow: StateFlow<String> = _graphPresetFlow.asStateFlow()

    private val _previewExtensionsFlow = MutableStateFlow(getPreviewExtensions())
    val previewExtensionsFlow: StateFlow<Set<String>> = _previewExtensionsFlow.asStateFlow()

    private val _previewFileNamesFlow = MutableStateFlow(getPreviewFileNames())
    val previewFileNamesFlow: StateFlow<Set<String>> = _previewFileNamesFlow.asStateFlow()

    // Kept in a field: SharedPreferences holds listeners only weakly. Listening, rather than
    // updating the flows in the setters, also picks up writes made through another instance.
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            KEY_COLOR_THEME -> _colorThemeFlow.value = getColorTheme()
            KEY_DARK_MODE -> _darkModeFlow.value = getDarkMode()
            KEY_GRAPH_PRESET -> _graphPresetFlow.value = getGraphPreset()
            KEY_PREVIEW_EXTENSIONS -> _previewExtensionsFlow.value = getPreviewExtensions()
            KEY_PREVIEW_FILE_NAMES -> _previewFileNamesFlow.value = getPreviewFileNames()
        }
    }

    init {
        preferences.registerOnSharedPreferenceChangeListener(preferenceListener)
    }

    fun isWifiOnlyDownloadsEnabled(): Boolean {
        return preferences.getBoolean(KEY_WIFI_ONLY_DOWNLOADS, true)
    }

    fun setWifiOnlyDownloadsEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOADS, enabled).apply()
    }

    fun isCommitFilesTreeViewEnabled(): Boolean {
        return preferences.getBoolean(KEY_COMMIT_FILES_TREE_VIEW, false)
    }

    fun setCommitFilesTreeViewEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_COMMIT_FILES_TREE_VIEW, enabled).apply()
    }

    fun getPreviewExtensions(): Set<String> {
        val stored = preferences.getStringSet(KEY_PREVIEW_EXTENSIONS, null)
        return if (stored.isNullOrEmpty()) {
            LinkedHashSet(DEFAULT_PREVIEW_EXTENSIONS)
        } else {
            stored.mapNotNull { sanitizeToken(it) }.toCollection(LinkedHashSet())
        }
    }

    fun setPreviewExtensions(extensions: Collection<String>) {
        val sanitized = extensions.mapNotNull { sanitizeToken(it) }
        preferences.edit()
            .putStringSet(KEY_PREVIEW_EXTENSIONS, LinkedHashSet(sanitized))
            .apply()
    }

    fun getPreviewFileNames(): Set<String> {
        val stored = preferences.getStringSet(KEY_PREVIEW_FILE_NAMES, null)
        return if (stored.isNullOrEmpty()) {
            LinkedHashSet(DEFAULT_PREVIEW_FILE_NAMES)
        } else {
            stored.mapNotNull { sanitizeToken(it, allowDots = true) }.toCollection(LinkedHashSet())
        }
    }

    fun setPreviewFileNames(fileNames: Collection<String>) {
        val sanitized = fileNames.mapNotNull { sanitizeToken(it, allowDots = true) }
        preferences.edit()
            .putStringSet(KEY_PREVIEW_FILE_NAMES, LinkedHashSet(sanitized))
            .apply()
    }

    fun addPreviewExtension(extension: String) {
        val normalized = sanitizeToken(extension) ?: return
        val current = getPreviewExtensions().toMutableSet()
        if (current.none { it.equals(normalized, ignoreCase = true) }) {
            current.add(normalized)
            setPreviewExtensions(current)
        }
    }

    fun removePreviewExtension(extension: String) {
        val normalized = sanitizeToken(extension) ?: return
        val current = getPreviewExtensions().toMutableSet()
        if (current.removeIf { it.equals(normalized, ignoreCase = true) }) {
            setPreviewExtensions(current)
        }
    }

    fun addPreviewFileName(name: String) {
        val normalized = sanitizeToken(name, allowDots = true) ?: return
        val current = getPreviewFileNames().toMutableSet()
        if (current.none { it.equals(normalized, ignoreCase = true) }) {
            current.add(normalized)
            setPreviewFileNames(current)
        }
    }

    fun removePreviewFileName(name: String) {
        val normalized = sanitizeToken(name, allowDots = true) ?: return
        val current = getPreviewFileNames().toMutableSet()
        if (current.removeIf { it.equals(normalized, ignoreCase = true) }) {
            setPreviewFileNames(current)
        }
    }

    fun getGraphPreset(): String {
        return preferences.getString(KEY_GRAPH_PRESET, GRAPH_PRESET_DEFAULT) ?: GRAPH_PRESET_DEFAULT
    }

    fun setGraphPreset(preset: String) {
        preferences.edit().putString(KEY_GRAPH_PRESET, preset).apply()
    }

    fun getColorTheme(): String {
        return preferences.getString(KEY_COLOR_THEME, COLOR_THEME_DEFAULT) ?: COLOR_THEME_DEFAULT
    }

    fun setColorTheme(theme: String) {
        preferences.edit().putString(KEY_COLOR_THEME, theme).apply()
    }

    fun getLastRepositoryId(): String? {
        return preferences.getString(KEY_LAST_REPOSITORY_ID, null)
    }

    fun setLastRepositoryId(id: String?) {
        if (id == null) preferences.edit().remove(KEY_LAST_REPOSITORY_ID).apply()
        else preferences.edit().putString(KEY_LAST_REPOSITORY_ID, id).apply()
    }

    fun getDarkMode(): String {
        return preferences.getString(KEY_DARK_MODE, DARK_MODE_SYSTEM) ?: DARK_MODE_SYSTEM
    }

    fun setDarkMode(mode: String) {
        preferences.edit().putString(KEY_DARK_MODE, mode).apply()
    }

    fun getLanguage(): String {
        return preferences.getString(KEY_LANGUAGE, LANGUAGE_SYSTEM) ?: LANGUAGE_SYSTEM
    }

    fun setLanguage(language: String) {
        preferences.edit().putString(KEY_LANGUAGE, language).apply()
    }

    fun getLocalAuthorName(): String = preferences.getString(KEY_LOCAL_AUTHOR_NAME, "") ?: ""
    fun setLocalAuthorName(name: String) {
        preferences.edit().putString(KEY_LOCAL_AUTHOR_NAME, name.trim()).apply()
    }

    fun getLocalAuthorEmail(): String = preferences.getString(KEY_LOCAL_AUTHOR_EMAIL, "") ?: ""
    fun setLocalAuthorEmail(email: String) {
        preferences.edit().putString(KEY_LOCAL_AUTHOR_EMAIL, email.trim()).apply()
    }

    fun getCustomStorageUri(): String? {
        return preferences.getString(KEY_CUSTOM_STORAGE_URI, null)
    }

    fun setCustomStorageUri(uri: String?) {
        preferences.edit().putString(KEY_CUSTOM_STORAGE_URI, uri).apply()
    }

    /** Folders recently cloned into, most recent first. Stored as one string: a StringSet loses the order. */
    fun getRecentCloneParents(): List<String> =
        preferences.getString(KEY_RECENT_CLONE_PARENTS, null)
            ?.split('\n')
            ?.filter { it.isNotBlank() }
            .orEmpty()

    fun rememberCloneParent(path: String) {
        val updated = (listOf(path) + getRecentCloneParents().filter { it != path }).take(MAX_RECENT_CLONE_PARENTS)
        preferences.edit().putString(KEY_RECENT_CLONE_PARENTS, updated.joinToString("\n")).apply()
    }

    fun getStarredReleasesSeenAt(): Long = preferences.getLong(KEY_STARRED_RELEASES_SEEN_AT, 0L)

    fun setStarredReleasesSeenAt(timestamp: Long) {
        preferences.edit().putLong(KEY_STARRED_RELEASES_SEEN_AT, timestamp).apply()
    }

    fun isCloneNotificationPromptShown(): Boolean = preferences.getBoolean(KEY_CLONE_NOTIFICATION_PROMPT_SHOWN, false)

    fun setCloneNotificationPromptShown() {
        preferences.edit().putBoolean(KEY_CLONE_NOTIFICATION_PROMPT_SHOWN, true).apply()
    }

    fun getRepositoriesBaseDir(context: Context): File {
        val uriString = getCustomStorageUri()
        if (uriString != null) {
            val resolved = treeUriToFile(Uri.parse(uriString))
            if (resolved != null && resolved.isDirectory && resolved.canWrite()) {
                ensureNomediaFile(resolved)
                return resolved
            }
        }
        val fallback = File(context.getExternalFilesDir(null) ?: context.filesDir, "repositories")
        if (!fallback.exists()) fallback.mkdirs()
        return fallback
    }

    fun ensureNomediaFile(dir: File) {
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) {
            try {
                dir.mkdirs()
                nomedia.createNewFile()
            } catch (_: Exception) {
            }
        }
    }

    private fun sanitizeToken(value: String?, allowDots: Boolean = false): String? {
        if (value.isNullOrBlank()) return null
        var token = value.trim()
        if (!allowDots) {
            token = token.removePrefix(".")
        }
        if (token.isEmpty()) return null
        return token.lowercase(Locale.ROOT)
    }

    companion object {
        private const val PREF_NAME = "app_settings"
        private const val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads_enabled"
        private const val KEY_COMMIT_FILES_TREE_VIEW = "commit_files_tree_view_enabled"
        internal const val KEY_PREVIEW_EXTENSIONS = "preview_extensions"
        internal const val KEY_PREVIEW_FILE_NAMES = "preview_file_names"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_CUSTOM_STORAGE_URI = "custom_storage_uri"
        private const val KEY_RECENT_CLONE_PARENTS = "recent_clone_parents"
        private const val MAX_RECENT_CLONE_PARENTS = 5
        private const val KEY_CLONE_NOTIFICATION_PROMPT_SHOWN = "clone_notification_prompt_shown"
        private const val KEY_STARRED_RELEASES_SEEN_AT = "starred_releases_seen_at"
        private const val KEY_GRAPH_PRESET = "graph_preset"
        private const val KEY_COLOR_THEME = "color_theme"
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_LAST_REPOSITORY_ID = "last_repository_id"
        private const val KEY_LOCAL_AUTHOR_NAME  = "local_author_name"
        private const val KEY_LOCAL_AUTHOR_EMAIL = "local_author_email"

        const val LANGUAGE_SYSTEM = "system"
        const val LANGUAGE_ENGLISH = "en"
        const val LANGUAGE_RUSSIAN = "ru"

        const val GRAPH_PRESET_DEFAULT = "Default"
        const val GRAPH_PRESET_COMPACT = "Compact"
        const val GRAPH_PRESET_LARGE = "Large"
        const val GRAPH_PRESET_WIDE = "Wide"

        const val DARK_MODE_SYSTEM = "System"
        const val DARK_MODE_LIGHT  = "Light"
        const val DARK_MODE_DARK   = "Dark"

        const val COLOR_THEME_DEFAULT = "Dynamic"
        const val COLOR_THEME_PURPLE  = "Purple"
        const val COLOR_THEME_BLUE    = "Blue"
        const val COLOR_THEME_GREEN   = "Green"
        const val COLOR_THEME_ORANGE  = "Orange"
        const val COLOR_THEME_ROSE    = "Rose"

        val DEFAULT_PREVIEW_EXTENSIONS: LinkedHashSet<String> = linkedSetOf(
            "c",
            "cpp",
            "h",
            "hpp",
            "cs",
            "go",
            "js",
            "jsx",
            "ts",
            "tsx",
            "py",
            "rb",
            "rs",
            "swift",
            "php",
            "html",
            "css",
            "scss",
            "sass",
            "less",
            "lua",
            "pl",
            "sh",
            "zsh",
            "bash",
            "fish",
            "ps1",
            "r",
            "dart",
            "ktm",
            "kt",
            "kts",
            "java",
            "xml",
            "json",
            "md",
            "gradle",
            "gradle.kts",
            "properties",
            "yml",
            "yaml",
            "txt",
            "gitignore",
            "gitattributes",
            "editorconfig",
            "cfg",
            "ini",
            "sh",
            "bat",
            "csv",
            "env"
        )

        val DEFAULT_PREVIEW_FILE_NAMES: LinkedHashSet<String> = linkedSetOf(
            "readme",
            "license",
            "changelog",
            "copying",
            "notice"
        )
    }
}
