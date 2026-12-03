package work.igor.explorer.ecrans.etat

// L'état de chaque écran à venir : un point de départ, que l'équipe de l'écran complète (ou déplace dans son propre
// fichier). Une équipe ne touche que les classes de ses écrans. Tout est en StateFlow, sans Android.

import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.Itineraires
import work.igor.commun.explorer.FicheLieu
import work.igor.commun.explorer.Lieu

// --- Équipe « chercher, lieu, lieux d'Igor » ---

// EtatRecherche, EtatLieu, EtatLieuxIgor : dans EtatsChercher.kt.

// --- Équipe « itinéraires, guidage » : EtatStations, EtatItineraires, EtatGuidage, EtatVoix sont dans EtatsGuidage.kt ---

// --- Équipe « transports, sentiers, souvenirs, trajets », et le mode trajet (socle) ---
// Leurs classes sont dans EtatsTrajets.kt (EtatTransports, EtatSentiers, EtatSouvenirs, EtatTrajets, EtatTrajetEnCours).
