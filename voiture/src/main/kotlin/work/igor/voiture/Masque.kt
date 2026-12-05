package work.igor.voiture

/** Retire d'une ligne ce qui ne doit ni s'afficher ni se copier : adresses Bluetooth, adresses de sites, noms d'hôte, adresses IP. */
object Masque {
    private val MAC = Regex("(?i)(?<![0-9a-f])(?:[0-9a-f]{2}[:-]){4}([0-9a-f]{2})[:-]([0-9a-f]{2})(?![0-9a-f])")
    private val SITE = Regex("(?i)\\b[a-z][a-z0-9+.-]*://\\S+")
    private val IP = Regex("(?<![0-9.])(?:[0-9]{1,3}\\.){3}[0-9]{1,3}(?![0-9.])")
    /** Un nom d'hôte nu (« igor.maison.example ») : des étiquettes séparées par des points, la dernière commence par une lettre. */
    private val HOTE = Regex("(?i)(?<![a-z0-9@._-])[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.[a-z][a-z0-9-]*(?![a-z0-9._-])")

    /** Une adresse Bluetooth ne garde que ses deux derniers octets (« …:EE:FF ») : assez pour reconnaître son adaptateur. */
    fun nettoie(ligne: String): String =
        HOTE.replace(IP.replace(SITE.replace(MAC.replace(ligne) { "…:${it.groupValues[1]}:${it.groupValues[2]}".uppercase() }, "(adresse)"), "(adresse)"), "(adresse)")
            .replace('\r', '⏎').replace('\n', '⏎').take(LONGUEUR)

    const val LONGUEUR = 300
}
