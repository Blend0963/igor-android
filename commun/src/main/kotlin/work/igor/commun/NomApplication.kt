package work.igor.commun

/**
 * Le nom d'une application tel qu'on le dit, quand Android ne donne pas son vrai nom (application invisible pour Igor
 * depuis Android 11) : « com.snapchat.android » → « Snapchat », jamais l'identifiant technique lu à voix haute.
 */
object NomApplication {
    /** Les morceaux d'un identifiant qui ne sont pas un nom. */
    private val VIDES = setOf(
        "com", "org", "net", "fr", "de", "io", "co", "me", "app", "apps", "android", "mobile", "client", "main",
        "free", "lite", "pro", "prod", "release", "messenger", "launcher", "www",
    )

    /** Un nom lisible tiré de [paquet] ; « une application » si rien ne s'y prête. */
    fun depuisPaquet(paquet: String): String {
        val morceaux = paquet.lowercase().split('.', '_', '-').filter { it.isNotBlank() && it.all(Char::isLetterOrDigit) }
        val nom = morceaux.drop(1).firstOrNull { it !in VIDES && it.any(Char::isLetter) }
            ?: morceaux.firstOrNull { it !in VIDES && it.any(Char::isLetter) }
            ?: return "une application"
        return nom.replaceFirstChar { it.titlecase() }
    }

    /** Le premier nom vrai (non vide, différent de l'identifiant), sinon celui tiré de l'identifiant. */
    fun choisit(paquet: String, vararg candidats: String?): String =
        candidats.firstOrNull { !it.isNullOrBlank() && it != paquet }?.trim() ?: depuisPaquet(paquet)
}
