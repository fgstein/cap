package fr.cap.app

private val SPLIT = Regex("[\\s'’\\-]+")

/** « Appeler le plombier » devient « App… plo… » : on s'y retrouve, les autres beaucoup moins. */
fun mask(title: String): String {
    val words = title.trim().split(SPLIT).filter { it.isNotEmpty() }
    // Les petits mots n'aident pas à s'y retrouver.
    val main = words.filter { it.length > 3 }.ifEmpty { words }
    // Jamais plus de la moitié d'un mot.
    return main.joinToString(" ") { it.take((it.length / 2).coerceIn(1, 3)) + "…" }
}

fun Task.shown(s: Settings) = if (secret || s.hideAll) mask(title) else title
fun Goal.shown(s: Settings) = if (secret || s.hideAll) mask(title) else title
