package work.igor.explorer.ecrans.sport

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.Arret
import work.igor.commun.montre.Formats
import work.igor.commun.montre.Zones
import work.igor.commun.montre.titre
import work.igor.commun.sport.Bornes
import work.igor.commun.sport.Borne
import work.igor.commun.sport.CaseChaleur
import work.igor.commun.sport.GrilleChaleur
import work.igor.commun.sport.Mesure
import work.igor.commun.sport.MesuresSport
import work.igor.commun.sport.OptionsCarteSport
import work.igor.commun.sport.PeriodePassages
import work.igor.commun.sport.PhotosSeance
import work.igor.commun.sport.PlacePhoto
import work.igor.commun.sport.Placement
import work.igor.commun.sport.PortionSport
import work.igor.commun.sport.Portions
import work.igor.commun.sport.Profil
import work.igor.commun.sport.SortePortion
import work.igor.commun.sport.SortieSport
import work.igor.commun.sport.Survol
import work.igor.connect.contrat.Activites
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Ce qui est ouvert par-dessus la carte. */
enum class FeuilleSport { Aucune, Options, Portions }

/** La vidéo du survol : rien, en cours (0 à 1), prête (partagée), ou un problème dit à la personne. */
sealed interface EtatVideo {
    data object Aucune : EtatVideo
    data class EnCours(val avance: Float) : EtatVideo
    data class Probleme(val texte: String) : EtatVideo
}

/** « Tous mes passages » : le sport, la période, et les tracés lus au site (null : en cours ; [probleme] sinon). */
data class Passages(
    val sport: String,
    val periode: PeriodePassages = PeriodePassages.DouzeMois,
    val traces: List<List<PointGeo>>? = null,
    val cases: List<CaseChaleur> = emptyList(),
    val probleme: String? = null,
)

/**
 * L'état de la carte Sport (croquis 95) : la séance, ses options, le repère relié entre profil et carte, le survol,
 * les photos, « Tous mes passages » et la vidéo. Tout ce qui se calcule vient de commun (work.igor.commun.sport) ; la
 * carte Mapbox (module explorer, SportCarteActivity) suit cet état, et le lui rend quand on touche le tracé.
 */
class EtatCarteSport(val sortie: SortieSport, optionsGardees: OptionsCarteSport, private val zone: ZoneId = ZoneId.systemDefault()) {
    val seance = sortie.detail.seance
    val sport: String = seance.sport
    /** La clé d'activité, pour « Tous mes passages » (`GET montre/passages?sport=`). */
    val activite: String = sortie.detail.resume.activite ?: Activites.duSport(sport)
    val zones: Zones = Zones.de(sortie.detail.resume.zonesMax ?: sortie.zonesMax, seance.poulsMax)
    val profil: Profil? = Profil.de(seance.flux)
    val survol: Survol? = profil?.let(Survol::de)
    val disponibles: List<Mesure> = MesuresSport.disponibles(seance.flux, zones)
    val portions: List<PortionSport> = profil?.let(Portions::toutes).orEmpty()

    var options by mutableStateOf(optionsGardees)
        private set
    var feuille by mutableStateOf(FeuilleSport.Aucune)
    /** Le repère relié (distance en mètres depuis le départ) ; null : aucun. */
    var repere by mutableStateOf<Double?>(null)
        private set
    var portionChoisie by mutableStateOf<PortionSport?>(null)
        private set
    /** Le survol : en cours, en pause, sa vitesse (×10, ×30, ×60) et où il en est (0 à 1). */
    var survolActif by mutableStateOf(false)
        private set
    var survolPause by mutableStateOf(false)
    var vitesseSurvol by mutableStateOf(Survol.VITESSES[1])
    var avanceSurvol by mutableStateOf(0.0)
    var photos by mutableStateOf<List<PlacePhoto>>(emptyList())
        private set
    val vignettes = mutableStateMapOf<String, ImageBitmap>()
    var photoOuverte by mutableStateOf<String?>(null)
    var passages by mutableStateOf<Passages?>(null)
        private set
    var video by mutableStateOf<EtatVideo>(EtatVideo.Aucune)
    /** La carte n'a pas de fond (pas de réseau, pas de jeton) : le tracé reste sur un fond uni. */
    var sansFond by mutableStateOf(false)

    /** La mesure qui colore le tracé : celle du sport (ou choisie), sinon la première que la séance a. */
    val mesure: Mesure get() = MesuresSport.retenue(seance.flux, options.mesurePour(sport))

    val arrets: List<Arret> get() = MesuresSport.arrets(seance.flux, mesure, zones)

    val legende: Pair<String, String> get() = MesuresSport.legende(seance.flux, mesure, zones)

    val bornes: List<Borne> get() = profil?.let { Bornes.de(it, options.bornesKm) }.orEmpty()

    val titre: String get() = sortie.detail.resume.titre()

    /** « Course · samedi 6 déc. · 08:12 ». */
    val sousTitre: String get() {
        val d = Instant.ofEpochMilli(seance.debut).atZone(zone)
        val jour = "${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRANCE)} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.FRANCE)}"
        return listOf(Formats.sport(sport), jour, "%02d:%02d".format(d.hour, d.minute)).joinToString(" · ")
    }

    /** Les quatre chiffres du bas : distance, durée, dénivelé, pouls moyen (ceux que la montre a mesurés). */
    val chiffres: List<Pair<String, String>> get() = buildList {
        seance.distanceM?.takeIf { it >= 100 }?.let { add(Formats.km(it) to "km") }
        add(Formats.heures(seance.dureeS) to "durée")
        seance.dPlus?.takeIf { it > 0 }?.let { add(Formats.entier(it.toInt()) to "m D+") }
        seance.poulsMoy?.let { add("$it" to "bpm moy.") }
    }

    /** La bulle du repère, ou du point du survol. */
    val bulle: String? get() {
        val p = profil ?: return null
        val d = if (survolActif) p.total * avanceSurvol else repere ?: return null
        return p.bulle(p.aDistance(d), sport)
    }

    fun changeOptions(o: OptionsCarteSport) { options = o }

    /** Choisir une couleur la retient pour ce sport. */
    fun choisisMesure(m: Mesure) { options = options.avecMesure(sport, m) }

    /** Le doigt sur le profil : [f] de 0 à 1 de la distance. */
    fun toucheProfil(f: Double) {
        val p = profil ?: return
        repere = p.total * f.coerceIn(0.0, 1.0)
    }

    /** Le doigt sur le tracé de la carte (déjà reconnu comme proche du tracé par la carte). */
    fun toucheCarte(lat: Double, lon: Double) {
        repere = profil?.plusProche(lat, lon)?.d
    }

    fun effaceRepere() { repere = null }

    /** Le point du repère sur la carte ; null sans repère. */
    val pointRepere: PointGeo? get() {
        val p = profil ?: return null
        val d = if (survolActif) p.total * avanceSurvol else repere ?: return null
        return p.aDistance(d).let { PointGeo(it.lat, it.lon) }
    }

    fun choisisPortion(p: PortionSport?) { portionChoisie = p; if (p != null) feuille = FeuilleSport.Aucune }

    /** Le kilomètre où tombe [d] (mètres depuis le départ) : celui qu'on allume en touchant le profil ; null sans portions. */
    fun kilometreA(d: Double): PortionSport? {
        val km = portions.filter { it.sorte == SortePortion.Kilometre }
        return km.firstOrNull { d >= it.debutM && d < it.finM } ?: km.lastOrNull()?.takeIf { d >= it.finM }
    }

    /** Le kilomètre qui finit à la borne [km] (« Kilomètre 3 » finit à la borne 3) ; null s'il n'existe pas. */
    fun kilometreDeBorne(km: Int): PortionSport? =
        portions.firstOrNull { it.sorte == SortePortion.Kilometre && kotlin.math.abs(it.finM - km * 1000.0) < 0.5 }

    /** Le doigt ailleurs sur la carte (croquis 164, planche C) : le tracé redevient entier, le repère s'en va. */
    fun toucheAilleurs() { portionChoisie = null; repere = null }

    /** Les positions de la portion choisie (à cadrer et à surligner). */
    val pointsPortion: List<PointGeo> get() = portionChoisie?.let { q -> profil?.entre(q.debutM, q.finM) }.orEmpty()

    fun lanceSurvol() {
        if (survol == null) return
        survolActif = true; survolPause = false; avanceSurvol = 0.0; feuille = FeuilleSport.Aucune; passages = null
    }

    fun arreteSurvol() { survolActif = false; survolPause = false }

    /** Le survol a avancé de [dtMs] à l'écran : la distance suit le temps de la séance, accéléré. */
    fun avance(dtMs: Long) {
        val p = profil ?: return
        if (!survolActif || survolPause) return
        val t = p.aDistance(p.total * avanceSurvol).tS - p.points.first().tS
        val f = Survol.fractionA(p, (t * 1000 / vitesseSurvol).toLong() + dtMs, vitesseSurvol)
        avanceSurvol = f
        if (f >= 1.0) survolPause = true
    }

    /** Le temps de la séance atteint par le survol (s). */
    val tempsSurvolS: Int get() = profil?.let { p -> (p.aDistance(p.total * avanceSurvol).tS - p.points.first().tS).toInt() } ?: 0

    /** Les photos de la séance, placées ; les vignettes sont décodées par [decode] (null : illisible). */
    suspend fun chargePhotos(source: PhotosSeance, decode: (ByteArray) -> ImageBitmap?) {
        val p = profil ?: return
        val l = runCatching { source.liste(seance.id) }.getOrDefault(emptyList())
        photos = l.mapNotNull { Placement.photo(it, p, seance.debut) }
        for (ph in photos) {
            val o = runCatching { source.octets(ph.photo.id) }.getOrNull() ?: continue
            decode(o)?.let { vignettes[ph.photo.id] = it }
        }
    }

    /** Ouvre « Tous mes passages » pour [sportPassages] sur la [periode] ; les tracés arrivent par [lire]. */
    suspend fun ouvrePassages(sportPassages: String = passages?.sport ?: activite, periode: PeriodePassages = passages?.periode ?: PeriodePassages.DouzeMois,
                              lire: suspend (String, Int) -> List<List<PointGeo>>) {
        arreteSurvol(); feuille = FeuilleSport.Aucune
        passages = Passages(sportPassages, periode)
        val r = runCatching { lire(sportPassages, periode.jours) }
        val courant = passages ?: return
        if (courant.sport != sportPassages || courant.periode != periode) return
        passages = r.fold(
            { t -> courant.copy(traces = t, cases = GrilleChaleur.de(t)) },
            { courant.copy(traces = emptyList(), probleme = "Les passages n'ont pas pu être lus : le site ne répond pas.") },
        )
    }

    fun fermePassages() { passages = null }

    /** « Mes autres passages » (option) : la chaleur des sorties du même sport sur 12 mois, sous le tracé, discrète. */
    var autresPassages by mutableStateOf<List<CaseChaleur>>(emptyList())
        private set

    /** Lit les autres passages une fois, quand l'option est allumée. */
    suspend fun chargeAutres(lire: suspend (String, Int) -> List<List<PointGeo>>) {
        if (!options.passages || autresPassages.isNotEmpty()) return
        autresPassages = runCatching { GrilleChaleur.de(lire(activite, PeriodePassages.DouzeMois.jours)) }.getOrDefault(emptyList())
    }

    /** Les cases de chaleur à dessiner : « Tous mes passages » ouvert, sinon les autres passages si l'option est allumée. */
    val casesVisibles: List<CaseChaleur> get() = passages?.cases ?: if (options.passages) autresPassages else emptyList()

    /** « Retour » : ferme d'abord ce qui est ouvert ; faux s'il n'y avait rien (la carte se ferme alors). */
    fun retour(): Boolean = when {
        photoOuverte != null -> { photoOuverte = null; true }
        feuille != FeuilleSport.Aucune -> { feuille = FeuilleSport.Aucune; true }
        survolActif -> { arreteSurvol(); true }
        passages != null -> { passages = null; true }
        portionChoisie != null -> { portionChoisie = null; true }
        repere != null -> { repere = null; true }
        else -> false
    }

    companion object {
        /** Les sports proposés dans « Tous mes passages » (planche 2, écran 6), celui de la séance en tête. */
        fun sportsPassages(activite: String): List<String> = (listOf(activite) + listOf("course", "marche", "velo", "randonnee")).distinct()
    }
}
