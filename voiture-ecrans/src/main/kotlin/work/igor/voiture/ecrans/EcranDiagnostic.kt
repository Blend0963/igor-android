package work.igor.voiture.ecrans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import work.igor.theme.defileSansCouper
import work.igor.voiture.CodeDefaut
import work.igor.voiture.Effacement
import work.igor.voiture.Moniteur

/**
 * Le diagnostic (croquis 201) : la voiture montre l'endroit de ce qu'on touche ; le bilan à gauche, les défauts à droite,
 * les contrôles antipollution, la relecture et l'effacement en bas.
 */
@Composable
internal fun EcranDiagnostic(v: Vue) {
    val d = v.voiture.defauts
    val bilan = Regles.bilan(v.voiture, v.ignores, v.maintenant)
    val nouveaux = Regles.nouveauxDefauts(d, v.ignores)
    // Ce qui est montré sur la voiture : le premier défaut à l'ouverture, puis ce qu'on touche.
    var choix by rememberSaveable { mutableStateOf<String?>(null) }
    val code = nouveaux.firstOrNull { it.first.code == choix } ?: nouveaux.firstOrNull().takeIf { choix == null }
    val point = bilan.points.firstOrNull { it.nom == choix }
    val zone = code?.let { Regles.zoneDuCode(it.first.code) } ?: point?.let { ZONES_BILAN[bilan.points.indexOf(it)] }
    val couleur = when { code != null -> if (code.second) Tons.rouge else Tons.or; point != null -> tonDe(point.niveau); else -> Tons.rouge }
    Box(Modifier.corps()) {
        Voiture407(Modifier.padding(start = 272.dp, end = 392.dp, bottom = 86.dp).fillMaxSize(), zone, couleur)
        Column(Modifier.padding(start = 4.dp, top = 4.dp).width(300.dp)) {
            // « 2 points à voir » sur deux lignes ; « Moteur sain · 2 points à surveiller » : le compte passe en dessous.
            val titre = bilan.titre.substringBefore(" · ").replace(" à voir", "\nà voir"); val suite = bilan.titre.substringAfter(" · ", "")
            Mot(titre, if (titre.length > 20) 30f else 40f, poids = FontWeight.Light, lignes = 2, interligne = 1.1f)
            val lu = d?.let { "lu ${Textes.ilYA(it.a, v.maintenant)}" + if (Regles.enLecture(v.voiture)) "" else " · dernières valeurs" }
            Mot(listOfNotNull(suite.ifEmpty { null }, lu).joinToString("\n"), 16f, Tons.gris, modifier = Modifier.padding(top = 6.dp), lignes = 2)
        }
        Column(Modifier.padding(top = 142.dp, bottom = 86.dp).width(286.dp).fillMaxHeight().bosse().padding(horizontal = 18.dp, vertical = 6.dp), Arrangement.SpaceEvenly) {
            bilan.points.forEachIndexed { i, p ->
                Row(Modifier.fillMaxWidth().height(56.dp).filetHaut(i == 0).touche(p.nom) { choix = p.nom }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Voyant(tonDe(p.niveau))
                    Column(Modifier.weight(1f)) { Mot(p.nom, 18f, poids = FontWeight.Medium); Mot(p.detail, 15f, Tons.gris) }
                }
            }
        }
        BoxWithConstraints(Modifier.align(Alignment.TopEnd).width(392.dp).fillMaxHeight().padding(bottom = 86.dp)) {
            Defauts(v, nouveaux, code?.first?.code, maxHeight) { choix = it }
        }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(72.dp), Arrangement.spacedBy(12.dp)) {
            Moniteurs(d?.moniteurs.orEmpty(), Modifier.weight(1f).fillMaxHeight())
            Pilule("Relire", Modifier.fillMaxHeight().bosse(24.dp).touche("Relire") { v.geste(GesteAutoradio.RelireDefauts) }, Trait.Relire)
            BoutonEffacer(v)
        }
    }
}

/** L'endroit de chaque ligne du bilan : voyant, codes, antipollution, prise. */
private val ZONES_BILAN = listOf(ZoneVoiture.Planche, ZoneVoiture.Moteur, ZoneVoiture.Echappement, ZoneVoiture.Planche)

internal fun tonDe(n: Niveau): Color = when (n) { Niveau.Ok -> Tons.vert; Niveau.Surveiller -> Tons.or; Niveau.Alerte -> Tons.rouge; Niveau.Inconnu -> Tons.gris }

/**
 * Les défauts : deux cartes et un défaut ignoré remplissent la colonne, comme au croquis ; au-delà, elle défile. [h] : sa
 * hauteur, dont se déduit celle d'une carte.
 */
@Composable
private fun Defauts(v: Vue, nouveaux: List<Pair<CodeDefaut, Boolean>>, choisi: String?, h: Dp, choisit: (String) -> Unit) {
    val d = v.voiture.defauts
    val connus = d?.let { (it.codes + it.enAttente).filter { c -> c.code in v.ignores }.distinctBy { c -> c.code } }.orEmpty()
    val carte = (h - 78.dp - 28.dp) / 2
    val tient = carte * nouveaux.size.coerceAtLeast(1) + 78.dp * connus.size + 14.dp * (nouveaux.size.coerceAtLeast(1) + connus.size - 1) <= h + 1.dp
    Column(if (tient) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().defileSansCouper(), Arrangement.spacedBy(14.dp)) {
        if (d == null) MotDefauts("Pas encore lus", "La lecture se fait toutes les 60 s, contact mis.", null, carte)
        else if (nouveaux.isEmpty()) MotDefauts("Aucun nouveau défaut", "", Tons.vert, carte)
        for ((c, enregistre) in nouveaux) {
            val k = if (enregistre) Tons.rouge else Tons.or
            Column(
                Modifier.fillMaxWidth().height(carte).then(if (c.code == choisi) Modifier.teinte(k, 22.dp) else Modifier.bosse())
                    .touche("Voir ${c.code}") { choisit(c.code) }.padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Nombre(c.code, 29)
                    Mot(if (enregistre) "enregistré" else "en attente", 16f, k)
                }
                if (c.description.isNotBlank()) Mot(c.description.replaceFirstChar { it.uppercase() }, 18f, lignes = 2, interligne = 1.25f)
                Creuse("Ignorer", "Ignorer", Modifier.align(Alignment.End)) { v.geste(GesteAutoradio.IgnorerCode(c.code, true)) }
            }
        }
        for (c in connus) Row(Modifier.fillMaxWidth().height(78.dp).bosse().padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Mot(buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(c.code) }
                    withStyle(SpanStyle(color = Tons.gris)) { append(" · connu, ignoré") }
                }, 17f)
                val depuis = v.reglages.ignores.firstOrNull { it.code == c.code }?.depuis?.let { "depuis le ${Textes.jour(it, v.zone)}" }
                Mot(listOfNotNull(c.description.ifBlank { null }, depuis).joinToString(" · "), 15f, Tons.gris)
            }
            Creuse("Reprendre", "Ne plus ignorer ${c.code}") { v.geste(GesteAutoradio.IgnorerCode(c.code, false)) }
        }
    }
}

@Composable
private fun MotDefauts(t: String, detail: String, coche: Color?, h: Dp) {
    Column(Modifier.fillMaxWidth().height(h).bosse().padding(18.dp), Arrangement.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (coche != null) AuTrait(Trait.Ok, coche, 28.dp)
            Mot(t, 26f, coche ?: Tons.texte, FontWeight.Light)
        }
        if (detail.isNotEmpty()) Mot(detail, 16f, Tons.gris, modifier = Modifier.padding(top = 6.dp), lignes = 2)
    }
}

/** Une pastille creusée (« creux pil » de 42). */
@Composable
internal fun Creuse(t: String, nom: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Pilule(t, modifier.height(42.dp).gorge(21.dp).touche(nom, onClick = onClick))

@Composable
private fun Moniteurs(m: List<Moniteur>, modifier: Modifier) {
    Row(modifier.bosse().padding(horizontal = 20.dp), if (m.isEmpty()) Arrangement.Start else Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (m.isEmpty()) Mot("Contrôles antipollution : pas encore lus", 16f, Tons.gris)
        for (x in m.take(5)) Row(Modifier.weight(1f, fill = false), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Voyant(if (x.complet) Tons.vert else Tons.or, petit = true)
            Mot(x.nom, 16f, if (x.complet) Color(0xFFCFC9BE) else Tons.or)
        }
        if (m.size > 5) Mot("+ ${m.size - 5}", 16f, if (m.drop(5).all { it.complet }) Color(0xFFCFC9BE) else Tons.or)
    }
}

/** « Effacer les défauts » dans la rangée du bas ; une seconde ligne ne paraît que pour dire pourquoi non, ou ce qui se passe. */
@Composable
private fun BoutonEffacer(v: Vue) {
    val blocage = Regles.blocageEffacement(v.voiture)
    @Composable
    fun b(nom: String, detail: String, trait: Trait, k: Color?, encre: Color, onClick: (() -> Unit)?) {
        val m = Modifier.fillMaxHeight().widthIn(max = 330.dp).then(if (k == null) Modifier.bosse(24.dp) else Modifier.teinte(k, 24.dp))
        Row((if (onClick != null) m.touche(nom, onClick = onClick) else m).padding(horizontal = 18.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            AuTrait(trait, encre)
            Column { Mot(nom, 16f, encre, FontWeight.Medium); if (detail.isNotEmpty()) Mot(detail, 14f, if (k == null) Tons.gris else encre) }
        }
    }
    val efface = { v.geste(GesteAutoradio.EffacerDefauts); Unit }; val repos = { v.etat.effacement = EtatEffacement.Repos }
    val clair = Color(0xFFFFB0AD)
    when (val e = v.etat.effacement) {
        EtatEffacement.Repos -> if (blocage == null) b("Effacer les défauts", "", Trait.Effacer, Tons.rouge, clair, efface)
            else b("Effacer les défauts", blocage, Trait.Effacer, null, Tons.texte, efface)
        is EtatEffacement.EnCours -> b("Effacement en cours…", "ne coupez pas le contact", Trait.Effacer, Tons.or, Tons.or, null)
        is EtatEffacement.Reussi -> b("Défauts effacés", e.message.takeUnless { it.startsWith("Défauts effacés") }.orEmpty(), Trait.Ok, Tons.vert, Tons.vert, repos)
        is EtatEffacement.Rate -> b("Effacement raté", e.message, Trait.Alerte, Tons.rouge, clair, repos)
    }
}

/** La tuile « Effacer les défauts » des réglages, et ses états : possible, impossible (et pourquoi), en cours, réussi, raté. */
@Composable
internal fun TuileEffacer(v: Vue, modifier: Modifier) {
    val blocage = Regles.blocageEffacement(v.voiture)
    @Composable
    fun tuile(nom: String, icone: Icone, detail: String, k: Color?, onClick: (() -> Unit)? = null) = Tuile(nom, modifier, icone, detail, k, enLigne = true, onClick = onClick)
    when (val e = v.etat.effacement) {
        EtatEffacement.Repos ->
            if (blocage == null) tuile("Effacer les défauts", Icone.Balai, "contact mis, moteur arrêté", Couleurs.rouge) { v.geste(GesteAutoradio.EffacerDefauts) }
            else tuile("Effacer les défauts", Icone.Balai, blocage, null) { v.geste(GesteAutoradio.EffacerDefauts) }
        is EtatEffacement.EnCours -> tuile("Effacement en cours…", Icone.Balai, "ne coupez pas le contact", Couleurs.ambre)
        is EtatEffacement.Reussi -> tuile("Défauts effacés", Icone.Coche, e.message.takeUnless { it.startsWith("Défauts effacés") }.orEmpty(), Couleurs.vert) { v.etat.effacement = EtatEffacement.Repos }
        is EtatEffacement.Rate -> tuile("Effacement raté", Icone.Alerte, e.message, Couleurs.rouge) { v.etat.effacement = EtatEffacement.Repos }
    }
}
