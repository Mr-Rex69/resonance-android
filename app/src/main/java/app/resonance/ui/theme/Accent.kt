package app.resonance.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Device-wide accent palettes. Each option carries a bright tone for dark
 * surfaces, a deeper tone for light surfaces, and matching containers. All
 * sixteen are tuned to sit on the neutral charcoal/paper foundation.
 */
enum class AccentOption(
    val key: String,
    val label: String,
    val primary: Color,
    val onPrimary: Color,
    val container: Color,
    val soft: Color,
    val lightPrimary: Color,
    val lightContainer: Color,
    val lightSoft: Color
) {
    Emerald(
        key = "emerald",
        label = "Emerald",
        primary = Color(0xFF14A756),
        onPrimary = Color(0xFF04411F),
        container = Color(0xFF04411F),
        soft = Color(0xFFB7F5D0),
        lightPrimary = Color(0xFF14A756),
        lightContainer = Color(0xFF04411F),
        lightSoft = Color(0xFFB7F5D0)
    ),
    Teal(
        key = "teal",
        label = "Teal",
        primary = Color(0xFF2DD4BF),
        onPrimary = Color(0xFF042F2E),
        container = Color(0xFF134E4A),
        soft = Color(0xFF99F6E4),
        lightPrimary = Color(0xFF0F766E),
        lightContainer = Color(0xFFCCFBF1),
        lightSoft = Color(0xFF042F2E)
    ),
    Lagoon(
        key = "lagoon",
        label = "Lagoon",
        primary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF082F49),
        container = Color(0xFF0C4A6E),
        soft = Color(0xFFBAE6FD),
        lightPrimary = Color(0xFF0369A1),
        lightContainer = Color(0xFFE0F2FE),
        lightSoft = Color(0xFF082F49)
    ),
    Azure(
        key = "azure",
        label = "Azure",
        primary = Color(0xFF60A5FA),
        onPrimary = Color(0xFF172554),
        container = Color(0xFF1E3A8A),
        soft = Color(0xFFBFDBFE),
        lightPrimary = Color(0xFF1D4ED8),
        lightContainer = Color(0xFFDBEAFE),
        lightSoft = Color(0xFF172554)
    ),
    Indigo(
        key = "indigo",
        label = "Indigo",
        primary = Color(0xFF818CF8),
        onPrimary = Color(0xFF1E1B4B),
        container = Color(0xFF312E81),
        soft = Color(0xFFC7D2FE),
        lightPrimary = Color(0xFF4338CA),
        lightContainer = Color(0xFFE0E7FF),
        lightSoft = Color(0xFF1E1B4B)
    ),
    Iris(
        key = "iris",
        label = "Iris",
        primary = Color(0xFFA78BFA),
        onPrimary = Color(0xFF2E1065),
        container = Color(0xFF4C1D95),
        soft = Color(0xFFDDD6FE),
        lightPrimary = Color(0xFF6D28D9),
        lightContainer = Color(0xFFEDE9FE),
        lightSoft = Color(0xFF2E1065)
    ),
    Orchid(
        key = "orchid",
        label = "Orchid",
        primary = Color(0xFFC084FC),
        onPrimary = Color(0xFF3B0764),
        container = Color(0xFF581C87),
        soft = Color(0xFFE9D5FF),
        lightPrimary = Color(0xFF7E22CE),
        lightContainer = Color(0xFFF3E8FF),
        lightSoft = Color(0xFF3B0764)
    ),
    Magenta(
        key = "magenta",
        label = "Magenta",
        primary = Color(0xFFE879F9),
        onPrimary = Color(0xFF4A044E),
        container = Color(0xFF701A75),
        soft = Color(0xFFF5D0FE),
        lightPrimary = Color(0xFFA21CAF),
        lightContainer = Color(0xFFFAE8FF),
        lightSoft = Color(0xFF4A044E)
    ),
    Rose(
        key = "rose",
        label = "Rose",
        primary = Color(0xFFF472B6),
        onPrimary = Color(0xFF500724),
        container = Color(0xFF831843),
        soft = Color(0xFFFBCFE8),
        lightPrimary = Color(0xFFBE185D),
        lightContainer = Color(0xFFFCE7F3),
        lightSoft = Color(0xFF500724)
    ),
    Crimson(
        key = "crimson",
        label = "Crimson",
        primary = Color(0xFFFB7185),
        onPrimary = Color(0xFF4C0519),
        container = Color(0xFF881337),
        soft = Color(0xFFFECDD3),
        lightPrimary = Color(0xFFBE123C),
        lightContainer = Color(0xFFFFE4E6),
        lightSoft = Color(0xFF4C0519)
    ),
    Red(
        key = "red",
        label = "Red",
        primary = Color(0xFFF87171),
        onPrimary = Color(0xFF450A0A),
        container = Color(0xFF7F1D1D),
        soft = Color(0xFFFECACA),
        lightPrimary = Color(0xFFB91C1C),
        lightContainer = Color(0xFFFEE2E2),
        lightSoft = Color(0xFF450A0A)
    ),
    Coral(
        key = "coral",
        label = "Coral",
        primary = Color(0xFFFB923C),
        onPrimary = Color(0xFF431407),
        container = Color(0xFF7C2D12),
        soft = Color(0xFFFED7AA),
        lightPrimary = Color(0xFFC2410C),
        lightContainer = Color(0xFFFFEDD5),
        lightSoft = Color(0xFF431407)
    ),
    Amber(
        key = "amber",
        label = "Amber",
        primary = Color(0xFFFBBF24),
        onPrimary = Color(0xFF451A03),
        container = Color(0xFF78350F),
        soft = Color(0xFFFDE68A),
        lightPrimary = Color(0xFFB45309),
        lightContainer = Color(0xFFFEF3C7),
        lightSoft = Color(0xFF451A03)
    ),
    Citron(
        key = "citron",
        label = "Citron",
        primary = Color(0xFFA3E635),
        onPrimary = Color(0xFF1A2E05),
        container = Color(0xFF365314),
        soft = Color(0xFFD9F99D),
        lightPrimary = Color(0xFF4D7C0F),
        lightContainer = Color(0xFFECFCCB),
        lightSoft = Color(0xFF1A2E05)
    ),
    Slate(
        key = "slate",
        label = "Slate",
        primary = Color(0xFF94A3B8),
        onPrimary = Color(0xFF0F172A),
        container = Color(0xFF334155),
        soft = Color(0xFFCBD5E1),
        lightPrimary = Color(0xFF475569),
        lightContainer = Color(0xFFE2E8F0),
        lightSoft = Color(0xFF0F172A)
    ),
    Sand(
        key = "sand",
        label = "Sand",
        primary = Color(0xFFD6C7A1),
        onPrimary = Color(0xFF2A2314),
        container = Color(0xFF3D3522),
        soft = Color(0xFFEFE5C8),
        lightPrimary = Color(0xFF6B5A2E),
        lightContainer = Color(0xFFF3EAD3),
        lightSoft = Color(0xFF2A2314)
    );

    /** Launcher activity-alias that carries this accent's app icon. */
    val launcherAlias: String get() = "app.resonance.Launcher$name"

    companion object {
        val all: List<AccentOption> = entries

        fun fromKey(key: String?): AccentOption {
            // "sun" was the old key for the amber accent; keep old installs working.
            val normalized = if (key == "sun") "amber" else key
            return all.firstOrNull { it.key == normalized } ?: Emerald
        }
    }
}
