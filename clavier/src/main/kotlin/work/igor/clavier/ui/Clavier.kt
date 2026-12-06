package work.igor.clavier.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.clavier.noyau.ActionValider
import work.igor.clavier.noyau.Clavier as Noyau
import work.igor.clavier.noyau.Disposition
import work.igor.clavier.noyau.EtatDictee
import work.igor.clavier.noyau.PageClavier
import work.igor.clavier.noyau.Touche

/*
 * Croquis 73 — le dessin du clavier d'Igor. Une vue plate [VueClavier] décide tout ; les gestes remontent par les
 * rappels. Aucune logique de réseau ni de micro ici : [onDicter] et [onDemanderIgor] passent par l'application Igor.
 *
 * L'autoradio (A pleine largeur, B compacte), le téléphone et le Pixel Fold (coupé en deux, pleine largeur, flottant,
 * table) partagent les mêmes touches et les mêmes règles ; seule la mise en page change.
 */

/** Les gestes que le clavier peut envoyer. */
class GestesClavier(
    val onTouche: (Touche) -> Unit = {},
    val onOeil: () -> Unit = {},
    val onDicter: () -> Unit = {},
    val onProposition: (String) -> Unit = {},
    val onSuggestion: (String) -> Unit = {},
    val onEmoji: (String) -> Unit = {},
    /** Rendre la main au clavier système : TOUJOURS offert, dans tous les états (jamais empêché). */
    val onClavierSysteme: () -> Unit = {},
)

@Composable
fun Clavier(vue: VueClavier, gestes: GestesClavier = GestesClavier(), modifier: Modifier = Modifier) {
    val p = vue.palette
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        val part = when (vue.disposition) {
            Disposition.AutoradioB -> 0.60f
            Disposition.AutoradioA -> 0.55f
            Disposition.FoldTable -> 0.50f
            else -> 0.46f
        }
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(part).background(p.fond).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            when (vue.disposition) {
                Disposition.AutoradioB -> DispoColonne(vue, gestes)
                Disposition.FoldCoupe -> DispoFoldCoupe(vue, gestes)
                Disposition.FoldFlottant -> DispoFlottant(vue, gestes)
                else -> DispoPleine(vue, gestes)
            }
        }
    }
}

// ── A, téléphone, Fold pleine largeur / table : le bandeau en haut, puis le corps ───────────────────────────────────

@Composable
private fun ColumnScope.DispoPleine(vue: VueClavier, gestes: GestesClavier) {
    Bandeau(vue, gestes)
    Box(Modifier.fillMaxWidth().weight(1f)) { Corps(vue, gestes) }
}

/** B : les touches à gauche (côté conducteur), la colonne « Igor propose » à droite, toujours visible. */
@Composable
private fun ColumnScope.DispoColonne(vue: VueClavier, gestes: GestesClavier) {
    BarreMots(vue, gestes)
    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(0.68f).fillMaxHeight()) { Corps(vue, gestes, bandeau = false) }
        ColonneIgor(vue, gestes, Modifier.weight(0.32f).fillMaxHeight())
    }
}

/** Fold ouvert, a : coupé en deux sous les pouces, Igor au milieu. */
@Composable
private fun ColumnScope.DispoFoldCoupe(vue: VueClavier, gestes: GestesClavier) {
    Bandeau(vue, gestes)
    if (vue.enRoulant || vue.dictee != EtatDictee.Repos) { Box(Modifier.fillMaxWidth().weight(1f)) { Corps(vue, gestes) }; return }
    val rangees = Noyau.rangees(vue.frappe.page)
    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DemiClavier(vue, gestes, rangees, gauche = true, Modifier.weight(1f))
        ColonneIgor(vue, gestes, Modifier.width(220.dp).fillMaxHeight(), titre = "Igor")
        DemiClavier(vue, gestes, rangees, gauche = false, Modifier.weight(1f))
    }
}

/** Fold ouvert, c : flottant, de la taille d'un téléphone, ancré en bas à droite. */
@Composable
private fun ColumnScope.DispoFlottant(vue: VueClavier, gestes: GestesClavier) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        Column(
            Modifier.width(420.dp).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(vue.palette.fond)
                .border(1.dp, vue.palette.trait, RoundedCornerShape(18.dp)).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PoigneeFlottant(vue)
            Bandeau(vue, gestes)
            Box(Modifier.fillMaxWidth().weight(1f)) { Corps(vue, gestes) }
        }
    }
}

@Composable
private fun PoigneeFlottant(vue: VueClavier) {
    Box(Modifier.fillMaxWidth().height(14.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.width(48.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(vue.palette.trait))
    }
}

// ── Le corps : touches, pavé, dictée ou « en roulant » selon l'état ──────────────────────────────────────────────────

@Composable
private fun Corps(vue: VueClavier, gestes: GestesClavier, bandeau: Boolean = true) {
    when {
        vue.enRoulant -> VueRoulant(vue, gestes)
        vue.dictee != EtatDictee.Repos && vue.dictee != EtatDictee.Indisponible -> VueDictee(vue)
        vue.paveNumerique -> Pave(vue, gestes)
        else -> Touches(vue, gestes, Noyau.rangees(vue.frappe.page))
    }
}

@Composable
private fun Touches(vue: VueClavier, gestes: GestesClavier, rangees: List<List<Touche>>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (rang in rangees) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (t in rang) Cle(vue, t) { gestes.onTouche(t) }
        }
    }
}

@Composable
private fun DemiClavier(vue: VueClavier, gestes: GestesClavier, rangees: List<List<Touche>>, gauche: Boolean, modifier: Modifier) {
    // Les touches se répartissent de part et d'autre de la charnière : moitié gauche, moitié droite de chaque rangée.
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (rang in rangees) {
            val moitie = (rang.size + 1) / 2
            val part = if (gauche) rang.take(moitie) else rang.drop(moitie)
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (t in part) Cle(vue, t) { gestes.onTouche(t) }
            }
        }
    }
}

@Composable
private fun Pave(vue: VueClavier, gestes: GestesClavier) {
    val p = vue.palette
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (rang in Noyau.pave()) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (t in rang) Cle(vue, t) { gestes.onTouche(t) }
        }
        // Le Valider prend le nom que l'application demande (Aller, Chercher, Envoyer…).
        Box(Modifier.fillMaxWidth().weight(1f)) { Row(Modifier.fillMaxSize()) { Cle(vue, Touche.Valider) { gestes.onTouche(Touche.Valider) } } }
    }
}

// ── Une touche ───────────────────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun RowScope.Cle(vue: VueClavier, t: Touche, onClick: () -> Unit) {
    val p = vue.palette
    val (mot, nom, largeur) = when (t) {
        is Touche.Lettre -> Triple(if (vue.frappe.majuscule) t.l.uppercase() else t.l, t.l, 1f)
        Touche.Majuscule -> Triple(if (vue.frappe.verrou) "⇪" else "⇧", "Majuscule", 1.4f)
        Touche.Effacer -> Triple("⌫", "Effacer", 1.4f)
        Touche.Espace -> Triple("espace", "Espace", 4f)
        Touche.Valider -> Triple(vue.action.mot, vue.action.mot, 2.2f)
        is Touche.Page -> when (t.page) {
            PageClavier.Lettres -> Triple("abc", "Lettres", 1.4f)
            PageClavier.Accents -> Triple("éè", "Accents", 1.4f)
            PageClavier.Chiffres -> Triple("123", "Chiffres", 1.4f)
        }
    }
    val valider = t == Touche.Valider
    val fonction = t is Touche.Page || t == Touche.Majuscule || t == Touche.Effacer
    val allumee = t == Touche.Majuscule && vue.frappe.majuscule
    val forme = RoundedCornerShape(10.dp)
    val fond = when {
        valider -> p.valider
        allumee -> p.teinte(p.rouge, 0.22f)
        fonction -> p.fonction
        else -> p.touche
    }
    Box(
        Modifier.weight(largeur).fillMaxHeight().clip(forme).background(fond).cible(nom, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val couleur = when {
            valider -> p.texteValider
            t == Touche.Espace -> p.pale
            else -> p.texte
        }
        Texte(mot, if (t is Touche.Lettre) 22 else 16, couleur, if (valider) FontWeight.Medium else FontWeight.Normal, lignes = 1, centre = true)
    }
}

// ── Le bandeau (A, téléphone, Fold) : l'œil, les suggestions, le micro, « replier » ─────────────────────────────────

@Composable
private fun Bandeau(vue: VueClavier, gestes: GestesClavier) {
    val p = vue.palette
    Row(Modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        BoutonOeil(vue, gestes)
        Box(Modifier.weight(1f).fillMaxHeight()) { Suggestions(vue, gestes) }
        BoutonMicro(vue, gestes)
        BoutonReplier(vue, gestes)
    }
}

/** B : au-dessus des touches, les mots de la frappe (la colonne Igor tient les propositions en permanence). */
@Composable
private fun ColumnScope.BarreMots(vue: VueClavier, gestes: GestesClavier) {
    Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        BoutonOeil(vue, gestes)
        Box(Modifier.weight(1f).fillMaxHeight()) { Suggestions(vue, gestes) }
        BoutonReplier(vue, gestes)
    }
}

@Composable
private fun BoutonOeil(vue: VueClavier, gestes: GestesClavier) {
    val p = vue.palette
    Box(
        Modifier.width(CIBLE).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(p.fonction)
            .cible(if (vue.motDePasse) "Igor ne regarde pas" else "Demander à Igor", actif = !vue.motDePasse, onClick = gestes.onOeil),
        contentAlignment = Alignment.Center,
    ) { Oeil(p, 24.dp, ferme = vue.motDePasse, attenue = vue.nuit) }
}

/** Les suggestions : les émojis puis les trois mots pendant la frappe, ou les suggestions d'Igor si le champ est vide. */
@Composable
private fun Suggestions(vue: VueClavier, gestes: GestesClavier) {
    val p = vue.palette
    if (vue.motDePasse) {
        Texte("Mot de passe · rien n'est proposé ni appris", 14, p.sourd, lignes = 1, modifier = Modifier.padding(start = 6.dp))
        return
    }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (e in vue.emojis.take(3)) Puce(p, e) { gestes.onEmoji(e) }
        when {
            vue.mots.isNotEmpty() -> for ((i, m) in vue.mots.withIndex()) Puce(p, m, fort = i == vue.mots.size / 2) { gestes.onSuggestion(m) }
            vue.suggestionsIgor.isNotEmpty() -> for (s in vue.suggestionsIgor.take(3)) Puce(p, s.texte) { gestes.onSuggestion(s.texte) }
            vue.emojis.isEmpty() -> Texte(if (vue.igorDisponible) "Igor propose selon le champ" else "Hors ligne", 14, p.sourd, lignes = 1, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun RowScope.Puce(p: Palette, t: String, fort: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp)).background(if (fort) p.teinte(p.rouge, 0.12f) else p.touche).cible(t, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Texte(t, 16, if (fort) p.texte else p.pale, if (fort) FontWeight.Medium else FontWeight.Normal, lignes = 1, centre = true) }
}

@Composable
private fun BoutonMicro(vue: VueClavier, gestes: GestesClavier) {
    val p = vue.palette
    val actif = vue.regles.dictee && vue.igorDisponible
    Box(
        Modifier.width(CIBLE).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(p.fonction)
            .border(1.dp, if (actif) p.rouge.copy(alpha = 0.55f) else p.trait, RoundedCornerShape(12.dp))
            .cible(if (actif) "Dicter à Igor" else "Dictée indisponible", actif = actif, onClick = gestes.onDicter),
        contentAlignment = Alignment.Center,
    ) { Picto(Pictos.MICRO, if (actif) p.rouge else p.sourd, 22.dp) }
}

@Composable
private fun BoutonReplier(vue: VueClavier, gestes: GestesClavier) {
    val p = vue.palette
    Box(
        Modifier.width(CIBLE).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(p.fonction).cible("Revenir au clavier du système", onClick = gestes.onClavierSysteme),
        contentAlignment = Alignment.Center,
    ) { Texte("⌨", 20, p.pale, lignes = 1) }
}

// ── La colonne « Igor propose » (B), et Fold coupé en deux ──────────────────────────────────────────────────────────

@Composable
private fun ColonneIgor(vue: VueClavier, gestes: GestesClavier, modifier: Modifier, titre: String = "Igor propose") {
    val p = vue.palette
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(p.fonction).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Oeil(p, 20.dp, attenue = vue.nuit)
            Texte(titre, 14, p.pale, FontWeight.Medium, lignes = 1, modifier = Modifier.padding(start = 8.dp))
        }
        val props = vue.propositions.ifEmpty { if (vue.igorDisponible) listOf("…") else listOf("Hors ligne") }
        for (prop in props.take(3)) Box(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp)).background(p.touche).cible(prop, onClick = { gestes.onProposition(prop) }).padding(10.dp),
            contentAlignment = Alignment.CenterStart,
        ) { Texte(prop, 15, p.texte, lignes = 2) }
        BoutonDicter(vue, gestes, Modifier.fillMaxWidth().height(CIBLE))
    }
}

@Composable
private fun BoutonDicter(vue: VueClavier, gestes: GestesClavier, modifier: Modifier) {
    val p = vue.palette
    val actif = vue.regles.dictee && vue.igorDisponible
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).background(if (actif) p.teinte(p.rouge, 0.18f) else p.touche)
            .border(1.dp, if (actif) p.rouge.copy(alpha = 0.6f) else p.trait, RoundedCornerShape(12.dp))
            .cible(if (actif) "Dicter à Igor" else "Dictée indisponible", actif = actif, onClick = gestes.onDicter),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Picto(Pictos.MICRO, if (actif) p.rouge else p.sourd, 20.dp, Modifier.padding(end = 8.dp))
        Texte("Dicter", 16, if (actif) p.texte else p.sourd, FontWeight.Medium, lignes = 1)
    }
}

// ── En roulant : la voix et trois propositions, pas de frappe libre ──────────────────────────────────────────────────

@Composable
private fun VueRoulant(vue: VueClavier, gestes: GestesClavier) {
    val p = vue.palette
    if (vue.motDePasse) {
        // État 8 : ni touches ni voix, « arrêtez-vous ».
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(p.fonction), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Oeil(p, 34.dp, ferme = true, attenue = vue.nuit)
                Texte("Mot de passe en roulant", 20, p.texte, FontWeight.Medium, modifier = Modifier.padding(top = 10.dp))
                Texte("Arrêtez-vous pour le saisir. Igor ne dicte pas un mot de passe.", 15, p.pale, lignes = 2, centre = true, modifier = Modifier.padding(top = 4.dp))
            }
        }
        return
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(p.teinte(p.rouge, 0.16f))
                .border(1.dp, p.rouge.copy(alpha = 0.6f), RoundedCornerShape(16.dp)).cible("Dicter à Igor", actif = vue.igorDisponible, onClick = gestes.onDicter).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Oeil(p, 34.dp, attenue = vue.nuit)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Texte("En roulant, la voix d'Igor", 20, p.texte, FontWeight.Medium)
                Texte("Touchez pour dicter. Le clavier revient à l'arrêt.", 15, p.pale, lignes = 2)
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val props = vue.propositions.ifEmpty { listOf("Oui", "Non", "Plus tard") }
            for (prop in props.take(3)) Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(p.touche).cible(prop, onClick = { gestes.onProposition(prop) }),
                contentAlignment = Alignment.Center,
            ) { Texte(prop, 18, p.texte, lignes = 1, centre = true) }
        }
    }
}

// ── Dictée en cours : même hauteur que les touches, l'application ne saute pas ──────────────────────────────────────

@Composable
private fun VueDictee(vue: VueClavier) {
    val p = vue.palette
    val (mot, detail, k) = when (val d = vue.dictee) {
        EtatDictee.Ecoute -> Triple("Igor écoute…", "Parlez, touchez pour arrêter.", p.rouge)
        EtatDictee.Transcription -> Triple("Igor transcrit…", "", p.rouge)
        is EtatDictee.Provisoire -> Triple("« ${d.texte} »", "Texte provisoire", p.pale)
        is EtatDictee.Erreur -> Triple(d.phrase, "", p.pale)
        else -> Triple("Dictée", "", p.pale)
    }
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(p.fonction).padding(18.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Oeil(p, 30.dp, attenue = vue.nuit)
            Texte(mot, 20, p.texte, FontWeight.Medium, lignes = 2, modifier = Modifier.padding(start = 14.dp))
        }
        if (detail.isNotEmpty()) Texte(detail, 15, p.pale, modifier = Modifier.padding(top = 6.dp, start = 44.dp))
    }
}
