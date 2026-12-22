package work.igor.voiture.ecrans

import work.igor.theme.Matiere
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import work.igor.theme.Lettres
import work.igor.theme.verre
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
import work.igor.theme.Teintes
import androidx.compose.ui.draw.drawBehind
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
    // Croquis 172, planche D (« .d-carnet ») : 12 autour, la colonne des gestes fait 208.
    Row(Modifier.fillMaxSize().padding(MARGE_ECRAN), horizontalArrangement = Arrangement.spacedBy(ECART_CARTES)) {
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
                // L'échéancier prend sa hauteur, le carburant le reste.
                Echeancier(v, c, Modifier.fillMaxWidth())
                Carburant(c, Modifier.fillMaxWidth().weight(1f))
            }
        }
        Column(Modifier.width(208.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // L'entretien ou les derniers trajets, à gauche (croquis 147, C).
            val trajetsVus = v.etat.carnetTrajets
            val nGestes = ((c?.gestes ?: GesteCarnet.entries).filter { it != GesteCarnet.Reprendre }).size
            // « .d-cd .d-b » : tous les boutons se partagent la colonne à parts égales (sept au croquis 175 : 67 chacun).
            BoutonCarnet(
                if (trajetsVus) "Entretien" else "Trajets", if (trajetsVus) Icone.Huile else Icone.Liste,
                Modifier.fillMaxWidth().weight(1f, fill = false).height(HAUTEUR_GESTE), chevron = true,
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
                BoutonCarnet(EtatEcrans.nomGeste(g), iconeGeste(g), Modifier.fillMaxWidth().weight(1f, fill = false).height(HAUTEUR_GESTE)) {
                    if (g == GesteCarnet.Plein && c?.plein == true) v.etat.ouvrePlein(v.voiture, c.km, v.reglages.dernierPrixLitre)
                    else v.geste(GesteAutoradio.Carnet(g))
                }
            }
        }
    }
}

/** La hauteur d'un geste quand la colonne a de la place (six boutons la remplissent, comme au croquis) ; moins sinon. */
private val HAUTEUR_GESTE = 90.dp

/** Un bouton de la colonne des gestes (« .d-cd .d-b ») : le pictogramme à gauche, le nom, un chevron s'il ouvre une page. */
@Composable
private fun BoutonCarnet(nom: String, icone: Icone, modifier: Modifier, chevron: Boolean = false, onClick: () -> Unit) {
    Row(modifier.verreBouton().cible(nom, onClick = onClick).padding(horizontal = 17.dp), verticalAlignment = Alignment.CenterVertically) {
        Picto(icone, Couleurs.pale, 24.dp)
        Text(nom, Modifier.weight(1f).padding(start = 13.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = styleTexte(16, Couleurs.texte, FontWeight.Medium).copy(fontSize = 16.5.sp))
        if (chevron) PictoDeTrace(work.igor.voiture.ecrans.igor.TraceIgor.Chevron.trace, Couleurs.pale, 18.dp, trait = 2.1f)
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
        Row(Modifier.fillMaxWidth().height(17.dp), verticalAlignment = Alignment.CenterVertically) {
            Etiquette("Échéancier")
            Text("reçu ${Textes.ilYA(c.a, v.maintenant)}", Modifier.padding(start = 7.dp), maxLines = 1, softWrap = false, style = styleTexte(13, Couleurs.sourd).copy(letterSpacing = 0.13.sp))
            Spacer(Modifier.weight(1f))
            if (prochaine != null) {
                val k = Couleurs.de(Regles.niveau(prochaine.etat))
                Text("prochaine :", Modifier.padding(end = 6.dp), maxLines = 1, softWrap = false, style = styleTexte(13, Couleurs.pale).copy(fontSize = 13.5.sp, letterSpacing = 0.135.sp))
                Text(habilleNombres("${prochaine.nom} · ${Regles.resteEcheance(prochaine)}", tabulaire = true), maxLines = 1, softWrap = false, style = styleTexte(13, k).copy(fontSize = 13.5.sp, letterSpacing = 0.135.sp))
            }
        }
        // Le kilométrage vivant : celui du carnet, plus ce que l'autoradio a roulé depuis (KmVivant).
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Chiffre(c.km?.let { Textes.entier(it) } ?: Textes.VIDE, 46, modifier = Modifier.alignByBaseline())
                    Text("km", Modifier.alignByBaseline().padding(start = 8.dp), maxLines = 1, style = styleTexte(16, Couleurs.pale))
                }
                ligneKm(c)?.let { Texte(it, 13, if (c.recalageEnAttente != null) Couleurs.ambre else Couleurs.sourd, lignes = 1) }
            }
            if (c.recalage) Bouton("Recaler", Icone.Relire, modifier = Modifier.height(CIBLE)) { v.etat.ouvreRecalage(v.voiture) }
        }
        if (echeances.isEmpty()) {
            Texte("Aucune échéance réglée", 16, Couleurs.pale, modifier = Modifier.padding(top = 12.dp))
            return@Carte
        }
        // Le fil (« .d-ec ») : un rond numéroté par échéance, dans l'ordre du carnet, cerclé de la couleur de son état ;
        // la prochaine est pleine. Dessous, son nom et ce qui reste.
        Box(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Box(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 13.dp).height(2.dp).background(Color.White.copy(alpha = 0.1f)))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                echeances.forEachIndexed { i, e ->
                    val k = Couleurs.de(Regles.niveau(e.etat))
                    val pleine = e == prochaine
                    Column(Modifier.weight(1f)) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(if (pleine) k else Matiere.Igor.creux).border(2.dp, k, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Text("${i + 1}", maxLines = 1, style = styleChiffre(14, if (pleine) Color(0xFF10201A) else k, FontWeight.Medium, tabulaire = false).copy(letterSpacing = 0.sp)) }
                        Text(e.nom, Modifier.padding(top = 9.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = styleTexte(16, Couleurs.texte, FontWeight.Medium).copy(fontSize = 16.5.sp, lineHeight = 20.sp))
                        Text(habilleUnites(Regles.resteEcheance(e)), maxLines = 2, overflow = TextOverflow.Ellipsis, style = styleChiffre(16, if (e.etat == EtatEcheance.Ok) Couleurs.pale else k, FontWeight.Normal, tabulaire = false).copy(letterSpacing = 0.sp))
                    }
                }
            }
        }
    }
}

/** « 8 800 km », « dans 593 j » : les chiffres en Rubik (le style de la ligne), les mots et les unités en Barlow, plus petits. */
internal fun habilleUnites(t: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    val mot = SpanStyle(fontFamily = Lettres.barlow, fontSize = 12.5.sp)
    for (m in NOMBRE_UNITE.findAll(t)) {
        // Le mot d'avant (« dans ») garde la taille du chiffre ; seule l'unité d'après est en petit.
        val avant = t.substring(i, m.range.first)
        if (i == 0) withStyle(SpanStyle(fontFamily = Lettres.barlow)) { append(avant) } else withStyle(mot) { append(avant) }
        append(m.value)
        i = m.range.last + 1
    }
    withStyle(mot) { append(t.substring(i)) }
}

private val NOMBRE_UNITE = Regex("""\d[\d\u00A0\u202F ,.]*\d|\d""")

@Composable
private fun Carburant(c: CarnetVu, modifier: Modifier) {
    Carte(modifier) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            Column(Modifier.weight(1.05f).fillMaxHeight()) {
                Box(Modifier.height(14.dp), contentAlignment = Alignment.CenterStart) { Etiquette("Carburant · ${c.mois.size.coerceAtLeast(1)} mois") }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                    Chiffre(Textes.nombre(c.moisEur, 2), 38, modifier = Modifier.alignByBaseline())
                    Text("€ ce mois", Modifier.alignByBaseline().padding(start = 8.dp), maxLines = 1, style = styleTexte(16, Couleurs.pale))
                }
                val mois = c.mois.takeLast(6)
                val max = mois.maxOfOrNull { it.eur }?.coerceAtLeast(1.0) ?: 1.0
                Row(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.Bottom) {
                    mois.forEachIndexed { i, m ->
                        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                            // La barre prend la place qui reste entre le montant et le nom du mois.
                            Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                                val part = (m.eur / max).toFloat().coerceIn(0f, 1f)
                                if (part < 0.97f && part > 0.03f) Spacer(Modifier.weight(1f - part))
                                // Les mois passés en clair neutre, le mois en cours en ambre (« .d-bars », croquis 172).
                                val ce = i == mois.lastIndex
                                val fond = if (ce) Brush.verticalGradient(listOf(Couleurs.ambre, Couleurs.ambre))
                                    else Brush.verticalGradient(listOf(Couleurs.texte.copy(alpha = 0.5f), Couleurs.texte.copy(alpha = 0.22f)))
                                if (m.eur >= 1) Text("${Textes.nombre(m.eur)} €", Modifier.padding(bottom = 4.dp), maxLines = 1, softWrap = false, style = styleChiffre(12, Couleurs.pale, FontWeight.Normal, tabulaire = false).copy(fontSize = 12.5.sp, letterSpacing = 0.sp))
                                if (part > 0.03f) Box(Modifier.fillMaxWidth().weight(part).clip(RoundedCornerShape(5.dp, 5.dp, 2.dp, 2.dp)).background(fond))
                                else Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(fond))
                            }
                            Text(Textes.mois(m.mois), Modifier.padding(top = 5.dp), maxLines = 1, softWrap = false, style = styleTexte(12, if (i == mois.lastIndex) Couleurs.texte else Couleurs.sourd).copy(fontSize = 12.5.sp))
                        }
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Box(Modifier.padding(bottom = 6.dp).height(14.dp), contentAlignment = Alignment.CenterStart) { Etiquette("Derniers pleins") }
                if (c.pleins.isEmpty()) Texte("Aucun plein noté", 16, Couleurs.pale)
                c.pleins.take(4).forEachIndexed { i, p ->
                    // « .d-ln + .d-ln » : le filet est pris sur le haut de la ligne (46 tout compris).
                    val filet = if (i > 0) Modifier.drawBehind { drawRect(Teintes.lisere, size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx())) } else Modifier
                    Row(Modifier.fillMaxWidth().height(46.dp).then(filet), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(habilleNombres("${Textes.jourDe(p.date)} · ${Textes.nombre(p.litres, 1)} L", tabulaire = true), maxLines = 1, softWrap = false, style = styleTexte(16))
                        Text(
                            buildAnnotatedString { append(Textes.nombre(p.eur, 2)); withStyle(SpanStyle(color = Couleurs.pale, fontSize = 13.sp, fontFamily = Lettres.barlow)) { append(" €") } },
                            maxLines = 1, softWrap = false, style = styleChiffre(18, Couleurs.texte, FontWeight.Normal, tabulaire = false).copy(letterSpacing = 0.sp),
                        )
                    }
                }
            }
        }
    }
}
