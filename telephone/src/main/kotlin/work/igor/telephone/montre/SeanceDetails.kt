package work.igor.telephone.montre

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.Formats
import work.igor.commun.montre.PointTrace
import work.igor.commun.montre.SeanceResume
import work.igor.commun.montre.titre
import work.igor.connect.contrat.Seance
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.Champ
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/*
 * Les détails d'une séance (demandes 9 et 10 du 10 décembre 2026) : la dernière sortie en grand en tête de Sport (on
 * la touche : la carte Sport s'ouvre sur son tracé), le filtre par catégorie, « Renommer » (un nom et une catégorie, gardés
 * par le site) et tous les chiffres de la séance.
 */

/** Les catégories des séances de la liste, dans l'ordre de la liste fixe. */
internal fun categoriesPresentes(l: List<SeanceResume>): List<Categorie> = l.map { it.categorie }.toSet().let { p -> Categorie.entries.filter { it in p } }

/** La sortie la plus récente qui a un tracé (l'aperçu du site) ; null sans aucune. */
internal fun derniereSortie(l: List<SeanceResume>): SeanceResume? = l.filter { it.apercu.size >= 2 }.maxByOrNull { it.debut }

/**
 * Le nom de la catégorie quand il ajoute quelque chose au titre (« Tour du lac » · Course) ; null s'il le répète
 * (« Course à pied », « Natation en piscine ») ou si c'est « Autre » sans nom choisi (le titre dit déjà le type).
 */
internal fun categorieEnPlus(s: SeanceResume): String? = s.categorie.nom.takeIf {
    !s.titre().startsWith(it, ignoreCase = true) && !(s.categorie == Categorie.Autre && s.nom == null)
}

/** La couleur d'une catégorie (miniatures, puces) : la palette d'Igor. */
internal fun couleurCategorie(c: Categorie): Color = when (c) {
    Categorie.Velo -> IgorColors.cyan
    Categorie.Randonnee, Categorie.Marche -> vertSante
    Categorie.Natation -> bleu
    Categorie.Musculation -> violet
    Categorie.Course, Categorie.Autre -> IgorColors.ambre
}

/**
 * Tous les chiffres d'une séance, dans l'ordre de lecture : ceux que la montre a mesurés, rien d'inventé (une mesure
 * absente n'a pas de ligne).
 */
internal fun tousLesChiffres(s: Seance, r: SeanceResume, zone: ZoneId): List<Pair<String, String>> = buildList {
    fun h(t: Long) = Instant.ofEpochMilli(t).atZone(zone).let { "%02d:%02d".format(it.hour, it.minute) }
    add("départ" to h(s.debut))
    add("arrivée" to h(s.debut + s.dureeS * 1000L))
    add("durée" to Formats.duree(s.dureeS))
    val d = s.distanceM?.takeIf { it >= 100 }
    if (d != null) {
        add("distance" to "${Formats.km(d)} km")
        (r.allureMoyS?.let(Formats::duree) ?: Formats.allure(d, s.dureeS))?.let { add("allure moyenne" to "$it /km") }
        if (s.dureeS > 0) add("vitesse moyenne" to "${String.format(Locale.FRANCE, "%.1f", d / s.dureeS * 3.6)} km/h")
    }
    s.dPlus?.takeIf { it > 0 }?.let { add("montée" to "+${Formats.entier(it.toInt())} m") }
    s.dMoins?.takeIf { it > 0 }?.let { add("descente" to "−${Formats.entier(it.toInt())} m") }
    s.poulsMoy?.let { add("pouls moyen" to "$it bpm") }
    s.poulsMax?.let { add("pouls maximum" to "$it bpm") }
    s.cadenceMoy?.let { add("cadence" to "$it pas/min") }
    s.calories?.let { add("calories" to "${Formats.entier(it)} kcal") }
    if (s.tours.isNotEmpty()) add("tours" to s.tours.size.toString())
    // Ce que la montre a calculé (croquis 145) : « — » quand elle ne l'a pas donné, aucune ligne pour une séance qui
    // n'en porte rien (séance d'avant, import).
    if (listOf(s.teAerobie, s.teAnaerobie, s.vo2max, s.recuperationH).any { it != null }) {
        fun un(v: Double?) = v?.let { String.format(Locale.FRANCE, "%.1f", it) } ?: "—"
        add("Training Effect aérobie" to un(s.teAerobie))
        add("Training Effect anaérobie" to un(s.teAnaerobie))
        add("récupération" to (s.recuperationH?.let { "$it h" } ?: "—"))
        add("VO2max" to un(s.vo2max))
    }
}

/** La dernière sortie en grand (demande 10) : son tracé, son titre ; on la touche pour l'ouvrir sur la carte Sport (croquis 95). */
@Composable
internal fun ApercuSortie(s: SeanceResume, maintenant: Long, zone: ZoneId, versCarte: Boolean, onClick: () -> Unit) {
    Tuile("Dernière sortie", Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth(), onClick = onClick,
        droite = if (versCarte) "voir sur la carte ›" else "ouvrir ›") {
        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)).background(IgorColors.carte2)) {
            TraceDessinee(s.apercu.mapIndexed { i, g -> PointTrace(i, g.lat, g.lon, i.toDouble() / (s.apercu.size - 1)) }, emptyList(),
                Modifier.fillMaxSize().padding(6.dp), epaisseur = 3.5.dp, unie = couleurCategorie(s.categorie))
        }
        Text(s.titre(), style = txt.copy(fontSize = 17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Sous(listOfNotNull(quand(s.debut, maintenant, zone), s.distanceM?.takeIf { it >= 100 }?.let { "${Formats.km(it)} km" }, Formats.duree(s.dureeS),
            s.dPlus?.takeIf { it > 0 }?.let { "+${Formats.entier(it.toInt())} m" }).joinToString(" · "))
    }
}

/** Une puce de choix (catégorie). */
@Composable
internal fun Puce(t: String, oui: Boolean, couleur: Color = IgorColors.cyan, onClick: () -> Unit) {
    Text(t, style = txt.copy(fontSize = 13.sp, color = if (oui) couleur else IgorColors.pale),
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (oui) couleur.copy(alpha = 0.14f) else IgorColors.carte2)
            .clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp))
}

/** Le filtre des séances par catégorie : « Toutes » puis les catégories présentes (rien s'il n'y en a qu'une). */
@Composable
internal fun FiltreCategories(presentes: List<Categorie>, choisie: Categorie?, onChoix: (Categorie?) -> Unit) {
    if (presentes.size < 2 && choisie == null) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Puce("Toutes", choisie == null) { onChoix(null) }
        presentes.forEach { c -> Puce(c.nom, c == choisie, couleurCategorie(c)) { onChoix(if (c == choisie) null else c) } }
    }
}

/** Tous les chiffres de la séance, deux colonnes. */
@Composable
internal fun TuileTousLesChiffres(lignes: List<Pair<String, String>>) {
    Tuile("Tous les chiffres", Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
        lignes.forEach { (t, v) ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(t, style = txt.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
                Text(v, style = txt.copy(fontSize = 14.sp))
            }
        }
    }
}

/**
 * Renommer une séance et la ranger (demande 9) : un nom (vide : le titre redevient celui du sport) et une catégorie
 * de la liste fixe. [probleme] : la phrase quand le site n'a pas pu le garder.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RenommerVue(s: SeanceResume, onGarder: (String?, Categorie) -> Unit, onAnnuler: () -> Unit, probleme: String? = null, enCours: Boolean = false) {
    var nom by rememberSaveable(s.id) { mutableStateOf(s.nom.orEmpty()) }
    var categorie by rememberSaveable(s.id) { mutableStateOf(s.categorie) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        TitrePage("Renommer", onAnnuler)
        Text("Nom", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(start = 18.dp, top = 8.dp, bottom = 6.dp))
        Box(Modifier.padding(horizontal = 16.dp)) {
            Champ(nom, { v -> nom = if (v.codePointCount(0, v.length) > Categorie.NOM_MAX) v.substring(0, v.offsetByCodePoints(0, Categorie.NOM_MAX)) else v }, Formats.sport(s.sport))
        }
        Text("Laissez vide pour reprendre « ${Formats.sport(s.sport)} ». ${Categorie.NOM_MAX} caractères au plus.",
            style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
        Text("Catégorie", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(start = 18.dp, top = 16.dp, bottom = 6.dp))
        FlowRow(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Categorie.entries.forEach { c -> Puce(c.nom, c == categorie, couleurCategorie(c)) { categorie = c } }
        }
        probleme?.let { Text(it, style = txt.copy(fontSize = 14.sp, color = IgorColors.ambre), modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Bouton("Annuler", onAnnuler, Modifier.weight(1f))
            Bouton(if (enCours) "Envoi…" else "Garder", { onGarder(Categorie.nettoyerNom(nom), categorie) }, Modifier.weight(1f), SorteBouton.PRINCIPAL, actif = !enCours)
        }
    }
}
