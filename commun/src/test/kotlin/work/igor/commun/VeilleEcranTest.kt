package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** « Maison éteinte » sur la tablette : voilée, rallumée au toucher ; le téléphone garde le verrou. */
class VeilleEcranTest {
    @Test fun laTabletteSeVoileLeTelephoneSeVerrouille() {
        assertEquals(GesteEcran.VOILER, VeilleEcran.geste(false, DeviceRules.TABLET, vues = false))
        // Des vues imposées : le mode tablette, même sous un autre rôle.
        assertEquals(GesteEcran.VOILER, VeilleEcran.geste(false, "salon", vues = true))
        assertEquals(GesteEcran.VERROUILLER, VeilleEcran.geste(false, DeviceRules.PHONE, vues = false))
        assertEquals(GesteEcran.VERROUILLER, VeilleEcran.geste(false, null, vues = false))
        assertEquals(GesteEcran.REVEILLER, VeilleEcran.geste(true, DeviceRules.TABLET, vues = false))
        assertEquals(GesteEcran.REVEILLER, VeilleEcran.geste(true, DeviceRules.PHONE, vues = false))
    }

    @Test fun luminositeEtEcranAllume() {
        assertEquals(0.01f, VeilleEcran.luminosite(true, 0.8f))
        assertEquals(0.8f, VeilleEcran.luminosite(false, 0.8f))
        assertEquals(-1f, VeilleEcran.luminosite(false, -1f))
        assertTrue(VeilleEcran.garderAllume(pleinEcran = true, voile = false))
        // Voilée, elle reste allumée (noire) : le toucher doit pouvoir la rallumer.
        assertTrue(VeilleEcran.garderAllume(pleinEcran = true, voile = true))
        assertFalse(VeilleEcran.garderAllume(pleinEcran = false, voile = false))
    }

    @Test fun lOrdreEcranDuCoeurEstLu() {
        // Le même ordre que le mur (`{to: "tablette", kind: "ecran", value: "off"}`), lu par Link.kt.
        fun ordre(v: String) = Inbox.order(kotlinx.serialization.json.Json.parseToJsonElement("""{"id":"o-1","kind":"ecran","at":5,"value":"$v"}""").let { it as kotlinx.serialization.json.JsonObject })
        assertEquals(Event.Order("o-1", 5, DeviceOrder.Screen(false)), ordre("off"))
        assertEquals(Event.Order("o-1", 5, DeviceOrder.Screen(true)), ordre("on"))
    }

    @Test fun maisonEteinteLaTabletteSeRevoileApres30sSansToucher() {
        // Rallumée au toucher pendant que la maison dort : de nouveau voilée 30 s après le dernier toucher.
        assertFalse(VeilleEcran.revoiler(sommeil = true, voile = false, dernierToucherMs = 1_000, maintenantMs = 30_999))
        assertTrue(VeilleEcran.revoiler(sommeil = true, voile = false, dernierToucherMs = 1_000, maintenantMs = 31_000))
        // La maison ne dort pas (le bouton « Éteindre l'écran », ou le cœur a dit « allumé ») : rallumée pour de bon.
        assertFalse(VeilleEcran.revoiler(sommeil = false, voile = false, dernierToucherMs = 0, maintenantMs = 999_999))
        // Déjà voilée : rien à faire.
        assertFalse(VeilleEcran.revoiler(sommeil = true, voile = true, dernierToucherMs = 0, maintenantMs = 999_999))
        assertEquals(30_000L, VeilleEcran.REVEILLE_MS)
    }
}
