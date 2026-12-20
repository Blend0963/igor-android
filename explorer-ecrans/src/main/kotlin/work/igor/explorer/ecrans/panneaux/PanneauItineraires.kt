package work.igor.explorer.ecrans.panneaux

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
        val pas = ItineraireTransports.frise(dt, destination?.nom ?: "Arrivée")
        var tout by remember(detail) { mutableStateOf(false) }
        FriseTransports(if (tout || pas.size <= PAS_COMPACTS + 1) pas else pas.take(PAS_COMPACTS))
        if (!tout && pas.size > PAS_COMPACTS + 1) {
            Row(Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { tout = true }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Texte("Tout le trajet · ${pas.size - PAS_COMPACTS} étapes de plus", Couleurs.accent, 14.sp, poids = FontWeight.Medium, lignes = 1)
                Picto("chevron-down", Couleurs.accent, 18.dp)
            }
        }
        return
    }
    ModesDeTrajet(mode) { m -> it.changeMode(m) }
    Spacer(Modifier.height(12.dp))
    when {
        enCours && choix.isEmpty() -> Texte("Calcul des itinéraires…", Couleurs.pale, 15.sp, Modifier.padding(vertical = 18.dp))
        erreur != null && choix.isEmpty() -> Texte(erreur!!, Couleurs.ambre, 15.sp, Modifier.padding(vertical = 18.dp))
    }
    // En transports (igor-geo 0.85) : les options du croquis 122 ; un igor-geo plus ancien garde les cartes d'avant.
    if (mode == ModeTrajet.TRANSPORTS && choix.any { c -> c.option.route.transports != null }) ListeTransports(choix, choisi, it::voirDetail)
    else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choix.forEachIndexed { i, c -> CarteChoix(c, i == choisi, mode) { it.choisis(i) } }
    }
    // Le départ compté, Annuler et Partir : fixés en bas de la feuille (PiedPanneauItineraires), jamais à faire défiler.
    if (mode == ModeTrajet.VOITURE) {
        Section("Éviter")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Evitement.entries.forEach { e -> Puce(e.puce.removePrefix("Éviter ").replaceFirstChar { c -> c.uppercase() }, null, e.cle in evites, Couleurs.ambre) { it.evite(e) } }
        }
        val etapes = destination?.etapes.orEmpty()
        Section("Étapes")
        etapes.forEachIndexed { i, e ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Picto("flag-variant", Couleurs.trajetEtape, 20.dp)
                Spacer(Modifier.width(10.dp))
                Texte(e.nom, Couleurs.texte, 15.sp, Modifier.weight(1f), lignes = 1)
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { it.retireEtape(i) }.semantics { contentDescription = "Retirer l'étape" },
                    contentAlignment = Alignment.Center) { Picto("delete-outline", Couleurs.pale, 20.dp) }
            }
        }
        if (etapes.size < 3) LigneChercherEtape { etat.chercherEtape() }
    }
}

/** « Chercher une étape » (12 décembre) : la recherche s'ouvre par-dessus ; l'appui long sur la carte marche toujours. */
@Composable
internal fun LigneChercherEtape(onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick)
        .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Picto("map-marker-plus", Couleurs.accent, 20.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Texte("Chercher une étape", Couleurs.accent, 15.sp, poids = FontWeight.Medium)
            Texte("ou un appui long sur la carte", Couleurs.pale, 13.sp)
        }
        Picto("magnify", Couleurs.accent, 20.dp)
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
    if (mode == ModeTrajet.TRANSPORTS && choix.any { c -> c.option.route.transports != null }) {
        if (detail != null) PiedDetailTransports(onListe = { it.detail.value = null }, onDemarrer = it::partir)
        else PiedItineraires(partirPossible = true, departDans = null, onAnnuler = { etat.retour() }, onPartir = { it.voirDetail(choisi) }, libelle = "Voir le trajet")
        return
    }
    departDans?.let { n -> CompteARebours(n, choix.getOrNull(choisi)?.option?.libelle, it::attends) }
    PiedItineraires(partirPossible = choix.isNotEmpty(), departDans = departDans, onAnnuler = { etat.retour() }, onPartir = it::partir)
}

/**
 * Le départ automatique, compté (« Départ dans 8 s ») : toucher la pastille l'arrête (« Attendre »), la feuille reste
 * et « Partir » attend le doigt.
 */
@Composable
internal fun CompteARebours(secondes: Int, libelle: String?, onAttendre: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(forme).background(Couleurs.teinte(Couleurs.accent, 0.14f))
        .border(1.dp, Couleurs.accent.copy(alpha = .45f), forme).clickable(role = Role.Button, onClick = onAttendre)
        .semantics { contentDescription = "Départ dans $secondes secondes. Toucher pour attendre." }
        .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Picto("timer-sand", Couleurs.accent, 20.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Texte("Départ dans $secondes s", Couleurs.texte, 16.sp, poids = FontWeight.Medium, lignes = 1)
            libelle?.let { l -> Texte(l, Couleurs.pale, 13.sp, lignes = 1) }
        }
        Texte("Attendre", Couleurs.accent, 14.sp, poids = FontWeight.Medium)
    }
}

/** « Annuler » (retour à l'étape d'avant) et « Partir » ; pendant le compte, « Partir » montre les secondes. */
@Composable
internal fun PiedItineraires(partirPossible: Boolean, departDans: Int?, onAnnuler: () -> Unit, onPartir: () -> Unit, libelle: String = "Partir") {
    val forme = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(0.42f).height(54.dp).clip(forme).background(Couleurs.carte2).border(1.dp, Couleurs.trait, forme)
            .clickable(role = Role.Button, onClick = onAnnuler), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Texte("Annuler", Couleurs.texte, 17.sp, poids = FontWeight.Medium)
        }
        Row(Modifier.weight(1f).height(54.dp).clip(forme).background(if (partirPossible) Couleurs.accent else Couleurs.carte2)
            .clickable(enabled = partirPossible, role = Role.Button, onClick = onPartir),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            val c = if (partirPossible) Couleurs.accentEncre else Couleurs.sourd
            Picto("navigation-variant", c, 22.dp)
            Spacer(Modifier.width(8.dp))
            Texte(if (departDans != null) "$libelle · $departDans s" else libelle, c, 17.sp, poids = FontWeight.Medium)
        }
    }
}

/** Un choix : son nom, sa durée, sa distance et ses routes, ses puces, son coût. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarteChoix(c: ChoixVu, choisi: Boolean, mode: ModeTrajet, onClick: () -> Unit) {
    val forme = RoundedCornerShape(16.dp)
    val r = c.option.route
    Column(Modifier.fillMaxWidth().clip(forme).background(if (choisi) Couleurs.teinte(Couleurs.accent, 0.14f) else Couleurs.carte2)
        .border(1.dp, if (choisi) Couleurs.accent.copy(alpha = 0x99 / 255f) else Couleurs.trait, forme)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Texte(c.option.libelle, Couleurs.texte, 17.sp, Modifier.weight(1f), lignes = 1)
            Texte(Formats.duree(r.dureeS), if (choisi) Couleurs.accent else Couleurs.texte, 24.sp, poids = FontWeight.Light)
        }
        val routes = r.etapes.flatMap { e -> e.numeros }.distinct().take(3).joinToString(", ")
        Texte(listOf(Formats.distance(r.distanceM), routes).filter { s -> s.isNotEmpty() }.joinToString(" · "), Couleurs.pale, 13.sp, lignes = 1)
        if (mode == ModeTrajet.TRANSPORTS && r.correspondances.isNotEmpty()) Texte(Choix.libelleTransports(r), Couleurs.pale, 13.sp, lignes = 2)
        val puces = buildList {
            c.radars?.takeIf { n -> n > 0 }?.let { n -> add((if (n == 1) "1 radar" else "$n radars") to Couleurs.ambre) }
            if (c.bouchonsMin > 0) add("+${c.bouchonsMin} min de bouchons" to Couleurs.rouge)
            c.gazoleMin?.let { p -> add("gazole ${Choix.euros(p)} sur le trajet" to Couleurs.vert) }
            // Croquis 147 : sans prix de HERE, l'estimation du téléphone (« ≈ »).
            if (r.peages.isNotEmpty() || (r.peageEur ?: 0.0) > 0) {
                val c = Choix.cout(r, null)
                add("péage" + (c?.peage?.takeIf { e -> e > 0 }?.let { e -> " " + (if (c.estime) "≈ " else "") + Choix.euros(e) } ?: "") to Couleurs.violet)
            }
            if (r.zfe.isNotEmpty()) add("ZFE" to Couleurs.ambre)
            if (r.ferries.isNotEmpty()) add("ferry" to Couleurs.bleu)
            c.meteo?.let { m -> add(m to if (c.meteoMauvaise) Couleurs.cyan else Couleurs.pale) }
        }
        if (puces.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            puces.forEach { (t, k) -> Petite(t, k) }
        }
        c.texteCout?.let { t -> Texte(t, Couleurs.pale, 13.sp, Modifier.padding(top = 8.dp), lignes = 2) }
    }
}

@Composable
private fun Petite(t: String, k: Color) =
    Texte(t, k, 12.sp, Modifier.clip(RoundedCornerShape(8.dp)).background(Couleurs.teinte(k, 0.16f)).padding(horizontal = 8.dp, vertical = 3.dp), lignes = 1)

/** Une puce qu'on allume (mode, évitement). */
@Composable
internal fun Puce(nom: String, picto: String?, allume: Boolean, k: Color, onClick: () -> Unit) {
    val forme = RoundedCornerShape(18.dp)
    Row(Modifier.height(36.dp).clip(forme).background(if (allume) Couleurs.teinte(k, 0.22f) else Couleurs.carte2)
        .border(1.dp, if (allume) k.copy(alpha = .6f) else Couleurs.trait, forme).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        picto?.let { Picto(it, if (allume) k else Couleurs.pale, 18.dp); Spacer(Modifier.width(6.dp)) }
        Texte(nom, if (allume) Couleurs.texte else Couleurs.pale, 14.sp, lignes = 1)
    }
}

/** Les pas de la frise montrés dans le détail avant « Tout le trajet » (croquis 122, écran 3 : jusqu'à la première correspondance). */
private const val PAS_COMPACTS = 4
