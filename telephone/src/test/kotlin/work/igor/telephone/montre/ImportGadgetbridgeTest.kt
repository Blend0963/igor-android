package work.igor.telephone.montre

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.connect.contrat.ImportEtat
import work.igor.connect.contrat.ImporterFit
import work.igor.connect.contrat.RaisonImport
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ImportGadgetbridgeTest {
    @get:Rule val dossier = TemporaryFolder()

    private val m = "files/montre-essai"
    private fun zip(vararg noms: String): ByteArray {
        val sortie = ByteArrayOutputStream()
        ZipOutputStream(sortie).use { z -> noms.forEachIndexed { i, n -> z.putNextEntry(ZipEntry(n)); z.write(ByteArray(20) { i.toByte() }); z.closeEntry() } }
        return sortie.toByteArray()
    }

    private val export = zip("$m/MONITOR/m1.fit", "$m/ACTIVITY/a1.fit", "preferences/p.json", "$m/SLEEP/s1.fit", "$m/MONITOR/m2.fit", "$m/ACTIVITY/a2.fit")

    /** Igor Connect joué par l'essai : il range (ok) ou refuse, et répond tout de suite, ou jamais. */
    private inner class Banc(val memoire: MemoireImport = MemoireImportFichier(File(dossier.root, "passes.txt"))) {
        val envoyes = mutableListOf<ImporterFit>()
        var joignable = true
        var repond = true
        var refus: (ImporterFit) -> String? = { null }
        var place = true
        var places = 0
        var lecture = LectureGadgetbridge()
        var fins = 0
        private var n = 0
        lateinit var import: ImportGadgetbridge
        fun cree(): ImportGadgetbridge {
            import = ImportGadgetbridge(
                envoyer = { f, o ->
                    if (!joignable) false else {
                        envoyes += f
                        assertEquals(f.taille, o.size.toLong())
                        if (repond) { val r = refus(f); import.recu(ImportEtat(f.id, r == null, r)) }
                        true
                    }
                },
                memoire = memoire,
                nouvelId = { "0f8fad5b-d9cb-469f-a165-7086772895%02d".format(n++) },
                place = { places++; place },
                lecture = lecture,
                fin = { fins++ },
            )
            return import
        }
    }

    private fun TestScope.lance(b: Banc, o: ByteArray = export) = launch(start = CoroutineStart.UNDISPATCHED) { b.import.importe { ByteArrayInputStream(o) } }

    @Test fun `un fichier a la fois, activites puis sommeil puis suivi, et la releve a la fin`() = runTest {
        val b = Banc(); b.cree()
        lance(b).join()
        assertEquals(listOf("gb-a1", "gb-a2", "gb-s1", "gb-m1", "gb-m2"), b.envoyes.map { it.nom })
        assertEquals(listOf(4, 4, 49, 32, 32), b.envoyes.map { it.typeFit })
        val e = b.import.etat.value
        assertEquals(PhaseImport.Fini, e.phase)
        assertEquals(5, e.total); assertEquals(5, e.envoyes)
        assertEquals(2, e.seances); assertEquals(1, e.nuits); assertEquals(2, e.suivis)
        assertEquals(1, b.fins)
    }

    @Test fun `le suivant ne part qu apres l accuse du precedent`() = runTest {
        val b = Banc(); b.repond = false; b.cree()
        val job = lance(b)
        runCurrent()
        assertEquals(1, b.envoyes.size)
        advanceTimeBy(5_000); runCurrent()
        assertEquals(1, b.envoyes.size)
        b.import.recu(ImportEtat("un-autre-id", true)) // pas le sien : rien ne bouge
        runCurrent()
        assertEquals(1, b.envoyes.size)
        b.import.recu(ImportEtat(b.envoyes[0].id, true))
        runCurrent()
        assertEquals(2, b.envoyes.size)
        job.cancel()
    }

    @Test fun `sans accuse Igor Connect est sans doute trop ancien`() = runTest {
        val b = Banc(); b.repond = false; b.cree()
        lance(b)
        advanceTimeBy(ImportGadgetbridge.DELAI_ACCUSE_MS + 1_000); runCurrent()
        val e = b.import.etat.value
        assertEquals(PhaseImport.Erreur, e.phase)
        assertEquals(ImportGadgetbridge.SILENCE, e.message)
        assertEquals(1, b.envoyes.size)
    }

    @Test fun `Igor Connect injoignable donne un message clair`() = runTest {
        val b = Banc(); b.joignable = false; b.cree()
        lance(b).join()
        assertEquals(PhaseImport.Erreur, b.import.etat.value.phase)
        assertEquals(ImportGadgetbridge.INJOIGNABLE, b.import.etat.value.message)
    }

    @Test fun `un second import du meme zip n envoie rien`() = runTest {
        val memoire = MemoireImportFichier(File(dossier.root, "passes.txt"))
        val b1 = Banc(memoire); b1.cree(); lance(b1).join()
        // Une autre instance (l'application relancée) relit la mémoire.
        val b2 = Banc(MemoireImportFichier(File(dossier.root, "passes.txt"))); b2.cree(); lance(b2).join()
        assertTrue(b2.envoyes.isEmpty())
        val e = b2.import.etat.value
        assertEquals(PhaseImport.Fini, e.phase)
        assertEquals(5, e.dejaLa)
        assertEquals(0, e.envoyes)
    }

    @Test fun `un import arrete reprend ou il s etait arrete`() = runTest {
        val b1 = Banc(); b1.repond = false; b1.cree()
        val job = lance(b1)
        runCurrent()
        b1.import.recu(ImportEtat(b1.envoyes[0].id, true)); runCurrent()
        b1.import.recu(ImportEtat(b1.envoyes[1].id, true)); runCurrent()
        job.cancel(); runCurrent()
        assertEquals(PhaseImport.Arrete, b1.import.etat.value.phase)
        assertEquals(2, b1.import.etat.value.envoyes)
        val b2 = Banc(); b2.cree(); lance(b2).join()
        // Le troisième n'avait pas d'accusé : il repart.
        assertEquals(listOf("gb-s1", "gb-m1", "gb-m2"), b2.envoyes.map { it.nom })
        assertEquals(2, b2.import.etat.value.dejaLa)
    }

    @Test fun `un refus est compte, les suivants partent`() = runTest {
        val b = Banc(); b.refus = { if (it.nom == "gb-a2") RaisonImport.INVALIDE else null }; b.cree()
        lance(b).join()
        val e = b.import.etat.value
        assertEquals(PhaseImport.Fini, e.phase)
        assertEquals(1, e.erreurs)
        assertEquals(4, e.envoyes)
        assertEquals(1, e.seances)
    }

    @Test fun `stockage plein chez Connect arrete l import`() = runTest {
        val b = Banc(); b.refus = { RaisonImport.STOCKAGE }; b.cree()
        lance(b).join()
        assertEquals(PhaseImport.Erreur, b.import.etat.value.phase)
        assertEquals(1, b.envoyes.size)
    }

    @Test fun `quand la file vers le site est pleine l import attend`() = runTest {
        val b = Banc(); b.place = false; b.cree()
        val job = lance(b)
        advanceTimeBy(10_000); runCurrent()
        assertTrue(b.envoyes.isEmpty())
        assertTrue(b.import.etat.value.attenteSite)
        b.place = true
        job.join()
        assertEquals(5, b.envoyes.size)
        assertEquals(false, b.import.etat.value.attenteSite)
    }

    @Test fun `un zip sans fichier de la montre ou illisible le dit`() = runTest {
        val b = Banc(); b.cree()
        lance(b, zip("preferences/p.json", "database/Gadgetbridge")).join()
        assertEquals(PhaseImport.Erreur, b.import.etat.value.phase)
        assertEquals(ImportGadgetbridge.VIDE, b.import.etat.value.message)
        lance(b, "pas un zip".toByteArray()).join()
        assertEquals(PhaseImport.Erreur, b.import.etat.value.phase)
    }

    @Test fun `les jours recus pendant l import sont comptes une fois`() = runTest {
        val b = Banc(); b.cree()
        b.import.jour("2026-01-01") // avant l'import : pas compté
        lance(b).join()
        b.import.jour("2026-01-02"); b.import.jour("2026-01-02"); b.import.jour("2026-01-03")
        assertEquals(2, b.import.etat.value.jours)
    }

    @Test fun `la memoire ignore les lignes abimees`() {
        val f = File(dossier.root, "passes.txt")
        f.writeText("4:gb-a1\nn'importe quoi\n32:gb-m1\n")
        val mem = MemoireImportFichier(f)
        assertTrue(mem.contient("4:gb-a1"))
        assertTrue(mem.contient("32:gb-m1"))
        assertEquals(false, mem.contient("n'importe quoi"))
        mem.ajoute("49:gb-s1")
        assertTrue(MemoireImportFichier(f).contient("49:gb-s1"))
    }

    @Test fun `une borne atteinte est dite a la fin`() = runTest {
        val b = Banc(); b.lecture = LectureGadgetbridge(maxEntrees = 3); b.cree()
        lance(b).join()
        val e = b.import.etat.value
        assertEquals(PhaseImport.Fini, e.phase)
        assertEquals(ImportGadgetbridge.BORNE, e.message)
    }

    @Test fun `sans montre appairee l import s arrete avec un message`() = runTest {
        val b = Banc(); b.refus = { RaisonImport.NON_APPAIREE }; b.cree()
        lance(b).join()
        assertEquals(PhaseImport.Erreur, b.import.etat.value.phase)
        assertEquals(ImportGadgetbridge.NON_APPAIREE, b.import.etat.value.message)
        assertEquals(1, b.envoyes.size)
    }

    @Test fun `l attente de place s espace puis s arrete apres 30 minutes`() = runTest {
        val b = Banc(); b.place = false; b.cree()
        val job = lance(b)
        advanceTimeBy(10 * 60_000L); runCurrent()
        // 2 s, 4 s, 8 s… puis une fois par minute : une vingtaine de relances en 10 minutes, pas 300.
        assertTrue("${b.places}", b.places in 5..25)
        job.join()
        assertEquals(PhaseImport.Erreur, b.import.etat.value.phase)
        assertEquals(ImportGadgetbridge.SANS_PLACE, b.import.etat.value.message)
        assertEquals(false, b.import.etat.value.attenteSite)
        assertTrue(b.envoyes.isEmpty())
        assertTrue(currentTime >= ImportGadgetbridge.ATTENTE_PLACE_MAX_MS)
    }

    @Test fun `la memoire est bornee, les plus anciennes cles s oublient`() {
        val f = File(dossier.root, "borne.txt")
        val mem = MemoireImportFichier(f, max = 3)
        (1..5).forEach { mem.ajoute("4:gb-a$it") }
        assertEquals(false, mem.contient("4:gb-a1"))
        assertTrue(mem.contient("4:gb-a5"))
        val relue = MemoireImportFichier(f, max = 3)
        assertEquals(listOf(false, false, true, true, true), (1..5).map { relue.contient("4:gb-a$it") })
        assertTrue(f.readLines().size <= 3)
        assertEquals(50_000, MemoireImportFichier.MAX)
    }

    @Test fun `annuler remet l etat a zero et n envoie plus rien`() = runTest {
        val b = Banc(); b.repond = false; b.cree()
        val job = lance(b)
        runCurrent()
        job.cancel(); runCurrent()
        b.import.remetAZero()
        assertEquals(EtatImport(), b.import.etat.value)
        assertEquals(1, b.envoyes.size)
    }

    @Test fun `ImportMontre annule revient au depart sans rien a reprendre`() {
        ImportMontre.annule()
        assertEquals(EtatImport(), ImportMontre.etat.value)
        assertEquals(null, ImportMontre.dernier)
    }

    @Test fun `les apercus sante recus pendant l import sont comptes a part, une fois`() = runTest {
        val b = Banc(); b.cree()
        b.import.apercu("s-1") // avant l'import : pas compté
        lance(b).join()
        b.import.apercu("s-2"); b.import.apercu("s-2"); b.import.apercu("s-3")
        assertEquals(2, b.import.etat.value.apercus)
        b.import.remetAZero()
        assertEquals(0, b.import.etat.value.apercus)
    }

    @Test fun `une seance aperçu sante (sport FIT 60) est reconnue, une course non`() {
        val apercu = work.igor.connect.contrat.Seance("s-1", "autre", 0, 60, flux = work.igor.connect.contrat.Flux(emptyList()), sportFit = 60, sousSportFit = 0)
        assertTrue(ImportGadgetbridge.estApercu(apercu))
        assertTrue(ImportGadgetbridge.estApercu(apercu.copy(sportFit = null, activite = "apercu_sante")))
        assertEquals(false, ImportGadgetbridge.estApercu(apercu.copy(sportFit = 1)))
    }

    @Test fun `vider la memoire oublie tout, dans le fichier aussi`() {
        val f = File(dossier.root, "vide.txt")
        val mem = MemoireImportFichier(f)
        mem.ajoute("4:gb-a1"); mem.ajoute("32:gb-m1")
        mem.vide()
        assertEquals(false, mem.contient("4:gb-a1"))
        assertEquals(false, MemoireImportFichier(f).contient("32:gb-m1"))
        mem.ajoute("4:gb-a2")
        assertTrue(MemoireImportFichier(f).contient("4:gb-a2"))
    }

    @Test fun `Tout renvoyer efface la memoire de l import et demande de choisir a nouveau l export`() {
        val f = File(dossier.root, "files")
        val memoire = File(f, ImportMontre.MEMOIRE)
        memoire.parentFile.mkdirs(); memoire.writeText("4:gb-a1\n")
        ImportMontre.toutRenvoyer(f)
        assertEquals(false, memoire.exists())
        assertEquals(PhaseImport.Repos, ImportMontre.etat.value.phase)
        assertEquals(ImportMontre.RECHOISIR, ImportMontre.etat.value.message)
        ImportMontre.annule()
    }
}
