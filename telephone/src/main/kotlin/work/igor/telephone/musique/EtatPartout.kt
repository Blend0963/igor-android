package work.igor.telephone.musique

import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.Rayon
import work.igor.voiture.ecrans.musique.ReglesMusique
import work.igor.voiture.ecrans.musique.VueMusique
import work.igor.voiture.musique.ArretMusique
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ClientPartout
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EnceintePartout
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.FileVue
import work.igor.voiture.musique.GenreEnceinte
import work.igor.voiture.musique.LectureVue
import work.igor.voiture.musique.ParolesVue
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.SelectionVue
import work.igor.voiture.musique.SuiteMusique
import work.igor.voiture.musique.VuePartout

/** Le volume multimédia d'Android, de 0 à 100 : celui de ce téléphone quand il est une enceinte. */
interface VolumeTelephone { val volume: Int; fun lis(); fun pose(v: Int) }

/**
 * Ce téléphone comme enceinte, vu des pages Musique. JONCTION : l'objet `EnceinteTelephone` y répond, branché dans
 * `MusiqueTelephone.duSite` ; en attendant, aucun geste n'a d'effet.
 */
interface EnceinteDuTelephone {
    /** Cet appareil a le droit d'être une enceinte. */
    val possible: Boolean get() = true
    /** Écouter les ordres d'Igor ; peut être redit sans crainte. [prendre] : un geste veut la musique ici, même si un autre téléphone tient l'enceinte. */
    fun allume(prendre: Boolean = false) {}
    /** La page Musique se ferme. */
    fun pageFermee() {}
    /** Le son part ou s'arrête tout de suite, sans attendre Igor. */
    fun lecture() {}
    fun pause() {}
    /** Où en est ce que joue ce téléphone, en millisecondes ; null : pas en main. */
    fun position(): Long? = null
}

/** Les paroles du titre [de] ; [phrase] : pourquoi il n'y en a pas ; [aRedire] : un refus passager. */
data class ParolesTel(val de: String? = null, val vue: ParolesVue? = null, val phrase: String? = null, val aRedire: Boolean = true)

/**
 * La musique partout au téléphone (croquis 239) : où elle joue, la page montrée, la file, les paroles. La
 * bibliothèque et la lecture restent dans [EtatMusique].
 */
class EtatPartout(
    private val client: ClientPartout?, private val musique: ClientMusique?, val telephone: EnceinteDuTelephone = object : EnceinteDuTelephone {}, val volumeTelephone: VolumeTelephone? = null,
    private val attenteMs: Long = 1_000,
) {
    var vue by mutableStateOf<VuePartout?>(null)
        private set
    /** Igor ne connaît pas la musique partout, ou ne l'ouvre pas à cet appareil : la page d'avant sert. */
    var ancien by mutableStateOf(false)
        private set
    var page by mutableStateOf(PageMusiqueTel.Ecouter)
        private set
    private var pagePosee = false
    /** Sans musique en cours : où jouer la prochaine. */
    private var choisie by mutableStateOf<String?>(null)
    /** Une enceinte qui joue autre chose, commandée à part. */
    private var aPart by mutableStateOf<String?>(null)
    /** L'appareil vers lequel la musique part ([EnceintePartout.cle]) ; null : aucun déplacement. */
    var enRoute by mutableStateOf<String?>(null)
        private set
    /** « Écouter ensemble » : toucher un appareil l'ajoute au lieu d'y déplacer la musique. */
    var ensemble by mutableStateOf(false)
    var selections by mutableStateOf<List<SelectionVue>>(emptyList())
        private set
    var file by mutableStateOf<FileVue?>(null)
        private set
    var fileRefus by mutableStateOf<String?>(null)
        private set
    /** Un titre est tenu par le doigt : la file ne bouge pas dessous. */
    var fileTenue = false
    var paroles by mutableStateOf(ParolesTel())
        private set
    val horlogeParoles = HorlogeParoles()
    /** Les pochettes de ce que jouent les autres enceintes, par version. */
    val pochettes = mutableStateMapOf<String, ImageBitmap>()
    private var gestes = 0
    private val fileUnAUn = Mutex()
    private var gestesFile = 0
    private var dernierRang = 0

    /** La page d'où l'on est venu à Lecture. */
    private var avant = PageMusiqueTel.Ecouter

    /** Le lecteur se range en bas : retour à ce qui était ouvert avant lui. */
    fun range(e: EtatMusique) { page = avant; e.range() }

    fun montre(e: EtatMusique, p: PageMusiqueTel) {
        if (p == PageMusiqueTel.Lecture && page.onglet && page != p) avant = page
        pagePosee = true; page = p
        if (p == PageMusiqueTel.Lecture) e.montre(VueMusique.Lecture) else if (p.onglet) e.montre(VueMusique.Bibliotheque)
    }

    /** Pour une capture ou un essai : la vue telle quelle. */
    internal fun pose(v: VuePartout?, p: PageMusiqueTel, f: FileVue? = null, paroles: ParolesTel = ParolesTel(), selections: List<SelectionVue> = emptyList(), enRoute: String? = null) {
        vue = v; page = p; pagePosee = true; file = f; this.paroles = paroles; this.selections = selections; this.enRoute = enRoute
    }

    // ── Où joue la musique ──

    suspend fun litVue(e: EtatMusique) {
        val avant = gestes
        when (val r = (client ?: return).vue()) {
            is ReponseMusique.Refus -> if (r.code == 403 || r.code == 404) { if (vue != null) { vue = null; e.choisitEnceinte(null) }; ancien = true }
            is ReponseMusique.Ok -> if (avant == gestes) {
                ancien = false; vue = r.valeur
                if (!pagePosee) montre(e, ReglesPartoutTel.premiere(r.valeur))
                suis(e)
            }
        }
    }

    /** Le lecteur commandé est celui qui a la musique. */
    private fun suis(e: EtatMusique) {
        val id = ReglesPartoutTel.aCommander(vue, aPart, choisie)
        if (aPart != null && id != aPart) aPart = null
        if (vue?.joue != null) choisie = null
        commande(e, id)
    }

    /** Ce qui était montré le reste si c'est la même musique ; sinon, ce qu'on sait déjà de la nouvelle. */
    private fun commande(e: EtatMusique, id: String?) {
        if (id == e.enceinte) return
        val l = e.lecture; val a = e.recueA; val p = e.pochette; val t = e.teinte; val x = vue?.enceintes?.firstOrNull { it.lecteur == id }
        e.choisitEnceinte(id)
        if (id == null || x == null) return
        if (l != null && (l.lecteur == id || l.titre != null && l.titre == x.titre)) { e.pose(l.copy(lecteur = id), a); e.pose(p, t) }
        else if (x.titre != null) e.pose(LectureVue(id, x.etat, x.titre, x.artiste, x.album, x.dureeS, x.positionS, x.volume), System.currentTimeMillis())
    }

    /** La musique passe sur [x], à la même seconde ; sans musique, [x] est choisi pour la suivante. Vrai : c'est fait. */
    suspend fun deplace(e: EtatMusique, x: EnceintePartout, de: EnceintePartout? = vue?.joue, lecture: Boolean = false): Boolean {
        if (enRoute != null || client == null) return false
        if (de == null) {
            if (x.lecteur == null || !x.present) { if (x.genre == GenreEnceinte.Telephone && x.ici) telephone.allume(prendre = true) else e.avis = "Musique à lancer d'abord : cet appareil est en veille"; return false }
            choisie = x.lecteur; commande(e, x.lecteur); return true
        }
        if (de.cle == x.cle) return false
        enRoute = x.cle; gestes++
        try {
            if (x.genre == GenreEnceinte.Telephone) telephone.allume(prendre = true)
            // Une musique en pause le reste, sauf demande : sans précision, Igor la relancerait.
            val joue = lecture || de.etat == EtatLecture.Lecture
            when (val r = client.deplace(x.cle, de.cle, lecture = joue)) {
                is ReponseMusique.Refus -> { dit(e, r); return false }
                is ReponseMusique.Ok -> {
                    aPart = null; choisie = null
                    val id = r.valeur ?: x.lecteur ?: return true
                    // Montré tout de suite : la relecture confirme, avec la position.
                    val la = x.copy(lecteur = id, present = true, etat = if (joue) EtatLecture.Lecture else de.etat, titre = de.titre, artiste = de.artiste, album = de.album, dureeS = de.dureeS, positionS = de.positionS, pochette = de.pochette)
                    vue = vue?.let { v -> v.copy(enceintes = v.enceintes.map { if (it.cle == x.cle) la else if (it.cle == de.cle) it.copy(etat = EtatLecture.Arret, titre = null, groupe = emptyList()) else it }, joue = la, proposer = null) }
                    commande(e, id)
                    return true
                }
            }
        } finally { enRoute = null; gestes++ }
    }

    /** Page à l'écran : ce téléphone écoute les ordres, la musique peut y venir. À relancer à chaque retour, l'enceinte s'éteignant d'elle-même. */
    suspend fun pageOuverte() { telephone.allume(); try { awaitCancellation() } finally { telephone.pageFermee() } }

    /** [x] joue la même musique, ou la quitte. */
    suspend fun groupe(e: EtatMusique, x: EnceintePartout) {
        val j = vue?.joue ?: return; val chef = ReglesPartoutTel.chef(j); val c = musique ?: return
        if (chef == null || x.lecteur == null) { e.avis = "Écoute ensemble impossible : appareil en veille"; return }
        if (x.lecteur == chef) { if (j.groupe.size > 1) e.avis = "${x.nom} mène l'écoute : « Déplacer » pour en changer"; return }
        gestes++
        (c.groupe(chef, x.lecteur!!, joindre = x.lecteur !in j.groupe && x.cle != j.cle) as? ReponseMusique.Refus)?.let { e.avis = it.phrase }
        gestes++
    }

    /** Lecture ou pause de ce que joue ce téléphone : le son obéit tout de suite, Igor l'apprend ensuite. Faux : la musique est ailleurs. */
    suspend fun bascule(e: EtatMusique): Boolean {
        val l = e.lecture ?: return false; val c = musique ?: return false
        if (vue?.joue?.let { it.ici && it.lecteur == l.lecteur } != true || l.etat != EtatLecture.Lecture && l.etat != EtatLecture.Pause) return false
        val pause = l.etat == EtatLecture.Lecture
        if (pause) telephone.pause() else telephone.lecture()
        e.pose(l.copy(etat = if (pause) EtatLecture.Pause else EtatLecture.Lecture, positionS = ReglesMusique.position(l, e.recueA, System.currentTimeMillis())), System.currentTimeMillis())
        (c.commande(if (pause) "pause" else "lecture", a = l.lecteur) as? ReponseMusique.Refus)?.let { e.avis = it.phrase }
        return true
    }

    /** Commande une enceinte qui joue autre chose, sans rien déplacer. */
    fun commandeAPart(e: EtatMusique, x: EnceintePartout) { aPart = x.lecteur ?: return; gestes++; commande(e, x.lecteur) }

    fun choisie(x: EnceintePartout): Boolean = vue?.joue == null && x.lecteur != null && x.lecteur == ReglesPartoutTel.aCommander(vue, null, choisie)

    /** Avant de jouer un titre : sans musique en cours, il part de ce téléphone (ou de l'appareil choisi), réveillé s'il le faut. */
    suspend fun avantDeJouer(e: EtatMusique): Boolean {
        val v = vue ?: return true
        ReglesPartoutTel.aCommander(v, aPart, choisie)?.let { commande(e, it); return true }
        // Pas d'enceinte « Téléphone » pour cet appareil : la musique part de l'enceinte par défaut de la maison.
        if (!telephone.possible || v.enceintes.none { it.genre == GenreEnceinte.Telephone && (it.ici || !it.present) }) return true
        telephone.allume(prendre = true); e.avis = "Préparation du téléphone"
        repeat(ATTENTES) { delay(attenteMs); litVue(e); if (ReglesPartoutTel.aCommander(vue, null, choisie) != null) { e.avis = null; return true } }
        e.avis = "Téléphone indisponible comme enceinte : une autre est à prendre dans « Enceintes »"
        return false
    }

    // ── Écouter ──

    suspend fun litSelections(): Boolean = (client?.selections() as? ReponseMusique.Ok)?.let { selections = it.valeur } != null
    suspend fun joueSelection(e: EtatMusique, s: SelectionVue) {
        if (!avantDeJouer(e)) return
        (client?.joueSelection(s.cle, e.enceinte) as? ReponseMusique.Refus)?.let { dit(e, it) }
    }
    /** Les radios et les podcasts de la bibliothèque ; ceux déjà lus restent si la relecture échoue. */
    suspend fun litRadios(e: EtatMusique): Boolean {
        val c = musique ?: return false; var tout = true
        for (r in listOf(Rayon.Radios, Rayon.Podcasts)) (c.bibliotheque(r.type) as? ReponseMusique.Ok)?.let { e.rayons[r] = ListeMusique.Elements(it.valeur) } ?: run { tout = false }
        return tout
    }

    suspend fun litPochette(x: EnceintePartout) {
        val v = x.pochette ?: return; if (v in pochettes) return
        val o = client?.pochette(x) ?: return
        val i = withContext(Dispatchers.Default) { runCatching {
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(o, 0, o.size, b)
            var n = 1; while (minOf(b.outWidth, b.outHeight) / (n * 2) >= COTE) n *= 2
            BitmapFactory.decodeByteArray(o, 0, o.size, BitmapFactory.Options().apply { inSampleSize = n })?.asImageBitmap()
        }.getOrNull() } ?: return
        if (pochettes.size >= POCHETTES) pochettes.clear()
        pochettes[v] = i
    }

    // ── À suivre ──

    suspend fun litFile(lecteur: String) {
        val avant = gestesFile
        when (val r = (client ?: return).file(lecteur)) {
            is ReponseMusique.Refus -> { fileRefus = r.phrase; if (r.code == 404) file = null }
            is ReponseMusique.Ok -> if (avant == gestesFile && !fileTenue) { file = r.valeur; fileRefus = null }
        }
    }

    /**
     * La suite, dans ce nouvel ordre : à l'écran d'abord, un geste à la fois. Puis l'ordre réel est relu : Music Assistant peut
     * finir seul un peu plus tard, et laisser en tête le titre déjà confié à l'enceinte.
     */
    suspend fun range(e: EtatMusique, lecteur: String, suite: List<ElementMusique>) {
        if (suite.isEmpty()) return
        val f = file ?: return; val courant = f.courant?.uri ?: e.lecture?.courant?.uri ?: return; val c = client ?: return
        val rang = ++gestesFile; dernierRang = rang; file = f.copy(elements = suite, total = suite.size)
        val r = fileUnAUn.withLock { c.range(lecteur, courant, suite.map { it.uri }) }
        gestesFile++
        if (r is ReponseMusique.Refus) { dit(e, r); if (dernierRang == rang) litFile(lecteur); return }
        for (attente in RELECTURES) { delay(attente * attenteMs); if (dernierRang != rang) return; litFile(lecteur) }
    }

    /** Un refus se dit, sauf quand un geste plus récent l'emporte. */
    private fun dit(e: EtatMusique, r: ReponseMusique.Refus) { if (r.phrase != ClientPartout.REMPLACE) e.avis = r.phrase }

    // ── Paroles ──

    suspend fun litParoles(lecteur: String, titre: String) {
        val de = "$lecteur|$titre"
        if (paroles.de != de) paroles = ParolesTel(de)
        val vu = when (val r = (client ?: return).paroles(lecteur)) {
            is ReponseMusique.Refus -> ParolesTel(de, phrase = r.phrase, aRedire = r.code != 404)
            is ReponseMusique.Ok -> if (r.valeur.lignes.isEmpty()) ParolesTel(de, phrase = ClientPartout.phrase(404, "sans_paroles"), aRedire = false) else ParolesTel(de, r.valeur, aRedire = false)
        }
        if (paroles.de == de) paroles = vu
    }

    /** Aller à cette ligne. */
    suspend fun vaA(e: EtatMusique, ms: Long, maintenant: Long) {
        val l = e.lecture ?: return
        horlogeParoles.va(ms, maintenant, l.etat == EtatLecture.Lecture); e.pose(l.copy(positionS = (ms / 1000).toInt()), maintenant)
        (musique?.commande("position", ms / 1000.0, l.lecteur) as? ReponseMusique.Refus)?.let { e.avis = it.phrase }
    }

    // ── Arrêt programmé, « Continuer là où je suis » ──

    suspend fun programme(e: EtatMusique, minutes: Int, maintenant: Long) = regle(e, { it.copy(arret = ArretMusique.A(maintenant + minutes * 60_000L)) }) { it.arretDans(minutes) }
    suspend fun programmeFin(e: EtatMusique) = regle(e, { it.copy(arret = ArretMusique.FinDuTitre) }) { it.arretFinDuTitre() }
    suspend fun programmeAnnule(e: EtatMusique) = regle(e, { it.copy(arret = null) }) { it.arretAnnule() }
    suspend fun poseSuite(e: EtatMusique, s: SuiteMusique) = regle(e, { it.copy(suite = s) }) { it.suite(s) }

    /** À l'écran d'abord ; un refus le défait et se dit. */
    private suspend fun regle(e: EtatMusique, attendu: (VuePartout) -> VuePartout, f: suspend (ClientPartout) -> ReponseMusique<Unit>) {
        val c = client ?: return; val avant = vue ?: return
        gestes++; vue = attendu(avant)
        val r = f(c)
        gestes++
        if (r is ReponseMusique.Refus) { vue = vue?.copy(arret = avant.arret, suite = avant.suite); dit(e, r) }
    }

    private companion object { val RELECTURES = listOf(2, 4); const val ATTENTES = 15; const val COTE = 640; const val POCHETTES = 6 }
}
