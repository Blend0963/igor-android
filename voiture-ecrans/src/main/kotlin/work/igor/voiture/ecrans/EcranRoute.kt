package work.igor.voiture.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import work.igor.voiture.EtatLiaison

/** Croquis 57, planche 1 : la vitesse, le trajet, le téléphone, la position, les messages et la musique, les lanceurs. */
@Composable
internal fun EcranRoute(v: Vue) {
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.width(250.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CarteVitesse(v, Modifier.fillMaxWidth().weight(1f))
                CartePosition(v, Modifier.fillMaxWidth().weight(1f))
            }
            CarteTrajet(v, Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.width(270.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CarteTelephone(v, Modifier.fillMaxWidth().weight(1f))
                CarteMessages(v, Modifier.fillMaxWidth().weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth().height(92.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val m = Modifier.weight(1f).fillMaxHeight()
            Tuile("Parler à Igor", m, oeil = true, centre = true) { v.etat.parler = true }
            Tuile("Téléphone", m, Icone.Telephone, centre = true) { v.geste(GesteAutoradio.OuvrirTelephone) }
            for (a in v.reglages.applications.filter { it.raccourci }.take(5)) {
                Tuile(a.nom, m, icone(a.genre), centre = true) { v.geste(GesteAutoradio.OuvrirApplication(a.id)) }
            }
            Tuile("Plus", m, Icone.Plus, centre = true) { v.etat.plus = true }
        }
    }
}

internal fun icone(g: GenreApplication): Icone = when (g) {
    GenreApplication.Navigation -> Icone.Navigation
    GenreApplication.Musique -> Icone.Musique
    GenreApplication.Radio -> Icone.Radio
    GenreApplication.Video -> Icone.Video
    GenreApplication.Son -> Icone.Son
    GenreApplication.Vehicule -> Icone.Vehicule
    GenreApplication.Navigateur -> Icone.Navigateur
    GenreApplication.Boutique -> Icone.Boutique
    GenreApplication.Reglages -> Icone.Reglages
    GenreApplication.Autre -> Icone.Application
}

@Composable
private fun CarteVitesse(v: Vue, modifier: Modifier) {
    val e = v.voiture
    Carte(modifier) {
        Titre("Vitesse", if (Regles.enLecture(e)) "" else Regles.phraseLiaison(e.liaison), Couleurs.sourd)
        Grand(Textes.nombre(Regles.valeur(e, Pids.VITESSE)), "km/h", 52)
        if (e.liaison == EtatLiaison.Arret) {
            // À l'arrêt : rien à lire, mais un geste pour repartir.
            Spacer(Modifier.weight(1f))
            Bouton("Démarrer la lecture", Icone.Demarrage, Couleurs.ambre, Modifier.fillMaxWidth()) { v.geste(GesteAutoradio.DemarrerLecture) }
        } else {
            val allumes = Regles.pavesRegime(Regles.valeur(e, Pids.REGIME))
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (i in 0 until 16) {
                    val zone = if (i > 12) Couleurs.rouge else if (i > 9) Couleurs.ambre else null
                    val k = when {
                        i < allumes -> zone ?: Couleurs.texte
                        zone != null -> zone.copy(alpha = if (allumes == 0) 1f else 0.4f)
                        else -> Couleurs.trait
                    }
                    Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(3.dp)).background(k))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Texte("régime ${Textes.nombre(Regles.valeur(e, Pids.REGIME))}", 14, Couleurs.pale, lignes = 1)
                Texte("eau ${Textes.nombre(Regles.valeur(e, Pids.EAU))}${if (Regles.valeur(e, Pids.EAU) != null) " °C" else ""}", 14, Couleurs.pale, lignes = 1)
                Texte("batt. ${Textes.nombre(Regles.tension(e), 1)}${if (Regles.tension(e) != null) " V" else ""}", 14, Couleurs.pale, lignes = 1)
            }
            if (e.liaison == EtatLiaison.Coupee && !e.message.isNullOrBlank()) Texte(e.message!!, 14, Couleurs.ambre, lignes = 2, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun CartePosition(v: Vue, modifier: Modifier) {
    val p = v.voiture.position
    Carte(modifier) {
        Titre("Sur la route")
        if (p == null) {
            Texte("Position inconnue", 26, poids = androidx.compose.ui.text.font.FontWeight.Light, lignes = 1)
            Texte("relais GPS du téléphone : en attente", 14, Couleurs.pale, modifier = Modifier.padding(top = 6.dp), lignes = 2)
        } else {
            Texte("Position reçue", 26, poids = androidx.compose.ui.text.font.FontWeight.Light, lignes = 1)
            Texte(Regles.phrasePosition(v.voiture, v.maintenant), 14, Couleurs.pale, modifier = Modifier.padding(top = 6.dp), lignes = 2)
            Texte(Regles.coordonnees(p.lat, p.lon), 14, Couleurs.sourd, modifier = Modifier.padding(top = 4.dp), lignes = 1)
        }
    }
}

@Composable
private fun Chiffre(nom: String, valeur: String, unite: String) {
    Column {
        Texte(nom, 14, Couleurs.pale, lignes = 1)
        Grand(valeur, unite)
    }
}

@Composable
private fun CarteTrajet(v: Vue, modifier: Modifier) {
    val t = Regles.trajet(v.voiture, v.carnet, v.zone)
    Carte(modifier) {
        Titre(t?.titre ?: "Dernier trajet", t?.droite ?: "")
        if (t == null) {
            Texte("Aucun trajet enregistré", 20, Couleurs.pale, modifier = Modifier.padding(top = 8.dp))
        } else {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                Chiffre("distance", Textes.nombre(t.distanceKm, 1), "km")
                Chiffre("durée", Textes.nombre(t.dureeMin), "min")
                Chiffre("conso", Textes.nombre(t.litres, 1), "L")
            }
            if (t.eur != null) {
                Box(Modifier.padding(top = 16.dp)) { Chiffre("coût", Textes.nombre(t.eur, 2), "€") }
            }
            if (Regles.proposeReprise(v.voiture, v.allume(Interrupteur.ProposerReprendre), v.maintenant)) {
                Bouton("Reprendre le trajet", Icone.Reprendre, Couleurs.cyan, Modifier.padding(top = 14.dp)) { v.geste(GesteAutoradio.Carnet(GesteCarnet.Reprendre)) }
            }
        }
        Spacer(Modifier.weight(1f))
        val e = Regles.prochaineEcheance(v.carnet)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Couleurs.carte2).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Texte("prochaine échéance", 14, Couleurs.pale, lignes = 1)
            if (e != null) Texte("${e.nom} · ${Regles.resteEcheance(e)}", 26, Couleurs.de(Regles.niveau(e.etat)), androidx.compose.ui.text.font.FontWeight.Light, lignes = 1)
            else Texte(Regles.phraseCarnet(v.reglages.refusCarnet), 20, if (v.reglages.refusCarnet == null) Couleurs.pale else Couleurs.ambre, lignes = 1)
        }
    }
}

@Composable
private fun CarteTelephone(v: Vue, modifier: Modifier) {
    val present = v.telephone?.present == true
    Carte(modifier, bord = if (present) null else Couleurs.ambre.copy(alpha = 0.6f), pointille = true) {
        Titre("Téléphone", if (present) "● sur le socle" else "● absent", if (present) Couleurs.vert else Couleurs.ambre)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Picto(if (present) Icone.Telephone else Icone.TelephonePose, if (present) Couleurs.vert else Couleurs.ambre, 34.dp)
            Texte(if (present) "Téléphone relié" else "Posez le téléphone sur le socle", 18, modifier = Modifier.padding(start = 12.dp), lignes = 2)
        }
        Spacer(Modifier.weight(1f))
        val nav = v.reglages.applications.firstOrNull { it.genre == GenreApplication.Navigation }
        if (nav != null) Bouton("Ouvrir ${nav.nom}", Icone.Navigation, Couleurs.cyan) { v.geste(GesteAutoradio.OuvrirApplication(nav.id)) }
    }
}

@Composable
private fun CarteMessages(v: Vue, modifier: Modifier) {
    val t = v.telephone
    val m = Regles.musique(v.reglages.musiqueLocale, t?.musique)
    // Sans l'accès aux notifications, la musique de l'autoradio (Deezer…) n'est pas visible : on le dit, et on y mène.
    val autoriser = !v.reglages.accesMusique && m?.joue != true
    Carte(modifier) {
        Titre("Messages · ${t?.messages ?: 0}", if (t?.lectureAuto == true) "lecture auto" else "lecture auto coupée")
        Texte(t?.dernierMessage ?: "Aucun message récent", 16, if (t?.dernierMessage != null) Couleurs.texte else Couleurs.pale, lignes = 1)
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (autoriser) {
                Column(Modifier.weight(1f).cible("Autoriser Igor à voir la musique") { v.geste(GesteAutoradio.Systeme(EcranSysteme.AccesNotifications)) }) {
                    Texte("Musique", 14, Couleurs.pale, androidx.compose.ui.text.font.FontWeight.Medium, lignes = 1)
                    Texte("Autoriser Igor à voir la musique ›", 17, Couleurs.ambre, lignes = 1)
                }
            } else Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Texte(listOfNotNull("Musique", m?.source).joinToString(" · "), 14, Couleurs.pale, androidx.compose.ui.text.font.FontWeight.Medium, lignes = 1)
                Texte(m?.titre ?: "Pas de musique", 17, lignes = 1)
                if (!m?.artiste.isNullOrBlank()) Texte(m!!.artiste!!, 14, Couleurs.pale, lignes = 1)
            }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BoutonPicto("Morceau précédent", Icone.Precedent) { v.geste(GesteAutoradio.Musique(CommandeMusique.Precedent)) }
            BoutonPicto(if (m?.joue == true) "Pause" else "Lecture", if (m?.joue == true) Icone.Pause else Icone.Lecture, Couleurs.violet) { v.geste(GesteAutoradio.Musique(CommandeMusique.LecturePause)) }
            BoutonPicto("Morceau suivant", Icone.Suivant) { v.geste(GesteAutoradio.Musique(CommandeMusique.Suivant)) }
        }
    }
}

/** Croquis 57, planche 16 : toutes les applications de l'autoradio, et le retour. */
@Composable
internal fun EcranPlus(v: Vue) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp)) {
        val hauteur = ((maxHeight - 20.dp) / 3).coerceAtLeast(CIBLE)
        val tuiles: List<Pair<ApplicationVue?, String>> =
            listOf<Pair<ApplicationVue?, String>>(null to "Téléphone") + v.reglages.applications.map { it to it.nom } +
                // Igor est l'écran d'accueil : la sortie vers le lanceur d'origine reste toujours à portée.
                (if (v.allume(Interrupteur.EcranAccueil)) listOf(null to ANCIEN_ACCUEIL) else emptyList()) + listOf(null to "Retour")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (rang in tuiles.chunked(5)) {
                Row(Modifier.fillMaxWidth().height(hauteur), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((a, nom) in rang) {
                        val m = Modifier.weight(1f).fillMaxHeight()
                        when {
                            a != null -> Tuile(nom, m, icone(a.genre), centre = true) { v.geste(GesteAutoradio.OuvrirApplication(a.id)) }
                            nom == "Retour" -> Tuile(nom, m, Icone.Retour, centre = true) { v.etat.plus = false }
                            nom == ANCIEN_ACCUEIL -> Tuile(nom, m, Icone.Ecran, centre = true) { v.geste(GesteAutoradio.AncienAccueil) }
                            else -> Tuile(nom, m, Icone.Telephone, centre = true) { v.geste(GesteAutoradio.OuvrirTelephone) }
                        }
                    }
                    repeat(5 - rang.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private const val ANCIEN_ACCUEIL = "Ancien écran d'accueil"
