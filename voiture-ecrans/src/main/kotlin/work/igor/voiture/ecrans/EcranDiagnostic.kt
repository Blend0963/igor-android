package work.igor.voiture.ecrans

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.material3.Text
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import work.igor.theme.Teintes
import work.igor.theme.melange
import work.igor.theme.verre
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
    // Croquis 172, planche D (« .d-diag ») : 12 autour, la colonne de droite fait 212, le bandeau 84, la rangée du bas 64.
    Row(Modifier.fillMaxSize().padding(MARGE_ECRAN), horizontalArrangement = Arrangement.spacedBy(ECART_CARTES)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(ECART_CARTES)) {
            // Le bandeau du bilan (« .d-ban ») : le halo de la couleur de l'état vient du coin, le compte en Rubik 50.
            Row(
                // « .d-ban » au croquis 175 : le relief d'une carte, le halo de l'état depuis le coin (24 % puis 3 % à 62 %), un liseré teinté.
                Modifier.fillMaxWidth().height(84.dp).verre(RAYON_CARTE).drawBehind {
                    val rx = size.width * 1.2f; val ry = size.height * 1.6f
                    scale(1f, ry / rx, Offset.Zero) {
                        drawRect(Brush.radialGradient(0f to k.copy(alpha = 0.24f), 0.62f to k.copy(alpha = 0.03f), 1f to k.copy(alpha = 0.03f), center = Offset.Zero, radius = rx), size = Size(size.width, size.height * rx / ry))
                    }
                }.border(1.dp, k.copy(alpha = 0.45f), RoundedCornerShape(RAYON_CARTE)).padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Chiffre("${bilan.bons}", 50, k, modifier = Modifier.alignByBaseline())
                    Chiffre("/${bilan.total}", 31, k.copy(alpha = 0.6f), modifier = Modifier.alignByBaseline())
                }
                Column(Modifier.padding(start = 20.dp)) {
                    Texte(bilan.titre, 24, lignes = 1)
                    Texte(bilan.sousTitre, 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Carte(Modifier.width(330.dp).fillMaxHeight()) {
                    Etiquette("Systèmes", modifier = Modifier.padding(bottom = 4.dp))
                    bilan.points.forEachIndexed { i, p ->
                        if (i > 0) Filet()
                        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Pastille(Couleurs.de(p.niveau), 7.dp, modifier = Modifier.padding(end = 12.dp))
                            Column(Modifier.weight(1f)) {
                                Texte(p.nom, 17, poids = FontWeight.Medium, lignes = 1)
                                Text(p.detail, maxLines = 1, overflow = TextOverflow.Ellipsis, style = styleTexte(13, Couleurs.pale).copy(fontSize = 13.5.sp))
                            }
                            Texte(p.mot, 14, Couleurs.de(p.niveau), FontWeight.Medium, lignes = 1, modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
                CarteDefauts(v, Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.fillMaxWidth().height(HAUTEUR_BOUTON), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val moniteurs = v.voiture.defauts?.moniteurs.orEmpty()
                if (moniteurs.isEmpty()) {
                    Moniteur("Contrôles antipollution : pas encore lus", null, Modifier.weight(1f).fillMaxHeight())
                } else {
                    for (m in moniteurs.take(5)) Moniteur(m.nom, m.complet, Modifier.weight(1f).fillMaxHeight())
                    if (moniteurs.size > 5) Moniteur("+ ${moniteurs.size - 5}", moniteurs.drop(5).all { it.complet }, Modifier.width(64.dp).fillMaxHeight())
                }
            }
        }
        Column(Modifier.width(212.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(ECART_CARTES)) {
            TuileEffacer(v, Modifier.fillMaxWidth().weight(1f))
            Bouton("Relire", Icone.Relire, modifier = Modifier.fillMaxWidth().height(HAUTEUR_BOUTON)) { v.geste(GesteAutoradio.RelireDefauts) }
        }
    }
}

@Composable
private fun Moniteur(nom: String, complet: Boolean?, modifier: Modifier) {
    // « .d-mo div » : une case en relief (croquis 175), le pictogramme de 19 dans la couleur de l'état.
    Row(modifier.verre(14.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (complet != null) Picto(if (complet) Icone.Coche else Icone.Horloge, if (complet) Couleurs.vert else Couleurs.ambre, 19.dp, Modifier.padding(end = 9.dp))
        Text(nom, maxLines = 2, overflow = TextOverflow.Ellipsis, style = styleTexte(14).copy(lineHeight = 16.1.sp))
    }
}

@Composable
private fun CarteDefauts(v: Vue, modifier: Modifier) {
    val d = v.voiture.defauts
    val ignores = v.ignores
    Carte(modifier) {
        Titre("Défauts", if (d != null) "lus ${Textes.ilYA(d.a, v.maintenant)}" else "", modifier = Modifier.padding(bottom = 4.dp))
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
            if (d == null) {
                Texte("Pas encore lus", 26, Couleurs.pale, FontWeight.Light)
                Texte("La lecture se fait toutes les 60 s, contact mis.", 14, Couleurs.pale, modifier = Modifier.padding(top = 6.dp))
                return@Column
            }
            val enregistres = d.codes.filter { it.code !in ignores }
            val enAttente = d.enAttente.filter { it.code !in ignores && enregistres.none { c -> c.code == it.code } }
            if (enregistres.isEmpty() && enAttente.isEmpty()) {
                Row(Modifier.padding(top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Texte("Aucun nouveau défaut", 28, Couleurs.vert, FontWeight.Light, lignes = 1)
                    Picto(Icone.Coche, Couleurs.vert, 26.dp, Modifier.padding(start = 10.dp))
                }
            }
            for (c in enregistres) Code(c, "enregistré", Couleurs.rouge, "Ignorer") { v.geste(GesteAutoradio.IgnorerCode(c.code, true)) }
            for (c in enAttente) Code(c, "en attente", Couleurs.ambre, "Ignorer") { v.geste(GesteAutoradio.IgnorerCode(c.code, true)) }
            val connus = (d.codes + d.enAttente).filter { it.code in ignores }.distinctBy { it.code }
            if (connus.isNotEmpty()) {
                Etiquette("Connus · ignorés", modifier = Modifier.padding(top = 14.dp, bottom = 2.dp))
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
                Text(c.code, Modifier.alignByBaseline(), maxLines = 1, softWrap = false, style = styleChiffre(19, Couleurs.texte, FontWeight.Medium).copy(letterSpacing = 0.sp))
                Text(suite, Modifier.alignByBaseline().padding(start = 9.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = styleTexte(13, k).copy(fontSize = 13.5.sp))
            }
            if (c.description.isNotBlank()) Texte(c.description, 14, Couleurs.pale, lignes = 2)
        }
        Bouton(bouton, modifier = Modifier.height(HAUTEUR_BOUTON), onClick = onClick)
    }
}

/** La tuile « Effacer les défauts » et ses états : possible, impossible (et pourquoi), en cours, réussi, raté. */
@Composable
internal fun TuileEffacer(v: Vue, modifier: Modifier, enLigne: Boolean = false) {
    val blocage = Regles.blocageEffacement(v.voiture)
    @Composable
    fun tuile(nom: String, icone: Icone, detail: String, k: Color?, onClick: (() -> Unit)? = null) {
        if (enLigne) Tuile(nom, modifier, icone, detail, k, enLigne = true, onClick = onClick) else CarteEffacer(nom, icone, detail, k, modifier, onClick)
    }
    when (val e = v.etat.effacement) {
        EtatEffacement.Repos ->
            if (blocage == null) tuile("Effacer les défauts", Icone.Balai, "contact mis, moteur arrêté", Couleurs.rouge) { v.geste(GesteAutoradio.EffacerDefauts) }
            else tuile("Effacer les défauts", Icone.Balai, blocage, null) { v.geste(GesteAutoradio.EffacerDefauts) }
        is EtatEffacement.EnCours -> tuile("Effacement en cours…", Icone.Balai, "ne coupez pas le contact", Couleurs.ambre)
        is EtatEffacement.Reussi -> tuile("Défauts effacés", Icone.Coche, e.message.takeUnless { it.startsWith("Défauts effacés") }.orEmpty(), Couleurs.vert) { v.etat.effacement = EtatEffacement.Repos }
        is EtatEffacement.Rate -> tuile("Effacement raté", Icone.Alerte, e.message, Couleurs.rouge) { v.etat.effacement = EtatEffacement.Repos }
    }
}

/**
 * La grande carte « Effacer les défauts » (« .d-eff ») : le halo de sa couleur vient du haut (34 % puis 12 %), liseré
 * teinté, le pictogramme de 40 en clair, le nom, puis le détail. Sans couleur (effacement impossible) : du verre.
 */
@Composable
private fun CarteEffacer(nom: String, icone: Icone, detail: String, k: Color?, modifier: Modifier, onClick: (() -> Unit)?) {
    // « .d-eff » au croquis 175 : le relief d'une carte, rempli de son halo (inchangé : il vient du haut, 34 % puis 12 %), liseré teinté.
    val forme = RoundedCornerShape(RAYON_CARTE)
    val fond = if (k == null) Modifier.verre(RAYON_CARTE) else Modifier.verre(RAYON_CARTE).drawBehind {
        drawRect(Color(0xFF1A1213))
        drawRect(Brush.radialGradient(
            0f to k.copy(alpha = 0.34f), 0.7f to k.copy(alpha = 0.12f), 1f to k.copy(alpha = 0.12f),
            center = Offset(size.width / 2, 0f), radius = size.height * 0.9f,
        ))
    }.border(1.dp, k.copy(alpha = 0.6f), forme)
    var m = modifier.then(fond)
    if (onClick != null) m = m.cible(nom, onClick = onClick)
    Column(m.padding(horizontal = 14.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Picto(icone, if (k == null) Couleurs.pale else melange(Color.White, k, 0.22f), 40.dp)
        Texte(nom, 18, poids = FontWeight.Medium, lignes = 2, centre = true, modifier = Modifier.padding(top = 14.dp))
        if (detail.isNotEmpty()) Text(detail, Modifier.padding(top = 6.dp), maxLines = 3, overflow = TextOverflow.Ellipsis,
            style = styleTexte(13, if (k == null) Couleurs.pale else melange(k, Couleurs.texte, 0.3f), centre = true).copy(fontSize = 13.5.sp))
    }
}
