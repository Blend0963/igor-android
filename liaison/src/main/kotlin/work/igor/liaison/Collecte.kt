package work.igor.liaison

import work.igor.commun.liaison.DemandeLiaison
import work.igor.commun.liaison.LiaisonContrat
import work.igor.commun.liaison.ProfilLiaison
import work.igor.commun.liaison.ReponseProfil
import work.igor.commun.liaison.ResultatLiaison

/**
 * Les réponses des profils d'un CONNECTE, rassemblées : le résultat quand tous ont répondu, ou au délai (ceux qui n'ont
 * pas répondu sont absents) ; une seule fois. Kotlin pur, essayé sur la JVM.
 */
class Collecte(private val attendus: List<ProfilLiaison>) {
    private val reponses = LinkedHashMap<ProfilLiaison, ReponseProfil>()
    var finie = false
        private set

    /** Une réponse ; le résultat si c'était la dernière attendue, sinon null. */
    fun reponse(p: ProfilLiaison, r: ReponseProfil): ResultatLiaison? {
        if (finie || p !in attendus || p in reponses) return null
        reponses[p] = r
        return if (attendus.all { it in reponses }) fin() else null
    }

    /** Le délai passé : le résultat avec ce qui a répondu ; null si c'était déjà fini. */
    fun delai(): ResultatLiaison? = if (finie) null else fin()

    private fun fin(): ResultatLiaison {
        finie = true
        return LiaisonContrat.bilanConnexion(attendus.associateWith { reponses[it] ?: ReponseProfil.Absent })
    }
}

/** Ce que Liaison écrit dans le journal d'Android : l'ordre et le résultat, jamais l'adresse entière. */
object Journal {
    fun ligne(d: DemandeLiaison, r: ResultatLiaison): String = when (d) {
        DemandeLiaison.Allume -> "ALLUME → ${r.mot}"
        is DemandeLiaison.Connecte -> "CONNECTE ${LiaisonContrat.masque(d.adresse)} → ${r.mot}"
        is DemandeLiaison.Refus -> "refusé → ${r.mot}"
    }
}
