package work.igor.explorer.ecrans.panneaux

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import work.igor.theme.verre
import work.igor.explorer.ecrans.ui.*
import work.igor.theme.Teintes
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.guidage.Choix
import work.igor.commun.explorer.guidage.DepartTrajet
import work.igor.commun.explorer.guidage.Evitement
import work.igor.commun.explorer.guidage.ItineraireTransports
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.explorer.ecrans.etat.chercherEtape
import work.igor.explorer.ecrans.etat.ChoixVu
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Texte

/**
 * Le choix de l'itinéraire (croquis 59, image 6 ; croquis 122 en transports) : les modes, deux ou trois choix (le choisi en bleu) avec leurs puces
 * (radars, bouchons, gazole, péage, ZFE, météo) et leur coût, puis les évitements et les étapes ; le départ compté, « Annuler » et « Partir » restent en bas
 * (PiedPanneauItineraires).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PanneauItineraires(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val it = etat.itineraires
    val mode by it.mode.collectAsState()
    val choix by it.choix.collectAsState()
    val choisi by it.choisi.collectAsState()
    val enCours by it.enCours.collectAsState()
    val erreur by it.erreur.collectAsState()
    val evites by it.evites.collectAsState()
    val destination by it.destination.collectAsState()

    val detail by it.detail.collectAsState()
    // Le détail d'une option en transports (croquis 122, écrans 3 et 4) : son en-tête et la frise du trajet.
    val ouverte = detail?.let { i -> choix.getOrNull(i) }
    val dt = ouverte?.option?.route?.transports
    if (mode == ModeTrajet.TRANSPORTS && ouverte != null && dt != null) {
        EnTeteDetailTransports(ouverte.option.route, dt)
        // La frise compacte (croquis 122, écran 3) : les premiers pas, la carte reste visible ; « Tout le trajet » déplie le reste.
        val pas = ItineraireTransports.frise(dt, destination?.nom ?: "Arrivée", depart = it.depart.collectAsState().value?.nom ?: DepartTrajet.VOTRE_POSITION)
        var tout by remember(detail) { mutableStateOf(false) }
        FriseTransports(if (tout || pas.size <= PAS_COMPACTS + 1) pas else pas.take(PAS_COMPACTS))
        if (!tout && pas.size > PAS_COMPACTS + 1) {
            // Croquis 172, « e-tout » : aligné sous les noms des arrêts, en clair.
            // 17 dp de haut dans la mise en page, 2 dp sous le dernier arrêt ; la cible du toucher (36 dp) déborde.
            Row(Modifier.padding(start = 20.dp, top = 2.dp, bottom = 1.dp).deborde(9.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { tout = true }.heightIn(min = 36.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Texte("Tout le trajet · ${pas.size - PAS_COMPACTS} étapes de plus", Couleurs.texte, 13.5.sp, poids = FontWeight.Medium, lignes = 1)
                Picto("chevron-down", Couleurs.texte, 14.dp)
            }
        }
        return
    }
    // « Voir le trajet » (croquis 180) : le choix retenu seul, la carte montre le reste.
    if (it.regarde.collectAsState().value && ouverte == null) { choix.getOrNull(choisi)?.let { c -> CarteChoix(c, true, mode) { it.regarde.value = false } }; return }
    ModesDeTrajet(mode, 56.dp) { m -> it.changeMode(m) }
    when {
        enCours && choix.isEmpty() -> Texte("Calcul des itinéraires…", Couleurs.pale, 15.sp, Modifier.padding(vertical = 18.dp))
        erreur != null && choix.isEmpty() -> Texte(erreur!!, Couleurs.ambre, 15.sp, Modifier.padding(vertical = 18.dp))
    }
    // En transports (igor-geo 0.85) : les options du croquis 122 ; un igor-geo plus ancien garde les cartes d'avant.
    if (mode == ModeTrajet.TRANSPORTS && choix.any { c -> c.option.route.transports != null }) ListeTransports(choix, choisi, it::voirDetail)
    else Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choix.forEachIndexed { i, c -> CarteChoix(c, i == choisi, mode) { it.choisis(i) } }
    }
    // Le départ compté, Annuler et Partir : fixés en bas de la feuille (PiedPanneauItineraires), jamais à faire défiler.
    if (mode == ModeTrajet.VOITURE) {
        // Croquis 175 : 12 dp sous les cartes, 9 dp au-dessus des puces (dont 3 de leur cible tactile).
        Section("Éviter", haut = 12.dp, bas = 6.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Evitement.entries.forEach { e -> Puce(e.puce.removePrefix("Éviter ").replaceFirstChar { c -> c.uppercase() }, null, e.cle in evites, Couleurs.ambre) { it.evite(e) } }
        }
        val etapes = destination?.etapes.orEmpty()
        if (etapes.isEmpty()) Section("Étapes") else ListeEtapes(etapes, it)
        if (etapes.size < 3) LigneChercherEtape { etat.chercherEtape() }
    }
}

/** « Chercher une étape » (12 décembre) : la recherche s'ouvre par-dessus ; l'appui long sur la carte marche toujours. */
@Composable
internal fun LigneChercherEtape(onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick)
        .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Picto("map-marker-plus", Couleurs.pale, 21.dp)
        Spacer(Modifier.width(13.dp))
        NomEtDetail("Chercher une étape", "ou un appui long sur la carte", Modifier.weight(1f))
        Picto("magnify", Couleurs.pale, 18.dp)
    }
}

/**
 * Le pied de la feuille des itinéraires (Feuille, `pied`, hors du défilement) : le départ compté, puis « Annuler » et
 * « Partir ». Fixé en bas : visible sans défiler en 1024 × 600 comme en 1280 × 720, quel que soit le nombre de choix.
 */
@Composable
fun PiedPanneauItineraires(etat: ExplorerEtat) {
    val it = etat.itineraires
    val choix by it.choix.collectAsState()
    val choisi by it.choisi.collectAsState()
    val departDans by it.departDans.collectAsState()
    val mode by it.mode.collectAsState()
    val detail by it.detail.collectAsState()
    // En transports (croquis 122) : la liste mène au détail d'une option, le détail à « Démarrer ».
    val depart by it.depart.collectAsState()
    val ici by etat.carte.position.collectAsState()
    // Le départ choisi (croquis 180) : la phrase dit pourquoi le GPS part ou non ; elle change toute seule en arrivant.
    val place = DepartTrajet.place(depart?.position, ici?.point)
    val peutPartir = DepartTrajet.peutPartir(place)
    val phrase = DepartTrajet.phrase(place)?.takeIf { choix.isNotEmpty() }
    if (mode == ModeTrajet.TRANSPORTS && choix.any { c -> c.option.route.transports != null }) {
        phrase?.let { p -> PhraseDepart(p) }
        if (detail != null && !peutPartir) Bouton("Options", Modifier.fillMaxWidth()) { it.detail.value = null }
        else if (detail != null) PiedDetailTransports(onListe = { it.detail.value = null }, onDemarrer = it::partir)
        else PiedItineraires(partirPossible = true, departDans = null, onAnnuler = { etat.retour() }, onPartir = { it.voirDetail(choisi) }, libelle = "Voir le trajet")
        return
    }
    phrase?.let { p -> PhraseDepart(p) }
    if (it.regarde.collectAsState().value && !peutPartir) { Bouton("Les itinéraires", Modifier.fillMaxWidth()) { it.regarde.value = false }; return }
    departDans?.let { n -> CompteARebours(n, choix.getOrNull(choisi)?.option?.libelle, it::attends) }
    PiedItineraires(partirPossible = choix.isNotEmpty(), departDans = departDans, onAnnuler = { etat.retour() }, onPartir = if (peutPartir) it::partir else it::regarder,
        libelle = if (peutPartir) "Partir" else "Voir le trajet")
}

/**
 * Le départ automatique, compté (« Départ dans 8 s ») : toucher la pastille l'arrête (« Attendre »), la feuille reste
 * et « Partir » attend le doigt.
 */
@Composable
internal fun CompteARebours(secondes: Int, libelle: String?, onAttendre: () -> Unit) {
    // Croquis 172, « e-cr » : une pastille ambre (le départ est « actif »), et un filet qui se vide avec les secondes.
    val forme = RoundedCornerShape(18.dp)
    val ambre = Couleurs.ambre
    val total = remember { secondes.coerceAtLeast(1) }
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).height(54.dp).clip(forme).background(ambre.copy(alpha = 0.10f))
        .border(1.dp, ambre.copy(alpha = 0.34f), forme).clickable(role = Role.Button, onClick = onAttendre)
        .semantics { contentDescription = "Départ dans $secondes secondes. Toucher pour attendre." }
        .drawBehind { drawRect(ambre, Offset(0f, size.height - 3.dp.toPx()), Size(size.width * (secondes.toFloat() / total).coerceIn(0f, 1f), 3.dp.toPx())) }
        .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Picto("timer-sand", ambre, 21.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // Mesuré contre le croquis 175 (« e-cr ») : la phrase 2 dp plus haut, le nom du choix 1 dp plus bas.
            Row(Modifier.offset(y = (-2).dp), verticalAlignment = Alignment.Bottom) {
                Texte("Départ dans ", Couleurs.texte, 15.sp, Modifier.alignByBaseline(), FontWeight.Medium, lignes = 1)
                Chiffres("$secondes", ambre, 16.sp, Modifier.alignByBaseline())
                Texte(" s", Couleurs.texte, 15.sp, Modifier.alignByBaseline(), FontWeight.Medium, lignes = 1)
            }
            libelle?.let { l -> Texte(l, Couleurs.pale, 12.5.sp, Modifier.offset(y = 1.dp), lignes = 1) }
        }
        Texte("Attendre", Couleurs.texte, 14.sp, poids = FontWeight.Medium)
    }
}

/** « Annuler » (retour à l'étape d'avant) et « Partir » ; pendant le compte, « Partir » montre les secondes. */
@Composable
internal fun PiedItineraires(partirPossible: Boolean, departDans: Int?, onAnnuler: () -> Unit, onPartir: () -> Unit, libelle: String = "Partir") {
    // Croquis 172, « e-bts » : « Annuler » neutre, « Partir » est LE bouton plein (ambre) de l'écran.
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Bouton("Annuler", Modifier.widthIn(min = 100.3.dp), onClick = onAnnuler)   // la largeur du croquis (« e-b », 100,3 dp)
        val texte = if (departDans != null) "$libelle · $departDans s" else libelle
        if (partirPossible) Bouton(texte, Modifier.weight(1f), "directions", plein = true, onClick = onPartir)
        else Row(Modifier.weight(1f).height(54.dp).verre(27.dp, matiere = Couleurs.matiere),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            Picto("directions", Couleurs.sourd, 20.dp)
            Texte(texte, Couleurs.sourd, 16.sp, poids = FontWeight.Medium)
        }
    }
}

/** Un choix : son nom, sa durée, sa distance et ses routes, ses puces, son coût. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarteChoix(c: ChoixVu, choisi: Boolean, mode: ModeTrajet, onClick: () -> Unit) {
    // Croquis 172, « e-rt » : du verre, coins de 20 ; le choix retenu s'éclaire. Les minutes en grand Rubik.
    val r = c.option.route
    Column(Modifier.fillMaxWidth().tuile(choisi, 20.dp, voile = 0.09f).clickable(role = Role.Button, onClick = onClick)
        .semantics { selected = choisi }.padding(horizontal = 15.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Texte(c.option.libelle, Couleurs.texte, 16.sp, poids = FontWeight.Medium, lignes = 1, hauteurLigne = 19.2.sp)
                val routes = r.etapes.flatMap { e -> e.numeros }.distinct().take(3).joinToString(", ")
                Chiffres(listOf(Formats.distance(r.distanceM), routes).filter { s -> s.isNotEmpty() }.joinToString(" · "), Couleurs.pale, 12.5.sp, Modifier.padding(top = 3.dp).ligneDe(15.dp))
            }
            Mesure(Formats.duree(r.dureeS), 30.sp)
        }
        if (mode == ModeTrajet.TRANSPORTS && r.correspondances.isNotEmpty()) Texte(Choix.libelleTransports(r), Couleurs.pale, 12.5.sp, lignes = 2)
        // Les puces gardent leur sens : ambre = radar (à surveiller), rouge = bouchons, bleu = pluie, vert = prix.
        val puces = buildList {
            c.radars?.takeIf { n -> n > 0 }?.let { n -> add((if (n == 1) "1 radar" else "$n radars") to TonPuce.AMBRE) }
            if (c.bouchonsMin > 0) add("+${c.bouchonsMin} min de bouchons" to TonPuce.ROUGE)
            c.meteo?.let { m -> add(m to if (c.meteoMauvaise) TonPuce.BLEU else TonPuce.NEUTRE) }
            c.gazoleMin?.let { p -> add("gazole ${Choix.euros(p)} sur le trajet" to TonPuce.VERT) }
            // Croquis 147 : sans prix de HERE, l'estimation du téléphone (« ≈ »).
            if (r.peages.isNotEmpty() || (r.peageEur ?: 0.0) > 0) {
                val c = Choix.cout(r, null)
                add("péage" + (c?.peage?.takeIf { e -> e > 0 }?.let { e -> " " + (if (c.estime) "≈ " else "") + Choix.euros(e) } ?: "") to TonPuce.NEUTRE)
            }
            if (r.zfe.isNotEmpty()) add("ZFE" to TonPuce.AMBRE)
            if (r.ferries.isNotEmpty()) add("ferry" to TonPuce.NEUTRE)
        }
        if (puces.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            puces.forEach { (t, k) -> PuceEtat(t, k, petite = true) }
        }
        c.texteCout?.let { t -> Texte(t, Couleurs.pale, 12.5.sp, Modifier.padding(top = 7.dp), lignes = 2, hauteurLigne = 16.sp) }
    }
}

/**
 * Une puce qu'on allume (croquis 172, « e-p ») : un choix parmi d'autres (un tri, un genre : [k] est la couleur des
 * actions) devient une puce pleine et claire ; un réglage allumé (un évitement, un carburant) prend sa couleur d'état.
 */
@Composable
internal fun Puce(nom: String, picto: String?, allume: Boolean, k: Color, onClick: () -> Unit) {
    val ton = when {
        !allume -> TonPuce.NEUTRE
        k == Couleurs.accent -> TonPuce.CHOISIE
        k == Couleurs.vert -> TonPuce.VERT
        else -> TonPuce.AMBRE
    }
    // 30 dp de haut comme sur le croquis ; la cible tactile reste de 48 dp (le toucher déborde au-dessus et au-dessous).
    Box(Modifier.heightIn(min = 36.dp).semantics { selected = allume }, contentAlignment = Alignment.Center) { PuceEtat(nom, ton, picto = picto, onClick = onClick) }
}

/** Les pas de la frise montrés dans le détail avant « Tout le trajet » (croquis 122, écran 3 : jusqu'à la première correspondance). */
private const val PAS_COMPACTS = 4
