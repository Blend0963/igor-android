package work.igor.voiture.ecrans

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.guidage.ChoixItineraire
import work.igor.commun.guidage.DestinationTrame
import work.igor.commun.guidage.EtapeReste
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.MeteoArriveeTrame
import work.igor.commun.guidage.OffreItineraires
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.ResteTrame
import work.igor.commun.guidage.RouteTrame
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.VirageSuivant
import work.igor.commun.guidage.VirageTrame
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Mesure
import work.igor.voiture.ecrans.route.EntreeRoute
import work.igor.voiture.ecrans.route.PiloteRoute

/** Le guidage inventé des essais et des captures de l'écran Route (lieux neutres, ceux des croquis). */
object JeuRoute {
    const val T = Jeu.MAINTENANT
    private const val MIN = 60_000L

    val DEVANT = listOf(
        PointDevant(SortePoint.Radar, 2_100, "Radar fixe 90"),
        PointDevant(SortePoint.Station, 4_800, "Station de la Vallée", prix = 1.689, lat = 48.86, lon = 2.36),
        PointDevant(SortePoint.Bouchon, 7_000, "+6 min", long = 2_400, niveau = 2),
        PointDevant(SortePoint.Radar, 10_600, "Radar fixe 110"),
        PointDevant(SortePoint.Peage, 12_000, "Gare de Saint-Arnoult", prix = 8.4),
        PointDevant(SortePoint.Meteo, 16_000, "Forte pluie", long = 8_000, sorte = "rain", conseil = "distances de freinage doublées"),
        PointDevant(SortePoint.Etape, 19_500, "Boulangerie du Marché"),
    )
    /** Une maison inventée : l'autoradio la connaît, le bouton « Maison » est à portée. */
    val MAISON = work.igor.voiture.guidage.Favori("Maison", 48.9, 2.3)
    val BUREAU = DestinationTrame("Bureau", 48.85, 2.35)

    val GUIDEE = TrameGuidage(
        seq = 10, a = T, guide = true, destination = BUREAU,
        virage = VirageTrame("arrow-right-top", 300, "Tournez à droite", puis = "puis tournez à gauche", puisM = 150, rue = "Avenue des Tilleuls", voies = "s,s,r*r", voiesM = 250),
        reste = ResteTrame(27_000, 33 * 60, T + 33 * MIN, bouchonsMin = 6, etape = EtapeReste("Boulangerie du Marché", T + 8 * MIN)),
        route = RouteTrame("Rue de la République", 90),
        devant = DEVANT,
        meteoArrivee = MeteoArriveeTrame(9, "averses", "rainy"),
    )
    /** Guidée, le prochain virage loin : Igor peut parler. */
    val LOIN = GUIDEE.copy(seq = 13, virage = GUIDEE.virage!!.copy(m = 2_400, voies = null, voiesM = null))
    val JONCTION = GUIDEE.copy(
        seq = 11,
        jonction = JonctionTrame(
            "sortie_droite", 400, cote = "d", voies = 3, voiesSortie = 1, ville = "Valombre", suivant = VirageSuivant("arrow-right-top", "Tournez à droite", 800),
            codeVoies = "s,s,s,r*r", sortieNumero = "17", numeros = listOf("N 999"), vers = "Saint-Imaginaire", route = listOf("A 99"),
        ),
    )
    val ITINERAIRES = TrameGuidage(
        seq = 12, a = T, guide = false, destination = BUREAU,
        itineraires = OffreItineraires(
            T,
            listOf(
                ChoixItineraire(33, 27.0, "par l'A 99", bouchonsMin = 6, peageEur = 2.4, peage = true),
                ChoixItineraire(38, 24.5, "par la N 998"),
                ChoixItineraire(41, 29.1, "par la D 9015", meteo = "averses"),
            ),
        ),
        meteoArrivee = MeteoArriveeTrame(9, "averses", "rainy"),
    )

    fun message(id: String, sorte: String, urgence: String, titre: String, texte: String) = JsonObject(
        mapOf(
            "id" to JsonPrimitive(id), "a" to JsonPrimitive(T - 1_000), "sorte" to JsonPrimitive(sorte), "urgence" to JsonPrimitive(urgence),
            "titre" to JsonPrimitive(titre), "texte" to JsonPrimitive(texte), "expire" to JsonPrimitive(T + 30 * MIN),
        ),
    )

    /** Une poussée franche : 6 s pied au plancher, de 60 à 105 km/h. */
    fun pousse(p: PiloteRoute, jusqua: Long = T) {
        for (i in 0..12) {
            val a = jusqua - (12 - i) * 500L
            val m = mapOf(
                Pids.REGIME to 2400.0 + i * 120, Pids.VITESSE to 60.0 + i * 3.8, Pids.CHARGE to 96.0, Pids.COLLECTEUR to 230.0, Pids.EAU to 89.0,
            ).mapValues { Mesure(it.key, it.value, a) }
            p.mesure(Jeu.LECTURE.copy(mesures = Jeu.MESURES.mapValues { it.value.copy(a = a) } + m), a)
        }
    }

    /** L'écran Route après ces trames, à [T]. */
    fun route(
        vararg trames: TrameGuidage, voiture: EtatVoiture = Jeu.LECTURE, lien: EtatLien = EtatLien.EnDirect,
        entree: (EntreeRoute) -> EntreeRoute = { it }, avant: (PiloteRoute) -> Unit = {},
    ): RouteVue {
        val p = PiloteRoute(zone = Jeu.ZONE)
        avant(p)
        for (t in trames) p.guidage(t, T, ModeVoix.TOUT)
        p.mesure(voiture, T)
        return p.tour(entree(EntreeRoute(T, voiture, lien, moteur = Jeu.MOTEUR, largeurPx = 1024, maison = MAISON))).vue
    }
}
