package work.igor.telephone.son

import android.content.Context
import work.igor.commun.son.ClientSon
import work.igor.commun.son.GesteSon
import work.igor.commun.son.LectureSonSite
import work.igor.commun.son.SourceSon
import work.igor.telephone.coeur.appelCoeur

/** Le son de la maison par la porte signée du site (`/site/app/son`) ; une panne du site est dite, jamais levée. */
class SonDuSite(context: Context) : SourceSon {
    private val ctx = context.applicationContext

    override suspend fun lis(): LectureSonSite = appel { it.lis() }

    override suspend fun agis(g: GesteSon): LectureSonSite = appel { it.agis(g) }

    private suspend fun appel(bloc: suspend (ClientSon) -> LectureSonSite): LectureSonSite =
        appelCoeur(ctx, DELAI_MS) { bloc(ClientSon(it.porte())) }.getOrElse { LectureSonSite.Panne(it.message ?: "Le site ne répond pas.") }

    private companion object {
        /** Le site attend le son 3 s au plus : 8 s suffisent, une carte ne reste pas suspendue. */
        const val DELAI_MS = 8_000
    }
}
