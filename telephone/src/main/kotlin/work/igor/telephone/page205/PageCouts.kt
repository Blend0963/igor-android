package work.igor.telephone.page205

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import work.igor.commun.coeur.CoutsMois
import work.igor.commun.coeur.Euros
import work.igor.commun.coeur.Portes
import work.igor.commun.coeur.Sortes
import work.igor.telephone.coeur.CoutsActions
import work.igor.telephone.coeur.CoutsEtat
import work.igor.telephone.coeur.Mois
import work.igor.telephone.coeur.VueCouts
import work.igor.telephone.coeur.jetons
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/*
 * ===== Coûts (croquis 205) =====
 * Ce qu'Igor a coûté depuis le premier du mois, jour par jour ; à côté, par usage. Les flèches changent de mois.
 */

/** Les jours du mois, de 0 à 1 du plus cher ; le mois en cours s'arrête à aujourd'hui. */
internal fun barresDuMois(d: CoutsMois, maintenant: Long, zone: ZoneId): List<Float> {
    val ym = YearMonth.parse(d.mois); val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    val n = if (YearMonth.from(auj) == ym) auj.dayOfMonth else ym.lengthOfMonth()
    val par = d.parJour.mapNotNull { j -> j.jour.takeLast(2).toIntOrNull()?.let { it to j.eur } }.toMap()
    val max = (par.values.maxOrNull() ?: 0.0).takeIf { it > 0 } ?: return List(n) { 0f }
    return (1..n).map { ((par[it] ?: 0.0) / max).toFloat() }
}

/** « 1,30 € » : sans le « ≈ » (la page dit en bas que c'est une estimation). */
internal fun euros(v: Double) = Euros.texte(v).removePrefix("≈ ")

@Composable
fun PageCouts(e: CoutsEtat, a: CoutsActions, maintenant: Long, zone: ZoneId) {
    val d = e.donnees
    val enCours = !e.peutAvancer(maintenant, zone)
    PageObjet(objet = {
        val nom = Mois.titre(e.mois)
        Voisins(if (enCours) nom.substringBefore(' ') + ", jusqu'ici" else nom, "Mois précédent", "Mois suivant", { a.onMois(Mois.precedent(e.mois)) }, if (enCours) null else ({ a.onMois(Mois.suivant(e.mois)) }),
            taille = 25, couleur = Tons.pale, modifier = Modifier.fillMaxWidth().hauteurDe(30.u))
        when {
            d == null && e.probleme != null -> CarteFeuille(Modifier.padding(top = 20.u)) { Souci(e.probleme, a.onActualiser) }
            d == null -> Text("Lecture…", style = mots(26, Tons.pale), modifier = Modifier.padding(top = 20.u))
            else -> {
                GrosChiffre(euros(d.total))
                Barres205(barresDuMois(d, maintenant, zone), Tons.ambre, 180, Modifier.padding(top = 20.u))
            }
        }
    }) {
        e.dit?.let { Text(it, style = mots(24, Tons.ambre)) }
        if (d != null) {
            Carte(when (e.vue) { VueCouts.PORTE -> "Par usage"; VueCouts.SORTE -> "Par travail"; VueCouts.MODELE -> "Par modèle" }) {
                val l = lignesDe(d, e.vue)
                if (l.isEmpty()) Text("Rien ce mois-ci.", style = mots(26, Tons.pale), modifier = Modifier.padding(vertical = 14.u))
                l.forEachIndexed { i, x -> Ligne(x.trait, if (x.nom == "Fil du site") "Conversations" else x.nom, x.sous, if (x.eur == 0.0) "gratuit" else euros(x.eur), Tons.gris, i == 0) }
            }
            Carte { Segments(listOf("Usage", "Travail", "Modèle"), e.vue.ordinal) { a.onVue(VueCouts.entries[it]) } }
            Discrets {
                val passee = d.alerte.let { it != null && d.total >= it }
                Discret(d.alerte?.let { "Alerte à ${euros(it)}" } ?: "Mettre une alerte", couleur = if (passee) Tons.ambre else Tons.pale) { a.onAlerte(d.alerte?.let { x -> if (x == Math.floor(x)) x.toLong().toString() else x.toString().replace('.', ',') } ?: "") }
                Discret("Tarifs", onClick = a.onTarifs)
            }
            Text((Mois.projection(d, maintenant, zone)?.takeIf { it > 0 }?.let { "À ce rythme, ${euros(it)} à la fin du mois. " } ?: "") + "Une estimation aux tarifs publics, pas la facture.", style = mots(20, Tons.eteint), modifier = Modifier.padding(horizontal = 12.u))
        }
    }
}

private class LigneCout(val trait: Trait205, val nom: String, val sous: String?, val eur: Double)

private fun lignesDe(d: CoutsMois, v: VueCouts): List<LigneCout> = when (v) {
    VueCouts.PORTE -> d.parPorte.map { p -> LigneCout(traitPorte(p.porte), Portes.nom(p.porte).let { if (it == "Ailleurs") p.porte else it }, null, p.eur) }
    VueCouts.SORTE -> d.parSorte.map { s -> LigneCout(traitSorte(s.sorte), Sortes.nom(s.sorte), null, s.eur) }
    VueCouts.MODELE -> d.parModele.map { m -> LigneCout(Traits205.serveur, m.modele, "${jetons(m.jetonsEntree)} jetons envoyés, ${jetons(m.jetonsSortie)} reçus", m.eur) }
}.sortedByDescending { it.eur }

private fun traitPorte(p: String): Trait205 {
    val n = Portes.nom(p).lowercase()
    return when { "voix" in n || "maison" in n -> Traits205.micro; "voiture" in n || "autoradio" in n -> Traits205.boussole; "fil" in n || "conversation" in n -> Traits205.bulle; "téléphone" in n -> Traits205.mobile; "mur" in n || "tablette" in n -> Traits205.ecran; else -> Traits205.bulle }
}
private fun traitSorte(s: String): Trait205 = when (s) { "voix" -> Traits205.micro; "memoire" -> Traits205.couches; "titres" -> Traits205.notes; "ocr" -> Traits205.pages; "recherche" -> Traits205.boussole; else -> Traits205.bulle }
