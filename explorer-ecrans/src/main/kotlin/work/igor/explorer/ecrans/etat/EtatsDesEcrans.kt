package work.igor.explorer.ecrans.etat

// L'état de chaque écran à venir : un point de départ, que l'équipe de l'écran complète (ou déplace dans son propre
// fichier). Une équipe ne touche que les classes de ses écrans. Tout est en StateFlow, sans Android.

import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.commun.explorer.Departs
import work.igor.commun.explorer.FicheLieu
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Profil
import work.igor.commun.explorer.SentierInfo
import work.igor.commun.explorer.Souvenirs
import work.igor.commun.explorer.Station
import work.igor.commun.explorer.Trajet

// --- Équipe « chercher, lieu, lieux d'Igor » ---

/** La recherche « Où allez-vous ? » (croquis 59, image 4). */
class EtatRecherche {
    val texte = MutableStateFlow("")
    val resultats = MutableStateFlow<List<Lieu>>(emptyList())
    val enCours = MutableStateFlow(false)
}

/** Un lieu touché ou choisi, et sa fiche (croquis 59, image 3). */
class EtatLieu {
    val lieu = MutableStateFlow<Lieu?>(null)
    val fiche = MutableStateFlow<FicheLieu?>(null)
}

/** Ce qu'Igor propose sur la carte (épingles cyan, sa phrase). */
class EtatLieuxIgor {
    val phrase = MutableStateFlow<String?>(null)
    val lieux = MutableStateFlow<List<Lieu>>(emptyList())
}

// --- Équipe « itinéraires, guidage » : EtatStations, EtatItineraires, EtatGuidage, EtatVoix sont dans EtatsGuidage.kt ---

// --- Équipe « transports, sentiers, souvenirs, trajets » ---

/** Une gare ou un arrêt, ses passages (croquis 59, image 5). */
class EtatTransports {
    val station = MutableStateFlow<Station?>(null)
    val departs = MutableStateFlow<Departs?>(null)
}

class EtatSentiers {
    val sentier = MutableStateFlow<SentierInfo?>(null)
    val profil = MutableStateFlow<Profil?>(null)
}

class EtatSouvenirs {
    val souvenirs = MutableStateFlow<Souvenirs?>(null)
}

/** Mes trajets (croquis 59, image 9). */
class EtatTrajets {
    val liste = MutableStateFlow<List<Trajet>>(emptyList())
    val choisi = MutableStateFlow<Trajet?>(null)
}

// --- Équipe « mode trajet (socle) », après le socle ---

/** Le trajet en cours, téléphone sur le socle (croquis 59, image 8) : tracé rouge, gros chiffres. */
class EtatTrajetEnCours {
    val trace = MutableStateFlow<List<PointGeo>>(emptyList())
    val debut = MutableStateFlow<Long?>(null)
    val distanceM = MutableStateFlow(0.0)
    /** Le réseau manque : « hors ligne » en ambre. */
    val horsLigne = MutableStateFlow(false)
}
