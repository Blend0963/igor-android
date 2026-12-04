package work.igor.voiture.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.voiture.CodeDefaut

/** Croquis 57, planche 3 : le bilan, les systèmes, les défauts, effacer, relire. */
@Composable
internal fun EcranDiagnostic(v: Vue) {
    val bilan = Regles.bilan(v.voiture, v.ignores, v.maintenant)
    val k = Couleurs.de(bilan.niveau)
    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(16.dp)).background(Couleurs.carte)
                    .border(1.dp, k.copy(alpha = 0.55f), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Grand("${bilan.bons}/${bilan.total}", "", 44, k)
                Column(Modifier.padding(start = 18.dp)) {
                    Texte(bilan.titre, 22, lignes = 1)
                    Texte(bilan.sousTitre, 14, Couleurs.pale, lignes = 1)
                }
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Carte(Modifier.weight(1f).fillMaxHeight()) {
                    Titre("Systèmes")
                    bilan.points.forEachIndexed { i, p ->
                        if (i > 0) Filet()
                        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Pastille(Couleurs.de(p.niveau), modifier = Modifier.padding(end = 9.dp))
                            Column(Modifier.weight(1f)) {
                                Texte(p.nom, 16, lignes = 1)
                                Texte(p.detail, 14, Couleurs.pale, lignes = 1)
                            }
                            Texte(p.mot, 14, Couleurs.de(p.niveau), lignes = 1, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
                CarteDefauts(v, Modifier.weight(1.25f).fillMaxHeight())
            }
            Row(Modifier.fillMaxWidth().height(CIBLE), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val moniteurs = v.voiture.defauts?.moniteurs.orEmpty()
                if (moniteurs.isEmpty()) {
                    Moniteur("Contrôles antipollution : pas encore lus", null, Modifier.weight(1f).fillMaxHeight())
                } else {
                    for (m in moniteurs.take(5)) Moniteur(m.nom, m.complet, Modifier.weight(1f).fillMaxHeight())
                    if (moniteurs.size > 5) Moniteur("+ ${moniteurs.size - 5}", moniteurs.drop(5).all { it.complet }, Modifier.width(64.dp).fillMaxHeight())
                }
            }
        }
        Column(Modifier.width(210.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TuileEffacer(v, Modifier.fillMaxWidth().weight(1f))
            Tuile("Relire", Modifier.fillMaxWidth().height(CIBLE), Icone.Relire, enLigne = true) { v.geste(GesteAutoradio.RelireDefauts) }
        }
    }
}

@Composable
private fun Moniteur(nom: String, complet: Boolean?, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(9.dp)).background(Couleurs.carte2).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (complet != null) Picto(if (complet) Icone.Coche else Icone.Horloge, if (complet) Couleurs.vert else Couleurs.ambre, 16.dp, Modifier.padding(end = 6.dp))
        Texte(nom, 14, Couleurs.pale, lignes = 2)
    }
}

@Composable
private fun CarteDefauts(v: Vue, modifier: Modifier) {
    val d = v.voiture.defauts
    val ignores = v.ignores
    Carte(modifier) {
        Titre("Défauts", if (d != null) "lus ${Textes.ilYA(d.a, v.maintenant)}" else "")
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
            if (d == null) {
                Texte("Pas encore lus", 26, Couleurs.pale, FontWeight.Light)
                Texte("La lecture se fait toutes les 60 s, contact mis.", 14, Couleurs.pale, modifier = Modifier.padding(top = 6.dp))
                return@Column
            }
            val enregistres = d.codes.filter { it.code !in ignores }
            val enAttente = d.enAttente.filter { it.code !in ignores && enregistres.none { c -> c.code == it.code } }
            if (enregistres.isEmpty() && enAttente.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Texte("Aucun nouveau défaut", 26, Couleurs.vert, FontWeight.Light, lignes = 1)
                    Picto(Icone.Coche, Couleurs.vert, 26.dp, Modifier.padding(start = 8.dp))
                }
            }
            for (c in enregistres) Code(c, "enregistré", Couleurs.rouge, "Ignorer") { v.geste(GesteAutoradio.IgnorerCode(c.code, true)) }
            for (c in enAttente) Code(c, "en attente", Couleurs.ambre, "Ignorer") { v.geste(GesteAutoradio.IgnorerCode(c.code, true)) }
            val connus = (d.codes + d.enAttente).filter { it.code in ignores }.distinctBy { it.code }
            if (connus.isNotEmpty()) {
                Texte("Connus · ignorés", 14, Couleurs.pale, FontWeight.Medium, modifier = Modifier.padding(top = 14.dp, bottom = 2.dp))
                for (c in connus) {
                    val depuis = v.reglages.ignores.firstOrNull { it.code == c.code }?.depuis
                    val suite = if (depuis != null) "ignoré depuis le ${Textes.jour(depuis, v.zone)}" else "ignoré"
                    Code(c, suite, Couleurs.pale, "Ne plus ignorer") { v.geste(GesteAutoradio.IgnorerCode(c.code, false)) }
                }
            }
        }
    }
}

@Composable
private fun Code(c: CodeDefaut, suite: String, k: Color, bouton: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Texte(c.code, 18, poids = FontWeight.Medium, lignes = 1)
                Texte(suite, 14, k, lignes = 1, modifier = Modifier.padding(start = 8.dp))
            }
            if (c.description.isNotBlank()) Texte(c.description, 14, Couleurs.pale, lignes = 2)
        }
        Bouton(bouton, onClick = onClick)
    }
}

/** La tuile « Effacer les défauts » et ses états : possible, impossible (et pourquoi), en cours, réussi, raté. */
@Composable
internal fun TuileEffacer(v: Vue, modifier: Modifier, enLigne: Boolean = false) {
    val blocage = Regles.blocageEffacement(v.voiture)
    when (val e = v.etat.effacement) {
        EtatEffacement.Repos ->
            if (blocage == null) Tuile("Effacer les défauts", modifier, Icone.Balai, "contact mis, moteur arrêté", Couleurs.rouge, centre = !enLigne, enLigne = enLigne) { v.geste(GesteAutoradio.EffacerDefauts) }
            else Tuile("Effacer les défauts", modifier, Icone.Balai, blocage, null, centre = !enLigne, enLigne = enLigne, actif = true) { v.geste(GesteAutoradio.EffacerDefauts) }
        is EtatEffacement.EnCours -> Tuile("Effacement en cours…", modifier, Icone.Balai, "ne coupez pas le contact", Couleurs.ambre, centre = !enLigne, enLigne = enLigne)
        is EtatEffacement.Reussi -> Tuile("Défauts effacés", modifier, Icone.Coche, e.message.takeUnless { it.startsWith("Défauts effacés") }.orEmpty(), Couleurs.vert, centre = !enLigne, enLigne = enLigne) { v.etat.effacement = EtatEffacement.Repos }
        is EtatEffacement.Rate -> Tuile("Effacement raté", modifier, Icone.Alerte, e.message, Couleurs.rouge, centre = !enLigne, enLigne = enLigne) { v.etat.effacement = EtatEffacement.Repos }
    }
}
