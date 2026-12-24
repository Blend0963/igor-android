package work.igor.explorer.ecrans.bloc

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.BiasAlignment
import kotlinx.coroutines.delay
import work.igor.theme.rememberHauteurVolet
import work.igor.theme.epouse
import work.igor.theme.HauteurVolet
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.guidage.BoutTrajet
import work.igor.commun.explorer.guidage.Choix
import work.igor.commun.explorer.guidage.DepartTrajet
import work.igor.commun.explorer.guidage.Evitement
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.explorer.ecrans.etat.ArriveeVue
import work.igor.explorer.ecrans.etat.ChoixVu
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.chercheBout
import work.igor.explorer.ecrans.etat.choisisBout
import work.igor.explorer.ecrans.etat.chercherEtape
import work.igor.explorer.ecrans.etat.ecrit
import work.igor.explorer.ecrans.panneaux.ContenuPanneau
import work.igor.explorer.ecrans.panneaux.ListeEtapes
import work.igor.explorer.ecrans.panneaux.ListeTransports
import work.igor.explorer.ecrans.panneaux.PanneauItineraires
import work.igor.explorer.ecrans.panneaux.PhraseDepart
import work.igor.explorer.ecrans.panneaux.PiedDetailTransports
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Texte

/** Le choix de l'itinéraire dans le croquis 200 : de, à, les quatre façons d'y aller, les choix, puis « Partir ». */
@Composable
internal fun BoxScope.ItineraireBloc(etat: ExplorerEtat, ctx: ContexteExplorer, pilote: PiloteBloc, pl: PlaceBloc, permise: Boolean) {
    val it = etat.itineraires
    val ouvert by etat.panneaux.ouvert.collectAsState()
    val choix by it.choix.collectAsState()
    val panneau = ouvert ?: Panneau.ITINERAIRES
    val recherche = panneau == Panneau.RECHERCHE
    val basVolet = if (choix.size > 1) 494.dp else 414.dp
    val hauteur = rememberHauteurVolet(300, fige = LocalPiloteBloc.current != null)
    val densite = LocalDensity.current
    var piedVu by remember { mutableIntStateOf(0) }
    LaunchedEffect(pilote, basVolet) { pilote.basItineraire(basVolet.value + 11.0) }
    // Un choix court : la feuille s'ajuste, et le trajet se recadre dans la place rendue, une fois la liste posée.
    if (panneau == Panneau.ITINERAIRES && choix.isNotEmpty()) LaunchedEffect(pilote, basVolet, hauteur.contenu, piedVu) {
        if (hauteur.contenu == HauteurVolet.ENTIER) return@LaunchedEffect
        delay(600)
        pilote.basItineraire(minOf(basVolet, with(densite) { (hauteur.contenu + piedVu).toDp() } + 44.dp).value + 11.0)
    }
    val clavier = (WindowInsets.ime.asPaddingValues().calculateBottomPadding() - pl.bas).coerceAtLeast(0.dp)
    @Composable fun entete(m: Modifier) = if (recherche) SaisieRecherche(etat, m) else DeA(etat, m)
    @Composable fun corps(m: Modifier) {
        val defile = remember(panneau) { androidx.compose.foundation.ScrollState(0) }
        Box(m.epouse(hauteur)) { key(panneau) {
            Column(Modifier.fillMaxWidth().apparait(panneau).efface({ defile.canScrollBackward }, { defile.canScrollForward }).verticalScroll(defile).padding(start = 16.dp, end = 16.dp, top = if (pl.d) 16.dp else 0.dp, bottom = 12.dp)) {
                when (panneau) {
                    Panneau.ITINERAIRES -> LesChoix(etat, ctx)
                    in setOf(Panneau.RECHERCHE, Panneau.STATIONS, Panneau.LIEUX, Panneau.CALQUES, Panneau.TRAJETS, Panneau.VOIX) -> ContenuBloc(panneau, etat, ctx, pilote)
                    else -> ContenuPanneau(panneau, etat, ctx)
                }
            }
        } }
        if (panneau == Panneau.ITINERAIRES) Column(Modifier.onSizeChanged { s -> piedVu = s.height }.padding(start = 16.dp, end = 16.dp, top = 8.dp)) { Pied(etat) }
    }
    if (!pl.d) {
        entete(Modifier.offset(12.dp, pl.haut + 36.dp).width(pl.w - 24.dp).apparait(true))
        val but = if (panneau == Panneau.ITINERAIRES) maxOf(pl.h - basVolet, pl.haut + 140.dp) else pl.haut + if (recherche) 104.dp else 140.dp
        val top by animateDpAsState(but, tween(300, easing = COURBE_BLOC), label = "itineraire")
        val pend by animateFloatAsState(if (recherche) -1f else 1f, tween(300, easing = COURBE_BLOC), label = "ancre")
        Box(Modifier.offset(8.dp, top).size(pl.w - 16.dp, (pl.h - 8.dp - top - clavier).coerceAtLeast(120.dp)), BiasAlignment(0f, pend)) {
        Column(Modifier.fillMaxWidth().verreBloc(28.dp).padding(top = 4.dp, bottom = 12.dp)) {
            Box(Modifier.fillMaxWidth().height(20.dp).clickable(role = Role.Button, onClick = { etat.retour() }).semantics { contentDescription = "Fermer" }, contentAlignment = Alignment.TopCenter) { TraitPoignee(Modifier.padding(top = 8.dp)) }
            corps(Modifier.weight(1f, fill = false))
        }
        }
    } else {
        BoutonsCarte(Modifier.offset(18.dp, pl.haut + 30.dp), { pilote.vue.value?.cap ?: 0.0 }, pilote.deuxD, pilote::nord, pilote::bascule2D, permise, { if (permise) pilote.recadre() else ctx.actions.demandePosition() },
            panneau == Panneau.CALQUES, { if (panneau == Panneau.CALQUES) etat.retour() else etat.panneaux.parDessus(Panneau.CALQUES) })
        val x = pl.w - 382.dp
        entete(Modifier.offset(x, pl.haut + 24.dp).width(366.dp).apparait(true))
        Column(Modifier.offset(x, pl.haut + 128.dp).width(366.dp).heightIn(max = (pl.h - pl.haut - 146.dp - clavier).coerceAtLeast(120.dp)).verreBloc(28.dp).padding(bottom = 16.dp)) { corps(Modifier.weight(1f, fill = false)) }
    }
}

/** « Votre position », la destination, et l'inversion. Une ligne touchée se choisit ; elle devient alors la saisie. */
@Composable
private fun DeA(etat: ExplorerEtat, modifier: Modifier) {
    val it = etat.itineraires
    val d by it.destination.collectAsState(); val depart by it.depart.collectAsState()
    val ici by etat.carte.position.collectAsState()
    val ouvert by etat.panneaux.ouvert.collectAsState(); val bout by it.bout.collectAsState()
    val saisie = bout.takeIf { ouvert == Panneau.BOUT }
    val possible = depart != null || ici != null
    Row(modifier.height(92.dp).verreBloc().padding(start = 17.dp, end = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Bout(etat, BoutTrajet.DEPART, depart?.nom ?: DepartTrajet.VOTRE_POSITION, Color(0xFF25A9DC), saisie)
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))
            Bout(etat, BoutTrajet.ARRIVEE, d?.nom.orEmpty(), ROUGE, saisie)
        }
        Box(Modifier.size(42.dp).poseBloc(21.dp).clickable(enabled = possible, role = Role.Button) { it.inverse() }.semantics { contentDescription = "Inverser le départ et l'arrivée" }, contentAlignment = Alignment.Center) {
            Trait("inverse", if (possible) CLAIR else DOUX, 20.dp)
        }
    }
}

@Composable
private fun Bout(etat: ExplorerEtat, b: BoutTrajet, nom: String, k: Color, saisie: BoutTrajet?) {
    val action = if (b == BoutTrajet.DEPART) "Changer le départ" else "Changer l'arrivée"
    Row(Modifier.fillMaxWidth().height(36.dp).then(if (saisie == b) Modifier else Modifier.clickable(onClickLabel = action, role = Role.Button) { etat.choisisBout(b) }), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(start = 1.dp).size(7.5.dp).background(k, CircleShape))
        Spacer(Modifier.width(7.5.dp))
        if (saisie != b) { Texte(nom, CLAIR, 16.sp, Modifier.weight(1f), lignes = 1); return@Row }
        val texte by etat.recherche.texte.collectAsState(); val surCarte by etat.itineraires.boutSurCarte.collectAsState()
        val focus = remember { FocusRequester() }
        LaunchedEffect(b) { runCatching { focus.requestFocus() } }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (texte.isEmpty()) Texte(if (surCarte) "Appui long sur la carte" else if (b == BoutTrajet.DEPART) "D'où partez-vous ?" else "Où allez-vous ?", DOUX, 16.sp, lignes = 1)
            if (!surCarte) BasicTextField(texte, etat::ecrit, Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = action }, singleLine = true,
                textStyle = TextStyle(fontFamily = work.igor.explorer.ecrans.ui.Barlow, color = CLAIR, fontSize = 16.sp), cursorBrush = SolidColor(ROUGE),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { etat.chercheBout() }))
        }
    }
}

private val MODES = listOf(ModeTrajet.VOITURE to ("voiture" to "Voiture"), ModeTrajet.TRANSPORTS to ("bus" to "Transports"), ModeTrajet.A_PIED to ("pied" to "À pied"), ModeTrajet.VELO to ("velo" to "Vélo"))

@Composable
private fun LesChoix(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val it = etat.itineraires
    val mode by it.mode.collectAsState(); val choix by it.choix.collectAsState(); val choisi by it.choisi.collectAsState()
    val enCours by it.enCours.collectAsState(); val erreur by it.erreur.collectAsState(); val evites by it.evites.collectAsState()
    val detail by it.detail.collectAsState(); val regarde by it.regarde.collectAsState()
    val departDans by it.departDans.collectAsState(); val destination by it.destination.collectAsState()
    // Le détail d'un trajet en transports garde le sien.
    if (mode == ModeTrajet.TRANSPORTS && detail?.let { i -> choix.getOrNull(i) }?.option?.route?.transports != null) { PanneauItineraires(etat, ctx); return }
    if (regarde) { choix.getOrNull(choisi)?.let { c -> Option(c, true, mode) { it.regarde.value = false } }; return }
    Row(Modifier.fillMaxWidth().padding(bottom = 11.dp), Arrangement.spacedBy(8.dp)) {
        for ((m, p) in MODES) TuileBloc(p.second, p.first, Modifier.weight(1f), choisie = m == mode) { it.changeMode(m) }
    }
    when {
        choix.isNotEmpty() -> if (mode == ModeTrajet.TRANSPORTS && choix.any { c -> c.option.route.transports != null }) ListeTransports(choix, choisi, it::voirDetail)
            else choix.forEachIndexed { i, c -> Option(c, i == choisi, mode) { it.choisis(i) } }
        enCours -> Texte("Calcul des itinéraires…", DOUX, 15.sp, Modifier.padding(horizontal = 4.dp, vertical = 16.dp))
        erreur != null -> Texte(erreur!!, AMBRE, 15.sp, Modifier.padding(horizontal = 4.dp, vertical = 16.dp))
    }
    if (mode != ModeTrajet.VOITURE) return
    val etapes = destination?.etapes.orEmpty()
    RangDefilant(3.dp, 9.dp) {
        if (etapes.size < 3) Pilule("Étapes", "etapes") { etat.chercherEtape() }
        @Composable fun evite(e: Evitement) = Pilule(when (e) { Evitement.PEAGES -> "Éviter les péages"; Evitement.AUTOROUTES -> "Éviter les autoroutes"; else -> e.puce }, null, if (e.cle in evites) AMBRE else null, Modifier.semantics { selected = e.cle in evites }) { it.evite(e) }
        evite(Evitement.PEAGES); evite(Evitement.AUTOROUTES)
        // Le départ se compte tout seul ; « Partir plus tard » arrête le compte : on part quand on touche « Partir ».
        Pilule("Partir plus tard", null, if (departDans == null && choix.isNotEmpty()) CLAIR else null, onClick = it::attends)
        Evitement.entries.filter { e -> e != Evitement.PEAGES && e != Evitement.AUTOROUTES }.forEach { e -> evite(e) }
    }
    ListeEtapes(etapes, it)
}

/** Une durée ou une distance : le nombre en grand, son unité en petit (« 14 min ») ; « 1 h 05 » reste entière. */
@Composable
internal fun Grand(t: String, taille: androidx.compose.ui.unit.TextUnit, unite: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier, couleurUnite: Color = CLAIR) {
    val coupe = t.indexOfFirst { it.isLetter() }.takeIf { it > 0 && t.substring(it).none { c -> c.isDigit() } }
    Row(modifier) {
        Leger(if (coupe == null) t else t.substring(0, coupe).trim(), taille, Modifier.alignByBaseline(), hauteur = taille)
        if (coupe != null) Leger(" " + t.substring(coupe), unite, Modifier.alignByBaseline(), couleurUnite, hauteur = unite)
    }
}

/** Un itinéraire : son nom, sa distance et ses routes, sa durée, ce qu'on y trouve et ce qu'il coûte. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Option(c: ChoixVu, choisi: Boolean, mode: ModeTrajet, onClick: () -> Unit) {
    val r = c.option.route
    Column(Modifier.padding(bottom = 9.dp).fillMaxWidth().then(if (choisi) Modifier.poseBloc(18.dp, Color(0xFF575757), Color(0xFF434343)) else Modifier.poseBloc())
        .clickable(role = Role.Button, onClick = onClick).semantics { selected = choisi }.padding(horizontal = 15.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Texte(c.option.libelle, CLAIR, 16.5.sp, poids = FontWeight.Medium, lignes = 1, hauteurLigne = 19.8.sp)
                val routes = r.etapes.flatMap { e -> e.numeros }.distinct().take(3).joinToString(", ")
                Texte(listOf(Formats.distance(r.distanceM), routes).filter { it.isNotEmpty() }.joinToString(" · "), DOUX, 13.5.sp, Modifier.padding(top = 2.dp), lignes = 1, hauteurLigne = 16.sp)
            }
            Grand(Formats.duree(r.dureeS), 31.sp, 14.sp)
        }
        if (mode == ModeTrajet.TRANSPORTS && r.correspondances.isNotEmpty()) Texte(Choix.libelleTransports(r), DOUX, 13.5.sp, lignes = 2)
        val puces = buildList {
            c.radars?.takeIf { n -> n > 0 }?.let { n -> add((if (n == 1) "1 radar" else "$n radars") to AMBRE) }
            if (c.bouchonsMin > 0) add("+${c.bouchonsMin} min de bouchons" to ROUGE_PUCE)
            c.meteo?.let { m -> add(m to if (c.meteoMauvaise) Color(0xFF7FB6EE) else CLAIR) }
            c.gazoleMin?.let { p -> add("gazole ${Choix.euros(p)} sur le trajet" to VERT) }
            if (r.peages.isNotEmpty() || (r.peageEur ?: 0.0) > 0) {
                val k = Choix.cout(r, null)
                add("péage" + (k?.peage?.takeIf { e -> e > 0 }?.let { e -> " " + (if (k.estime) "≈ " else "") + Choix.euros(e) } ?: "") to CLAIR)
            }
            if (r.zfe.isNotEmpty()) add("ZFE" to AMBRE)
            if (r.ferries.isNotEmpty()) add("ferry" to CLAIR)
        }
        if (puces.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for ((t, k) in puces) Box(Modifier.padding(top = 7.dp).height(23.dp).background(k.copy(alpha = if (k == CLAIR) .08f else .13f), RoundedCornerShape(12.dp)).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
                Texte(t, k, 12.5.sp, lignes = 1)
            }
        }
        c.texteCout?.let { t -> Texte(t, DOUX, 12.5.sp, Modifier.padding(top = 7.dp), lignes = 2, hauteurLigne = 16.sp) }
    }
}

/** « Annuler » et « Partir » : fixés en bas, avec les mêmes règles qu'aujourd'hui (départ choisi ailleurs, transports, compte à rebours). */
@Composable
private fun Pied(etat: ExplorerEtat) {
    val it = etat.itineraires
    val choix by it.choix.collectAsState(); val choisi by it.choisi.collectAsState(); val departDans by it.departDans.collectAsState()
    val mode by it.mode.collectAsState(); val detail by it.detail.collectAsState(); val depart by it.depart.collectAsState()
    val regarde by it.regarde.collectAsState(); val ici by etat.carte.position.collectAsState()
    val place = DepartTrajet.place(depart?.position, ici?.point)
    val peutPartir = DepartTrajet.peutPartir(place)
    DepartTrajet.phrase(place)?.takeIf { choix.isNotEmpty() }?.let { p -> PhraseDepart(p) }
    val transports = mode == ModeTrajet.TRANSPORTS && choix.any { c -> c.option.route.transports != null }
    @Composable fun deux(texte: String, actif: Boolean, partir: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        BoutonGris("Annuler") { etat.retour() }
        BoutonOr(texte, "partir", Modifier.weight(1f), actif, partir)
    }
    when {
        transports && detail != null && !peutPartir -> BoutonGris("Options", Modifier.fillMaxWidth()) { it.detail.value = null }
        transports && detail != null -> PiedDetailTransports(onListe = { it.detail.value = null }, onDemarrer = it::partir)
        transports -> deux("Voir le trajet", true) { it.voirDetail(choisi) }
        regarde && !peutPartir -> BoutonGris("Les itinéraires", Modifier.fillMaxWidth()) { it.regarde.value = false }
        else -> deux((if (peutPartir) "Partir" else "Voir le trajet") + (departDans?.let { n -> " · $n s" } ?: ""), choix.isNotEmpty(), if (peutPartir) it::partir else it::regarder)
    }
}

/** Arrivé : le bloc se referme autour de la destination, jusqu'à « Terminer ». */
@Composable
internal fun BoxScope.ArriveeBloc(etat: ExplorerEtat, a: ArriveeVue, pl: PlaceBloc) =
    Column((if (pl.d) Modifier.offset(pl.w - 382.dp, pl.haut + 24.dp).width(366.dp) else Modifier.align(Alignment.BottomStart).offset(10.dp, -14.dp - pl.bas).width(pl.w - 20.dp)).verreBloc().padding(20.dp)) {
        Etiquette("ARRIVÉE")
        Leger(a.nom, 25.sp, Modifier.padding(top = 3.dp, bottom = 4.dp), lignes = 3, hauteur = 30.sp)
        Texte("Le bloc se referme autour de votre destination." + if (a.metres >= 10) " ${Formats.distance(a.metres)} parcourus." else "", DOUX, 15.sp, hauteurLigne = 18.sp)
        BoutonOr("Terminer", null, Modifier.fillMaxWidth().padding(top = 16.dp)) { etat.guidage.arrivee.value = null }
    }
