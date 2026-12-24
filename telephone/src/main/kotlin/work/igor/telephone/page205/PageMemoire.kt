package work.igor.telephone.page205

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import work.igor.commun.coeur.Categories
import work.igor.commun.coeur.Fait
import work.igor.commun.coeur.Portes
import work.igor.telephone.coeur.FeuilleMemoire
import work.igor.telephone.coeur.Heures
import work.igor.telephone.coeur.MemoireActions
import work.igor.telephone.coeur.MemoireEtat
import java.time.ZoneId

/*
 * ===== Mémoire (croquis 205) =====
 * Ce qu'Igor vient d'apprendre, à confirmer, corriger ou oublier ; à côté, ce qu'il sait, par sorte. Toucher une sorte
 * montre ses faits ; toucher un fait l'ouvre en entier (d'où il vient, depuis quand), comme avant.
 */

private const val SEMAINE_MS = 7 * 86_400_000L

/** Le fait à montrer en grand : le plus récent de la semaine que la personne n'a pas déjà confirmé. */
internal fun faitNouveau(l: List<Fait>, vus: Set<String>, maintenant: Long): Fait? =
    l.filter { it.id !in vus && maintenant - it.cree in 0..SEMAINE_MS }.maxByOrNull { it.cree }

/** Une sorte de faits : son nom au pluriel, ce qu'on y range, son dessin et sa couleur. */
private class Sorte(val nom: String, val quoi: String, val trait: Trait205, val couleur: Color)
private fun sorteDe(c: String): Sorte = when (c) {
    "identity" -> Sorte("Identité", "qui vous êtes", Traits205.invite, Tons.gris)
    "preference" -> Sorte("Préférences", "goûts, réglages", Traits205.coeur, Tons.rose)
    "baseline" -> Sorte("Repères", "ce qui est normal chez vous", Traits205.mesure, Tons.vert)
    "device" -> Sorte("Appareils", "la maison, la voiture", Traits205.maison, Tons.sarcelle)
    "pattern" -> Sorte("Habitudes", "horaires, trajets", Traits205.repetition, Tons.bleu)
    "correction" -> Sorte("Corrections", "ce que vous avez repris", Traits205.coche, Tons.ambre)
    else -> Sorte(Categories.nom(c), "", Traits205.couches, Tons.gris)
}
/** L'ordre du croquis d'abord. */
private val ORDRE = listOf("preference", "pattern", "device", "identity", "baseline", "correction")

@Composable
fun PageMemoire(e: MemoireEtat, vus: Set<String>, onVrai: (String) -> Unit, a: MemoireActions, maintenant: Long, zone: ZoneId) {
    val v = e.vue
    val faits = v?.faits.orEmpty()
    var loupe by rememberSaveable { mutableStateOf(false) }
    val neuf = faitNouveau(faits, vus, maintenant)
    PageObjet(objet = {
        when {
            v == null && e.probleme != null -> CarteFeuille { Souci(e.probleme, a.onActualiser) }
            v == null -> CarteFeuille { Text("Lecture…", style = mots(26, Tons.pale)) }
            faits.isEmpty() -> PageVide("Igor ne sait encore rien de vous", "Il retient ce que vous lui demandez : « retiens que je préfère 19 °C la nuit », à la voix, au téléphone, dans la voiture ou dans une conversation.")
            neuf != null -> CarteFeuille(onClick = { a.onOuvre(neuf.id) }) {
                Phrase("Appris cette semaine", "« ${neuf.texte.trim().trim('«', '»').trim()} »", lignes = 8)
                Pilules { Pilule("C'est vrai", ton = TonPilule.FORT) { onVrai(neuf.id) }; Pilule("Corriger") { a.onCorriger(neuf.id) }; Pilule("Oublier") { a.onEffacer(neuf.id) } }
            }
            else -> CarteFeuille { Phrase("Cette semaine", "Rien de nouveau", if (faits.size == 1) "Igor garde un fait sur vous." else "Igor garde ${faits.size} faits sur vous.") }
        }
    }) {
        if (loupe) ChampCreux(e.recherche, "Chercher dans la mémoire", droite = { PictoTouche(Traits205.croix, "Fermer la recherche") { loupe = false; a.onRecherche("") } }) { a.onRecherche(it) }
        e.dit?.let { Text(it, style = mots(24, Tons.ambre)) }
        if (v != null && e.probleme != null) Text(e.probleme, style = mots(24, Tons.ambre))
        val n = e.comptes()
        val cherche = e.recherche.isNotBlank()
        if (faits.isNotEmpty() && !cherche) Carte("Ce qu'Igor sait de vous") {
            (ORDRE + n.keys.filter { it !in ORDRE }).filter { (n[it] ?: 0) > 0 }.forEachIndexed { i, c ->
                val s = sorteDe(c)
                LigneTouche(s.trait, s.nom, s.quoi, "${n[c]}", s.couleur, i == 0) { a.onCategorie(if (e.categorie == c) null else c) }
            }
        }
        if (cherche || e.categorie != null) {
            val g = e.groupes()
            if (g.isEmpty()) Text("Rien ne correspond.", style = mots(24, Tons.pale))
            g.forEach { (c, l) ->
                val s = sorteDe(c)
                Carte(s.nom) { l.forEachIndexed { i, f ->
                    val d = listOfNotNull(f.origine?.let { Portes.nom(it.porte) } ?: "à la main", Heures.court(f.origine?.a ?: f.cree, maintenant, zone).ifEmpty { null }).joinToString(" · ")
                    LigneFait205(f.texte, d, i == 0) { a.onOuvre(f.id) }
                } }
            }
        }
        if (v != null) {
            if (v.filsSeuls > 0) Text("${v.filsSeuls} souvenir${if (v.filsSeuls > 1) "s" else ""} dans des conversations à part : visibles depuis elles.", style = mots(21, Tons.pale), modifier = Modifier.padding(horizontal = 12.u))
            Discrets {
                Discret("Ajouter un fait", onClick = a.onAjouter)
                if (!loupe && faits.isNotEmpty()) Discret("Chercher") { loupe = true }
                if (v.oublies.isNotEmpty()) Discret("Oubliés (${v.oublies.size})") { a.onFeuille(FeuilleMemoire.Oublies) }
                if (faits.isNotEmpty()) { Discret("Exporter", onClick = a.onExporter); Discret("Tout effacer…", couleur = Tons.rouge, onClick = a.onToutEffacer) }
            }
        }
    }
}
