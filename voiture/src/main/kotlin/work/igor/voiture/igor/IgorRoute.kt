package work.igor.voiture.igor

/** Une phrase à dire, une seule fois : l'hôte la donne à la voix (musique baissée), puis appelle [IgorRoute.voixFinie]. */
data class PhraseIgor(val texte: String, val urgence: Urgence, val cle: String)

/** Un geste qui sort d'Igor vers l'hôte : guider vers une station ou une aire (ajouter une étape), ouvrir le carnet. */
data class GesteIgor(val action: ActionIgor, val station: StationRoute?, val message: MessageIgor)

/**
 * Ce que les écrans montrent à cet instant.
 *
 * - [bulle] : dans le bandeau, à la place des onglets ; touchée, elle s'ouvre en encart ([IgorRoute.toucheBulle]).
 * - [encart] : dans la vue du milieu, à la place du trajet ou du moteur ; une alerte reste jusqu'à « J'ai compris ».
 * - [encartReste] : la part du temps qui reste avant que l'encart se range (le trait du bas) ; null : il reste.
 * - [parle] : l'œil s'anime ; [bandeauRougi] : pendant la voix d'une alerte.
 * - [sousTitre] : la phrase dite, si les sous-titres sont réglés.
 * - [aDire] : la nouvelle phrase à dire (rendue une seule fois).
 * - [pointNonLu] : le point de couleur de l'œil, l'urgence la plus forte des messages non lus.
 */
data class SortieIgor(
    val bulle: MessageIgor? = null,
    val encart: MessageIgor? = null,
    val encartReste: Float? = null,
    val parle: Boolean = false,
    val bandeauRougi: Boolean = false,
    val sousTitre: String? = null,
    val aDire: PhraseIgor? = null,
    val pointNonLu: Urgence? = null,
) {
    companion object { val RIEN = SortieIgor() }
}

/**
 * Igor sur la route : les déclencheurs locaux, les messages du site, et la discrétion commune à tous (croquis 69).
 *
 * - rien à moins de 500 m d'un virage ni pendant une consigne de guidage ; une alerte attend 10 s au plus ;
 * - rien pendant un appel ni quand on parle à Igor ; une alerte s'affiche quand même, sans voix, et se dit après ;
 * - jamais deux fois le même message ; un à la fois ;
 * - la cadence du niveau (normal : un message toutes les 5 min au plus ; les alertes ne comptent pas) ;
 * - le silence de nuit (s'il est réglé, 23 h - 6 h) : écrit seulement, sauf les alertes ;
 * - voix haute ou écrit seulement, par sorte ;
 * - la bulle se range après 8 s, l'encart après 30 s ; l'œil garde un point de couleur tant que ce n'est pas lu.
 *
 * Une seule horloge : celle des entrées. Pas d'Android, pas de fil : l'hôte appelle [avance] une fois par seconde.
 */
class IgorRoute(reglages: ReglagesIgor = ReglagesIgor(), memoire: MemoireIgor = MemoireIgor()) {
    var reglages: ReglagesIgor = reglages

    private val declencheurs = Declencheurs(memoire)
    /** Ce qu'Igor garde d'une fois sur l'autre : à écrire dans la mémoire de l'application ([MemoireIgor.ecrit]). */
    val memoire: MemoireIgor get() = declencheurs.memoire

    /** L'appareil est oublié : ce qu'Igor gardait de la voiture s'en va aussi. */
    fun oublieMemoire() = declencheurs.oublie()

    private class Attente(val m: MessageIgor, var premiere: Long? = null)
    private class Affiche(val m: MessageIgor, val depuis: Long)

    private val file = ArrayList<Attente>()
    private val vus = LinkedHashSet<String>()
    private val nonLus = ArrayList<MessageIgor>()
    private val apresAppel = ArrayList<MessageIgor>()
    private var bulle: Affiche? = null
    private var encart: Affiche? = null
    private var voix: Affiche? = null
    private var dernierMessage: Long? = null
    private var arretDepuis: Long? = null
    private var jour: Long = 0
    private var phraseEnCours: String? = null

    /** Ce qui attend son moment. */
    fun enAttente(): List<MessageIgor> = file.map { it.m }

    /** Pose un message (local ou du site). Faux s'il a déjà été vu ou si le niveau ne le laisse pas passer. */
    fun ajoute(m: MessageIgor): Boolean {
        if (reglages.niveau == NiveauIgor.Discret && m.urgence != Urgence.Alerte && !m.arrivee) return false
        if (!vus.add(m.cle)) return false
        while (vus.size > VUS_GARDES) vus.remove(vus.first())
        file += Attente(m)
        borne(file) { it.m }
        return true
    }

    /** [GARDES_MAX] au plus : partent d'abord les plus anciens qui ne sont pas des alertes. */
    private fun <T> borne(l: MutableList<T>, m: (T) -> MessageIgor) {
        while (l.size > GARDES_MAX) {
            val i = l.indices.filter { m(l[it]).urgence != Urgence.Alerte }.minByOrNull { m(l[it]).cree } ?: l.indices.minBy { m(l[it]).cree }
            l.removeAt(i)
        }
    }

    /** Un message de l'événement `igor` du site. */
    fun recoit(m: MessageSite, maintenant: Long): Boolean = MessagesSite.versIgor(m, maintenant)?.let(::ajoute) ?: false

    fun avance(e: EntreeIgor): SortieIgor {
        val a = e.maintenant
        jour = e.jour
        declencheurs.observe(e, reglages).forEach { ajoute(it) }

        arretDepuis = if ((e.vitesseKmh ?: 0.0) <= ARRET_KMH) arretDepuis ?: a else null
        file.removeAll { it.m.expire <= a }
        nonLus.removeAll { it.expire <= a && it.cle != encart?.m?.cle }
        apresAppel.removeAll { it.expire <= a }

        bulle?.let { if (a - it.depuis >= BULLE_MS) bulle = null }
        encart?.let { if (it.m.forme != Forme.Alerte && a - it.depuis >= ENCART_MS) encart = null }
        voix?.let { if (a - it.depuis >= VOIX_MAX_MS) finVoix() }

        val muet = e.appel || e.parleAIgor
        var aDire: PhraseIgor? = null
        if (!muet && voix == null && apresAppel.isNotEmpty()) aDire = parle(apresAppel.removeAt(0), a)

        if (aDire == null) {
            val ordre = file.sortedWith(compareByDescending<Attente> { it.m.urgence.ordinal }.thenBy { it.m.cree })
            for (att in ordre) {
                if (att.premiere == null) att.premiere = a
                if (!peutSortir(att, e, muet)) continue
                aDire = montre(att.m, e, muet)
                break
            }
        }

        val v = voix
        val en = encart
        return SortieIgor(
            bulle = bulle?.m,
            encart = en?.m?.let { if (it.lignesALArret && arretDepuis == null) it.copy(lignes = listOf(LigneIgor(PictoIgor.Message, Ton.Neutre, "Le texte s'affiche à l'arrêt."))) else it },
            encartReste = en?.takeIf { it.m.forme != Forme.Alerte }?.let { (1f - (a - it.depuis).toFloat() / ENCART_MS).coerceIn(0f, 1f) },
            parle = v != null,
            bandeauRougi = v?.m?.urgence == Urgence.Alerte,
            sousTitre = if (reglages.sousTitres) phraseEnCours?.let { "« $it »" } else null,
            aDire = aDire,
            pointNonLu = nonLus.maxByOrNull { it.urgence.ordinal }?.urgence,
        )
    }

    private fun peutSortir(att: Attente, e: EntreeIgor, muet: Boolean): Boolean {
        val m = att.m
        val a = e.maintenant
        val alerte = m.urgence == Urgence.Alerte
        if (!alerte && muet) return false
        if (m.aLArret && (arretDepuis.let { it == null || a - it < A_L_ARRET_MS })) return false
        val g = e.guidage
        val proche = g.consigneEnCours || (g.distanceVirageM != null && g.distanceVirageM < VIRAGE_M)
        if (proche && (!alerte || a - (att.premiere ?: a) < ALERTE_ATTENTE_MS)) return false
        if (alerte) return true
        if (bulle != null || encart != null || voix != null) return false
        val dernier = dernierMessage
        return m.toutDeSuite || dernier == null || a - dernier >= cadence()
    }

    private fun cadence(): Long = when (reglages.niveau) { NiveauIgor.Bavard -> CADENCE_BAVARD_MS; else -> CADENCE_MS }

    private fun montre(m: MessageIgor, e: EntreeIgor, muet: Boolean): PhraseIgor? {
        val a = e.maintenant
        file.removeAll { it.m === m }
        if (m.forme == Forme.Bulle) bulle = Affiche(m, a) else encart = Affiche(m, a)
        nonLus.removeAll { it.cle == m.cle }
        nonLus += m
        borne(nonLus) { it }
        val alerte = m.urgence == Urgence.Alerte
        if (!alerte) dernierMessage = a
        // Une alerte grave (« arrêtez-vous ») se dit toujours, même réglée sur « écrit seulement » (décision d'assemblage).
        val enVoix = m.grave || reglages.rendu(m.sorte) == Rendu.Voix
        val ditOk = m.phrase != null && enVoix && (alerte || !(reglages.nuit && nuit(e.minuteDuJour)))
        if (!ditOk) return null
        if (muet) { apresAppel += m; return null }
        return parle(m, a)
    }

    private fun parle(m: MessageIgor, a: Long): PhraseIgor {
        voix = Affiche(m, a)
        phraseEnCours = m.phrase
        return PhraseIgor(m.phrase!!, m.urgence, m.cle)
    }

    private fun finVoix() { voix = null; phraseEnCours = null }

    /** La voix a fini de dire la phrase : l'œil se calme, le bandeau reprend sa couleur. */
    fun voixFinie(@Suppress("UNUSED_PARAMETER") maintenant: Long) = finVoix()

    /** La bulle touchée : elle s'ouvre en encart. */
    fun toucheBulle(maintenant: Long) {
        val b = bulle ?: return
        if (encart?.m?.forme == Forme.Alerte) return
        bulle = null
        encart = Affiche(b.m.copy(forme = Forme.Encart), maintenant)
    }

    /** L'œil touché : le dernier message non lu revient en encart. */
    fun toucheOeil(maintenant: Long) {
        if (encart?.m?.forme == Forme.Alerte) return
        val m = nonLus.lastOrNull { it.cle != encart?.m?.cle } ?: return
        if (bulle?.m?.cle == m.cle) bulle = null
        encart = Affiche(if (m.forme == Forme.Bulle) m.copy(forme = Forme.Encart) else m, maintenant)
    }

    /**
     * Une action d'encart. Le message est lu et rangé. « Plus tard » le redonne au prochain arrêt de 5 s. Rend le geste
     * à faire par l'hôte (guider, ouvrir le carnet), ou null.
     */
    fun action(cle: String, action: ActionIgor, maintenant: Long): GesteIgor? {
        val m = encart?.m?.takeIf { it.cle == cle } ?: bulle?.m?.takeIf { it.cle == cle } ?: nonLus.lastOrNull { it.cle == cle } ?: return null
        if (encart?.m?.cle == cle) encart = null
        if (bulle?.m?.cle == cle) bulle = null
        nonLus.removeAll { it.cle == cle }
        return when (action) {
            ActionIgor.PlusTard -> {
                if (m.lignes.any { it.picto == PictoIgor.Entretien }) declencheurs.reporteEntretien(jour)
                file += Attente(m.copy(aLArret = true, cree = maintenant, expire = maxOf(m.expire, maintenant + PLUS_TARD_VIE_MS)))
                borne(file) { it.m }
                null
            }
            ActionIgor.GuiderStation, ActionIgor.GuiderAire, ActionIgor.VoirCarnet -> GesteIgor(action, m.station, m)
            ActionIgor.Compris, ActionIgor.JaiCompris, ActionIgor.Fermer -> null
        }
    }

    companion object {
        const val VIRAGE_M = 500.0
        /** Messages en attente, et non lus, gardés au plus. */
        const val GARDES_MAX = 20
        const val ALERTE_ATTENTE_MS = 10_000L
        const val CADENCE_MS = 5 * 60_000L
        const val CADENCE_BAVARD_MS = 60_000L
        const val BULLE_MS = 8_000L
        const val ENCART_MS = 30_000L
        /** Si la voix ne dit pas qu'elle a fini, l'œil se calme seul. */
        const val VOIX_MAX_MS = 20_000L
        const val A_L_ARRET_MS = 5_000L
        const val ARRET_KMH = 1.0
        const val PLUS_TARD_VIE_MS = 60 * 60_000L
        const val NUIT_DEBUT_MIN = 23 * 60
        const val NUIT_FIN_MIN = 6 * 60
        private const val VUS_GARDES = 500

        /** De 23 h à 6 h. */
        fun nuit(minuteDuJour: Int): Boolean = minuteDuJour >= NUIT_DEBUT_MIN || minuteDuJour < NUIT_FIN_MIN
    }
}
