package work.igor.voiture.portail

/** Ce que montre le bouton « Portail » de l'autoradio. */
enum class EtatPortail {
    /** Jamais vu depuis le démarrage : pas de bouton. */
    Absent,
    Deconnecte, Pret, Envoi,
    /** Le boîtier a appuyé sur la télécommande. Personne ne sait si le portail a bougé. */
    Emis,
    /** Moins de 3 s après le précédent : le boîtier n'a rien émis. */
    Attendre,
    SansReponse,
}

/**
 * La conversation avec le boîtier du portail (un ESP32 sur l'USB de l'autoradio, qui appuie sur la vraie télécommande) :
 * 115200 8N1, des lignes ASCII. `IGOR?` → `IGOR PORTAIL <n>` ; `OPEN` → une impulsion puis `OK`, ou `ATTENDRE` à moins
 * de 3 s de la précédente. Tout le reste (messages de démarrage, bruit) est ignoré.
 *
 * Un ordre part une seule fois : jamais répété, jamais gardé pour plus tard. Rien d'Android : les heures sont données.
 */
class LiaisonPortail(private val debut: Long) {
    private val ligne = StringBuilder()
    private var jetee = false
    private var dernierAppel: Long? = null
    private var vuA: Long? = null
    private var ordreA: Long? = null       // demandé, pas encore parti
    private var partiA: Long? = null       // parti, réponse attendue (ou reçue en retard)
    private var resultat: Pair<EtatPortail, Long>? = null

    /** Il a dit son nom au moins une fois. */
    val reconnu: Boolean @Synchronized get() = vuA != null

    /** Personne n'a dit le bon nom : ce n'est pas le boîtier. */
    @Synchronized fun renonce(a: Long): Boolean = vuA == null && a - debut >= ESSAI_MS

    @Synchronized fun recoit(octets: ByteArray, n: Int, a: Long) {
        for (i in 0 until n) {
            val c = octets[i].toInt() and 0xFF
            if (c == '\n'.code || c == '\r'.code) {
                if (!jetee) lit(ligne.toString().trim(), a)
                ligne.setLength(0); jetee = false
            } else if (!jetee) {
                ligne.append(c.toChar())
                if (ligne.length > LIGNE_MAX) { jetee = true; ligne.setLength(0) }
            }
        }
    }

    private fun lit(l: String, a: Long) {
        if (NOM.matches(l)) { vuA = a; return }
        val mot = when (l) { "OK" -> EtatPortail.Emis; "ATTENDRE", "BUSY" -> EtatPortail.Attendre; else -> return }
        if (partiA == null || vuA == null) return
        partiA = null; vuA = a
        resultat = mot to a
    }

    /** Le bouton a été tenu. Faux : rien ne partira (pas relié, ou un ordre est déjà en route). */
    @Synchronized fun ouvre(a: Long): Boolean {
        if (etat(a) in setOf(EtatPortail.Absent, EtatPortail.Deconnecte, EtatPortail.Envoi)) return false
        ordreA = a; partiA = null; resultat = null
        return true
    }

    /** Ce qu'il faut écrire maintenant ; null : rien. Appelé souvent (toutes les 100 ms environ). */
    @Synchronized fun tic(a: Long): String? {
        ordreA?.let { o ->
            ordreA = null
            if (a - o < ORDRE_MS) { partiA = a; return "OPEN\n" }
            resultat = EtatPortail.SansReponse to a
        }
        if (enAttente(a)) return null
        val attente = if (vuA == null) APPEL_MS else VIE_MS
        if (dernierAppel.let { it != null && a - it < attente }) return null
        dernierAppel = a
        return "IGOR?\n"
    }

    private fun enAttente(a: Long) = partiA.let { it != null && a - it < REPONSE_MS }

    @Synchronized fun etat(a: Long): EtatPortail {
        val vu = vuA ?: return EtatPortail.Absent
        val o = ordreA
        if (o != null) return if (a - o < ORDRE_MS) EtatPortail.Envoi else EtatPortail.SansReponse
        partiA?.let { p ->
            if (a - p < REPONSE_MS) return EtatPortail.Envoi
            if (a - p < REPONSE_MS + MONTRE_MS) return EtatPortail.SansReponse
        }
        resultat?.let { (r, quand) -> if (a - quand < MONTRE_MS) return r }
        return if (a - vu < PERDU_MS) EtatPortail.Pret else EtatPortail.Deconnecte
    }

    companion object {
        const val DEBIT = 115_200
        const val APPEL_MS = 500L
        const val VIE_MS = 5_000L
        const val PERDU_MS = 12_000L
        /** Le temps laissé à un appareil inconnu pour dire son nom (l'ESP démarre en une seconde environ). */
        const val ESSAI_MS = 4_000L
        const val ORDRE_MS = 1_000L
        const val REPONSE_MS = 3_000L
        const val MONTRE_MS = 3_000L
        private const val LIGNE_MAX = 32
        private val NOM = Regex("IGOR PORTAIL [0-9]{1,2}")
    }
}

/**
 * Qui lit quel appareil USB : le boîtier du portail et certains récepteurs GPS ont la même puce (CP210x). Le portail
 * demande son nom à l'appareil d'abord ; le GPS ne prend que ce qui n'est pas le boîtier. [nom] : celui qu'Android donne à la prise.
 */
class PrisesUsb {
    private val autres = HashSet<String>()
    private val essais = HashMap<String, Int>()
    private var portail = false
    private var boitier: String? = null
    @Volatile var gpsAllume = false

    @Synchronized fun suitPortail(oui: Boolean) { portail = oui }
    @Synchronized fun pourPortail(vendeur: Int, nom: String): Boolean = vendeur == VENDEUR && nom !in autres
    @Synchronized fun pourGps(vendeur: Int, nom: String): Boolean = !portail || vendeur != VENDEUR || nom in autres || (boitier != null && nom != boitier)
    /** L'appareil qui a dit le bon nom (null : la liaison est finie). Les autres de même puce sont au GPS. */
    @Synchronized fun estLePortail(nom: String?) { boitier = nom; if (nom != null) essais.remove(nom) }
    @Synchronized fun pasLePortail(nom: String) { autres += nom; essais[nom] = (essais[nom] ?: 0) + 1 }
    /** Le GPS ouvre cet appareil : le portail ne le lui prend pas en pleine lecture. */
    @Synchronized fun gpsPrend(vendeur: Int, nom: String) { if (vendeur == VENDEUR) autres += nom }
    /** Aucune phrase de GPS, à aucun débit : vrai si l'appareil revient au portail (un boîtier trop lent à répondre). */
    @Synchronized fun gpsRend(nom: String): Boolean = portail && encore(nom) && autres.remove(nom)
    private fun encore(nom: String) = (essais[nom] ?: 0) < ESSAIS_MAX
    /** Les prises occupées en ce moment : les autres sont oubliées. */
    @Synchronized fun presents(noms: Set<String>) { autres.retainAll(noms); essais.keys.retainAll(noms) }
    /** Personne ne lit le GPS ici : ce qui n'avait pas répondu est redemandé, [ESSAIS_MAX] fois par branchement (une autre application le lit peut-être). */
    @Synchronized fun reexamine() { if (!gpsAllume) autres.removeAll(::encore) }

    companion object {
        const val VENDEUR = 0x10C4
        const val ESSAIS_MAX = 3
        /** Le registre de l'application. */
        val partagees = PrisesUsb()
    }
}
