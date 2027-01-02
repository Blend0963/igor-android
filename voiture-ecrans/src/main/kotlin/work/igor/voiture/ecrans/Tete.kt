package work.igor.voiture.ecrans

import work.igor.theme.couleurVivante
import work.igor.theme.placeDeChoix
import work.igor.theme.PlacesChoix
import work.igor.theme.MatiereGlissante
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import work.igor.voiture.EtatLiaison
import work.igor.voiture.ecrans.igor.BandeauIgor
import work.igor.voiture.ecrans.igor.OeilIgor
import work.igor.voiture.ecrans.igor.occupeBandeau
import work.igor.voiture.ecrans.route.CarteVitesseRegles
import work.igor.voiture.igor.SortieIgor

/** La hauteur de la rangée du haut (croquis 201). Elle n'a ni fond ni filet : la lueur de l'écran passe derrière d'un seul tenant. */
internal val HAUTEUR_TETE = 62.dp

/** La marge entre deux morceaux de la tête. */
private val ECART = 14.dp

/** La signature d'Igor, la même qu'au mur : l'œil au trait fin, puis IGOR en capitales grises très espacées (mur : 38 / 2,5 / 13 et 22). */
internal object SignatureIgor {
    val OEIL = 30.dp; val ANNEAU = OEIL * (2.5f / 38f); val PUPILLE = OEIL * (13f / 38f)
    @Composable fun Nom() = Text("IGOR", maxLines = 1, softWrap = false, style = lettres(17.4f, Color(0xFFA29C92), FontWeight.Medium, 1.15f).let { it.copy(letterSpacing = it.fontSize * .42f) })
}

/** Ce que dit la petite ligne sous « IGOR » : l'eau et la batterie en lecture, sinon l'état de la liaison. */
internal fun ligneTete(v: Vue): String {
    val mesures = CarteVitesseRegles.motBandeau(v.voiture).replace(" °C", "°")
    val etat = if (v.voiture.liaison == EtatLiaison.Lecture && mesures.isNotEmpty()) "" else Regles.phraseBandeau(v.voiture)
    return listOf(etat, mesures).filter { it.isNotEmpty() }.joinToString(Regles.SEPARATEUR)
}

/** « 7 °C · couvert » → « 7° · couvert ». */
internal fun meteoTete(t: String): String = t.replace(Regex("""^(-?\d+)\s?°C"""), "$1°")

/**
 * La tête (croquis 201) : la signature d'Igor et une ligne d'état ; les cinq onglets dans leur creux ; la météo et l'heure. Les
 * onglets ne bougent jamais : leur place est celle du croquis, calculée avec les textes de référence. Une météo plus longue
 * (« 7° · couvert ») prend la place libre à droite des onglets : la plus longue coupe qui tient.
 */
@Composable
internal fun Tete(v: Vue, meteo: String?, igor: SortieIgor, carburant: work.igor.voiture.ecrans.bord.CarburantVu? = null) {
    val mesureur = rememberTextMeasurer(); val d = LocalDensity.current
    val style = lettres(17f, Tons.gris)
    val (coupes, largeurs) = remember(meteo, d) {
        val c = Regles.coupesMeteo(meteo).map(::meteoTete)
        c to c.map { mesureur.measure(it, style, maxLines = 1, softWrap = false).size.width }
    }
    val (refGauche, refMeteo) = remember(d) {
        mesureur.measure("eau 88° · 14,1 V", lettres(14.5f), maxLines = 1, softWrap = false).size.width to mesureur.measure("7°", style, maxLines = 1, softWrap = false).size.width
    }
    val occupe = igor.occupeBandeau()
    Layout(
        modifier = Modifier.fillMaxWidth().height(HAUTEUR_TETE).padding(start = 20.dp, end = 24.dp),
        content = {
            Row(horizontalArrangement = Arrangement.spacedBy(ECART), verticalAlignment = Alignment.CenterVertically) {
                OeilIgor(igor, SignatureIgor.OEIL, SignatureIgor.ANNEAU, SignatureIgor.PUPILLE) { v.geste(GesteAutoradio.OeilIgor) }
                Column {
                    SignatureIgor.Nom()
                    if (!occupe) Mot(ligneTete(v), 14.5f, if (v.voiture.liaison == EtatLiaison.Coupee) Tons.or else Tons.gris)
                }
            }
            // Une bulle d'Igor, ou « Igor parle », prend la place des onglets le temps qu'il faut.
            if (occupe) Box { CotesAnciennes { BandeauIgor(igor) { v.geste(GesteAutoradio.BulleIgor) } } } else BarreOnglets(v)
            // Hors ligne : dit, jamais bloquant. Ce qui attend part quand Igor répond.
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!occupe && carburant != null) PastilleCarburant(carburant) { v.etat.ouvreCarburant() }
                if (v.reglages.tunnel.etat == work.igor.voiture.tunnel.EtatTunnel.Direct) BoutonTunnel(v)
                else if (v.lien != EtatLien.EnDirect || v.voiture.file.horsLigne) { AuTrait(Trait.Coupe, Tons.or, 22.dp); Mot("hors ligne", 15f, Tons.or, modifier = Modifier.padding(end = 8.dp)) }
                else if (v.voiture.file.enAttente > 0) { AuTrait(Trait.Envoi, Tons.gris, 20.dp); Mot("${v.voiture.file.enAttente}", 15f, Tons.gris, modifier = Modifier.padding(end = 8.dp)) }
            }
            Box { if (coupes.isNotEmpty()) AuTrait(traitMeteo(meteo), Tons.gris) }
            Layout(content = { for (c in coupes) Text(c, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, style = style) }) { m, c ->
                val p = m.getOrNull(Regles.coupeMeteo(largeurs, c.maxWidth))?.measure(Constraints())
                layout(p?.width ?: 0, p?.height ?: 0) { p?.place(0, 0) }
            }
            Chiffre(Textes.heure(v.maintenant, v.zone), 34, Tons.texte, interligne = 1.185f, serre = 0f, tabulaire = false)
        },
    ) { m, c ->
        val e = ECART.roundToPx(); val pict = 24.dp.roundToPx(); val entre = 8.dp.roundToPx()
        val libre = c.copy(minWidth = 0, minHeight = 0)
        val pAttente = m[2].measure(libre); val pPicto = m[3].measure(libre); val pHeure = m[5].measure(libre)
        val droite = c.maxWidth - pHeure.width - e
        val pGauche: Placeable; val pMilieu: Placeable; val pTexte: Placeable; val xMilieu: Int
        val sansMeteo = coupes.isEmpty()
        if (occupe) {
            pGauche = m[0].measure(libre)
            pTexte = m[4].measure(libre.copy(maxWidth = largeurs.firstOrNull() ?: 0))
            xMilieu = pGauche.width + e
            val prise = (if (sansMeteo) 0 else pict + entre + pTexte.width + e) + pAttente.width
            pMilieu = m[1].measure(Constraints(maxWidth = (droite - prise - xMilieu).coerceAtLeast(0)))
        } else {
            // La place des onglets au croquis : deux ressorts égaux de part et d'autre, avec « eau 88° · 14,1 V » et « 7° ».
            pMilieu = m[1].measure(libre)
            val ref = pict + 2.dp.roundToPx() + e + refGauche
            val reste = (c.maxWidth - ref - pMilieu.width - (pict + entre + refMeteo) - pHeure.width - 6 * e).coerceAtLeast(0)
            xMilieu = ref + 2 * e + reste / 2
            pGauche = m[0].measure(libre.copy(maxWidth = (xMilieu - e).coerceAtLeast(0)))
            val place = droite - (xMilieu + pMilieu.width + e) - pAttente.width - pict - entre
            pTexte = m[4].measure(libre.copy(maxWidth = place.coerceAtLeast(refMeteo)))
        }
        layout(c.maxWidth, c.maxHeight) {
            fun pose(q: Placeable, x: Int) = q.place(x, (c.maxHeight - q.height) / 2)
            pose(pGauche, 0); pose(pMilieu, xMilieu); pose(pHeure, c.maxWidth - pHeure.width)
            val xTexte = droite - pTexte.width
            val xMeteo = if (sansMeteo) droite else xTexte - entre - pict
            if (!sansMeteo) { pose(pTexte, xTexte); pose(pPicto, xMeteo) }
            pose(pAttente, xMeteo - pAttente.width)
        }
    }
}

/** L'autonomie d'un coup d'œil ; sur la réserve, en ambre. Touchée, la page Carburant. */
@Composable
private fun PastilleCarburant(c: work.igor.voiture.ecrans.bord.CarburantVu, onClick: () -> Unit) {
    val k = if (c.reserve) Tons.or else Tons.gris
    Row(
        Modifier.padding(end = 10.dp).then(if (c.reserve) Modifier.teinte(Tons.or, 20.dp) else Modifier).touche("Carburant", onClick = onClick).height(40.dp).padding(horizontal = if (c.reserve) 12.dp else 4.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) { AuTrait(Trait.Pompe, k, 20.dp); Mot(c.texte, 16f, k) }
}

/** Le tunnel quitté pour une application : dit, et le chemin du retour d'un toucher. */
@Composable
private fun BoutonTunnel(v: Vue) = Row(
    Modifier.padding(end = 10.dp).bosse(20.dp).touche("Revenir au tunnel") { v.geste(GesteTunnel.Reprendre) }.height(40.dp).padding(horizontal = 12.dp),
    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) { AuTrait(Trait.Tunnel, Tons.or, 22.dp); Mot("Revenir", 15f, Tons.or) }

@Composable
private fun BarreOnglets(v: Vue) {
    val places = remember { PlacesChoix() }
    Box(Modifier.gorge(24.dp).padding(4.dp)) {
        MatiereGlissante(places, if (v.etat.plus) -1 else v.etat.onglet.ordinal, Onglet.entries.size, Modifier.plaquette(20.dp))
        Row { for (o in Onglet.entries) {
            val choisi = v.etat.onglet == o && !v.etat.plus
            Box(
                Modifier.placeDeChoix(places, o.ordinal).touche(o.nom) { v.etat.va(o) }.height(40.dp).padding(horizontal = 19.dp),
                contentAlignment = Alignment.Center,
            ) { Mot(o.nom, 17f, couleurVivante(if (choisi) Color.White else GRIS_ONGLET), FontWeight.Medium) }
        } }
    }
}

internal val GRIS_ONGLET = Color(0xFFAAA49A)

/** Le pictogramme de la météo d'après ses mots ; le nuage de pluie du croquis quand ils n'en disent rien de plus précis. */
internal fun traitMeteo(t: String?): Trait {
    val m = t.orEmpty().lowercase()
    return when {
        "orage" in m -> Trait.Orage
        "neige" in m || "verglas" in m -> Trait.Neige
        "brouillard" in m || "brume" in m -> Trait.Brouillard
        "pluie" in m || "averse" in m || "bruine" in m -> Trait.Pluie
        "vent" in m || "tempête" in m -> Trait.Vent
        "soleil" in m || "dégagé" in m || "clair" in m || "ensoleill" in m -> Trait.Soleil
        "couvert" in m || "nuage" in m -> Trait.Nuage
        else -> Trait.Pluie
    }
}
