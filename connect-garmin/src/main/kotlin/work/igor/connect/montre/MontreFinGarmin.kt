// Igor Connect (AGPL-3.0, voir LICENSE) : les réponses aux demandes de la montre pour l'agenda et la position
// (atelier, architecture/2026-12-11-montre-fin.md, § 4). Écrit pour Igor à partir des faits lus dans Gadgetbridge
// (commit 00d8747 : ProtocolBufferHandler.processProtobufCalendarRequest et processProtobufCoreRequest,
// GarminUtils.toLocationData) ; le code n'en est pas copié. Rien n'a été essayé sur la vraie montre.
package work.igor.connect.montre

import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCalendar
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCore
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiDataTypes
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.GarminTimeUtils
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.GarminUtils
import work.igor.connect.contrat.AgendaMontre
import work.igor.connect.contrat.FonctionsMontre
import work.igor.connect.contrat.PositionTelephone

object MontreFinGarmin {
    /** Une position plus vieille n'est pas donnée à la montre (le téléphone a pu bouger). */
    const val POSITION_FRAICHE_MS = 10 * 60_000L
    /** Un agenda plus vieux est redemandé à Igor (la réponse part quand même avec ce qui est gardé). */
    const val AGENDA_VIEUX_MS = 30 * 60_000L
    private const val JOUR_MS = 24 * 3_600_000L

    /**
     * La réponse à une demande d'événements : seulement si la montre annonce `CALENDAR`, seulement les événements des
     * [FonctionsMontre.AGENDA_JOURS] prochains jours qui touchent la période demandée (secondes Unix, comme
     * Gadgetbridge les compare), les journées entières seulement si la montre les demande, [max_events] au plus (100 si
     * 0), titres et lieux coupés aux longueurs demandées (0 : sans limite, [FonctionsMontre.TITRE_MAX] au plus).
     */
    fun reponseAgenda(
        demande: GdiCalendar.CalendarEventsRequest,
        agenda: AgendaMontre?,
        capacites: Set<String>,
        maintenant: Long,
    ): GdiCalendar.CalendarEventsResponse {
        val r = GdiCalendar.CalendarEventsResponse.newBuilder().setStatus(GdiCalendar.CalendarEventsResponse.ResponseStatus.OK)
        if (!FonctionsMontre.agenda(capacites) || agenda == null) return r.build()
        val debutS = demande.startDate
        val finS = demande.endDate
        if (demande.hasEndDate() && finS < debutS) {
            return r.setStatus(GdiCalendar.CalendarEventsResponse.ResponseStatus.INVALID_DATE_RANGE).build()
        }
        val horizon = maintenant + FonctionsMontre.AGENDA_JOURS * JOUR_MS
        val max = (if (demande.maxEvents > 0) demande.maxEvents else 100).coerceAtMost(FonctionsMontre.AGENDA_MAX)
        agenda.evenements.asSequence()
            .filter { it.fin >= maintenant && it.debut < horizon }
            .filter { it.fin / 1000 >= debutS && (!demande.hasEndDate() || it.debut / 1000 <= finS) }
            .filter { !it.journee || demande.includeAllDay }
            .sortedBy { it.debut }
            .take(max)
            .forEach { e ->
                val ev = GdiCalendar.CalendarEvent.newBuilder()
                    .setStartDate(e.debut / 1000)
                    .setEndDate(e.fin / 1000)
                    .setAllDay(e.journee)
                if (demande.includeTitle) ev.setTitle(coupe(e.titre, demande.maxTitleLength))
                if (demande.includeLocation && e.lieu != null) ev.setLocation(coupe(e.lieu!!, demande.maxLocationLength))
                r.addEvents(ev)
            }
        return r.build()
    }

    private fun coupe(t: String, max: Int): String {
        val m = if (max <= 0) FonctionsMontre.TITRE_MAX else minOf(max, FonctionsMontre.TITRE_MAX)
        val cp = t.codePoints().limit(m.toLong()).toArray()
        return String(cp, 0, cp.size)
    }

    /** La position est-elle bonne à donner ? Fraîche ([POSITION_FRAICHE_MS]) et pas dans le futur (5 min de marge). */
    fun fraiche(p: PositionTelephone?, maintenant: Long): Boolean =
        p != null && maintenant - p.t in -300_000L..POSITION_FRAICHE_MS

    /**
     * La réponse à une demande de position : sans `LOCATION_UPDATE` annoncée, ou position refusée par le réglage,
     * NO_VALID_LOCATION ; une position fraîche : OK (GENERAL_LOCATION, comme Gadgetbridge) ; sinon TRY_AGAIN_LATER
     * (Igor est prévenu à part, et la donnera à la demande suivante).
     */
    fun reponsePosition(p: PositionTelephone?, permise: Boolean, capacites: Set<String>, maintenant: Long): GdiCore.GetLocationResponse {
        val r = GdiCore.GetLocationResponse.newBuilder()
        if (!FonctionsMontre.position(capacites) || !permise) return r.setStatus(GdiCore.GetLocationResponse.Status.NO_VALID_LOCATION).build()
        if (p == null || !fraiche(p, maintenant)) return r.setStatus(GdiCore.GetLocationResponse.Status.TRY_AGAIN_LATER).build()
        val d = GdiCore.LocationData.newBuilder()
            .setPosition(GdiDataTypes.ScPoint.newBuilder().setLat(GarminUtils.degreesToSemicircles(p.lat)).setLon(GarminUtils.degreesToSemicircles(p.lon)))
            .setTimestamp(GarminTimeUtils.javaMillisToGarminTimestamp(p.t))
            .setDatatype(GdiCore.LocationData.DataType.GENERAL_LOCATION)
        p.alt?.let { d.setAltitude(it.toFloat()) }
        p.precision?.let { d.setHorizontalAccuracy(it.toFloat()) }
        return r.setStatus(GdiCore.GetLocationResponse.Status.OK).setLocationData(d).build()
    }
}
