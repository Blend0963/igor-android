package work.igor.voiture.ecrans

import work.igor.theme.couleurVivante
import androidx.compose.runtime.remember
import work.igor.theme.placeDeChoix
import work.igor.theme.PlacesChoix
import work.igor.theme.MatiereGlissante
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.max
import work.igor.voiture.Trajet
import work.igor.voiture.ecrans.route.ChercheurLieux
import work.igor.voiture.envoi.Plein

/**
 * Le carnet (croquis 201) : le kilométrage, l'entretien (chaque échéance se touche : la voiture montre où, et le geste qui
 * la remet à neuf paraît), le carburant ; ou les derniers trajets.
 */
@Composable
internal fun EcranCarnet(
    v: Vue, chercheur: work.igor.voiture.ecrans.route.ChercheurLieux? = null, trajets: TrajetsCarnet? = null, lisTrajets: () -> Unit = {},
) {
    val c = v.carnet
    // Les deux pavés, que le croquis ne montre pas, gardent leurs cotes.
    v.etat.saisieKm?.let { Box(Modifier.corps()) { CotesAnciennes { PaveKm(v, it, c?.km) } }; return }
    v.etat.saisiePlein?.let { Box(Modifier.corps()) { CotesAnciennes { PavePlein(v, it, chercheur, v.reglages.carburant) } }; return }
    val gestes = (c?.gestes ?: GesteCarnet.entries).filter { it != GesteCarnet.Reprendre }
    Box(Modifier.corps()) {
        Haut(v, c, geste = GesteCarnet.Plein in gestes)
        if (v.etat.carnetTrajets) ListeTrajets(v, trajets, lisTrajets, Modifier.padding(top = 78.dp).fillMaxSize())
        else Entretien(v, c, gestes.filter { it != GesteCarnet.Plein })
    }
}

/** La rangée du haut : le kilométrage (vivant), « Recaler », le choix entretien ou trajets, et « Plein fait », toujours là. */
@Composable
private fun Haut(v: Vue, c: CarnetVu?, geste: Boolean) {
    Row(Modifier.padding(start = 4.dp).fillMaxWidth().height(64.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        if (c != null) {
            Nombre(c.km?.let { Textes.entier(it) } ?: Textes.VIDE, 46, "km")
            if (c.recalage) Creuse("Recaler", "Recaler") { v.etat.ouvreRecalage(v.voiture) }
            Column(Modifier.weight(1f)) {
                if (c.kmVoiture) Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { Voyant(Tons.vert, petit = true); Mot("lu sur la voiture", 14f, Tons.vert) }
                else Mot("reçu ${Textes.ilYA(c.a, v.maintenant)}", 14f, Tons.gris)
                ligneKm(c)?.let { Mot(it, 14f, if (c.recalageEnAttente != null) Tons.or else Tons.gris) }
            }
        } else Spacer(Modifier.weight(1f))
        val places = remember { PlacesChoix() }
        Box(Modifier.gorge(28.dp).padding(4.dp)) {
            MatiereGlissante(places, if (v.etat.carnetTrajets) 1 else 0, 2, Modifier.plaquette(23.dp))
            Row { for ((nom, vus) in listOf("Entretien" to false, "Trajets" to true)) {
                val la = v.etat.carnetTrajets == vus
                Pilule(nom, Modifier.placeDeChoix(places, if (vus) 1 else 0).height(46.dp).touche(nom) { v.etat.carnetTrajets = vus }, couleur = couleurVivante(if (la) Color.White else Color(0xFFAAA49A)))
            } }
        }
        Pilule("Plein fait", Modifier.height(58.dp).teinte(Tons.vert, 29.dp).touche("Plein fait") {
            if (c?.plein == true) v.etat.ouvrePlein(v.voiture, c.km, v.reglages.dernierPrixLitre) else if (geste) v.geste(GesteAutoradio.Carnet(GesteCarnet.Plein)) else v.etat.refus = PLEIN_A_REGLER
        }, Trait.Pompe, taille = 18f)
    }
}

/** Le bouton reste visible sans ce réglage : disparu, il semble oublié. */
internal const val PLEIN_A_REGLER = "Le plein n'est pas activé sur le serveur d'Igor."

/** Une ligne de l'entretien : une échéance du carnet, ou un geste que le site relaie sans échéance à lui. */
private class LigneEntretien(val nom: String, val reste: String, val ton: Color, val geste: GesteCarnet?, val prochaine: Boolean = false)

@Composable
private fun Entretien(v: Vue, c: CarnetVu?, gestes: List<GesteCarnet>) {
    val prochaine = Regles.prochaineEcheance(c)
    val echeances = c?.echeances.orEmpty().take(6).map { e ->
        LigneEntretien(Regles.nomEcheance(e.nom), Regles.resteEcheance(e).removePrefix("dans ").replace(Regex(" j$"), " jours"),
            tonDe(Regles.niveau(e.etat)), Regles.gesteEcheance(e.nom)?.takeIf { it in gestes }, e == prochaine)
    }
    val seuls = gestes.filter { g -> echeances.none { it.geste == g } }.map { LigneEntretien(NOMS_ENTRETIEN.getValue(it), "", Tons.gris, it) }
    val lignes = echeances + seuls
    // À l'ouverture, la prochaine échéance est choisie.
    var choix by rememberSaveable { mutableStateOf<String?>(null) }
    val choisie = lignes.firstOrNull { it.nom == choix } ?: lignes.firstOrNull { it.prochaine }
    Column(Modifier.padding(top = 78.dp).width(384.dp).fillMaxHeight(), Arrangement.spacedBy(11.dp)) {
        if (lignes.isEmpty()) Column(Modifier.fillMaxWidth().bosse(20.dp).padding(18.dp)) {
            Mot("Aucune échéance réglée", 18f)
            Mot("Aucun geste n'est réglé sur le site d'Igor.", 15f, Tons.gris, modifier = Modifier.padding(top = 4.dp))
        }
        for (l in lignes) {
            val la = l === choisie
            // Une échéance proche ou dépassée garde sa couleur, choisie ou non.
            val ton = if (l.ton == Tons.gris) Tons.vert else l.ton
            Row(
                Modifier.fillMaxWidth().weight(1f, fill = false).height(HAUTEUR_ENTRETIEN).then(if (la) Modifier.teinte(ton, 20.dp) else Modifier.bosse(20.dp))
                    .touche(l.nom) { choix = l.nom }.padding(horizontal = 18.dp),
                Arrangement.spacedBy(15.dp), Alignment.CenterVertically,
            ) {
                AuTrait(traitEntretien(l.geste ?: Regles.gesteEcheance(l.nom)), ton)
                Mot(l.nom, 18f, poids = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (l.reste.isNotEmpty()) Valeur(l.reste, c = when (ton) { Tons.vert -> Tons.texte; Tons.rouge -> Tons.rougeMot; else -> ton })
            }
        }
    }
    val geste = choisie?.geste
    Voiture407(
        Modifier.padding(start = 390.dp, top = 64.dp, bottom = 190.dp).fillMaxSize(),
        // Ce que le croquis montre : tout ce qui se change est sous le capot ; le contrôle technique ne désigne aucun endroit.
        ZoneVoiture.Moteur.takeIf { choisie != null && (geste ?: Regles.gesteEcheance(choisie.nom)).let { it != null && it != GesteCarnet.Controle } },
        Tons.vert,
    )
    Box(Modifier.fillMaxSize()) {
        if (geste != null) Pilule(
            FAITS.getValue(geste), Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 176.dp).height(60.dp).or(30.dp).touche(FAITS.getValue(geste)) { v.geste(GesteAutoradio.Carnet(geste)) },
            Trait.Ok, ENCRE_OR, 18f, 26.dp,
        ) else if (lignes.isNotEmpty()) Mot("Touchez un entretien pour voir où il se fait", 16f, Tons.gris, modifier = Modifier.align(Alignment.BottomCenter).padding(start = 400.dp, bottom = 167.dp))
        val bas = Modifier.align(Alignment.BottomStart).padding(start = 400.dp).fillMaxWidth().height(146.dp).bosse()
        if (c != null) Carburant(c, bas) else Column(bas.padding(horizontal = 22.dp), Arrangement.Center) {
            Mot("Le carnet n'a pas encore été reçu d'Igor", 24f, poids = FontWeight.Light)
            v.reglages.refusCarnet?.let { Mot("Raison : ${it.phrase}", 16f, Tons.or, modifier = Modifier.padding(top = 4.dp)) }
            Mot("Il arrive dès que l'autoradio a du réseau, puis reste lisible sans. Les gestes marchent déjà : ils attendent dans la file et partent plus tard.",
                15f, Tons.gris, modifier = Modifier.padding(top = 5.dp), lignes = 2)
        }
    }
}

/** La hauteur d'une ligne quand les cinq remplissent la colonne, comme au croquis ; moins s'il y en a plus. */
private val HAUTEUR_ENTRETIEN = 86.dp

private val NOMS_ENTRETIEN = mapOf(
    GesteCarnet.Plein to "Plein", GesteCarnet.Vidange to "Vidange", GesteCarnet.FiltreGasoil to "Filtre à gazole", GesteCarnet.FiltreAir to "Filtre à air",
    GesteCarnet.Distribution to "Distribution", GesteCarnet.Controle to "Contrôle technique", GesteCarnet.Reprendre to "Trajet",
)
private val FAITS = mapOf(
    GesteCarnet.Plein to "Plein fait", GesteCarnet.Vidange to "Vidange faite", GesteCarnet.FiltreGasoil to "Filtre à gazole changé", GesteCarnet.FiltreAir to "Filtre à air changé",
    GesteCarnet.Distribution to "Distribution faite", GesteCarnet.Controle to "Contrôle fait", GesteCarnet.Reprendre to "Reprendre le trajet",
)

private fun traitEntretien(g: GesteCarnet?): Trait = when (g) {
    GesteCarnet.Vidange -> Trait.Huile
    GesteCarnet.FiltreAir, GesteCarnet.FiltreGasoil -> Trait.Filtre
    GesteCarnet.Distribution -> Trait.Roue
    GesteCarnet.Plein -> Trait.Pompe
    GesteCarnet.Controle -> Trait.Ok
    else -> Trait.Clef
}

/** Le carburant : la dépense du mois, les six derniers mois, les derniers pleins. */
@Composable
private fun Carburant(c: CarnetVu, modifier: Modifier) {
    Row(modifier.padding(horizontal = 22.dp, vertical = 13.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
        val mois = c.mois.takeLast(6)
        Column {
            Cap("Carburant")
            Nombre(Textes.nombre(c.moisEur), 38, "€", modifier = Modifier.padding(top = 6.dp))
            Mot(Textes.enMois(mois.lastOrNull()?.mois), 15f, Tons.gris)
        }
        val max = mois.maxOfOrNull { it.eur }?.coerceAtLeast(1.0) ?: 1.0
        Row(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(6.dp), Alignment.Bottom) {
            for (m in mois) Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.Bottom, Alignment.CenterHorizontally) {
                // Le montant au-dessus de sa barre, en petit : l'écran d'avant le disait déjà.
                if (m.eur >= 1) Mot("${Textes.nombre(m.eur)} €", 13f, Tons.gris, interligne = 1f, modifier = Modifier.padding(bottom = 3.dp))
                Box(Modifier.width(26.dp).height((82f * (m.eur / max).toFloat()).coerceIn(4f, 82f).dp).drawBehind {
                    ombreCss(Color(0x77000000), 7.dp.toPx().coerceAtMost(size.minDimension / 2), 3.dp.toPx(), 3.dp.toPx(), 7.dp.toPx())
                }.clip(RoundedCornerShape(7.dp)).background(BARRE))
                Mot(Textes.mois(m.mois), 14f, Tons.gris, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Column(Modifier.width(190.dp)) {
            Cap("Derniers pleins", Modifier.padding(bottom = 6.dp))
            if (c.pleins.isEmpty()) Mot("Aucun plein noté", 16f, Tons.gris)
            for (p in c.pleins.take(3)) Row(Modifier.fillMaxWidth().height(31.dp), verticalAlignment = Alignment.CenterVertically) {
                Mot("${Textes.jourDe(p.date)} · ${Textes.nombre(p.litres)} L", 16f, Tons.gris, modifier = Modifier.weight(1f))
                Mot("${Textes.nombre(p.eur, 2)} €", 16f)
            }
        }
    }
}

private val BARRE = degradeCss(170f, listOf(Tons.bleu, Tons.bleu.copy(alpha = 0.55f)))
