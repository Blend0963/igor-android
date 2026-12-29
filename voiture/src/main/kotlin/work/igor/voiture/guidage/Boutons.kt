package work.igor.voiture.guidage

import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.guidage.DestinationTrame
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.GesteTrajetWire
import java.util.Locale

/*
 * La rangée des boutons du GPS (igor-guide-card `mode: buttons`) : Chercher, Maison, Travail (s'il est déclaré),
 * Stations, Étape, Voix, Waze (s'il est installé), Stop. Lesquels se montrent, lesquels sont grisés, et ce que
 * chacun fait. Règles de l'original :
 *   - téléphone absent : Chercher, Maison, Travail, Stations, Étape sont grisés (c'est sa carte qui calcule) ;
 *   - Stop est grisé quand il n'y a rien à arrêter ;
 *   - Voix : le pictogramme passe au haut-parleur barré ; ici trois crans : tout → alertes → muet ;
 *   - Waze part avec la destination en cours quand il y en a une ;
 *   - sous 600 px de large, les boutons n'ont plus que leur pictogramme ;
 *   - hors ligne ou non appairé : la rangée entière est retirée (véhicule seulement).
 */

enum class Bouton(val picto: String, val nom: String) {
    Chercher("magnify", "chercher"), Maison("home", "maison"), Travail("briefcase", "travail"), Stations("gas-station", "stations"),
    Etape("flag-checkered", "étape"), SurLeTrajet("road-variant", "trajet"), Voix("volume-high", "voix"), Waze("waze", "waze"), Stop("stop", "stop"),
}

/** Un lieu favori (Maison, Travail) ; sans position, son bouton est grisé. */
data class Favori(val nom: String, val lat: Double?, val lon: Double?)

/** Un lieu choisi dans la recherche ou les stations. */
data class LieuChoisi(val nom: String, val lat: Double, val lon: Double, val detail: String = "")

enum class SorteRecherche(val titre: String) { Destination("où allons-nous ?"), Stations("stations-service"), Etape("ajouter une étape") }

/** Ce qu'un bouton fait. */
sealed interface ActionBouton {
    /** Ouvrir la fenêtre de recherche (ou la liste des stations). */
    data class Ouvrir(val sorte: SorteRecherche) : ActionBouton
    /** Un geste à envoyer au téléphone par la télécommande. */
    data class Trajet(val geste: GesteTrajet) : ActionBouton
    /** Changer de cran de voix (réglage local : c'est l'autoradio qui parle). */
    data class Voix(val mode: ModeVoix) : ActionBouton
    /** Ouvrir Waze sur l'autoradio avec ce lien. */
    data class Waze(val lien: String) : ActionBouton
    /** Ouvrir la fenêtre « Étapes » (croquis 152) : leur ordre, les retirer, en ajouter une. */
    data object Etapes : ActionBouton
    /** Ouvrir « Sur le trajet » (croquis 157, planche B) : les lieux devant soi, guidé seulement. */
    data object SurLeTrajet : ActionBouton
}

data class VueBouton(
    val bouton: Bouton,
    /** Le pictogramme du moment (nom sans « mdi: ») : la voix a le sien selon son cran. */
    val picto: String,
    val nom: String,
    val actif: Boolean,
    /** Stop est rouge, Waze cyan, la voix coupée se remarque. */
    val accent: AccentBouton,
    /** Nul : grisé, ne fait rien. */
    val action: ActionBouton?,
)

enum class AccentBouton { Aucun, Rouge, Waze, Allume }

data class VueBoutons(
    /** Faux : la rangée n'est pas montrée du tout. */
    val visible: Boolean,
    /** Faux (écran étroit) : les pictogrammes seuls. */
    val noms: Boolean,
    val boutons: List<VueBouton>,
)

/** Ce que la rangée a besoin de savoir. */
data class EntreeBoutons(
    val etat: EtatColonne,
    val telephonePresent: Boolean,
    /** Guidé à l'instant ([EtatGuidage.guide]) ou par le mode dégradé. */
    val guide: Boolean,
    /** La destination en cours ([EtatGuidage.destination]), guidée ou seulement posée. */
    val destination: DestinationTrame?,
    val voix: ModeVoix,
    val maison: Favori? = null,
    val travail: Favori? = null,
    val wazeInstalle: Boolean = false,
    val largeurPx: Int = 1024,
)

object Boutons {
    const val ETROIT_PX = 600

    fun vue(e: EntreeBoutons): VueBoutons {
        if (e.etat == EtatColonne.VehiculeSeul) return VueBoutons(false, false, emptyList())
        val tel = e.telephonePresent
        fun b(k: Bouton, actif: Boolean, action: ActionBouton?, picto: String = k.picto, accent: AccentBouton = AccentBouton.Aucun) =
            VueBouton(k, picto, k.nom, actif && action != null, accent, action.takeIf { actif })
        fun favori(k: Bouton, f: Favori) = b(k, tel && f.lat != null && f.lon != null, if (f.lat != null && f.lon != null) ActionBouton.Trajet(GesteTrajet.Aller(f.lat, f.lon, nom(f.nom))) else null)
        val liste = mutableListOf<VueBouton>()
        liste += b(Bouton.Chercher, tel, ActionBouton.Ouvrir(SorteRecherche.Destination))
        liste += favori(Bouton.Maison, e.maison ?: Favori("Maison", null, null))
        e.travail?.let { liste += favori(Bouton.Travail, it) }
        liste += b(Bouton.Stations, tel, ActionBouton.Ouvrir(SorteRecherche.Stations))
        // Des étapes déjà là : le bouton ouvre leur liste (l'ordre, retirer, ajouter) ; sinon la recherche d'une étape.
        liste += b(Bouton.Etape, tel, if (e.destination?.etapes.isNullOrEmpty()) ActionBouton.Ouvrir(SorteRecherche.Etape) else ActionBouton.Etapes)
        // Guidé par le téléphone : ce qu'il y a devant, sur sa route (croquis 157).
        if (e.guide && tel) liste += b(Bouton.SurLeTrajet, true, ActionBouton.SurLeTrajet)
        liste += b(Bouton.Voix, true, ActionBouton.Voix(e.voix.suivant()),
            picto = when (e.voix) { ModeVoix.TOUT -> "volume-high"; ModeVoix.ALERTES -> "volume-medium"; ModeVoix.MUET -> "volume-off" },
            accent = if (e.voix == ModeVoix.TOUT) AccentBouton.Aucun else AccentBouton.Allume)
        if (e.wazeInstalle) liste += b(Bouton.Waze, true, ActionBouton.Waze(lienWaze(e.destination)), accent = AccentBouton.Waze)
        // L'original grisait Stop hors guidage ; ici il sert aussi à retirer une destination posée restée sans réponse, et
        // c'est le seul arrêt d'un guidage interrompu.
        liste += b(Bouton.Stop, e.guide || e.destination != null || e.etat == EtatColonne.Interrompu, ActionBouton.Trajet(GesteTrajet.Arreter), accent = AccentBouton.Rouge)
        return VueBoutons(true, e.largeurPx >= ETROIT_PX, liste)
    }

    /** Waze, avec la destination en cours quand il y en a une. */
    fun lienWaze(d: DestinationTrame?): String =
        if (d != null) "https://waze.com/ul?ll=${"%.5f".format(Locale.ROOT, d.lat)},${"%.5f".format(Locale.ROOT, d.lon)}&navigate=yes" else "https://waze.com/ul"

    /** Le nom d'un lieu comme la télécommande l'accepte : nettoyé, 60 caractères au plus, « destination » à défaut. */
    fun nom(n: String): String = n.replace(Regex("[\\p{Cntrl}]"), " ").trim().take(GesteTrajetWire.MAX_NOM).trim().ifEmpty { "destination" }

    /**
     * Le lieu choisi dans la fenêtre ouverte par [sorte]. Guidé, une étape ou une station devient un arrêt sur le
     * chemin (la destination est gardée) ; sinon le lieu devient la destination.
     */
    fun choix(lieu: LieuChoisi, sorte: SorteRecherche, guide: Boolean): GesteTrajet =
        if (guide && sorte != SorteRecherche.Destination) GesteTrajet.Etape(lieu.lat, lieu.lon, nom(lieu.nom)) else GesteTrajet.Aller(lieu.lat, lieu.lon, nom(lieu.nom))
}

/**
 * Les derniers lieux choisis sur l'autoradio (destinations et étapes) : trente gardés, l'historique de la fenêtre
 * Chercher ; trois montrés sur l'écran Route. Le plus récent d'abord, un même nom une seule fois. L'hôte garde la
 * liste d'un lancement au suivant.
 */
object LieuxRecents {
    const val GARDES = 30
    const val MONTRES = 3
    const val SANS_AUCUN = "ou dites « Igor, emmène-moi à la maison »"

    fun ajoute(liste: List<LieuChoisi>, lieu: LieuChoisi): List<LieuChoisi> = (listOf(lieu) + liste.filter { it.nom != lieu.nom }).take(GARDES)
    fun montres(liste: List<LieuChoisi>): List<LieuChoisi> = liste.take(MONTRES)

    /** Les lieux dont le nom (ou le détail) contient le texte tapé, sans tenir compte des accents ni des majuscules. */
    fun filtre(liste: List<LieuChoisi>, texte: String): List<LieuChoisi> {
        val q = simple(texte)
        if (q.length < 2) return liste
        return liste.filter { simple(it.nom).contains(q) || simple(it.detail).contains(q) }
    }

    private fun simple(t: String): String =
        java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
            .lowercase().replace(Regex("\\s+"), " ").trim()
}
