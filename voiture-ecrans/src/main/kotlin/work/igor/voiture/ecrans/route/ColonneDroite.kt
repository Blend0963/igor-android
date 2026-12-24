package work.igor.voiture.ecrans.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.commun.explorer.Lecture
import work.igor.connect.contrat.Lire
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Cap
import work.igor.voiture.ecrans.CommandeMusique
import work.igor.voiture.ecrans.EcranSysteme
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.MusiqueVue
import work.igor.voiture.ecrans.ReglagesAutoradio
import work.igor.voiture.ecrans.Regles
import work.igor.voiture.ecrans.SocleTelephone
import work.igor.voiture.ecrans.TelephoneVu
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.bosse
import work.igor.voiture.ecrans.degradeCss
import work.igor.voiture.ecrans.pleine
import work.igor.voiture.ecrans.teinte
import work.igor.voiture.ecrans.touche

/*
 * La colonne de droite de l'écran Route (croquis 201) : le téléphone, les messages, la musique. Elle ne bouge pas quand le
 * milieu change ; hors ligne, l'encart « Hors ligne » la remplace.
 */

/** Les messages non lus en toutes lettres jusqu'à dix, comme au croquis. */
internal fun phraseMessages(n: Int): String {
    val nombres = listOf("Aucun", "Un", "Deux", "Trois", "Quatre", "Cinq", "Six", "Sept", "Huit", "Neuf", "Dix")
    return (nombres.getOrNull(n) ?: "$n") + if (n <= 1) " message non lu" else " messages non lus"
}

@Composable
internal fun ColonneDroite(telephone: TelephoneVu?, reglages: ReglagesAutoradio, geste: (GesteAutoradio) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(14.dp)) {
        TuileTelephone(telephone, Modifier.fillMaxWidth())
        Messages(telephone, Modifier.fillMaxWidth().weight(1f)) { geste(GesteAutoradio.LireMessages) }
        Musique(Regles.musique(reglages.musiqueLocale, telephone?.musique), reglages, geste, Modifier.fillMaxWidth())
    }
}

@Composable
private fun TuileTelephone(t: TelephoneVu?, modifier: Modifier) {
    val vert = SocleTelephone.etat(t).ton == SocleTelephone.Ton.Vert
    val k = if (vert) Tons.vert else Tons.or
    Row(modifier.height(74.dp).teinte(k).padding(horizontal = 15.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        AuTrait(Trait.Tel, Tons.texte)
        Column {
            Mot(if (vert) "Téléphone relié" else "Téléphone absent", 18f, poids = FontWeight.Medium)
            Mot(if (!vert) "reliez-le en Bluetooth" else if (t?.socle == false) "en Bluetooth" else "sur le socle : la carte", 15f, k)
        }
    }
}

/** Les messages : jamais leur texte, seulement combien et le dernier (qui, quelle application) ; toucher les fait lire. */
@Composable
private fun Messages(t: TelephoneVu?, modifier: Modifier, onLire: () -> Unit) {
    val n = t?.messages ?: 0
    // La zone touchable est posée sous le contenu (et non autour) : les textes gardent leur propre lecture pour TalkBack.
    Box(modifier.bosse()) {
        if (n > 0) Box(Modifier.matchParentSize().semantics { contentDescription = "Lire mes messages" }.touche("Lire mes messages", onClick = onLire))
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 15.dp), Arrangement.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { AuTrait(Trait.Mess, Tons.gris); Cap("Messages") }
            Mot(phraseMessages(n), 20f, modifier = Modifier.padding(top = 11.dp))
            if (n > 0) {
                // Un téléphone d'avant répète ici la phrase du nombre : une fois suffit.
                t?.dernierMessage?.takeIf { it != phraseMessages(n) }?.let { Mot(it, 16f, modifier = Modifier.padding(top = 3.dp)) }
                Mot("Touchez pour les écouter", 16f, Tons.gris, modifier = Modifier.padding(top = 3.dp))
            } else {
                t?.dernierMessage?.let { Mot(it, 16f, Tons.gris, modifier = Modifier.padding(top = 3.dp)) }
                Mot(if (t?.lectureAuto == true) "lecture auto" else "lecture auto coupée", 16f, Tons.gris, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

private val VIOLET_LECTURE = degradeCss(150f, listOf(Color(0xFFC4A8EE), Color(0xFF9A78D2)))

@Composable
private fun Musique(m: MusiqueVue?, r: ReglagesAutoradio, geste: (GesteAutoradio) -> Unit, modifier: Modifier) {
    Column(modifier.bosse().padding(start = 18.dp, end = 18.dp, top = 15.dp, bottom = 17.dp)) {
        // Sans l'accès aux notifications, la musique de l'autoradio (Deezer…) n'est pas visible : on le dit, et on y mène.
        if (!r.accesMusique && m?.joue != true) Column(Modifier.fillMaxWidth().touche("Autoriser Igor à voir la musique") { geste(GesteAutoradio.Systeme(EcranSysteme.AccesNotifications)) }) {
            Cap("Musique")
            Mot("Autoriser Igor à voir la musique ›", 17f, Tons.or, modifier = Modifier.padding(top = 8.dp), lignes = 2)
        } else {
            Cap(listOfNotNull("Musique", m?.source?.takeIf { !it.equals("musique", ignoreCase = true) }).joinToString(" · "))
            Mot(m?.titre ?: "Pas de musique", 20f, modifier = Modifier.padding(top = 8.dp))
            if (!m?.artiste.isNullOrBlank()) Mot(m.artiste, 16f, Tons.gris)
        }
        Row(Modifier.fillMaxWidth().padding(top = 13.dp), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            Rond(Trait.Prec, "Morceau précédent") { geste(GesteAutoradio.Musique(CommandeMusique.Precedent)) }
            val joue = m?.joue == true
            // En couleur quand la musique joue, en relief sinon.
            Box(Modifier.size(72.dp).then(if (joue) Modifier.pleine(36.dp, VIOLET_LECTURE, Color(0x559A78D2), flou = 20.dp) else Modifier.bosse(36.dp)).touche(if (joue) "Pause" else "Lecture") { geste(GesteAutoradio.Musique(CommandeMusique.LecturePause)) }, Alignment.Center) {
                AuTrait(if (joue) Trait.Pause else Trait.Lecture, if (joue) Color(0xFF1C1230) else Tons.texte)
            }
            Rond(Trait.Suiv, "Morceau suivant") { geste(GesteAutoradio.Musique(CommandeMusique.Suivant)) }
        }
    }
}

@Composable
private fun Rond(t: Trait, nom: String, onClick: () -> Unit) = Box(Modifier.size(62.dp).bosse(31.dp).touche(nom, onClick = onClick), Alignment.Center) { AuTrait(t, Tons.texte) }
