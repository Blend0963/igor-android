package work.igor.voiture.ecrans.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlin.math.min
import work.igor.theme.Lettres
import work.igor.voiture.conduite.Consommation
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Bloc
import work.igor.voiture.ecrans.Cap
import work.igor.voiture.ecrans.CarnetVu
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Nombre
import work.igor.voiture.ecrans.Regles
import work.igor.voiture.ecrans.Textes
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.TrajetVu
import work.igor.voiture.ecrans.Voyant
import work.igor.voiture.ecrans.gorge
import work.igor.voiture.ecrans.touche
import work.igor.voiture.ecrans.habilleNombres
import work.igor.voiture.envoi.ArretFile

/*
 * Le milieu sans rien de pressé (croquis 201) : la voiture, et dessous la carte du trajet, en cours ou dernier. Pendant un
 * guidage que rien ne dessine (« continuez »), la carte prend toute la place entre les boutons et la rue, avec sa courbe.
 */

/** La hauteur de la carte sous la voiture. */
val HAUTEUR_CARTE_TRAJET = 176.dp

/** Le trajet en cours. [pleine] : toute la hauteur donnée, les chiffres au-dessus de la courbe et ses légendes. */
@Composable
internal fun CarteTrajetEnCours(c: CroisiereVue, modifier: Modifier = Modifier, pleine: Boolean = false, onBord: (() -> Unit)? = null) {
    Bloc(modifier) {
        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 15.dp)) {
            // « trajet en cours · conduite souple » : l'étiquette à gauche, la conduite à droite, comme au croquis.
            val style = c.titre.substringAfter(" · ", "")
            Entete(c.titre.substringBefore(" · "), listOf(c.droite, style).filter { it.isNotEmpty() }.joinToString(" · "))
            if (pleine) {
                Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(34.dp)) { TroisChiffres(c) }
                Box(Modifier.fillMaxWidth().weight(1f).padding(top = 10.dp)) {
                    Courbe(c, Modifier.fillMaxSize(), onBord)
                    Mot(c.titreConso, 14f, Tons.gris, modifier = Modifier.padding(start = 14.dp, top = 9.dp))
                    c.maintenant?.let { m ->
                        Mot(buildAnnotatedString { append("maintenant "); withStyle(SpanStyle(color = Tons.vert, fontFamily = Lettres.rubik)) { append(m.mot) }; append(" ${m.unite.mot}") },
                            14f, Tons.gris, Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = 9.dp))
                    }
                }
            } else Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(34.dp)) {
                TroisChiffres(c)
                Courbe(c, Modifier.weight(1f).height(88.dp), onBord)
            }
            // La moyenne, les litres et les accélérations fortes : une ligne sous les chiffres.
            Mot(details(c), 15f, Tons.gris, Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun TroisChiffres(c: CroisiereVue) {
    ChiffreTrajet("distance", Textes.nombre(c.distanceKm, 1), "km")
    ChiffreTrajet("coût", c.total?.let { approche(c) + Textes.nombre(it, 2) } ?: Textes.VIDE, "€")
    ChiffreTrajet("éco", c.eco?.toString() ?: Textes.VIDE, "/100", Tons.vert)
}

private fun approche(c: CroisiereVue) = if (c.reelle) "" else "≈ "

private fun details(c: CroisiereVue): AnnotatedString {
    val a = VueMilieuRegles.accelerations(c.accelerations)
    val l = listOfNotNull(c.moyenne?.let { "moyenne ${Consommation.mot(it, c.reelle)} L/100" }, "${approche(c)}${Textes.nombre(c.litres, 1)} L consommés", a.takeIf { it.isNotEmpty() })
    return work.igor.voiture.ecrans.habilleNombres(l.joinToString(" · "), couleur = Tons.texte)
}

@Composable
private fun Entete(nom: String, droite: String) = Row(Modifier.fillMaxWidth().height(19.dp), verticalAlignment = Alignment.CenterVertically) {
    Cap(nom)
    Mot(droite, 16f, Tons.gris, modifier = Modifier.weight(1f).padding(start = 14.dp).wrapContentWidth(Alignment.End))
}

/** Ce que coûte le trajet, en direct (croquis 244, B) : le total, les péages passés, le carburant brûlé. */
@Composable
internal fun CarteCoutTrajet(c: CroisiereVue, modifier: Modifier = Modifier) {
    val total = c.total ?: return
    Bloc(modifier) {
        Row(Modifier.fillMaxSize().padding(horizontal = 26.dp), Arrangement.spacedBy(26.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Mot(work.igor.voiture.ecrans.habilleNombres("Trajet en cours · ${Textes.nombre(c.distanceKm, if (c.distanceKm < 10) 1 else 0)} km · ${work.igor.commun.voiture.ResumeTrajet.duree(c.dureeMin * 60_000L)}"), 17f, Tons.gris, lignes = 1)
                Nombre(approche(c) + Textes.nombre(total, 2), 52, "€", interligne = 1.2f)
            }
            Part("Péages", c.peagesEur, work.igor.voiture.ecrans.BLEU_PEAGE)
            if (c.eur != null) Part("Carburant", c.eur, work.igor.voiture.ecrans.VERT_CARBURANT, approche(c))
        }
    }
}

@Composable
private fun Part(nom: String, eur: Double, k: Color, devant: String = "") = Column {
    Mot(nom, 17f, k)
    Nombre(devant + Textes.nombre(eur, 2), 32, "€", interligne = 1.2f)
}

/** Un chiffre de 44 et son nom au-dessus. */
@Composable
private fun ChiffreTrajet(nom: String, valeur: String, unite: String, c: Color = Tons.texte, taille: Int = 44) = Column {
    Mot(nom, 16f, Tons.gris)
    Nombre(valeur, taille, unite, c, interligne = 1.15f)
}

/** Le dernier trajet (voiture arrêtée) et la prochaine échéance du carnet. [t] nul : aucun trajet gardé. */
@Composable
internal fun CarteDernierTrajet(t: TrajetVu?, pauses: String, carnet: CarnetVu?, refus: ArretFile?, modifier: Modifier = Modifier) {
    Bloc(modifier) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 15.dp)) {
            // Quatre chiffres en 1024 × 600 : un peu plus petits, pour tenir sur la rangée.
            val serre = maxWidth < 540.dp && t?.eur != null
            Column(Modifier.fillMaxSize()) {
                Entete(t?.titre ?: "Dernier trajet", listOf(t?.droite.orEmpty(), pauses).filter { it.isNotEmpty() }.joinToString(" · "))
                if (t == null) Mot("Aucun trajet enregistré", 20f, Tons.gris, modifier = Modifier.padding(top = 22.dp))
                else Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(if (serre) 22.dp else 34.dp)) {
                    val n = if (serre) 36 else 44
                    ChiffreTrajet("distance", Textes.nombre(t.distanceKm, 1), "km", taille = n)
                    ChiffreTrajet("durée", Textes.nombre(t.dureeMin), "min", taille = n)
                    ChiffreTrajet("conso", (if (t.reelle || t.litres == null) "" else "≈ ") + Textes.nombre(t.litres, 1), "L", taille = n)
                    if (t.eur != null) ChiffreTrajet("coût", Textes.nombre(t.eur, 2), "€", taille = n)
                }
                Spacer(Modifier.weight(1f))
                LigneEcheance(carnet, refus)
            }
        }
    }
}

/** La prochaine échéance du carnet : son voyant, son nom, ce qui reste, son état. */
@Composable
private fun LigneEcheance(carnet: CarnetVu?, refus: ArretFile?) {
    val e = Regles.prochaineEcheance(carnet)
    val k = if (e != null) Couleurs.de(Regles.niveau(e.etat)) else if (refus == null) Tons.gris else Tons.or
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        AuTrait(Trait.Huile, k, 20.dp)
        if (e == null) Mot(Regles.phraseCarnet(refus), 16f, k, modifier = Modifier.weight(1f))
        else {
            Mot(work.igor.voiture.ecrans.habilleNombres("${e.nom} · ${Regles.resteEcheance(e)}"), 16f, modifier = Modifier.weight(1f, fill = false))
            Voyant(k, petit = true)
            Mot(Regles.motEcheance(e.etat), 15f, k)
        }
    }
}

/** La courbe des 15 dernières minutes (90 points de 0 à 30 L/100) dans son creux, la moyenne en pointillé. */
@Composable
private fun Courbe(c: CroisiereVue, modifier: Modifier, onBord: (() -> Unit)? = null) {
    Box(modifier.gorge(16.dp).then(if (onBord != null) Modifier.touche("Ordinateur de bord", onClick = onBord) else Modifier).semantics { contentDescription = c.titreConso }.padding(horizontal = 10.dp, vertical = 8.dp).drawWithCache {
        val haut = 30.0; val points = c.courbe
        fun y(v: Double) = size.height * (1 - (v / haut).coerceIn(0.0, 1.0)).toFloat() * 0.94f + size.height * 0.03f
        val ligne = Path(); val aire = Path()
        if (points.size >= 2) {
            val pas = size.width / (maxOf(points.size, 90) - 1); val x0 = size.width - pas * (points.size - 1)
            points.forEachIndexed { i, v -> if (i == 0) ligne.moveTo(x0, y(v)) else ligne.lineTo(x0 + pas * i, y(v)) }
            aire.addPath(ligne); aire.lineTo(size.width, size.height); aire.lineTo(x0, size.height); aire.close()
        }
        val tirets = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())); val trait = Stroke(2.2.dp.toPx())
        onDrawBehind {
            drawPath(aire, Tons.vert.copy(alpha = 0.2f)); drawPath(ligne, Tons.vert, style = trait)
            c.moyenne?.let { m -> drawLine(Tons.vert.copy(alpha = 0.6f), Offset(0f, y(m)), Offset(size.width, y(m)), 1.dp.toPx(), pathEffect = tirets) }
        }
    })
}
