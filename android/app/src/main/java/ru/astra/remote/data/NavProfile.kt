package ru.astra.remote.data

/** A held mouse drag: modifiers ("shift", "alt+ctrl", "") + mouse button ('l', 'm', 'r'). */
data class Chord(val mods: String, val button: Char) {
    val wire: String get() = "${mods.ifEmpty { "-" }} $button"
    val human: String
        get() {
            val btn = when (button) { 'l' -> "левая кнопка"; 'r' -> "правая кнопка"; else -> "колесо (зажать)" }
            val m = mods.split('+').filter { it.isNotBlank() }.joinToString(" + ") { it.replaceFirstChar(Char::uppercase) }
            return if (m.isEmpty()) btn.replaceFirstChar(Char::uppercase) else "$m + $btn"
        }
}

/** How a 3D program navigates with a mouse. Zoom is always the wheel. */
data class NavProfile(
    val id: String,
    val name: String,
    val orbit: Chord,
    val pan: Chord,
    /** Key combo for "fit model in view", if the program has a well-known one. */
    val fit: String? = null,
)

val NAV_PROFILES = listOf(
    NavProfile("archicad", "Archicad", orbit = Chord("shift", 'm'), pan = Chord("", 'm')),
    NavProfile("revit", "Revit", orbit = Chord("shift", 'm'), pan = Chord("", 'm')),
    NavProfile("autocad", "AutoCAD", orbit = Chord("shift", 'm'), pan = Chord("", 'm')),
    NavProfile("fusion", "Fusion 360", orbit = Chord("shift", 'm'), pan = Chord("", 'm'), fit = "f6"),
    NavProfile("blender", "Blender", orbit = Chord("", 'm'), pan = Chord("shift", 'm'), fit = "home"),
    NavProfile("sketchup", "SketchUp", orbit = Chord("", 'm'), pan = Chord("shift", 'm'), fit = "shift+z"),
    NavProfile("max", "3ds Max", orbit = Chord("alt", 'm'), pan = Chord("", 'm'), fit = "ctrl+shift+z"),
    NavProfile("rhino", "Rhino", orbit = Chord("", 'r'), pan = Chord("shift", 'r')),
)

fun navProfile(id: String?): NavProfile = NAV_PROFILES.firstOrNull { it.id == id } ?: NAV_PROFILES.first()
