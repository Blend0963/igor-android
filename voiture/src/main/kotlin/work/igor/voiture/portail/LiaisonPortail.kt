package work.igor.voiture.portail

/** Ce que montre un bouton de portail sur l'autoradio. */
enum class EtatPortail {
    /** Jamais vu depuis le démarrage : pas de bouton. */
    Absent,
    Deconnecte, Pret, Envoi,
    /** Le boîtier a appuyé sur la télécommande. Personne ne sait si le portail a bougé. */
    Emis,
    /** Moins de 3 s après le précédent : le boîtier n'a rien émis. */
    Attendre,
    SansReponse,
    /** L'interphone ou le site a refusé. */
    Echec,
    /** Annoncé par le boîtier, pas encore construit : montré, jamais commandé. */
    EnAttente,
}

/** Un portail du boîtier. [nom] : celui que le boîtier donne (jamais écrit dans l'application) ; null : il n'en donne pas. */
data class PortailVu(val numero: Int, val nom: String?, val etat: EtatPortail,
    /** Sa position, enregistrée sur l'autoradio ; null : la distance ne se vérifie pas. */
    val lieu: LieuPortail? = null) {
    /** Commandé par l'interphone, donc par Internet, d'où que soit la voiture. */
    val interphone: Boolean get() = numero == INTERPHONE
    companion object {
        /** Le boîtier numérote ses portails à partir de 1. */
        const val INTERPHONE = 0
        const val NOM_MAX = 20

        /** Un nom d'une ligne, court, sans caractère invisible ; null : vide. */
        fun nomPropre(t: String): String? = t.filterNot { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() }.trim().take(NOM_MAX).trim().ifEmpty { null }

        /** Les noms choisis sur l'autoradio passent avant ceux du boîtier et d'Igor. */
        fun nommes(l: List<PortailVu>, noms: Map<Int, String>): List<PortailVu> = l.map { p -> noms[p.numero]?.let { p.copy(nom = it) } ?: p }

        /** [lieux] null : pas encore lus. */
        fun places(l: List<PortailVu>, lieux: Map<Int, LieuPortail>?): List<PortailVu> = l.map { it.copy(lieu = if (lieux == null) LieuPortail.ILLISIBLE else lieux[it.numero]) }

        // Gardés en une ligne : « numéro=nom », séparés par une tabulation (aucun nom n'en contient).
        fun ecritNoms(noms: Map<Int, String>): String? = noms.entries.joinToString("\t") { "${it.key}=${it.value}" }.ifEmpty { null }
        fun litNoms(t: String?): Map<Int, String> = t.orEmpty().split('\t').mapNotNull { x ->
            (x.substringBefore('=', "").toIntOrNull() ?: return@mapNotNull null) to (nomPropre(x.substringAfter('=')) ?: return@mapNotNull null)
        }.toMap()
        /**
         * Les boutons de la barre : ceux du boîtier, et celui de l'interphone. Ce dernier prend la place du premier
         * portail que le boîtier dit « en attente » (et son nom s'il n'en a pas) ; sinon il vient après les autres.
         */
        fun ensemble(boitier: List<PortailVu>, interphone: PortailVu?): List<PortailVu> {
            if (interphone == null) return boitier
            val i = boitier.indexOfFirst { it.etat == EtatPortail.EnAttente }
            if (i < 0) return boitier + interphone
            return boitier.toMutableList().also { it[i] = interphone.copy(nom = interphone.nom ?: boitier[i].nom) }
        }
    }
}

/**
 * La conversation avec le boîtier du portail (un ESP32 sur l'USB de l'autoradio, qui appuie sur la vraie télécommande) :
 * 115200 8N1, des lignes ASCII. `IGOR?` → `IGOR PORTAIL <n>` ; `OPEN` → une impulsion puis `OK`, ou `ATTENDRE` à moins
 * de 3 s de la précédente. `PORTAILS?` → une ligne par portail, `PORTAIL <n> PRET <nom>` ou `PORTAIL <n> ATTENTE <nom>`
 * (en attente de construction) ; sans réponse, il n'y a que le premier. Le suivant s'ouvre par `OPEN <n>` et répond
 * `OK <n>` ou `ATTENDRE <n>` ; `OPEN` et `OK` seuls restent ceux du premier. Tout le reste (messages de démarrage, bruit) est ignoré.
 *
 * Un ordre part une seule fois : jamais répété, jamais gardé pour plus tard. Rien d'Android : les heures sont données.
 */
class LiaisonPortail(private val debut: Long) {
    private val ligne = StringBuilder()
    private var jetee = false
    private var dernierAppel: Long? = null
    private var vuA: Long? = null
    private val annonces = java.util.TreeMap<Int, Pair<String, Boolean>>()
    private var questions = 0
    private var questionA = 0L
    private var vise = 1                   // le portail du dernier ordre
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
        PORTAIL.matchEntire(l)?.let { m ->
            if (vuA != null) annonces[m.groupValues[1].toInt()] = m.groupValues[3] to (m.groupValues[2] == "PRET")
            return
        }
        val m = REPONSE.matchEntire(l) ?: return
        val mot = if (m.groupValues[1] == "OK") EtatPortail.Emis else EtatPortail.Attendre
        if (partiA == null || vuA == null || (m.groupValues[2].toIntOrNull() ?: 1) != vise) return
        partiA = null; vuA = a
        resultat = mot to a
    }

    /** Le bouton a été tenu. Faux : rien ne partira (pas relié, pas construit, ou un ordre est déjà en route). */
    @Synchronized fun ouvre(a: Long, numero: Int = 1): Boolean {
        if (etat(a) in setOf(EtatPortail.Absent, EtatPortail.Deconnecte, EtatPortail.Envoi)) return false
        if (portails(a).none { it.numero == numero && it.etat != EtatPortail.EnAttente }) return false
        vise = numero
        ordreA = a; partiA = null; resultat = null
        return true
    }

    /** Ce qu'il faut écrire maintenant ; null : rien. Appelé souvent (toutes les 100 ms environ). */
    @Synchronized fun tic(a: Long): String? {
        ordreA?.let { o ->
            ordreA = null
            if (a - o < ORDRE_MS) { partiA = a; return if (vise == 1) "OPEN\n" else "OPEN $vise\n" }
            resultat = EtatPortail.SansReponse to a
        }
        if (enAttente(a)) return null
        if (vuA != null && annonces.isEmpty() && questions < QUESTIONS_MAX && (questions == 0 || a - questionA >= APPEL_MS)) {
            questions++; questionA = a
            return "PORTAILS?\n"
        }
        val attente = if (vuA == null) APPEL_MS else VIE_MS
        if (dernierAppel.let { it != null && a - it < attente }) return null
        dernierAppel = a
        return "IGOR?\n"
    }

    private fun enAttente(a: Long) = partiA.let { it != null && a - it < REPONSE_MS }

    /** Les portails du boîtier, chacun avec son état : celui d'un ordre ne concerne que le portail visé. */
    @Synchronized fun portails(a: Long): List<PortailVu> {
        val e = etat(a)
        if (e == EtatPortail.Absent) return emptyList()
        if (annonces.isEmpty()) return listOf(PortailVu(1, null, e))
        return annonces.map { (n, v) ->
            PortailVu(n, v.first, when {
                !v.second -> EtatPortail.EnAttente
                n == vise || e == EtatPortail.Deconnecte -> e
                else -> EtatPortail.Pret
            })
        }
    }

    /** La liaison, et l'ordre en cours s'il y en a un. */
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
        private const val LIGNE_MAX = 40
        const val QUESTIONS_MAX = 3
        private val NOM = Regex("IGOR PORTAIL [0-9]{1,2}")
        private val PORTAIL = Regex("PORTAIL ([1-2]) (PRET|ATTENTE) ([A-Za-z0-9][A-Za-z0-9 '-]{0,11})")
        private val REPONSE = Regex("(OK|ATTENDRE|BUSY)(?: ([1-2]))?")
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
