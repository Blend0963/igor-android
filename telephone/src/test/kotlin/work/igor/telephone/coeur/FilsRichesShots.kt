package work.igor.telephone.coeur

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import work.igor.commun.coeur.Fil
import work.igor.commun.coeur.MemoireFil
import work.igor.commun.coeur.MessageFil
import work.igor.commun.coeur.ModeFil
import work.igor.commun.coeur.RenduFil
import java.time.ZoneId
import java.time.ZonedDateTime

/** Les fils riches (croquis 77) : texte mis en forme, graphiques, sondages actifs et figés, avec des données inventées. */
class FilsRichesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 3200)))

    private val zone = ZoneId.of("Europe/Paris")
    private val maintenant = ZonedDateTime.of(2026, 12, 6, 15, 12, 0, 0, zone).toInstant().toEpochMilli()
    private fun il(min: Long) = maintenant - min * 60_000
    private fun fil(titre: String, memoire: MemoireFil, vararg m: MessageFil) = Fil("f1", titre, ModeFil.FIL, memoire, null, m.toList())

    private val texteRiche = """
        Voici l'état du studio :

        | Élément | État | Pièce | Puissance |
        |---|---|---|---:|
        | Lumière du salon | éteinte | Studio | 0 W |
        | Lumière de la cuisine | éteinte | Studio | 0 W |
        | Volets | fermés | Studio | — |
        | Ventilateur | éteint | Studio | 2,5 W |

        ## Ce que je peux faire
        - **Allumer** une pièce entière
        - Programmer les volets à `07:30`

        1. d'abord *vérifier* les fenêtres
        2. puis [voir la doc](https://exemple.invalid/doc)

        > Le ventilateur consomme un peu en veille.

        ```yaml
        service: light.turn_on
        target:
          area_id: studio
        ```
        Fichier prêt : [📎 studio.csv](api/media/0123abcd-0123-4567-89ab-0123456789ab)
    """.trimIndent()

    @Test fun texteMisEnForme() = paparazzi.snapshot {
        FilVue(FilEtat("f1", fil = fil("Lumières du studio", MemoireFil.SEULE,
            MessageFil(true, "créer un tableau pour tester", il(12)),
            MessageFil(false, texteRiche, il(12)),
        )), FilActions(), maintenant, zone)
    }

    private val jours = "\"lun\",\"mar\",\"mer\",\"jeu\",\"ven\",\"sam\",\"dim\""
    private val graphiques = """
        Mardi a été le jour le plus chargé (**14,2 kWh**), à cause du chauffe-eau.
        ```chart
        {"type":"bar","title":"Par jour","unit":"kWh","labels":[$jours],"series":[{"name":"Cette semaine","data":[8.9,14.2,8.4,7.9,10.6,12.8,11]},{"name":"La précédente","data":[8.2,9.9,8.8,8.6,9.8,13.3,10.5]}]}
        ```
        ```chart
        {"type":"line","title":"Température du salon","unit":"°C","labels":["0 h","3 h","6 h","9 h","12 h","15 h","18 h","21 h","24 h"],"series":[{"name":"Salon","data":[18.5,18.1,17.6,17.4,18,19,19.5,19.2,18.7]},{"name":"Dehors","data":[4.5,4.1,3.9,4.6,6.5,8.2,8.8,7.3,5.6]}]}
        ```
        ```chart
        {"type":"area","title":"Production solaire","unit":"kWh","labels":[$jours],"series":[{"name":"Panneaux","data":[2.1,3.4,1.2,null,4.8,5.5,3.9]}]}
        ```
    """.trimIndent()

    private val graphiques2 = """
        Et la répartition :
        ```chart
        {"type":"stacked","title":"Par usage","unit":"kWh","labels":[$jours],"series":[{"name":"Chauffage","data":[4,7,4,3,5,6,5]},{"name":"Eau chaude","data":[2,4,2,2,3,3,3]},{"name":"Le reste","data":[2.9,3.2,2.4,2.9,2.6,3.8,3]}]}
        ```
        ```chart
        {"type":"pie","title":"Répartition de la semaine","unit":"kWh","labels":["Chauffage","Eau chaude","Cuisine","Lumières","Autre"],"series":[{"name":"kWh","data":[30.4,17.8,12.6,5.9,7.4]}]}
        ```
    """.trimIndent()

    @Test fun graphiquesEmpileCamembert() = paparazzi.snapshot {
        FilVue(FilEtat("f1", fil = fil("Consommation", MemoireFil.PARTAGEE,
            MessageFil(true, "et par usage ?", il(8)),
            MessageFil(false, graphiques2, il(8)),
        )), FilActions(), maintenant, zone)
    }

    @Test fun graphiques() = paparazzi.snapshot {
        FilVue(FilEtat("f1", fil = fil("Consommation", MemoireFil.PARTAGEE,
            MessageFil(true, "ma conso électrique de la semaine ?", il(8)),
            MessageFil(false, graphiques, il(8)),
        )), FilActions(), maintenant, zone)
    }

    private val sondages = """
        D'accord. Deux questions avant de tout régler :
        ```sondage
        {"question":"Le chauffage pendant l'absence ?","choix":["Hors-gel (7 °C)","Éco (16 °C)","Ne rien changer"],"autre":true}
        ```
        ```sondage
        {"question":"Que dois-je simuler ?","choix":["Lumières le soir","Volets matin et soir","La télé du salon"],"multiple":true}
        ```
    """.trimIndent()

    @Test fun sondagesActifs() = paparazzi.snapshot {
        RenduPage {
            RenduRiche(RenduFil.blocs(sondages), {}, SondagesFil(actif = true,
                choixInitiaux = listOf(setOf("Hors-gel (7 °C)"), setOf("Lumières le soir", "La télé du salon"))))
        }
    }

    @Test fun sondageFige() = paparazzi.snapshot {
        FilVue(FilEtat("f1", fil = fil("Vacances", MemoireFil.PARTAGEE,
            MessageFil(true, "prépare la maison pour les vacances", il(3)),
            MessageFil(false, sondages, il(3)),
            MessageFil(true, "Le chauffage pendant l'absence ? : Hors-gel (7 °C)\nQue dois-je simuler ? : Lumières le soir, La télé du salon", il(2)),
            MessageFil(false, "C'est noté : hors-gel, lumières et télé simulées chaque soir.", il(1)),
        )), FilActions(), maintenant, zone)
    }

    @Test fun sondageEnvoiDirect() = paparazzi.snapshot {
        FilVue(FilEtat("f1", fil = fil("Vacances", MemoireFil.PARTAGEE,
            MessageFil(true, "et le chauffe-eau ?", il(1)),
            MessageFil(false, "Une question :\n```sondage\n{\"question\":\"Le chauffe-eau pendant l'absence ?\",\"choix\":[\"Coupé\",\"Laissé tel quel\"],\"autre\":true}\n```", il(1)),
        )), FilActions(), maintenant, zone)
    }
}

@Composable
private fun RenduPage(contenu: @Composable () -> Unit) {
    PageCoeur { Box(Modifier.padding(16.dp)) { contenu() } }
}
