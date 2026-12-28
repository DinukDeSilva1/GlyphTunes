package com.metrolist.shared.settings

/** The camera cutout the Camera Glyph is drawn around. */
enum class CameraShape(
    val label: String,
) {
    CIRCLE("Circle (punch hole)"),
    NOTCH("U notch (teardrop)"),
}
