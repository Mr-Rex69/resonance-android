package app.resonance.ui.theme

/** How the app chooses between its dark and light schemes. */
enum class ThemeMode(
    val key: String,
    val label: String,
    val subtitle: String
) {
    System(
        key = "system",
        label = "System",
        subtitle = "Follows your device setting"
    ),
    Light(
        key = "light",
        label = "Light",
        subtitle = "Always light, warm paper"
    ),
    Dark(
        key = "dark",
        label = "Dark",
        subtitle = "Always dark, charcoal"
    );

    companion object {
        val all: List<ThemeMode> = entries
        fun fromKey(key: String?): ThemeMode = all.firstOrNull { it.key == key } ?: Dark
    }
}
