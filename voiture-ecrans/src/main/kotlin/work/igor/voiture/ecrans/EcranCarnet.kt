package work.igor.voiture.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Croquis 57, planche 4 (la mise en page voulue : échéancier et carburant à gauche, les gestes à droite). */
@Composable
internal fun EcranCarnet(
    v: Vue, chercheur: work.igor.voiture.ecrans.route.ChercheurLieux? = null, trajets: TrajetsCarnet? = null, lisTrajets: () -> Unit = {},
) {
    val c = v.carnet
    v.etat.saisieKm?.let { PaveKm(v, it, c?.km); return }
    v.etat.saisiePlein?.let { PavePlein(v, it, chercheur, v.reglages.carburant); return }
    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (v.etat.carnetTrajets) {
                ListeTrajets(v, trajets, lisTrajets, Modifier.fillMaxWidth().weight(1f))
            } else if (c == null) {
                Carte(Modifier.fillMaxSize()) {
                    Titre("Carnet")
                    Texte("Le carnet n'a pas encore été reçu d'Igor", 26, poids = FontWeight.Light)
                    v.reglages.refusCarnet?.let { Texte("Raison : ${it.phrase}", 18, Couleurs.ambre, modifier = Modifier.padding(top = 6.dp)) }
                    Texte(
                        "Il arrive dès que l'autoradio a du réseau, puis reste lisible sans. Les gestes de droite marchent déjà : ils attendent dans la file et partent plus tard.",
                        16, Couleurs.pale, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            } else {
                Echeancier(v, c, Modifier.fillMaxWidth().weight(1f))
                Carburant(c, Modifier.fillMaxWidth().weight(1f))
            }
        }
        Column(Modifier.width(210.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // L'entretien ou les derniers trajets, à gauche (croquis 147, C).
            val trajetsVus = v.etat.carnetTrajets
            Tuile(
                if (trajetsVus) "Entretien" else "Trajets", Modifier.fillMaxWidth().height(CIBLE),
                if (trajetsVus) Icone.Huile else Icone.Liste, k = Couleurs.bleu, enLigne = true,
            ) { v.etat.carnetTrajets = !trajetsVus }
            // « Plein fait » revient quand le site sait noter un plein saisi, même sans bouton réglé chez la maison.
            val gestes = ((c?.gestes ?: GesteCarnet.entries).filter { it != GesteCarnet.Reprendre })
                .let { if (c?.plein == true && GesteCarnet.Plein !in it) listOf(GesteCarnet.Plein) + it else it }
            // Aucun geste réglé côté site : la colonne le dit au lieu de rester vide.
            if (gestes.isEmpty()) Carte(Modifier.fillMaxSize()) {
                Titre("Gestes")
                Texte("Aucun geste n'est réglé sur le site d'Igor.", 18, Couleurs.pale, modifier = Modifier.padding(top = 6.dp))
            }
            for (g in gestes) {
                Tuile(
                    EtatEcrans.nomGeste(g), Modifier.fillMaxWidth().weight(1f), iconeGeste(g),
                    k = if (g == GesteCarnet.Plein) Couleurs.vert else null, centre = true,
                ) {
                    if (g == GesteCarnet.Plein && c?.plein == true) v.etat.ouvrePlein(v.voiture, c.km, v.reglages.dernierPrixLitre)
                    else v.geste(GesteAutoradio.Carnet(g))
                }
            }
        }
    }
}

private fun iconeGeste(g: GesteCarnet): Icone = when (g) {
    GesteCarnet.Plein -> Icone.Plein
    GesteCarnet.Vidange -> Icone.Huile
    GesteCarnet.FiltreGasoil -> Icone.Filtre
    GesteCarnet.FiltreAir -> Icone.FiltreAir
    GesteCarnet.Distribution -> Icone.Distribution
    GesteCarnet.Controle -> Icone.Controle
    GesteCarnet.Reprendre -> Icone.Reprendre
}

@Composable
private fun Echeancier(v: Vue, c: CarnetVu, modifier: Modifier) {
    val prochaine = Regles.prochaineEcheance(c)
    val echeances = c.echeances.take(6)
    Carte(modifier) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Texte("Échéancier", 14, Couleurs.pale, FontWeight.Medium, lignes = 1)
            Texte("reçu ${Textes.ilYA(c.a, v.maintenant)}", 13, Couleurs.sourd, lignes = 1, modifier = Modifier.padding(start = 10.dp))
            Spacer(Modifier.weight(1f))
            if (prochaine != null) {
                Texte("prochaine : ", 14, Couleurs.pale, lignes = 1)
                Texte("${prochaine.nom} · ${Regles.resteEcheance(prochaine)}", 14, Couleurs.de(Regles.niveau(prochaine.etat)), FontWeight.Medium, lignes = 1)
            }
        }
        // Le kilométrage vivant : celui du carnet, plus ce que l'autoradio a roulé depuis (KmVivant).
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Grand(c.km?.let { Textes.entier(it) } ?: Textes.VIDE, "km")
                ligneKm(c)?.let { Texte(it, 13, if (c.recalageEnAttente != null) Couleurs.ambre else Couleurs.sourd, lignes = 1) }
            }
            if (c.recalage) Bouton("Recaler", Icone.Relire, modifier = Modifier.height(CIBLE)) { v.etat.ouvreRecalage(v.voiture) }
        }
        if (echeances.isEmpty()) {
            Texte("Aucune échéance réglée", 16, Couleurs.pale, modifier = Modifier.padding(top = 12.dp))
            return@Carte
        }
        // Le fil : une pastille par échéance, dans l'ordre du carnet.
        Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp).height(30.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Couleurs.trait))
            Row(Modifier.fillMaxWidth()) {
                echeances.forEachIndexed { i, e ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Couleurs.de(Regles.niveau(e.etat))), contentAlignment = Alignment.Center) {
                            Texte("${i + 1}", 16, Couleurs.fond, FontWeight.Medium, lignes = 1)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            echeances.forEachIndexed { i, e ->
                val k = Couleurs.de(Regles.niveau(e.etat))
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(Couleurs.carte2)) {
                    Box(Modifier.fillMaxWidth().height(3.dp).background(k))
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Texte("${i + 1}", 13, k, lignes = 1)
                        Texte(e.nom, 16, lignes = 1)
                        Texte(Regles.resteEcheance(e), 14, if (e.etat == EtatEcheance.Ok) Couleurs.pale else k, lignes = 2)
                    }
                }
            }
        }
    }
}

@Composable
private fun Carburant(c: CarnetVu, modifier: Modifier) {
    Carte(modifier) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Titre("Carburant · ${c.mois.size.coerceAtLeast(1)} mois")
                Grand(Textes.nombre(c.moisEur, 2), "€ ce mois")
                val mois = c.mois.takeLast(6)
                val max = mois.maxOfOrNull { it.eur }?.coerceAtLeast(1.0) ?: 1.0
                Row(Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                    mois.forEachIndexed { i, m ->
                        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                            // La barre prend la place qui reste entre le montant et le nom du mois.
                            Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                                val part = (m.eur / max).toFloat().coerceIn(0f, 1f)
                                if (part < 0.97f && part > 0.03f) Spacer(Modifier.weight(1f - part))
                                if (m.eur >= 1) Texte("${Textes.nombre(m.eur)} €", 13, Couleurs.pale, lignes = 1)
                                if (part > 0.03f) Box(Modifier.fillMaxWidth().weight(part).clip(RoundedCornerShape(4.dp)).background(if (i == mois.lastIndex) Couleurs.vert else Couleurs.bleu))
                                else Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (i == mois.lastIndex) Couleurs.vert else Couleurs.bleu))
                            }
                            Texte(Textes.mois(m.mois), 13, Couleurs.sourd, lignes = 1)
                        }
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Titre("Derniers pleins")
                if (c.pleins.isEmpty()) Texte("Aucun plein noté", 16, Couleurs.pale)
                c.pleins.take(4).forEachIndexed { i, p ->
                    if (i > 0) Filet()
                    Row(Modifier.fillMaxWidth().height(38.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Texte("${Textes.jourDe(p.date)} · ${Textes.nombre(p.litres, 1)} L", 16, lignes = 1)
                        Texte("${Textes.nombre(p.eur, 2)} €", 15, Couleurs.pale, lignes = 1)
                    }
                }
            }
        }
    }
}
