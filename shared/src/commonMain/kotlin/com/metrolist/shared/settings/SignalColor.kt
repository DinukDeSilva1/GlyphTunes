package com.metrolist.shared.settings

/** The one accent of the Glyph look: the logo dot, progress head and camera ring. */
enum class SignalColor(
    val label: String,
    val argb: Long,
) {
    RED("Glyph red", 0xFFFF5D68),
    AMBER("Amber", 0xFFFFA726),
    GREEN("Green", 0xFF35C46A),
    BLUE("Blue", 0xFF4A9BFF),
    VIOLET("Violet", 0xFFA78BFA),
}
