package work.igor.telephone

import android.content.Context
import work.igor.commun.SiteException
import work.igor.commun.disposition.Brouillon
import work.igor.commun.disposition.ClientDisposition
import work.igor.commun.disposition.Disposition
import work.igor.commun.disposition.SuiteDisposition
import work.igor.telephone.page205.SourceDisposition

/** La disposition de la page Maison, lue et enregistrée au site d'Igor par la porte signée (croquis 249). */
class DispositionDuSite(private val ctx: Context) : SourceDisposition {
    private fun client() = ClientDisposition((House.client(ctx) ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")).porte())
    override suspend fun lis(tableau: String, vue: String?): Disposition? = client().lis(tableau, vue)
    override suspend fun enregistre(tableau: String, b: Brouillon): SuiteDisposition = client().enregistre(tableau, b)
    override fun relis() = House.reload(ctx)
}
