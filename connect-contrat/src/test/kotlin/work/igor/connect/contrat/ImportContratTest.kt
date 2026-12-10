package work.igor.connect.contrat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportContratTest {
    private val id = "0f8fad5b-d9cb-469f-a165-70867728950e"

    @Test fun `aller retour ImporterFit`() {
        val m = ImporterFit(id, "gb-activite-1", ImporterFit.TYPE_ACTIVITE, 1234)
        val json = Wire.encode(m)
        assertTrue(json.contains("\"type\":\"importerFit\""))
        assertEquals(m, Wire.decodeVersConnect(json))
    }

    @Test fun `aller retour ImportEtat accepte et refuse`() {
        val ok = ImportEtat(id, true)
        assertEquals(ok, Wire.decodeDeConnect(Wire.encode(ok)))
        val non = ImportEtat(id, false, RaisonImport.TYPE)
        assertEquals(non, Wire.decodeDeConnect(Wire.encode(non)))
    }

    @Test fun `un id qui n est pas un uuid rend le message illisible`() {
        assertNull(Wire.decodeVersConnect(Wire.encode(ImporterFit("../x", "a", 4, 10))))
        assertNull(Wire.decodeDeConnect(Wire.encode(ImportEtat("pas-un-uuid", true))))
    }

    @Test fun `une raison inconnue devient fichier invalide`() {
        val r = Wire.decodeDeConnect(Wire.encode(ImportEtat(id, false, "le nom de votre montre"))) as ImportEtat
        assertEquals(RaisonImport.INVALIDE, r.raison)
    }

    @Test fun `les types acceptes sont activite, suivi et sommeil`() {
        assertEquals(setOf(4, 32, 49), ImporterFit.TYPES)
        assertEquals(10L * 1024 * 1024, ImporterFit.TAILLE_MAX)
    }

    @Test fun `les anciens messages restent lisibles et un type inconnu reste ignore`() {
        // Rétrocompatibilité : l'ajout ne change rien aux messages existants.
        assertEquals(Synchroniser, Wire.decodeVersConnect("{\"v\":1,\"type\":\"synchroniser\"}"))
        assertNull(Wire.decodeVersConnect("{\"v\":1,\"type\":\"importerTout\",\"id\":\"$id\"}"))
        assertNull(Wire.decodeDeConnect("{\"v\":1,\"type\":\"importFini\",\"id\":\"$id\"}"))
    }

    @Test fun `le nom d un fichier importe est nettoye, prefixe et valide pour Connect`() {
        assertEquals("gb-2024-05-12t10-00-00", ImporterFit.nomDe("2024-05-12T10-00-00.fit"))
        assertEquals("gb-sleep-1", ImporterFit.nomDe("SLEEP_1.FIT"))
        assertEquals("gb-fichier", ImporterFit.nomDe("....fit"))
        assertEquals("gb-fichier", ImporterFit.nomDe(""))
        val long = ImporterFit.nomDe("a".repeat(300) + ".fit")
        assertEquals(ImporterFit.NOM_MAX, long.length)
        assertTrue(ImporterFit.nomValide(long))
        assertTrue(ImporterFit.nomValide("gb-abc-1"))
        assertFalse(ImporterFit.nomValide("../abc"))
        assertFalse(ImporterFit.nomValide("Gb-ABC"))
        assertFalse(ImporterFit.nomValide("gb-" + "a".repeat(ImporterFit.NOM_MAX)))
    }

    @Test fun `sans montre appairee, la raison est connue`() {
        assertTrue(RaisonImport.NON_APPAIREE in RaisonImport.TOUTES)
        val r = Wire.decodeDeConnect(Wire.encode(ImportEtat(id, false, RaisonImport.NON_APPAIREE))) as ImportEtat
        assertEquals(RaisonImport.NON_APPAIREE, r.raison)
    }
}
