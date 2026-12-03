package work.igor.explorer.ecrans.etat

// L'état de chaque écran à venir : un point de départ, que l'équipe de l'écran complète (ou déplace dans son propre
// fichier). Une équipe ne touche que les classes de ses écrans. Tout est en StateFlow, sans Android.

import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.FicheLieu
import work.igor.commun.explorer.Itineraires
import work.igor.commun.explorer.Lieu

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

/** Les stations-service (onglet « Stations »). */
class EtatStations {
    val stations = MutableStateFlow<List<Lieu>>(emptyList())
}

// --- Équipe « itinéraires, guidage » ---

/** Les itinéraires vers une destination (croquis 59, image 6). */
class EtatItineraires {
    val destination = MutableStateFlow<Destination?>(null)
    val itineraires = MutableStateFlow<Itineraires?>(null)
    /** L'indice de l'itinéraire choisi dans `itineraires.routes`. */
    val choisi = MutableStateFlow(0)
}

/** Le guidage (croquis 59, image 2). */
class EtatGuidage {
    val actif = MutableStateFlow(false)
}

/** La voix du guidage (onglet « Voix »). */
class EtatVoix {
    val active = MutableStateFlow(true)
}

// --- Équipe « transports, sentiers, souvenirs, trajets », et le mode trajet (socle) ---
// Leurs classes sont dans EtatsTrajets.kt (EtatTransports, EtatSentiers, EtatSouvenirs, EtatTrajets, EtatTrajetEnCours).
