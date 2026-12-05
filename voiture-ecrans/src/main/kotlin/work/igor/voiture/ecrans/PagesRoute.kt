package work.igor.voiture.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.voiture.conduite.Boite
import work.igor.voiture.ecrans.igor.PageIgorRoute
import work.igor.voiture.ecrans.lanceurs.BarreLanceurs
import work.igor.voiture.ecrans.lanceurs.ReglageLanceurs
import work.igor.voiture.ecrans.parler.ReglageSensibilite

/*
 * Les pages de réglages venues avec la route guidée (bloc p8) : les rapports de boîte, les lanceurs du bas,
 * la voix d'Igor et « Igor sur la route ». Chacune rend un geste ; l'hôte garde la valeur.
 */

/** Réglages → Voiture · OBD → Rapports de boîte : appris en roulant, ou saisis à la main (km/h à 1000 tr/min). */
@Composable
internal fun PageBoite(v: Vue) {
    val r = v.reglages
    Entete("Rapports de boîte", "Igor apprend les rapports en roulant. Vous pouvez aussi les saisir : la vitesse à 1000 tr/min, du 1er au dernier.")
    var texte by remember(r.rapportsManuels) { mutableStateOf(r.rapportsManuels?.let { Boite.texte(it) }.orEmpty()) }
    var faux by remember(r.rapportsManuels) { mutableStateOf(false) }
    fun valide() {
        val t = texte.trim()
        if (t.isEmpty()) {
            faux = false
            if (r.rapportsManuels != null) v.geste(GesteAutoradio.Rapports(null))
            return
        }
        val k = Boite.lit(t)
        faux = k == null
        if (k != null && k != r.rapportsManuels) v.geste(GesteAutoradio.Rapports(k))
    }
    Groupe {
        Ligne("Appris", if (r.rapportsAppris.isEmpty()) "rien encore" else "${r.rapportsAppris.size} rapports · ${Boite.texte(r.rapportsAppris)}", hauteur = 46.dp)
        Filet()
        Ligne("Saisis", detail = if (faux) "1 à ${Boite.RAPPORTS_MAX} nombres croissants, « 8 ; 15,5 ; 23 »" else if (r.rapportsManuels != null) "prennent le pas sur l'apprentissage" else "facultatif") {
            BasicTextField(
                value = texte,
                onValueChange = { t -> texte = t.filter { it.isDigit() || it in ",.; " }.take(60) },
                singleLine = true,
                textStyle = TextStyle(color = if (faux) Couleurs.rouge else Couleurs.texte, fontSize = 18.sp, fontFamily = Barlow, textAlign = TextAlign.End),
                cursorBrush = SolidColor(Couleurs.ambre),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { valide() }),
                modifier = Modifier.width(240.dp).height(CIBLE),
                decorationBox = { champ ->
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Couleurs.carte2).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterEnd) {
                        if (texte.isEmpty()) Texte(Textes.VIDE, 18, Couleurs.sourd, lignes = 1)
                        champ()
                    }
                },
            )
        }
    }
    Boutons {
        Bouton("Enregistrer", Icone.Coche, Couleurs.cyan) { valide() }
        Bouton("Oublier l'apprentissage", Icone.Oublier, Couleurs.rouge, actif = r.rapportsAppris.isNotEmpty()) { v.geste(GesteAutoradio.OublierRapports) }
    }
}

/** Réglages → Cet écran → Lanceurs du bas. */
@Composable
internal fun PageLanceurs(v: Vue) {
    val apps = v.reglages.applications
    ReglageLanceurs(v.reglages.lanceurs ?: BarreLanceurs.parDefaut(apps), apps, { v.geste(GesteAutoradio.Lanceurs(it)) }, aLArret = !Regles.moteurTourne(v.voiture))
}

/** Réglages → Igor → Voix d'Igor : la sensibilité du micro. */
@Composable
internal fun PageVoix(v: Vue) {
    ReglageSensibilite(v.reglages.sensibilite, { v.geste(GesteAutoradio.ReglerSensibilite(it)) })
}

/** Réglages → Igor → Igor sur la route. */
@Composable
internal fun PageIgor(v: Vue) {
    PageIgorRoute(v.reglages.igor) { v.geste(GesteAutoradio.ReglerIgor(it)) }
}
