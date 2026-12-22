package work.igor.voiture.ecrans

import work.igor.theme.defileSansCouper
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
            // Le bandeau du bilan (« .d-ban » du croquis 175) : du verre teinté par la couleur de l'état, le compte en Rubik 50.
            Row(Modifier.fillMaxWidth().height(84.dp).verreBandeau(RAYON_CARTE, k).padding(horizontal = 23.dp), verticalAlignment = Alignment.CenterVertically) {
                // Le rouge du compte est le rouge clair du croquis (#FF6B73) : le rouge d'Igor se lit mal sur le verre.
                val encre = if (k == Couleurs.rouge) Teintes.rougeClair else k
                // Le compte et son total d'un seul trait (« 4/4 ») : pas de point perdu entre les deux.
                Chiffre(androidx.compose.ui.text.buildAnnotatedString {
                    append("${bilan.bons}")
                    pushStyle(androidx.compose.ui.text.SpanStyle(fontSize = 31.sp, color = encre.copy(alpha = 0.6f), letterSpacing = (-1f).sp))
                    append("/${bilan.total}")
                // Le compte tient dans les 60 du croquis, quelle que soit la largeur de ses chiffres : le titre commence à 115.
                }, 50, encre, modifier = Modifier.width(60.dp).wrapContentWidth(Alignment.Start, unbounded = true))
                Column(Modifier.padding(start = 20.dp)) {
                    Text(bilan.titre, maxLines = 1, overflow = TextOverflow.Ellipsis, style = styleTexte(24).copy(lineHeight = 29.sp))
                    Text(bilan.sousTitre, Modifier.padding(top = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = styleTexte(14, Couleurs.pale).copy(lineHeight = 17.5.sp))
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
    // « .d-mo div » : une case au relief doux (croquis 175), le pictogramme de 19 dans la couleur de l'état.
    Row(modifier.relief(14.dp, doux = true).padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        if (complet != null) Picto(if (complet) Icone.Coche else Icone.Horloge, if (complet) Couleurs.vert else Couleurs.ambre, 19.dp, Modifier.padding(end = 9.dp))
        Text(nom, maxLines = 2, overflow = TextOverflow.Ellipsis, style = styleTexte(14).copy(lineHeight = 16.1.sp))
    }
}

@Composable
private fun CarteDefauts(v: Vue, modifier: Modifier) {
    val d = v.voiture.defauts
    val ignores = v.ignores
    // « .d-k » des défauts : avec des défauts à montrer, la carte se resserre (12 en haut, 10 en bas) pour en tenir trois.
    val enregistres = d?.codes.orEmpty().filter { it.code !in ignores }
    val enAttente = d?.enAttente.orEmpty().filter { it.code !in ignores && enregistres.none { c -> c.code == it.code } }
    val serre = enregistres.isNotEmpty() || enAttente.isNotEmpty()
    Carte(modifier, haut = if (serre) 12.dp else 14.dp, bas = if (serre) 10.dp else 14.dp) {
        Titre("Défauts", if (d != null) "lus ${Textes.ilYA(d.a, v.maintenant)}" else "", bas = 0.dp)
        Column(Modifier.fillMaxWidth().weight(1f).defileSansCouper()) {
            if (d == null) {
                Texte("Pas encore lus", 26, Couleurs.pale, FontWeight.Light, modifier = Modifier.padding(top = 10.dp))
                Texte("La lecture se fait toutes les 60 s, contact mis.", 14, Couleurs.pale, modifier = Modifier.padding(top = 6.dp))
                return@Column
            }
            if (!serre) {
                // « .d-ok » : 14 au-dessus, 8 dessous, la coche de 28 à 10 du texte.
                Row(Modifier.padding(top = 14.dp, bottom = 8.dp).height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Aucun nouveau défaut", maxLines = 1, softWrap = false, style = styleTexte(28, Couleurs.vert, FontWeight.Light).copy(lineHeight = 34.sp))
                    Picto(Icone.Coche, Couleurs.vert, 28.dp, Modifier.padding(start = 10.dp))
                }
            }
            for (c in enregistres) Code(c, "enregistré", Teintes.rougeClair, "Ignorer") { v.geste(GesteAutoradio.IgnorerCode(c.code, true)) }
            for (c in enAttente) Code(c, "en attente", Couleurs.ambre, "Ignorer") { v.geste(GesteAutoradio.IgnorerCode(c.code, true)) }
            val connus = (d.codes + d.enAttente).filter { it.code in ignores }.distinctBy { it.code }
            if (connus.isNotEmpty()) {
                Etiquette("Connus · ignorés", modifier = Modifier.padding(top = 12.dp).offset(y = 2.dp))
                for (c in connus) {
                    val depuis = v.reglages.ignores.firstOrNull { it.code == c.code }?.depuis
                    val suite = if (depuis != null) "ignoré depuis le ${Textes.jour(depuis, v.zone)}" else "ignoré"
                    Code(c, suite, Couleurs.pale, "Ne plus ignorer") { v.geste(GesteAutoradio.IgnorerCode(c.code, false)) }
                }
            }
        }
    }
}

/** Un défaut (« .d-df ») : 8 au-dessus, 64 de haut ; le code en Rubik 19, sa suite, sa description, et son bouton à 12. */
@Composable
private fun Code(c: CodeDefaut, suite: String, k: Color, bouton: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(HAUTEUR_BOUTON), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.code, Modifier.alignByBaseline(), maxLines = 1, softWrap = false, style = styleChiffre(19, Couleurs.texte, FontWeight.Medium, tabulaire = false).copy(letterSpacing = 0.sp, lineHeight = 23.sp))
                Text(suite, Modifier.alignByBaseline().padding(start = 9.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = styleTexte(13, k).copy(fontSize = 13.5.sp))
            }
            if (c.description.isNotBlank()) Text(c.description, maxLines = 1, overflow = TextOverflow.Ellipsis, style = styleTexte(14, Couleurs.pale).copy(lineHeight = 17.5.sp))
        }
        // « .d-df .d-b » : un bouton de 64, 20 de marge, le mot en 15,5.
        Box(Modifier.height(HAUTEUR_BOUTON).verreBouton().cible(bouton, onClick = onClick).padding(horizontal = 21.dp), contentAlignment = Alignment.Center) {
            Text(bouton, Modifier.offset(y = 1.dp), maxLines = 1, softWrap = false, style = styleTexte(15, poids = FontWeight.Medium).copy(fontSize = 15.5.sp))
        }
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
    val fond = if (k == null) Modifier.relief(RAYON_CARTE) else Modifier.relief(RAYON_CARTE, filet = k.copy(alpha = 0.6f), fond = SolidColor(Color(0xFF1A1213))).drawBehind {
        // « radial-gradient(120% 90% at 50% 0%, 34 %, 12 % à 70 %) ».
        haloCss(1.2f, 0.9f, 0.5f, 0f, 0f to k.copy(alpha = 0.34f), 0.7f to k.copy(alpha = 0.12f), 1f to k.copy(alpha = 0.12f))
    }
    var m = modifier.then(fond)
    if (onClick != null) m = m.cible(nom, onClick = onClick)
    val rouge = k == Couleurs.rouge
    Column(m.padding(horizontal = 14.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        // « .d-eff » : le pictogramme de 40 (rouge clair #FF6B73), 14 dessous, le nom (18), 6, le détail (13,5, #D9A4A7).
        Picto(icone, if (k == null) Couleurs.pale else if (rouge) Teintes.rougeClair else melange(Color.White, k, 0.22f), 40.dp)
        Text(nom, Modifier.padding(top = 14.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = styleTexte(18, poids = FontWeight.Medium, centre = true).copy(lineHeight = 22.sp))
        if (detail.isNotEmpty()) Text(detail, Modifier.padding(top = 6.dp), maxLines = 3, overflow = TextOverflow.Ellipsis,
            style = styleTexte(13, if (k == null) Couleurs.pale else if (rouge) Color(0xFFD9A4A7) else melange(k, Couleurs.texte, 0.3f), centre = true).copy(fontSize = 13.5.sp))
    }
}
