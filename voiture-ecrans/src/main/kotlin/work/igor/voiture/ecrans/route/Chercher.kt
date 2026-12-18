package work.igor.voiture.ecrans.route

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import work.igor.commun.guidage.GesteTrajet
import work.igor.voiture.ecrans.BoutonPicto
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.guidage.Boutons
import work.igor.voiture.guidage.LieuChoisi
import work.igor.voiture.guidage.LieuxRecents
import work.igor.commun.guidage.frise.Mots
import work.igor.voiture.guidage.SorteRecherche

/*
 * Croquis 68, écran 6a : Chercher une destination (inventaire n° 27 et 30). Plein écran : le champ, les résultats
 * près de la voiture, un clavier AZERTY dessiné par Igor (celui d'Android couvre la moitié de l'écran, ses touches
 * sont petites). Décision du 5 décembre (question 3) : le clavier à l'arrêt ; au-dessus de 5 km/h, la voix seule.
 *
 * La recherche elle-même passe par l'hôte (la porte geo signée du site, `car_search`) : il implémente
 * [ChercheurLieux]. Ici, aucun réseau.
 */

/** Un lieu trouvé ; [distanceM] : depuis la voiture, null si inconnue. */
data class LieuTrouve(val nom: String, val detail: String, val lat: Double, val lon: Double, val distanceM: Int? = null)

/** Ce que rend la porte geo : la réponse, ou une phrase à montrer telle quelle (hors ligne, refusé…). */
sealed interface ReponseGeo<out T> {
    data class Ok<T>(val valeur: T) : ReponseGeo<T>
    data class Refus(val phrase: String) : ReponseGeo<Nothing>
}

/**
 * Ce que l'hôte fournit : la recherche près de la voiture (`car_search`) et les stations (`car_nearby` croisé avec
 * `car_fuel`), par la porte geo du site. Jamais d'exception : un échec est un [ReponseGeo.Refus].
 */
interface ChercheurLieux {
    suspend fun lieux(texte: String): ReponseGeo<List<LieuTrouve>>
    suspend fun stations(carburant: Carburant): ReponseGeo<PrixStations>
}

enum class Saisie { Clavier, Voix }

object ReglesChercher {
    /** Au-dessus, la voix seule. */
    const val CLAVIER_MAX_KMH = 5.0
    /** Le clavier ne revient que presque arrêté : pas de va-et-vient autour de 5 km/h. */
    const val RETOUR_CLAVIER_KMH = 3.0
    const val MIN_CARACTERES = 2
    const val MAX_CARACTERES = 80
    const val MAX_RESULTATS = 8
    /** La pause de frappe avant de chercher. */
    const val PAUSE_MS = 450L
    const val INVITE = "Adresse, ville, lieu…"

    /**
     * Clavier ou voix, selon la vitesse (OBD, sinon GPS). Vitesse inconnue (aucune lecture) : on garde ce qui était,
     * et le clavier au départ, comme l'original.
     */
    fun saisie(avant: Saisie, vitesseKmh: Double?): Saisie {
        val v = vitesseKmh?.takeIf { it.isFinite() } ?: return avant
        return when (avant) {
            Saisie.Clavier -> if (v > CLAVIER_MAX_KMH) Saisie.Voix else Saisie.Clavier
            Saisie.Voix -> if (v <= RETOUR_CLAVIER_KMH) Saisie.Clavier else Saisie.Voix
        }
    }

    /** Le texte à demander : espaces resserrés, deux lettres au moins, 80 au plus ; null : rien à chercher. */
    fun aChercher(t: String): String? = t.replace(Regex("\\s+"), " ").trim().take(MAX_CARACTERES).trim().takeIf { it.length >= MIN_CARACTERES }

    /** « Y aller » ou « en étape » : une étape n'existe que guidé (sinon le lieu devient la destination). */
    fun geste(l: LieuTrouve, enEtape: Boolean, guide: Boolean): GesteTrajet =
        if (enEtape && guide) GesteTrajet.Etape(l.lat, l.lon, Boutons.nom(l.nom)) else GesteTrajet.Aller(l.lat, l.lon, Boutons.nom(l.nom))

    fun distance(m: Int?): String = if (m == null) "" else Mots.metres(m.toDouble())

    /**
     * L'historique sous la barre : tous les lieux déjà choisis tant que moins de deux lettres sont tapées, puis ceux
     * qui contiennent le texte (accents et majuscules ignorés). Ils se choisissent comme un résultat.
     */
    fun historique(texte: String, lieux: List<LieuChoisi>): List<LieuTrouve> =
        (if (aChercher(texte) == null) lieux else LieuxRecents.filtre(lieux, texte)).map { LieuTrouve(it.nom, it.detail, it.lat, it.lon) }
}

// ── Le clavier ─────────────────────────────────────────────────────────────────────────────────────────────────────

enum class PageClavier { Lettres, Accents, Chiffres }

sealed interface Touche {
    data class Lettre(val l: String) : Touche
    data object Majuscule : Touche
    data object Effacer : Touche
    data object Espace : Touche
    data object Valider : Touche
    data class Page(val page: PageClavier) : Touche
}

/** Le clavier AZERTY d'Igor : trois pages, une majuscule qui ne vaut qu'une lettre. */
class EtatClavier {
    var page by mutableStateOf(PageClavier.Lettres)
        private set
    var majuscule by mutableStateOf(false)
        private set

    fun rangees(): List<List<Touche>> {
        fun l(s: String) = s.split(' ').map { Touche.Lettre(it) }
        return when (page) {
            PageClavier.Lettres -> listOf(
                l("a z e r t y u i o p"), l("q s d f g h j k l m"),
                listOf(Touche.Majuscule) + l("w x c v b n ' -") + Touche.Effacer,
                listOf(Touche.Page(PageClavier.Chiffres), Touche.Page(PageClavier.Accents), Touche.Espace, Touche.Lettre(","), Touche.Valider),
            )
            PageClavier.Accents -> listOf(
                l("é è ê ë à â ù û ç ô"), l("î ï ö ü ä œ æ ÿ ' -"),
                listOf(Touche.Majuscule) + l(". / & ( ) ? !") + Touche.Effacer,
                listOf(Touche.Page(PageClavier.Chiffres), Touche.Page(PageClavier.Lettres), Touche.Espace, Touche.Lettre(","), Touche.Valider),
            )
            PageClavier.Chiffres -> listOf(
                l("1 2 3 4 5 6 7 8 9 0"), l("- / : ; ( ) & @ ' #"),
                l(". , ? ! + °") + Touche.Effacer,
                listOf(Touche.Page(PageClavier.Lettres), Touche.Page(PageClavier.Accents), Touche.Espace, Touche.Lettre(","), Touche.Valider),
            )
        }
    }

    /** Le texte après la touche (80 caractères au plus). */
    fun tape(texte: String, t: Touche): String = when (t) {
        is Touche.Lettre -> {
            val l = if (majuscule) t.l.uppercase() else t.l
            majuscule = false
            if (page == PageClavier.Accents) page = PageClavier.Lettres
            (texte + l).take(ReglesChercher.MAX_CARACTERES)
        }
        Touche.Majuscule -> { majuscule = !majuscule; texte }
        Touche.Effacer -> texte.dropLast(1)
        Touche.Espace -> if (texte.isEmpty() || texte.endsWith(" ")) texte else (texte + " ").take(ReglesChercher.MAX_CARACTERES)
        Touche.Valider -> texte
        is Touche.Page -> { page = t.page; texte }
    }
}

// ── L'état de la fenêtre ───────────────────────────────────────────────────────────────────────────────────────────

sealed interface Resultats {
    data object Repos : Resultats
    data object EnCours : Resultats
    data class Trouves(val lieux: List<LieuTrouve>) : Resultats
    data object Rien : Resultats
    data class Refus(val phrase: String) : Resultats
}

/** Ce que la fenêtre Chercher garde : le texte, le clavier, les résultats. L'hôte la crée à l'ouverture. */
class EtatChercher(val sorte: SorteRecherche = SorteRecherche.Destination) {
    var texte by mutableStateOf("")
    var resultats by mutableStateOf<Resultats>(Resultats.Repos)
    var saisie by mutableStateOf(Saisie.Clavier)
    /** « Chercher » touché : le clavier se range, les 8 résultats se voient ; un toucher sur le champ le rouvre. */
    var clavierRange by mutableStateOf(false)
    /** Change à chaque « Chercher » : la recherche part sans attendre la pause. */
    var relance by mutableIntStateOf(0)
    val clavier = EtatClavier()

    /** Demande le texte en cours ; une réponse arrivée après un changement du texte n'est pas montrée. */
    suspend fun cherche(ch: ChercheurLieux) {
        val q = ReglesChercher.aChercher(texte) ?: run { resultats = Resultats.Repos; return }
        resultats = Resultats.EnCours
        val r = ch.lieux(q)
        if (ReglesChercher.aChercher(texte) != q) return
        resultats = when (r) {
            is ReponseGeo.Refus -> Resultats.Refus(r.phrase)
            is ReponseGeo.Ok -> r.valeur.take(ReglesChercher.MAX_RESULTATS).let { if (it.isEmpty()) Resultats.Rien else Resultats.Trouves(it) }
        }
    }

    fun touche(t: Touche) {
        texte = clavier.tape(texte, t)
        if (t == Touche.Valider) { clavierRange = true; relance++ }
    }
}

// ── L'écran ────────────────────────────────────────────────────────────────────────────────────────────────────────

/**
 * La fenêtre Chercher, plein écran (ou dans la boîte que l'hôte lui donne). [vitesseKmh] : la vitesse lue (OBD,
 * sinon GPS) ; [guide] : guidé à l'instant (« Étape » proposé) ; [onGeste] : le geste à envoyer au téléphone par la
 * télécommande ; [onVoix] : ouvrir « Parler à Igor » ; [chercheur] : null dans les captures (rien n'est demandé).
 */
@Composable
fun Chercher(
    etat: EtatChercher, vitesseKmh: Double?, guide: Boolean,
    onGeste: (GesteTrajet) -> Unit, onVoix: () -> Unit, onFerme: () -> Unit,
    chercheur: ChercheurLieux? = null, modifier: Modifier = Modifier,
    historique: List<LieuChoisi> = emptyList(), onEffacer: (() -> Unit)? = null,
) {
    LaunchedEffect(vitesseKmh) { etat.saisie = ReglesChercher.saisie(etat.saisie, vitesseKmh) }
    if (chercheur != null) {
        LaunchedEffect(etat.texte, etat.relance) {
            if (etat.relance == 0 || !etat.clavierRange) delay(ReglesChercher.PAUSE_MS)
            etat.cherche(chercheur)
        }
    }
    val clavier = etat.saisie == Saisie.Clavier
    Column(modifier.fillMaxSize().background(Couleurs.fond).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().height(CIBLE), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            BoutonPicto("Fermer la recherche", Icone.Retour, onClick = onFerme)
            Champ(etat, clavier, Modifier.weight(1f).fillMaxHeight())
            BoutonMicro(onVoix)
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Liste(etat, clavier, guide, historique, onGeste, onEffacer)
        }
        when {
            !clavier -> VoixSeule(onVoix)
            !etat.clavierRange -> Clavier(etat)
        }
    }
}

/** Le micro à droite du champ : la voix d'Igor (« emmène-moi à … »). */
@Composable
internal fun BoutonMicro(onVoix: () -> Unit) {
    val forme = RoundedCornerShape(12.dp)
    Box(
        Modifier.width(CIBLE).fillMaxHeight().clip(forme).background(Couleurs.carte2).border(1.dp, Couleurs.rouge.copy(alpha = 0.55f), forme)
            .cible("Chercher à la voix", onClick = onVoix),
        contentAlignment = Alignment.Center,
    ) { PictoTrace(TracesRoute.MICRO, Couleurs.rouge, 24.dp) }
}

@Composable
private fun Champ(etat: EtatChercher, clavier: Boolean, modifier: Modifier) {
    val forme = RoundedCornerShape(14.dp)
    Row(
        modifier.clip(forme).background(Couleurs.carte).border(1.5.dp, if (clavier) Couleurs.cyan.copy(alpha = 0.7f) else Couleurs.trait, forme)
            .cible("Champ de recherche", clavier) { etat.clavierRange = false }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PictoTrace(TracesRoute.CHERCHER, Couleurs.pale, 22.dp)
        val vide = etat.texte.isEmpty()
        val invite = if (etat.sorte == SorteRecherche.Etape) "Ajouter une étape : adresse, lieu…" else ReglesChercher.INVITE
        Texte(
            if (vide) invite else etat.texte + if (clavier && !etat.clavierRange) "|" else "",
            22, if (vide) Couleurs.sourd else Couleurs.texte, lignes = 1, modifier = Modifier.padding(start = 12.dp).weight(1f),
        )
        Texte("près de la voiture", 14, Couleurs.sourd, lignes = 1)
    }
}

@Composable
private fun Liste(
    etat: EtatChercher, clavier: Boolean, guide: Boolean, historique: List<LieuChoisi>,
    onGeste: (GesteTrajet) -> Unit, onEffacer: (() -> Unit)?,
) {
    val deja = ReglesChercher.historique(etat.texte, historique)
    val tout = ReglesChercher.aChercher(etat.texte) == null
    // L'historique d'abord, puis les résultats autour de la voiture : une seule liste, qui défile.
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (deja.isNotEmpty()) {
            Titre("Déjà choisis")
            Grille(deja, etat.sorte, guide, onGeste, Icone.Horloge.trace)
            if (tout && onEffacer != null) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) {
                    PetitBouton("Effacer l'historique", Icone.Balai.trace, Couleurs.pale, onEffacer)
                }
            }
        }
        when (val r = etat.resultats) {
            is Resultats.Trouves -> {
                if (deja.isNotEmpty()) Titre("Autour de la voiture")
                Grille(r.lieux, etat.sorte, guide, onGeste, TracesRoute.LIEU)
            }
            Resultats.EnCours -> Message("Recherche près de la voiture…", Couleurs.pale)
            Resultats.Rien -> Message("Rien trouvé près de la voiture. Essayez un autre mot, ou la ville.", Couleurs.pale)
            is Resultats.Refus -> Message(r.phrase, Couleurs.ambre)
            Resultats.Repos -> when {
                !clavier -> Message("En roulant, la voix seulement : touchez le micro et dites « emmène-moi à … ».", Couleurs.sourd)
                deja.isEmpty() -> Message("Tapez au moins deux lettres : les lieux les plus proches de la voiture viennent d'abord.", Couleurs.sourd)
                else -> Unit
            }
        }
    }
}

@Composable
private fun Titre(t: String) = Texte(t, 14, Couleurs.sourd, lignes = 1, modifier = Modifier.padding(top = 10.dp, start = 6.dp, bottom = 2.dp))

@Composable
private fun Grille(lieux: List<LieuTrouve>, sorte: SorteRecherche, guide: Boolean, onGeste: (GesteTrajet) -> Unit, picto: String) {
    for (rang in lieux.chunked(2)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for (l in rang) Resultat(l, sorte, guide, onGeste, Modifier.weight(1f), picto)
            if (rang.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Message(t: String, k: Color) = Texte(t, 17, k, modifier = Modifier.padding(top = 14.dp, start = 6.dp), lignes = 3)

@Composable
private fun Resultat(l: LieuTrouve, sorte: SorteRecherche, guide: Boolean, onGeste: (GesteTrajet) -> Unit, modifier: Modifier, picto: String = TracesRoute.LIEU) {
    val enEtape = sorte != SorteRecherche.Destination
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).cible(if (enEtape && guide) "Étape : ${l.nom}" else "Y aller : ${l.nom}") { onGeste(ReglesChercher.geste(l, enEtape, guide)) }.padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PictoTrace(picto, Couleurs.cyan, 22.dp, Modifier.padding(start = 4.dp, end = 12.dp))
                Column(Modifier.weight(1f)) {
                    Texte(l.nom, 17, lignes = 1)
                    if (l.detail.isNotEmpty()) Texte(l.detail, 13, Couleurs.pale, lignes = 1)
                }
                Texte(ReglesChercher.distance(l.distanceM), 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 8.dp))
            }
            // Guidé : l'autre choix d'un toucher (en étape, ou y aller).
            if (guide) PetitBouton(if (enEtape) "Y aller" else "Étape", if (enEtape) Icone.Navigation.trace else TracesRoute.ETAPE) {
                onGeste(ReglesChercher.geste(l, !enEtape, true))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.trait))
    }
}

/** Un bouton compact (60 de côté au moins) : « Étape », « Y aller ». */
@Composable
internal fun PetitBouton(nom: String, trace: String, k: Color = Couleurs.cyan, onClick: () -> Unit) {
    val forme = RoundedCornerShape(12.dp)
    Row(
        Modifier.height(CIBLE).clip(forme).background(Couleurs.carte2).border(1.dp, Couleurs.trait, forme).cible(nom, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        PictoTrace(trace, k, 20.dp, Modifier.padding(end = 6.dp))
        Texte(nom, 15, lignes = 1)
    }
}

/** Au-dessus de 5 km/h : pas de clavier, la voix. */
@Composable
private fun VoixSeule(onVoix: () -> Unit) {
    val forme = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().height(110.dp).clip(forme).background(Couleurs.carte).border(1.dp, Couleurs.trait, forme).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PictoTrace(TracesRoute.MICRO, Couleurs.rouge, 40.dp)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Texte("En roulant, la voix seulement", 20)
            Texte("Le clavier revient à l'arrêt. Dites « Igor, emmène-moi à … ».", 15, Couleurs.pale, lignes = 2)
        }
        Row(
            Modifier.height(72.dp).clip(RoundedCornerShape(14.dp)).background(Couleurs.teinte(Couleurs.rouge, 0.2f))
                .border(1.dp, Couleurs.rouge.copy(alpha = 0.6f), RoundedCornerShape(14.dp)).cible("Parler à Igor", onClick = onVoix).padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PictoTrace(TracesRoute.MICRO, Couleurs.rouge, 26.dp, Modifier.padding(end = 10.dp))
            Texte("Parler à Igor", 19, poids = FontWeight.Medium, lignes = 1)
        }
    }
}

@Composable
private fun Clavier(etat: EtatChercher) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (rang in etat.clavier.rangees()) {
            Row(Modifier.fillMaxWidth().height(CIBLE), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (t in rang) Cle(t, etat) { etat.touche(t) }
            }
        }
    }
}

@Composable
private fun RowScope.Cle(t: Touche, etat: EtatChercher, onClick: () -> Unit) {
    val (mot, nom, largeur) = when (t) {
        is Touche.Lettre -> Triple(if (etat.clavier.majuscule) t.l.uppercase() else t.l, t.l, 1f)
        Touche.Majuscule -> Triple("", "Majuscule", 1.4f)
        Touche.Effacer -> Triple("", "Effacer", 1.4f)
        Touche.Espace -> Triple("espace", "Espace", 4f)
        Touche.Valider -> Triple("Chercher", "Chercher", 2.2f)
        is Touche.Page -> when (t.page) {
            PageClavier.Lettres -> Triple("abc", "Lettres", 1.4f)
            PageClavier.Accents -> Triple("é è à ç", "Accents", 1.4f)
            PageClavier.Chiffres -> Triple("123", "Chiffres", 1.4f)
        }
    }
    val valider = t == Touche.Valider
    val allumee = t == Touche.Majuscule && etat.clavier.majuscule
    val forme = RoundedCornerShape(10.dp)
    Box(
        Modifier.weight(largeur).fillMaxHeight().clip(forme)
            .background(if (valider) Couleurs.cyan else if (allumee) Couleurs.teinte(Couleurs.cyan, 0.3f) else Couleurs.carte2)
            .cible(nom, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when (t) {
            Touche.Majuscule -> PictoTrace(TracesRoute.MAJUSCULE, if (allumee) Couleurs.cyan else Couleurs.texte, 22.dp)
            Touche.Effacer -> PictoTrace(TracesRoute.EFFACER, Couleurs.texte, 22.dp)
            else -> Texte(mot, if (t is Touche.Lettre) 22 else 15, if (valider) Couleurs.fond else if (t == Touche.Espace) Couleurs.pale else Couleurs.texte,
                if (valider) FontWeight.Medium else FontWeight.Normal, lignes = 1, centre = true)
        }
    }
}
