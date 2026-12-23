package work.igor.telephone.widgets

import android.content.Context
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.commun.meteo.CaseMoment
import work.igor.commun.meteo.OuvreMoment
import work.igor.commun.meteo.TonCase
import work.igor.commun.meteo.TypeCase
import work.igor.telephone.DonneesAgendaWidget
import work.igor.telephone.EtatWidgetAgenda
import work.igor.telephone.WidgetAgendaChoix
import java.time.ZoneId

/** Le soir, le premier rendez-vous de demain dans une case du widget Igor (croquis 187). */
object RdvDemain {
    suspend fun lis(ctx: Context, maintenant: Long): CaseMoment? {
        val d = DonneesAgendaWidget.charge(ctx) as? EtatWidgetAgenda.Pret ?: return null
        return de(d.visibles(), maintenant, d.zone())
    }

    /** [l] : déjà sans titres quand le verrou d'Igor est choisi (« Rendez-vous »). */
    fun de(l: List<OccurrenceAgenda>, maintenant: Long, zone: ZoneId): CaseMoment? {
        val demain = WidgetAgendaChoix.jour(maintenant, zone).plusDays(1)
        val du = WidgetAgendaChoix.duJour(l, demain, zone)
        val o = du.firstOrNull { !it.journee } ?: du.firstOrNull() ?: return null
        return CaseMoment("rdv-demain", TypeCase.RDV, TonCase.CALME, if (o.journee) "Demain" else "Demain ${EnTeteVivant.heure(o.debut, zone)}", o.titre, false, 0, OuvreMoment.Agenda)
    }
}
