package work.igor.voiture.ecrans.lanceurs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.ApplicationVue
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Entete
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Section
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.ecrans.route.ClavierIgor
import work.igor.voiture.ecrans.route.EtatClavier
import work.igor.voiture.ecrans.route.PictoTrace
import work.igor.voiture.ecrans.route.Touche

/*
 * Réglages → Lanceurs du bas (croquis 68, écran 8) : la barre telle qu'elle sera (Parler à Igor fixe, six places,
 * Plus), une place choisie avec Avancer, Reculer, Retirer, et dessous les écrans d'Igor et les applications de
 * l'autoradio, filtrés par genre, chacun avec le pictogramme de son genre (aucun logo). Coche verte : déjà dans la
 * barre. Remplacer : la place choisie, puis un toucher dans la liste. Renommer (le clavier d'Igor) et Pictogramme (ceux
 * d'Igor, jamais un logo) changent ce que la rangée montre pour cette place ; « Rétablir » les remet.
 *
 * Fait pour la colonne de droite des réglages, qui défile : aucune hauteur imposée à l'ensemble, aucun poids vertical.
 * Réglable à l'arrêt seulement ([aLArret]).
 */

private const val TRACE_AVANCER = "M15.41,16.58L10.83,12L15.41,7.41L14,6L8,12L14,18L15.41,16.58Z"
private const val TRACE_RECULER = "M8.59,16.58L13.17,12L8.59,7.41L10,6L16,12L10,18L8.59,16.58Z"
private const val TRACE_AJOUTER = "M12,20C7.59,20 4,16.41 4,12C4,7.59 7.59,4 12,4C16.41,4 20,7.59 20,12C20,16.41 16.41,20 12,20M12,2A10,10 0 0,0 2,12A10,10 0 0,0 12,22A10,10 0 0,0 22,12A10,10 0 0,0 12,2M13,7H11V11H7V13H11V17H13V13H17V11H13V7Z"
private const val TRACE_RENOMMER = "M20.71,7.04C21.1,6.65 21.1,6 20.71,5.63L18.37,3.29C18,2.9 17.35,2.9 16.96,3.29L15.12,5.12L18.87,8.87M3,17.25V21H6.75L17.81,9.93L14.06,6.18L3,17.25Z"
private const val TRACE_ORIGINE = "M12.5,8C9.85,8 7.45,9 5.6,10.6L2,7V16H11L7.38,12.38C8.77,11.22 10.54,10.5 12.5,10.5C16.04,10.5 19.05,12.81 20.1,16L22.47,15.22C21.08,11.03 17.15,8 12.5,8Z"
private const val TRACE_DANS = "M12 2C6.5 2 2 6.5 2 12S6.5 22 12 22 22 17.5 22 12 17.5 2 12 2M10 17L5 12L6.41 10.59L10 14.17L17.59 6.58L19 8L10 17Z"

/** Ce que l'écran garde le temps du réglage : la place choisie et le filtre. */
class EtatReglageLanceurs(choisie: Int? = null, filtre: FiltreLanceurs = FiltreLanceurs.Tous) {
    var choisie by mutableStateOf(choisie)
    var filtre by mutableStateOf(filtre)
    /** Ce qu'on change sur la place choisie (son nom, son pictogramme) ; null : rien. */
    var edition by mutableStateOf<EditionLanceur?>(null)
    /** Le nom en cours de saisie. */
    var nom by mutableStateOf("")
    val clavier = EtatClavier()

    fun choisit(i: Int?) { choisie = i; edition = null }

    fun renomme(depart: String) { nom = depart; edition = EditionLanceur.Nom }

    /** Une touche du clavier : le nom change ([PersoLanceur.NOM_MAX] au plus) ; « Valider » rend le nom à garder. */
    fun tape(t: Touche): String? {
        if (t == Touche.Valider) { edition = null; return nom }
        nom = clavier.tape(nom, t).take(PersoLanceur.NOM_MAX)
        return null
    }
}

enum class EditionLanceur { Nom, Picto }

/**
 * [barre] : la barre gardée (ou [BarreLanceurs.parDefaut]) ; [onChange] : la nouvelle barre, à garder par l'hôte
 * ([MemoireLanceurs.ecrit] de [BarreLanceurs.ecrit]).
 */
@Composable
fun ReglageLanceurs(
    barre: BarreLanceurs, applications: List<ApplicationVue>, onChange: (BarreLanceurs) -> Unit,
    aLArret: Boolean = true, etat: EtatReglageLanceurs = remember { EtatReglageLanceurs() }, modifier: Modifier = Modifier,
) {
    val choisie = etat.choisie?.takeIf { it in 0 until BarreLanceurs.PLACES && aLArret }
    Column(modifier.fillMaxWidth()) {
        Entete("Lanceurs du bas de Route", "Parler à Igor reste en premier, Plus en dernier ; six places entre les deux, qu'on peut laisser vides.", "8 places · réglable à l'arrêt")
        Row(Modifier.fillMaxWidth().height(88.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = Modifier.weight(1f).fillMaxHeight()
            TuileLanceur("Parler à Igor", null, m, oeil = true, detail = "fixe")
            for (i in 0 until BarreLanceurs.PLACES) {
                val v = barre.places[i]?.let { barre.vu(it, applications) }
                val toucher = { etat.choisit(if (choisie == i) null else i) }
                if (v == null) TuileLanceur("vide", null, m, actif = aLArret, choisie = choisie == i, vide = true, onClick = toucher)
                else TuileLanceur(v.nom, traceLanceur(v), m, actif = aLArret, choisie = choisie == i, onClick = toucher)
            }
            TuileLanceur("Plus", Icone.Plus.trace, m, detail = "fixe")
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(CIBLE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                !aLArret -> Texte("Réglable à l'arrêt : la barre reste telle quelle en roulant.", 15, Couleurs.ambre, lignes = 2)
                choisie == null -> Texte("Touchez une place pour l'avancer, la reculer, la vider ou la remplacer.", 15, Couleurs.pale, lignes = 2)
                else -> {
                    val nom = barre.places[choisie]?.let { barre.vu(it, applications)?.nom } ?: "Place ${choisie + 1} (vide)"
                    Texte("$nom :", 15, lignes = 1)
                    Action("Avancer", TRACE_AVANCER, actif = choisie > 0) { onChange(barre.avance(choisie)); etat.choisit(choisie - 1) }
                    Action("Reculer", TRACE_RECULER, actif = choisie < BarreLanceurs.PLACES - 1) { onChange(barre.recule(choisie)); etat.choisit(choisie + 1) }
                    Action("Retirer", Icone.Fermer.trace, Couleurs.rouge, actif = barre.places[choisie] != null) { onChange(barre.retire(choisie)); etat.edition = null }
                    Texte("Remplacer : touchez ci-dessous", 13, Couleurs.sourd, lignes = 2, modifier = Modifier.weight(1f).padding(start = 4.dp))
                }
            }
        }
        val lanceur = choisie?.let { barre.places[it] }
        if (choisie != null && lanceur != null) {
            val vu = barre.vu(lanceur, applications)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(CIBLE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Action("Renommer", TRACE_RENOMMER, Couleurs.cyan) { etat.renomme(vu?.nom.orEmpty()) }
                Action("Pictogramme", vu?.let(::traceLanceur) ?: Icone.Application.trace, Couleurs.cyan) { etat.edition = EditionLanceur.Picto }
                Action("Rétablir", TRACE_ORIGINE, actif = barre.perso[lanceur] != null) { onChange(barre.retablit(choisie)); etat.edition = null }
            }
            when (etat.edition) {
                EditionLanceur.Nom -> Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val forme = RoundedCornerShape(12.dp)
                    Row(
                        Modifier.fillMaxWidth().height(CIBLE).clip(forme).background(Couleurs.carte2).border(1.5.dp, Couleurs.cyan.copy(alpha = 0.7f), forme).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Texte(etat.nom + "|", 18, lignes = 1, modifier = Modifier.weight(1f))
                        Texte("${etat.nom.length}/${PersoLanceur.NOM_MAX} · vide : le nom d'origine", 12, Couleurs.sourd, lignes = 1)
                    }
                    ClavierIgor(etat.clavier, "Valider") { t -> etat.tape(t)?.let { onChange(barre.renomme(choisie, it)) } }
                }
                EditionLanceur.Picto -> Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (rang in PictoLanceur.entries.chunked(8)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (p in rang) {
                                val pris = barre.perso[lanceur]?.picto == p
                                val forme = RoundedCornerShape(12.dp)
                                Column(
                                    Modifier.weight(1f).height(64.dp).clip(forme).background(if (pris) Couleurs.teinte(Couleurs.cyan, 0.22f) else Couleurs.carte2)
                                        .border(1.dp, if (pris) Couleurs.cyan.copy(alpha = 0.7f) else Couleurs.trait, forme)
                                        .cible(p.nom) { onChange(barre.pictogramme(choisie, p)); etat.edition = null },
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                                ) {
                                    PictoTrace(p.trace, if (pris) Couleurs.cyan else Couleurs.pale, 24.dp)
                                    Texte(p.nom, 11, Couleurs.sourd, lignes = 1, centre = true)
                                }
                            }
                            repeat(8 - rang.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                null -> Unit
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Section("Écrans d'Igor et applications de l'autoradio", Modifier.padding(end = 10.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (f in Catalogue.filtres(applications)) Filtre(f.nom, f == etat.filtre) { etat.filtre = f }
        }
        val entrees = Catalogue.entrees(applications, etat.filtre)
        Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (rang in entrees.chunked(3)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (v in rang) Entree(v, barre.ou(v.lanceur) >= 0, aLArret, Modifier.weight(1f)) { onChange(barre.touche(v.lanceur, choisie)) }
                    repeat(3 - rang.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Action(nom: String, trace: String, k: Color = Couleurs.texte, actif: Boolean = true, onClick: () -> Unit) {
    val forme = RoundedCornerShape(12.dp)
    val c = if (actif) k else Couleurs.sourd
    Row(
        Modifier.height(CIBLE).clip(forme).background(Couleurs.carte2).border(1.dp, if (actif && k != Couleurs.texte) k.copy(alpha = 0.55f) else Couleurs.trait, forme)
            .cible(nom, actif, onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PictoTrace(trace, c, 20.dp, Modifier.padding(end = 6.dp))
        Texte(nom, 15, c, lignes = 1)
    }
}

@Composable
private fun Filtre(nom: String, choisi: Boolean, onClick: () -> Unit) {
    val forme = RoundedCornerShape(12.dp)
    Row(
        Modifier.height(CIBLE).widthIn(min = CIBLE).clip(forme).background(if (choisi) Couleurs.teinte(Couleurs.cyan, 0.22f) else Couleurs.carte2)
            .border(1.dp, if (choisi) Couleurs.cyan.copy(alpha = 0.6f) else Couleurs.trait, forme).cible(nom, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) { Texte(nom, 15, if (choisi) Couleurs.cyan else Couleurs.texte, lignes = 1) }
}

@Composable
private fun Entree(v: LanceurVu, dans: Boolean, actif: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Row(
        modifier.height(64.dp).clip(forme).background(Couleurs.carte).cible(if (dans) "Retirer ${v.nom}" else "Ajouter ${v.nom}", actif, onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PictoTrace(traceLanceur(v), Couleurs.pale, 22.dp, Modifier.padding(end = 10.dp))
        Column(Modifier.weight(1f)) {
            Texte(v.nom, 16, lignes = 1)
            Texte(Catalogue.mot(v.genre), 12, Couleurs.sourd, lignes = 1)
        }
        PictoTrace(if (dans) TRACE_DANS else TRACE_AJOUTER, if (dans) Couleurs.vert else Couleurs.cyan, 22.dp)
    }
}
