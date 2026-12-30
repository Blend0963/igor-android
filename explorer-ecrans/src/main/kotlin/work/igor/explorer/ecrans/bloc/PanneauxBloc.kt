package work.igor.explorer.ecrans.bloc

import work.igor.theme.couleurVivante
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.ModeDeplacement
import work.igor.commun.explorer.ModeSport
import work.igor.commun.explorer.PlaceNommee
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.explorer.guidage.TriStations
import work.igor.explorer.ecrans.etat.*
import work.igor.explorer.ecrans.panneaux.GrilleCategories
import work.igor.explorer.ecrans.panneaux.ListeLieux
import work.igor.explorer.ecrans.panneaux.PanneauLieu
import work.igor.explorer.ecrans.panneaux.PanneauTrajets
import work.igor.explorer.ecrans.panneaux.SuiteMesLieux
import work.igor.explorer.ecrans.panneaux.SuiteVoix
import work.igor.explorer.ecrans.panneaux.VueAutour
import work.igor.explorer.ecrans.panneaux.VueFamilles
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.HeureChercher
import work.igor.explorer.ecrans.ui.LienTexte
import work.igor.explorer.ecrans.ui.Mot
import work.igor.explorer.ecrans.ui.PuceEtat
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Texte
import work.igor.explorer.ecrans.ui.TonPuce

/*
 * Les panneaux des croquis 200 et 211, dans leur mise en page ; dessous, en faisant défiler, ce que les panneaux d'Explorer savaient
 * faire de plus. Les états et les actions sont ceux d'Explorer.
 */

/** Les panneaux que le croquis dessine ; les autres gardent leur contenu dans le même volet. */
internal fun contenuDuBloc(p: Panneau) = p in setOf(Panneau.STATIONS, Panneau.LIEUX, Panneau.CALQUES, Panneau.TRAJETS, Panneau.VOIX, Panneau.RECHERCHE)

@Composable
internal fun ContenuBloc(p: Panneau, etat: ExplorerEtat, ctx: ContexteExplorer, pilote: PiloteBloc) = when (p) {
    Panneau.STATIONS -> Stations(etat)
    Panneau.LIEUX -> SensDuRegard(etat)
    // La voix se règle avec les calques (croquis 211).
    Panneau.CALQUES, Panneau.VOIX -> Calques(etat, ctx)
    Panneau.TRAJETS -> Trajets(etat, ctx)
    else -> Recherche(etat)
}

/** Des pilules qui défilent d'un bord à l'autre du volet. */
@Composable
internal fun RangDefilant(haut: Dp, bas: Dp, contenu: @Composable RowScope.() -> Unit) = Row(
    rememberScrollState().let { d ->
        // Coupées au bord des lignes, comme sur le croquis, mais en s'effaçant : ni pilule ni ombre tranchée net.
        Modifier.layout { m, c ->
            val e = 12.dp.roundToPx()
            val p = m.measure(c.copy(minWidth = c.maxWidth + 2 * e, maxWidth = c.maxWidth + 2 * e))
            layout(c.maxWidth, p.height) { p.place(-e, 0) }
        }.effaceCotes({ d.canScrollBackward }, { d.canScrollForward }).horizontalScroll(d).padding(start = 12.dp, end = 12.dp, top = haut, bottom = bas)
    },
    Arrangement.spacedBy(8.dp), content = contenu,
)

@Composable
private fun Titre(t: String, etat: ExplorerEtat, sortie: String = "Retour") = Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Leger(t, 25.sp, Modifier.weight(1f), hauteur = 30.sp)
    Sortie(etat, sortie)
}

@Composable
private fun Sortie(etat: ExplorerEtat, mot: String, modifier: Modifier = Modifier) = Texte(mot, DOUX, 15.sp, modifier.clickable(role = Role.Button) { etat.retour() }.padding(8.dp), lignes = 1, hauteurLigne = 18.sp)

/** Une tuile de 58 dp (les lieux gardés, les façons d'y aller). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TuileBloc(nom: String, picto: String, modifier: Modifier = Modifier, choisie: Boolean = false, long: (() -> Unit)? = null, onClick: () -> Unit) =
    Column(modifier.height(58.dp).poseBloc(17.dp, couleurVivante(if (choisie) Color(0xFF5A5A5A) else Color(0xFF343434)), couleurVivante(if (choisie) Color(0xFF424242) else Color(0xFF292929)))
        .combinedClickable(role = Role.Button, onLongClick = long, onClick = onClick).semantics { selected = choisie },
        Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Trait(picto, CLAIR, 20.dp)
        Texte(nom, CLAIR, 13.sp, poids = FontWeight.Medium, lignes = 1, hauteurLigne = 15.6.sp)
    }

@Composable
private fun RowScope.NomDetail(nom: String, detail: String? = null) = Column(Modifier.weight(1f)) {
    Texte(nom, CLAIR, 16.sp, lignes = 1, hauteurLigne = 19.sp)
    if (detail != null) Texte(detail, DOUX, 13.sp, Modifier.padding(top = 1.dp), lignes = 2, hauteurLigne = 15.6.sp)
}

@Composable
private fun Stations(etat: ExplorerEtat) {
    val st = etat.stations
    val tri by st.tri.collectAsState(); val carburant by st.carburant.collectAsState()
    val lignes by st.lignes.collectAsState(); val note by st.note.collectAsState(); val enCours by st.enCours.collectAsState()
    LaunchedEffect(Unit) { st.cherche() }
    Titre("Stations", etat)
    RangDefilant(0.dp, 10.dp) {
        Pilule(carburant.nom, "pompe", work.igor.commun.explorer.bloc.FamilleBloc.STATIONS.couleur, onClick = st::carburantSuivant)
        for (t in TriStations.entries) if (t != TriStations.TRAJET) Pilule(t.nom, null, if (t == tri) CLAIR else null, Modifier.semantics { selected = t == tri }) { st.trie(t) }
    }
    if (lignes.isEmpty()) { Texte(if (enCours) "Recherche des stations…" else note.orEmpty(), DOUX, 15.sp, Modifier.padding(horizontal = 4.dp, vertical = 10.dp)); return }
    Lignes {
        lignes.forEachIndexed { i, l ->
            Ligne(i == 0, onClick = { st.prixDe.value = null; etat.itineraires.versStation(l) }) {
                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { Trait("pompe", if (l.moinsChere) VERT else work.igor.commun.explorer.bloc.FamilleBloc.STATIONS.couleur, 21.dp) }
                NomDetail(l.station.marque.ifBlank { l.station.nom }.ifBlank { "Station" }, l.detail)
                Leger(l.prixTexte, 15.sp, couleur = when { l.moinsChere -> VERT; l.rupture != null -> ROUGE_PUCE; else -> DOUX }, poids = FontWeight.Normal)
            }
        }
    }
    note?.let { Texte(it, DOUX, 13.5.sp, Modifier.padding(horizontal = 4.dp, vertical = 10.dp), hauteurLigne = 18.9.sp) }
}

internal val VERT = Color(0xFF8FD19E)
internal val AMBRE = Color(0xFFF0BD63)
internal val ROUGE_PUCE = Color(0xFFF2807B)

/** « Dans le sens où vous regardez » : la boussole et ce qu'il y a devant ; fermé, on revient à la recherche. */
@Composable
private fun SensDuRegard(etat: ExplorerEtat) {
    val autour by etat.chercher.autour.actif.collectAsState()
    if (autour) VueAutour(etat) else LaunchedEffect(Unit) { etat.retour() }
}

/** Maison, Travail (et leur temps, quand on le sait), Favoris ; un appui long change le lieu. */
@Composable
private fun TroisLieux(etat: ExplorerEtat, ici: PointGeo?, mode: ModeDeplacement) {
    val mes by etat.chercher.mesLieux.collectAsState(); val maisonHA by etat.chercher.maison.collectAsState()
    val favoris by etat.recherche.favorisOuverts.collectAsState(); val attendu by etat.recherche.aDefinir.collectAsState()
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), Arrangement.spacedBy(9.dp)) {
        for ((p, picto) in listOf(PlaceNommee.MAISON to "maison", PlaceNommee.TRAVAIL to "agenda")) {
            val m = remember(mes, maisonHA) { etat.monLieu(p) }?.let { l -> ici?.let { Distance.metres(it, l.position) } }?.takeIf { it >= 80 }
            TuileBloc(listOfNotNull(if (p == PlaceNommee.MAISON) "Maison" else "Travail", m?.let { Distance.temps(it, mode) }).joinToString(" · "), picto, Modifier.weight(1f), choisie = attendu == p, long = { etat.appuiLongMonLieu(p) }) { etat.toucheMonLieu(p) }
        }
        TuileBloc("Favoris", "coeur", Modifier.weight(1f), choisie = favoris) { etat.basculeFavoris() }
    }
    SuiteMesLieux(etat)
}

@Composable
private fun Loin(ici: PointGeo?, p: PointGeo) { if (ici != null) Texte(Formats.distance(Distance.metres(ici, p)), DOUX, 14.5.sp, lignes = 1) }

/** Une tuile de « Sur la carte » : ce qu'elle montre, et son interrupteur. */
@Composable
private fun TuileCalque(nom: String, allume: Boolean, modifier: Modifier, onChange: () -> Unit) = Row(
    modifier.height(52.dp).then(if (allume) Modifier.poseBloc(18.dp, Color(0xFF4A4A4A), Color(0xFF373737)) else Modifier.poseBloc(18.dp))
        .clickable(role = Role.Switch, onClick = onChange).semantics { selected = allume }.padding(start = 14.dp, end = 11.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) { Texte(nom, CLAIR, 14.5.sp, Modifier.weight(1f), FontWeight.Medium, lignes = 2, hauteurLigne = 16.7.sp); BasculeBloc(allume, petite = true) }

/** Ce que la carte montre, et la voix du guidage ; dessous, les genres de lieux et qui parle. */
@Composable
private fun Calques(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val r by etat.carte.reglages.collectAsState()
    val modes by etat.chercher.couche.modesTransport.collectAsState(); val eteintes by etat.chercher.couche.eteintes.collectAsState()
    val voix by etat.voix.mode.collectAsState()
    val offerts = ModeSport.calquesOfferts(r.mode); val montres = ModeSport.calquesMontres(r)
    fun calque(c: Calque, nom: String = c.nom) = if (c in offerts) Triple(nom, c in montres, { etat.carte.bascule(c, c !in montres) }) else null
    Titre("Sur la carte", etat, "Terminé")
    listOfNotNull(
        calque(Calque.TRAFIC, "Trafic"), calque(Calque.TRANSPORTS, "Transports en commun"), calque(Calque.SOUVENIRS, "Souvenirs"), calque(Calque.TRAJETS, "Mes trajets"),
        Triple("Zoom aux carrefours", r.zoomCarrefour) { etat.carte.zoomCarrefour(!r.zoomCarrefour) },
        calque(Calque.RELIEF, "Relief et altitudes"), Triple("Vue satellite", r.satellite) { etat.carte.satellite(!r.satellite) },
        calque(Calque.SENTIERS), calque(Calque.PISTES),
    ).chunked(2).forEachIndexed { i, rang ->
        Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else 9.dp), Arrangement.spacedBy(9.dp)) {
            for ((nom, la, change) in rang) TuileCalque(nom, la, Modifier.weight(1f), change)
            if (rang.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    Etiquette("LA VOIX DU GUIDAGE", Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 7.dp))
    val choix = listOf(ModeVoix.MUET, ModeVoix.ALERTES, ModeVoix.TOUT)
    Segments(listOf("Muette", "Alertes", "Tout"), choix.indexOf(voix)) { etat.voix.choisis(choix[it]) }
    SuiteVoix(etat, ctx)
    VueFamilles(eteintes, onFamille = { f, on -> etat.basculeFamille(f, on) }, onTout = { etat.toutesLesFamilles(it) }, modes = modes, onMode = { etat.basculeModeTransport(it) })
}

@Composable
private fun Trajets(etat: ExplorerEtat, ctx: ContexteExplorer) = Box(Modifier.fillMaxWidth().padding(top = 4.dp)) {
    // Le carnet a déjà son titre : seul « Retour » s'y ajoute.
    Column(Modifier.fillMaxWidth()) { PanneauTrajets(etat, ctx) }
    Sortie(etat, "Retour", Modifier.align(Alignment.TopEnd))
}

/** La saisie, dans la barre : retour, le texte, l'effacer, et l'œil pour poser la question à Igor. */
@Composable
internal fun SaisieRecherche(etat: ExplorerEtat, modifier: Modifier) {
    val texte by etat.recherche.texte.collectAsState()
    val attendu by etat.recherche.aDefinir.collectAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(modifier.height(56.dp).verreBloc(28.dp).padding(end = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(51.dp, 56.dp).clickable(role = Role.Button, onClick = etat::fermePanneaux).semantics { contentDescription = "Retour" }, contentAlignment = Alignment.CenterStart) { Trait("retour", CASSE, 21.dp, Modifier.padding(start = 18.dp)) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (texte.isEmpty()) Texte(attendu?.let { if (it == PlaceNommee.MAISON) "Votre maison" else "Votre travail" } ?: "Où allez-vous ?", Color(0xFF8D887F), 16.5.sp, lignes = 1)
            BasicTextField(texte, etat::ecrit, Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Où allez-vous ?" }, singleLine = true,
                textStyle = TextStyle(fontFamily = work.igor.explorer.ecrans.ui.Barlow, color = CASSE, fontSize = 16.5.sp), cursorBrush = SolidColor(ROUGE),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { etat.chercheMaintenant() }))
        }
        if (texte.isNotEmpty()) Box(Modifier.size(42.dp).clickable(role = Role.Button) { etat.ecrit("") }.semantics { contentDescription = "Effacer" }, contentAlignment = Alignment.Center) { Trait("croix", DOUX, 18.dp) }
        Box(Modifier.size(42.dp).clickable(role = Role.Button) { etat.demandeAIgor(texte) }.semantics { contentDescription = "Demander à Igor" }) { OeilBloc() }
    }
}

/** Ce que la recherche trouve (ou l'historique) d'abord, dans les lignes du croquis ; puis les modes, mes lieux, les genres. */
@Composable
private fun Recherche(etat: ExplorerEtat, maintenant: LocalDateTime = HeureChercher.current ?: LocalDateTime.now()) {
    val r = etat.recherche
    val texte by r.texte.collectAsState(); val mode by r.mode.collectAsState(); val message by r.message.collectAsState()
    val resultats by r.resultats.collectAsState(); val historique by r.historique.collectAsState()
    val categorie by r.categorie.collectAsState(); val genre by r.genre.collectAsState(); val lieux by r.lieuxCategorie.collectAsState()
    val origine by r.origine.collectAsState(); val favoris by r.favorisOuverts.collectAsState()
    val mes by etat.chercher.mesLieux.collectAsState()
    val ici = etat.carte.position.collectAsState().value?.point
    val modeCarte by etat.carte.mode.collectAsState()
    val dernier by etat.itineraires.dernier.collectAsState(); val attendu by r.aDefinir.collectAsState()
    @Composable fun etiquette(t: String) = Etiquette(t.uppercase(java.util.Locale.FRENCH), Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp))
    val g = genre
    val vide = g == null && texte.isBlank()
    if (vide) {
        TroisLieux(etat, ici, mode)
        // Rien ne se propose à qui cherche une étape, un départ, ou l'adresse de sa maison.
        if (!favoris && attendu == null && !etat.panneaux.contient(Panneau.ITINERAIRES)) Lignes(Modifier.padding(bottom = 12.dp)) {
            dernier?.let { d -> Ligne(true, onClick = { etat.itineraires.reprendsDernier(); etat.panneaux.ouvre(Panneau.ITINERAIRES) }) { Trait("recents", CLAIR); NomDetail("Reprendre le dernier guidage", d.first.nom) } }
            Ligne(dernier == null, onClick = { etat.trajetEnCours.demarre(); etat.passeEnMode(ModeExplorer.TRAJET) }) { Trait("trajets", CLAIR); NomDetail("Rouler sans destination", "vitesse, durée, distance") }
            Ligne(false, onClick = { etat.panneaux.parDessus(Panneau.TRAJETS) }) { Trait("journal", CLAIR); NomDetail("Mes trajets", "ceux du téléphone et de l'autoradio") }
        }
    }
    when {
        favoris -> {
            etiquette("Favoris")
            if (mes.lieux.isEmpty()) Mot("Aucun lieu gardé : ouvrez un lieu, puis « Garder ».")
            else Lignes { mes.lieux.forEachIndexed { i, x -> Ligne(i == 0, onClick = { etat.choisisLieu(MoteurChercher.lieuDe(x)) }) { Trait("coeur", CLAIR); NomDetail(x.nom, x.adresse.ifBlank { null }); Loin(ici, x.position) } } }
        }
        g != null -> {
            etiquette("Résultats · ${g.nom}")
            message?.let { Mot(it) }
            if (lieux.isNotEmpty()) ListeLieux(lieux, origine ?: ici, maintenant) { etat.choisisLieu(it) }
        }
        texte.isNotBlank() || historique.isNotEmpty() -> {
            val vus = if (texte.isNotBlank()) resultats else historique
            etiquette(if (texte.isNotBlank()) "Résultats" else "Récemment")
            if (texte.isNotBlank()) message?.let { Mot(it) }
            if (vus.isNotEmpty()) Lignes { vus.forEachIndexed { i, x ->
                Ligne(i == 0, onClick = { etat.choisisResultat(x) }) { Trait(if (texte.isNotBlank()) "loupe" else "recents", CLAIR); NomDetail(x.nom, x.adresse.ifBlank { null }); Loin(ici, x.position) }
            } }
        }
    }
    // Des résultats sous le doigt : eux seuls, comme au croquis ; la croix du champ ramène le reste.
    if (!favoris && g == null && texte.isNotBlank() && resultats.isNotEmpty()) return
    if (!vide) TroisLieux(etat, ici, mode)
    Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(6.dp)) {
        for (m in ModeDeplacement.entries) PuceEtat(m.nom, if (m == mode) TonPuce.CHOISIE else TonPuce.NEUTRE, Modifier.semantics { selected = m == mode }, m.picto, onClick = { etat.choisisMode(m) })
    }
    Section("Autour de vous")
    GrilleCategories(categorie, modeCarte) { etat.ouvreCategorie(it) }
    if (!etat.panneaux.contient(Panneau.ITINERAIRES)) Lignes(Modifier.padding(top = 12.dp)) {
        Ligne(true, onClick = { etat.autourDeMoi(true); etat.panneaux.parDessus(Panneau.LIEUX) }) { Trait("compass-outline", CLAIR); NomDetail("Dans le sens où vous regardez", "à 900 m, la boussole du téléphone donne la direction") }
    }
}

/** Le reste de la fiche d'Explorer : l'adresse, les puces, la phrase d'Igor, les modes et toutes les actions. */
@Composable
internal fun SuiteFiche(etat: ExplorerEtat, ctx: ContexteExplorer) { Spacer(Modifier.height(14.dp)); PanneauLieu(etat, ctx, enTete = false) }
