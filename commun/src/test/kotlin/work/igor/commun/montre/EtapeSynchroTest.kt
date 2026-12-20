package work.igor.commun.montre

import org.junit.Assert.assertEquals
import org.junit.Test

class EtapeSynchroTest {
    private val h = 3_600_000L
    private val t = 100 * h

    private fun e(synchro: Long? = t - h, attente: Int = 0, connect: Int? = 0, lie: Boolean = true, installee: Boolean = true,
                  ok: Long? = t - h, echec: Long? = null, montre: Boolean = true) =
        etapeSynchro(t, EtatSynchro(installee, lie, montre, synchro, connect, attente, ok, echec))

    @Test fun aJourSous2hSansFichierEnAttente() = assertEquals(EtapeSynchro.A_JOUR, e())
    @Test fun connectAbsentOuMontreJamaisVue() {
        assertEquals(EtapeSynchro.MONTRE_ABSENTE, e(installee = false))
        assertEquals(EtapeSynchro.MONTRE_ABSENTE, e(montre = false, synchro = null))
    }
    @Test fun igorNonLie() = assertEquals(EtapeSynchro.IGOR_NON_LIE, e(lie = false))
    @Test fun connectSansSynchroDepuisPlusDe2h() = assertEquals(EtapeSynchro.CONNECT_SANS_SYNCHRO, e(synchro = t - 3 * h))
    @Test fun fichiersEnAttenteDansConnect() = assertEquals(EtapeSynchro.FICHIERS_EN_ATTENTE_DANS_CONNECT, e(connect = 3))
    @Test fun envoiAuSiteEnEchecPlusRecentQueLeDernierSucces() {
        assertEquals(EtapeSynchro.ENVOI_AU_SITE_EN_ECHEC, e(attente = 2, ok = t - 2 * h, echec = t - h))
        // un échec plus ancien que le dernier succès : la file se vide encore
        assertEquals(EtapeSynchro.ENVOI_EN_COURS, e(attente = 2, ok = t - 1000, echec = t - h))
    }
}
