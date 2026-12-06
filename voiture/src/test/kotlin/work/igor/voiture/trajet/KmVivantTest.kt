package work.igor.voiture.trajet

import work.igor.voiture.envoi.FausseMemoire
import work.igor.voiture.envoi.TRAJET
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

/** Tous les chiffres sont inventés (aucun vrai kilométrage). */
class KmVivantTest {
    private val memoire = FausseMemoire()
    private val sorts = mutableMapOf<String, SortRecalage>()
    private fun km() = KmVivant(memoire) { sorts[it] ?: SortRecalage.Fait }

    private fun roule(id: Long, km: Double, actif: Boolean = true) = TRAJET.copy(id = id, distanceKm = km, active = actif)
    private fun assertKm(attendu: Double?, k: KmVivant) {
        val v = k.vu().km
        if (attendu == null) assertNull(v) else assertEquals(attendu, v!!, 0.001)
    }

    @Test fun `sans carnet, rien n'est inventé, les trajets d'avant le premier suivi ne comptent pas`() {
        val k = km()
        k.suit(listOf(roule(1, 30.0, actif = false)))
        assertKm(null, k)
        k.carnet(10_000.0, 100)
        assertKm(10_000.0, k)
        // Le vieux trajet, déjà vu au premier suivi, ne grossit pas le compteur.
        k.suit(listOf(roule(1, 30.0, actif = false)))
        assertKm(10_000.0, k)
    }

    @Test fun `le kilométrage augmente avec la distance roulée depuis la lecture`() {
        val k = km()
        k.suit(emptyList())
        k.carnet(10_000.0, 100)
        k.suit(listOf(roule(2, 0.0)))
        k.suit(listOf(roule(2, 12.5)))
        assertKm(10_012.5, k)
        assertEquals(12.5, k.vu().depuisLecture, 0.001)
        // Le trajet se ferme (dernier), puis un autre part.
        k.suit(listOf(roule(2, 13.0, actif = false)))
        k.suit(listOf(roule(3, 4.0), roule(2, 13.0, actif = false)))
        assertKm(10_017.0, k)
    }

    @Test fun `la maison enregistre le trajet, pas de double compte`() {
        val k = km()
        k.suit(emptyList())
        k.carnet(10_000.0, 100)
        k.suit(listOf(roule(2, 13.0)))
        k.suit(listOf(roule(2, 13.0, actif = false)))
        // Home Assistant a ajouté les 13 km du trajet (arrondis au km par le capteur).
        k.carnet(10_013.0, 200)
        assertKm(10_013.0, k)
        assertEquals(0.0, k.vu().depuisLecture, 0.001)
        k.suit(listOf(roule(3, 5.0), roule(2, 13.0, actif = false)))
        assertKm(10_018.0, k)
    }

    @Test fun `la maison en retard (trajet pas encore reçu), le compte de l'autoradio reste, le reste d'entretien aussi`() {
        val k = km()
        k.suit(emptyList())
        k.carnet(10_000.0, 100)
        k.suit(listOf(roule(2, 0.5)))
        k.suit(listOf(roule(2, 20.0, actif = false)))
        k.carnet(10_000.0, 200)
        assertKm(10_020.0, k)
        assertEquals(20.0, k.vu().depuisLecture, 0.001)
        // Elle le reçoit plus tard.
        k.carnet(10_020.0, 300)
        assertKm(10_020.0, k)
        assertEquals(0.0, k.vu().depuisLecture, 0.001)
    }

    @Test fun `la maison en avance (recalée chez elle, ou des trajets que l'autoradio n'a pas vus), on la suit`() {
        val k = km()
        k.suit(emptyList())
        k.carnet(10_000.0, 100)
        k.suit(listOf(roule(2, 5.0)))
        k.carnet(10_500.0, 200)
        assertKm(10_500.0, k)
        k.suit(listOf(roule(2, 7.0)))
        assertKm(10_502.0, k)
    }

    @Test fun `la maison recalée à la baisse chez elle, on la suit`() {
        val k = km()
        k.suit(emptyList())
        k.carnet(10_000.0, 100)
        k.suit(listOf(roule(2, 5.0)))
        k.carnet(9_000.0, 200)
        assertKm(9_000.0, k)
    }

    @Test fun `une copie gardée relue (même heure du site) ne change rien`() {
        val k = km()
        k.suit(emptyList())
        k.carnet(10_000.0, 100)
        k.suit(listOf(roule(2, 5.0)))
        k.carnet(10_000.0, 100)
        assertKm(10_005.0, k)
    }

    @Test fun `tout est gardé, un redémarrage reprend où l'on en était, sans recompter le trajet en cours`() {
        val k = km()
        k.suit(emptyList())
        k.carnet(10_000.0, 100)
        k.suit(listOf(roule(2, 8.0)))
        val k2 = km()
        assertKm(10_008.0, k2)
        k2.suit(listOf(roule(2, 8.0)))
        k2.suit(listOf(roule(2, 9.0)))
        assertKm(10_009.0, k2)
    }

    @Test fun `recalé sur l'autoradio, la valeur saisie compte tout de suite, la maison ne l'écrase pas tant qu'elle ne l'a pas`() {
        val k = km()
        k.suit(emptyList())
        k.carnet(10_000.0, 100)
        k.suit(listOf(roule(2, 3.0)))
        sorts["a"] = SortRecalage.EnAttente
        k.recale(12_000, "a")
        assertEquals(12_000, k.vu().recalageEnAttente)
        k.suit(listOf(roule(2, 5.0)))
        assertKm(12_002.0, k)
        // Le carnet relu dit encore l'ancienne valeur : le reste d'entretien tient compte du recalage.
        k.carnet(10_005.0, 200)
        assertKm(12_002.0, k)
        assertEquals(1_997.0, k.vu().depuisLecture, 0.001)
        // Fait : la lecture qui suit peut encore être d'avant le réglage, elle est laissée.
        sorts["a"] = SortRecalage.Fait
        assertNull(k.vu().recalageEnAttente)
        k.carnet(10_005.0, 300)
        assertKm(12_002.0, k)
        k.carnet(12_000.0, 400)
        assertKm(12_002.0, k)
        k.carnet(12_002.0, 500)
        assertKm(12_002.0, k)
    }

    @Test fun `un recalage mis de côté par le site, on revient au kilométrage de la maison`() {
        val k = km()
        k.suit(emptyList())
        k.carnet(10_000.0, 100)
        sorts["b"] = SortRecalage.EnAttente
        k.recale(1_500_000, "b")
        sorts["b"] = SortRecalage.MisDeCote
        k.carnet(10_000.0, 200)
        assertKm(10_000.0, k)
        assertNull(k.vu().recalageEnAttente)
    }

    @Test fun `sans kilométrage dans le carnet, le reste d'entretien baisse quand même de la distance roulée`() {
        val k = km()
        k.suit(emptyList())
        k.carnet(null, 100)
        k.suit(listOf(roule(2, 7.0)))
        assertKm(null, k)
        assertEquals(7.0, k.vu().depuisLecture, 0.001)
    }

    @Test fun `oublier efface tout`() {
        val k = km()
        k.suit(emptyList())
        k.carnet(10_000.0, 100)
        k.oublie()
        assertKm(null, k)
        assertEquals(emptyMap<String, String>(), memoire.cles)
    }

    @Test fun `une distance qui recule ou illisible n'enlève ni n'ajoute rien`() {
        val k = km()
        k.suit(emptyList())
        k.carnet(10_000.0, 100)
        k.suit(listOf(roule(2, 6.0)))
        k.suit(listOf(roule(2, 2.0)))
        k.suit(listOf(roule(2, Double.NaN)))
        k.suit(listOf(roule(2, 7.0)))
        assertKm(10_007.0, k)
    }
}
