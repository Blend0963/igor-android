package work.igor.explorer.ecrans.panneaux

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.explorer.RetoucheThemePerso
import work.igor.commun.explorer.SelecteurThemePerso
import work.igor.commun.explorer.ThemeCartePerso
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.VueRetouche
import work.igor.explorer.ecrans.ui.BoutonTuile
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.CoucheRetouche
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.LigneLisibilite
import work.igor.explorer.ecrans.ui.RetoucheTheme
import work.igor.explorer.ecrans.ui.Texte

/** Les noms des couches qu'on retouche sur le téléphone fermé (croquis 75 : un sous-ensemble sûr). */
private val NOMS = mapOf(
    "trace" to "Tracé d'Igor", "position" to "Position", "radar" to "Radars", "major" to "Grands axes",
    "minor" to "Petites rues", "water" to "Eau", "earth" to "Sol", "city" to "Noms de ville",
)

/** Les couches de la retouche, telles que la vue les montre (couleur, cadenas, taille et ses bornes). */
internal fun couchesRetouche(e: RetoucheThemePerso): List<CoucheRetouche> = SelecteurThemePerso.RETOUCHES.map { k ->
    val b = e.cleTaille(k)?.let { ThemeCartePerso.TAILLES_IGOR[it] }
    CoucheRetouche(
        key = k, nom = NOMS[k] ?: k, couleur = e.couleur(k), verrou = e.verrou(k),
        taille = e.taille(k), tailleMin = b?.start ?: 0.0, tailleMax = b?.endInclusive ?: 1.0,
    )
}

/**
 * Retoucher un thème (croquis 75, sur le téléphone fermé), ouvert depuis Calques : nuit ou jour, une couche, sa
 * couleur et sa taille, annuler ; le contrôle de lisibilité avertit seulement. « Enregistrer une version » (une copie
 * neuve pour un thème de départ), « Utiliser partout » (enregistre si besoin, puis le choisit). L'éditeur complet
 * (toutes les couches) est sur le site et sur le Pixel Fold ouvert.
 */
@Composable
fun PanneauTheme(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val r by etat.themes.retouche.collectAsState()
    val v = r ?: run {
        TitrePanneau("Retoucher le thème")
        Texte("Aucun thème ouvert : choisissez-en un dans Calques.", Couleurs.pale, 14.sp)
        return
    }
    val scope = rememberCoroutineScope()
    val geo = ctx.geo
    VueRetoucheTheme(
        v,
        onGeste = { g -> etat.themes.retouche(g) },
        onEnregistre = geo?.let { g -> { scope.launch { etat.themes.enregistre(g) }; Unit } },
        onUtilise = geo?.let { g -> { scope.launch { if (etat.themes.utilise(g, etat.carte) != null) etat.panneaux.retour() }; Unit } },
    )
}

/** Le panneau seul, sans état (captures). [onEnregistre] / [onUtilise] null : sans site, rien ne s'enregistre. */
@Composable
fun VueRetoucheTheme(
    v: VueRetouche,
    onGeste: (RetoucheThemePerso.() -> Unit) -> Unit,
    onEnregistre: (() -> Unit)?,
    onUtilise: (() -> Unit)?,
) {
    val e = v.edition
    val ctl = e.controle()
    TitrePanneau("Retoucher le thème")
    if (v.id == null) Texte("Un thème de départ : la première retouche en fait une copie, à vous.", Couleurs.sourd, 12.5.sp, Modifier.padding(bottom = 6.dp))
    RetoucheTheme(
        nom = e.theme.nom, variante = e.variante, couches = couchesRetouche(e), choisie = e.choisie,
        controleMot = ctl.mot, controleNiveau = ctl.niveau,
        controles = ctl.controles.map { LigneLisibilite(it.nom, it.niveau) },
        peutAnnuler = e.peutAnnuler, defile = false,
        surVariante = { n -> onGeste { variante(n) } },
        surChoix = { k -> onGeste { choisir(k) } },
        surCouleur = { k, h -> onGeste { poseCouleur(k, h) } },
        surTaille = { k, t -> onGeste { poseTaille(k, t) } },
        surAnnuler = { onGeste { annule() } },
    )
    v.message?.let { Texte(it, if (it == "Version enregistrée.") Couleurs.vert else Couleurs.ambre, 13.5.sp, Modifier.padding(top = 10.dp)) }
    if (onEnregistre == null || onUtilise == null) {
        Texte("Sans le site d'Igor, rien ne s'enregistre.", Couleurs.ambre, 13.sp, Modifier.padding(top = 10.dp))
    } else {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BoutonTuile(if (v.occupe) "Envoi…" else "Enregistrer une version", "bookmark-outline", Modifier.weight(1f)) { if (!v.occupe) onEnregistre() }
            BoutonTuile("Utiliser partout", "check", Modifier.weight(1f), principal = true) { if (!v.occupe) onUtilise() }
        }
    }
    Texte("L'éditeur complet (toutes les couches) est sur le site et sur le Pixel Fold ouvert.", Couleurs.sourd, 12.sp, Modifier.padding(top = 10.dp))
}
