package work.igor.explorer.ecrans.panneaux

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.PoliceCarte
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.ThemeCarte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.VueThemes
import work.igor.explorer.ecrans.ui.BoutonTuile
import work.igor.explorer.ecrans.ui.PuceChercher
import work.igor.explorer.ecrans.ui.SelecteurTheme
import work.igor.commun.explorer.SelecteurThemePerso
import work.igor.commun.explorer.ThemeCartePerso
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import work.igor.commun.explorer.ThemesSite
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Interrupteur
import work.igor.explorer.ecrans.ui.Oeil
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Texte
import work.igor.explorer.ecrans.ui.hex

/**
 * Calques et thème de la carte (croquis 59, image 7 ; deux thèmes depuis le 3 décembre 2026 ; « Mes thèmes » du
 * croquis 75) : le thème en vignettes (Igor, Mapbox, Lagune, Ardoise), mes thèmes gardés par le site (le même partout), l'éclairage
 * (Mapbox : les cinq ; Lagune et Ardoise : Auto, Jour, Nuit), la police de la carte (Lagune et Ardoise), les calques. Gardés à chaque toucher. Le contrôle de lisibilité avertit seulement.
 */
@Composable
fun PanneauCalques(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val r by etat.carte.reglages.collectAsState()
    val themes by etat.themes.vue.collectAsState()
    val geo = ctx.geo
    // Les thèmes sont relus à chaque ouverture du panneau (une suppression faite sur le site s'y voit).
    LaunchedEffect(geo) { if (geo != null) etat.themes.charge(geo) }
    val portee = rememberCoroutineScope()
    VueCalques(
        r, onTheme = etat.carte::choisisTheme, onEclairage = etat.carte::choisisEclairage, onCalque = etat.carte::bascule,
        onRelief = etat.carte::choisisRelief, onPolice = etat.carte::choisisPolice,
        themes = themes, sansSite = geo == null,
        onThemePerso = { id -> if (geo != null) portee.launch { etat.themes.choisis(geo, etat.carte, id) } },
        onSupprime = { id -> if (geo != null) portee.launch { etat.themes.supprime(geo, etat.carte, id) } },
        onZoomCarrefour = etat.carte::zoomCarrefour,
    )
}

/** Le panneau seul, sans état (captures). [aSupprimerAuDepart] : la confirmation déjà ouverte (captures). */
@Composable
fun VueCalques(
    r: ReglagesCarte,
    onTheme: (ThemeCarte) -> Unit, onEclairage: (Eclairage) -> Unit, onCalque: (Calque, Boolean) -> Unit,
    themes: VueThemes = VueThemes(), sansSite: Boolean = false,
    onRelief: (work.igor.commun.explorer.ModeRelief) -> Unit = {},
    onPolice: (PoliceCarte) -> Unit = {},
    onThemePerso: (String) -> Unit = {}, onSupprime: (String) -> Unit = {},
    aSupprimerAuDepart: String? = null,
    onZoomCarrefour: (Boolean) -> Unit = {},
) {
    TitrePanneau("Calques")
    Section("Thème de la carte")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (t in ThemeCarte.entries) Vignette(t, t == r.theme && r.perso == null, Modifier.weight(1f)) { onTheme(t) }
    }
    MesThemes(r.perso, themes, sansSite, onThemePerso, onSupprime, aSupprimerAuDepart)
    if (r.theme.eclairages) {
        Section("Éclairage", Modifier.padding(top = 6.dp))
        val affiche = eclairageAffiche(r.theme, r.eclairage)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (e in r.theme.eclairagesProposes) Choix(e.nom, e == affiche, Modifier.weight(1f)) { onEclairage(e) }
        }
    }
    // La police des étiquettes : pour les thèmes d'igor-geo seulement (Lagune, Ardoise), pas pour un de mes thèmes.
    if (r.theme.styleIgorGeo && r.perso == null) {
        Section("Police de la carte", Modifier.padding(top = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (p in PoliceCarte.entries) Choix(p.nom, p == r.police, Modifier.weight(1f)) { onPolice(p) }
        }
    }
    Section("Sur la carte", Modifier.padding(top = 6.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Couleurs.carte2).padding(horizontal = 14.dp)) {
        Calque.entries.forEachIndexed { i, c ->
            if (c == Calque.RELIEF) LigneRelief(r.relief, derniere = i == Calque.entries.lastIndex, onRelief)
            else Ligne(c, c in r.calques, derniere = i == Calque.entries.lastIndex) { onCalque(c, it) }
        }
    }
    // Croquis 86 : le réglage qui coupe le zoom aux ronds-points et sorties (la carte reste en 3D qui suit).
    Section("En route", Modifier.padding(top = 6.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Couleurs.carte2).padding(horizontal = 14.dp)) {
        LigneReglage("source-branch", "Zoom aux carrefours", "à plat sur les ronds-points et les sorties", r.zoomCarrefour, Couleurs.cyan, onZoomCarrefour)
    }
}

@Composable
private fun LigneReglage(picto: String, nom: String, detail: String, allume: Boolean, couleur: Color, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!allume) }.padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Picto(picto, if (allume) couleur else Couleurs.pale, 22.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Texte(nom, Couleurs.texte, 15.5.sp)
            Texte(detail, Couleurs.sourd, 12.5.sp)
        }
        Interrupteur(allume, nom, onChange)
    }
}

/**
 * Les thèmes (croquis 75 ; par usage et sans éditeur depuis le 10 décembre 2026) : ceux d'Igor en puces (Conduite,
 * Ville, Randonnée, Transports…) — en toucher un le garde comme une copie à vous et le choisit ; les vôtres en tuiles
 * (aperçu nuit/jour, pastille de lisibilité), toucher en choisit un ; « Supprimer » sous le thème choisi, avec une
 * confirmation. Sans site (non appairé) : une phrase.
 */
@Composable
private fun MesThemes(
    choisi: String?, v: VueThemes, sansSite: Boolean, onChoix: (String) -> Unit, onSupprime: (String) -> Unit, aSupprimerAuDepart: String?,
) {
    var aSupprimer by remember { mutableStateOf(aSupprimerAuDepart) }
    if (sansSite) {
        Section("Mes thèmes", Modifier.padding(top = 6.dp))
        Texte("Vos thèmes viennent du site d'Igor : appairez ce téléphone pour les voir.", Couleurs.pale, 13.sp)
        return
    }
    if (v.defauts.isNotEmpty()) {
        Section("Thèmes d'Igor", Modifier.padding(top = 6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            v.defauts.forEach { d -> PuceChercher(d.theme.nom, picto = PICTOS_USAGE[d.theme.usage], onClick = { onChoix(d.id) }) }
        }
    }
    Section("Mes thèmes", Modifier.padding(top = 6.dp))
    when {
        v.erreur != null -> Texte(v.erreur, Couleurs.ambre, 13.sp, Modifier.padding(bottom = 6.dp))
        v.chargement && v.miens.isEmpty() -> Texte("Lecture de vos thèmes…", Couleurs.pale, 13.sp, Modifier.padding(bottom = 6.dp))
        v.miens.isEmpty() -> Texte("Aucun thème à vous pour l'instant : touchez un thème d'Igor pour le prendre.", Couleurs.pale, 13.sp, Modifier.padding(bottom = 6.dp))
    }
    if (v.message != null) Texte(v.message, Couleurs.vert, 13.sp, Modifier.padding(bottom = 6.dp))
    if (v.miens.isNotEmpty()) {
        val tuiles = SelecteurThemePerso.vignettes(emptyList(), v.miens.map { Triple(it.id, it.ligne, it.theme) })
        SelecteurTheme(tuiles, choisi, Modifier.fillMaxWidth(), titre = null, defile = false, surChoix = onChoix)
    }
    val courant = v.miens.firstOrNull { it.id == choisi }
    if (courant != null) {
        val ctl = ThemeCartePerso.controleTheme(courant.theme)
        // Avertir seulement : le thème reste choisi.
        if (ctl.niveau < 2) Texte("« ${courant.theme.nom} » : ${ctl.mot}. Un avertissement : vous gardez ce thème.", Couleurs.ambre, 13.sp, Modifier.padding(bottom = 6.dp))
        if (aSupprimer == courant.id) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Couleurs.teinte(Couleurs.rouge, 0.16f))
                .border(1.dp, Couleurs.rouge.copy(alpha = 0.55f), RoundedCornerShape(14.dp)).padding(12.dp)) {
                Texte("Supprimer « ${courant.theme.nom} » ? Il disparaît de tous vos appareils.", Couleurs.texte, 14.sp)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BoutonTuile("Supprimer", "delete", Modifier.weight(1f), actif = true) { aSupprimer = null; onSupprime(courant.id) }
                    BoutonTuile("Annuler", "close", Modifier.weight(1f)) { aSupprimer = null }
                }
            }
        } else if (ThemesSite.supprimable(courant.id)) {
            BoutonTuile("Supprimer « ${courant.theme.nom} »", "delete", Modifier.fillMaxWidth()) { aSupprimer = courant.id }
        }
    }
}

/** Le pictogramme d'un thème par usage. */
private val PICTOS_USAGE = mapOf("conduite" to "navigation-variant", "ville" to "map-marker", "randonnee" to "hiking", "transports" to "subway-variant")

/** L'aperçu de chaque thème : le noir d'Igor ; le sol clair et l'eau de Mapbox (ses couleurs par défaut, de jour). */
private val APERCUS = mapOf(
    ThemeCarte.IGOR to listOf(PaletteExplorer.NUIT.batimentHaut, PaletteExplorer.NUIT.sol),
    ThemeCarte.MAPBOX to listOf("#EDEAE4", "#AFCFE6"),
    ThemeCarte.LAGUNE to listOf("#47AAC1", "#CCCDD8"),
    ThemeCarte.ARDOISE to listOf("#3FB3C6", "#D8D3C9"),
)

/**
 * La puce d'éclairage montrée comme choisie. Sur Lagune et Ardoise, un Aube ou un Crépuscule venu du thème Mapbox
 * (gardé tel quel dans les réglages) se lit Jour ou Nuit, comme la carte le résout ; en toucher une écrit Jour ou Nuit.
 */
internal fun eclairageAffiche(theme: ThemeCarte, e: Eclairage): Eclairage =
    if (e in theme.eclairagesProposes) e
    else if (theme.styleIgorGeo) (if (e.clair) Eclairage.JOUR else Eclairage.NUIT)
    else e

@Composable
private fun Vignette(t: ThemeCarte, choisi: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val forme = RoundedCornerShape(12.dp)
    Column(
        modifier.clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "Thème ${t.nom}"; selected = choisi },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().height(64.dp).clip(forme)
                .background(Brush.linearGradient(APERCUS.getValue(t).map(::hex)))
                .border(2.dp, if (choisi) Couleurs.rouge else Couleurs.trait, forme),
            contentAlignment = Alignment.Center,
        ) { if (t == ThemeCarte.IGOR) Oeil(18.dp, Modifier.alpha(0.55f)) }
        Spacer(Modifier.height(5.dp))
        Texte(t.nom, if (choisi) Couleurs.texte else Couleurs.pale, 13.5.sp, lignes = 1)
        Texte(t.detail, Couleurs.sourd, 11.5.sp, lignes = 3)
    }
}

@Composable
private fun Choix(nom: String, choisi: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val forme = RoundedCornerShape(10.dp)
    Box(
        modifier.height(34.dp).clip(forme).background(if (choisi) Couleurs.teinte(Couleurs.rouge, 0.14f) else Couleurs.carte2)
            .border(1.dp, if (choisi) Couleurs.rouge.copy(alpha = 0.6f) else Couleurs.trait, forme)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = choisi },
        contentAlignment = Alignment.Center,
    ) { Texte(nom, if (choisi) Couleurs.texte else Couleurs.pale, 12.5.sp, lignes = 1, modifier = Modifier.padding(horizontal = 2.dp)) }
}

private fun couleurDe(c: Calque): Color = when (c) {
    Calque.TRAFIC, Calque.TRAJETS -> Couleurs.rouge
    Calque.RELIEF -> Couleurs.vert
    else -> Couleurs.bleu
}

private fun pictoDe(c: Calque) = when (c) {
    Calque.TRAFIC -> "traffic-light"
    Calque.SENTIERS -> "hiking"
    Calque.RELIEF -> "terrain"
    Calque.TRANSPORTS -> "subway-variant"
    Calque.SOUVENIRS -> "image-multiple"
    Calque.TRAJETS -> "map-marker-path"
}

/** Le relief, à trois positions (Auto, Toujours, Jamais) au lieu d'un interrupteur. */
@Composable
private fun LigneRelief(mode: work.igor.commun.explorer.ModeRelief, derniere: Boolean, onRelief: (work.igor.commun.explorer.ModeRelief) -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .drawBehind { if (!derniere) drawLine(Couleurs.trait, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .padding(vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picto(pictoDe(Calque.RELIEF), if (mode != work.igor.commun.explorer.ModeRelief.JAMAIS) couleurDe(Calque.RELIEF) else Couleurs.pale, 22.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Texte(Calque.RELIEF.nom, Couleurs.texte, 15.5.sp)
                Texte(when (mode) {
                    work.igor.commun.explorer.ModeRelief.AUTO -> "pour la randonnée, la montre, à pied, à vélo ; pas en voiture"
                    work.igor.commun.explorer.ModeRelief.TOUJOURS -> "relief 3D et ombrage, partout"
                    work.igor.commun.explorer.ModeRelief.JAMAIS -> "la carte à plat, partout"
                }, Couleurs.sourd, 12.5.sp)
            }
        }
        Row(Modifier.padding(top = 8.dp, start = 34.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in work.igor.commun.explorer.ModeRelief.entries) Choix(m.nom, m == mode, Modifier.weight(1f)) { onRelief(m) }
        }
    }
}

@Composable
private fun Ligne(c: Calque, allume: Boolean, derniere: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .drawBehind { if (!derniere) drawLine(Couleurs.trait, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .clickable(role = Role.Switch) { onChange(!allume) }
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Picto(pictoDe(c), if (allume) couleurDe(c) else Couleurs.pale, 22.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Texte(c.nom, Couleurs.texte, 15.5.sp)
            Texte(c.detail, Couleurs.sourd, 12.5.sp)
        }
        Interrupteur(allume, c.nom, onChange)
    }
}

