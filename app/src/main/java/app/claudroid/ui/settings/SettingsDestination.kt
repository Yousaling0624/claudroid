package app.claudroid.ui.settings

/**
 * Every top-level settings destination, including the pages that land in later phases.
 *
 * The enum is deliberately UI-free: the shell owns titles and icons, so this file can be
 * restored from saved state and unit-tested on the JVM without touching Compose. The
 * later remote-host / backup phases only have to add their page bodies; the routes and
 * [fromKey] parsing already exist.
 */
enum class SettingsDestination {
    ROOT,
    API,
    TIERS,
    ENGINE,
    LABS,
    APPEARANCE,
    WORKSPACE,
    ADVANCED,
    ABOUT,
    HOSTS,
    HOST,
    FILES,
    BACKUP,
    ;

    companion object {
        /**
         * Restores a route from `rememberSaveable`. An unknown or missing value falls
         * back to the root instead of crashing the settings screen; persisted route
         * strings can outlive a renamed page.
         */
        fun fromKey(key: String?): SettingsDestination {
            val cleaned = key?.trim().orEmpty()
            if (cleaned.isEmpty()) return ROOT
            return entries.firstOrNull { it.name.equals(cleaned, ignoreCase = true) } ?: ROOT
        }
    }
}
