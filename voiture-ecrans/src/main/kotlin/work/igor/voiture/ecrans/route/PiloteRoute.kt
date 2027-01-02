package work.igor.voiture.ecrans.route

import kotlinx.serialization.json.JsonObject
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.explorer.guidage.Releve
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.TrameGuidage
import work.igor.voiture.EtatVoiture
import work.igor.voiture.conduite.ConseilRapport
import work.igor.voiture.conduite.Consommation
import work.igor.voiture.conduite.Engage
import work.igor.voiture.conduite.RapportAppris
import work.igor.voiture.ecrans.EtatLien
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.MoteurUsine
import work.igor.voiture.ecrans.Pids
import work.igor.voiture.ecrans.Regles
import work.igor.voiture.ecrans.RouteVue
import work.igor.voiture.ecrans.degrade.VueHorsLigne
import work.igor.voiture.guidage.AdresseVoiture
import work.igor.voiture.guidage.Ambiance
import work.igor.voiture.guidage.Boutons
import work.igor.commun.guidage.frise.DemandePrix
import work.igor.voiture.guidage.EntreeBoutons
import work.igor.voiture.guidage.EntreeMilieu
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.EtatGuidage
import work.igor.voiture.guidage.EtatRelais
import work.igor.voiture.guidage.Favori
import work.igor.commun.guidage.frise.Frise
import work.igor.voiture.guidage.LieuChoisi
import work.igor.voiture.guidage.LieuxRecents
import work.igor.voiture.guidage.Lien
import work.igor.voiture.guidage.MesuresMoteur
import work.igor.commun.guidage.frise.MeteoRoute
import work.igor.voiture.guidage.ModeDegrade
import work.igor.voiture.guidage.Parole
import work.igor.voiture.guidage.PasRelais
import work.igor.voiture.guidage.PhraseADire
import work.igor.commun.guidage.frise.StationPrix
import work.igor.commun.guidage.frise.Vignettes
import work.igor.commun.guidage.frise.VueFrise
import work.igor.voiture.guidage.VueMilieu
import work.igor.voiture.igor.ActionIgor
import work.igor.voiture.igor.EcheanceIgor
import work.igor.voiture.igor.EntreeIgor
import work.igor.voiture.igor.GuidageIgor
import work.igor.voiture.igor.IgorRoute
import work.igor.voiture.igor.MessagesSite
import work.igor.voiture.igor.PhraseIgor
import work.igor.voiture.igor.PluieRoute
import work.igor.voiture.igor.SortieIgor
import work.igor.voiture.igor.StationRoute
import work.igor.voiture.trajet.PasReprise
import java.time.ZoneId
import java.util.TimeZone

/** Ce que l'hôte sait à la seconde, pour l'écran Route. */
data class EntreeRoute(
    val maintenant: Long,
    val voiture: EtatVoiture,
    val lien: EtatLien = EtatLien.EnDirect,
    /** Le téléphone est sur le socle (ou dans la voiture). */
    val telephonePresent: Boolean = true,
    /** Le dernier relevé du GPS de l'autoradio, pour le mode dégradé ; null : pas de GPS. */
    val releve: Releve? = null,
    /** La vitesse que donne le GPS (km/h), la doublure du boîtier OBD ; null : pas de position fraîche. */
    val vitesseGpsKmh: Double? = null,
    val adresse: AdresseVoiture? = null,
    /** La limitation lue par l'autoradio lui-même (igor-geo, car_limit), pour l'afficher même sans trajet ; celle du téléphone passe avant. */
    val limiteHorsTrajet: Int? = null,
    val voix: ModeVoix = ModeVoix.TOUT,
    val wazeInstalle: Boolean = false,
    val maison: Favori? = null,
    val travail: Favori? = null,
    val largeurPx: Int = 1024,
    /** Le mode dégradé est permis (GPS de l'autoradio présent). */
    val relaisPermis: Boolean = false,
    /** Le prix du litre connu du carnet, pour le coût du trajet. */
    val prixLitre: Double? = null,
    /** Les péages passés, comptés par le téléphone (croquis 244) ; ceux d'avant le départ affiché sont écartés. */
    val peages: List<work.igor.commun.voiture.Peage> = emptyList(),
    val moteur: MoteurUsine? = null,
    /** La reprise du trajet ([work.igor.voiture.trajet.SuiviReprise.pas]) ; null : rien à en dire. */
    val reprise: PasReprise? = null,
    /** Depuis quand le lien avec le site est perdu ; null : inconnu. ([PiloteRoute.coupeDepuis], s'il est su, passe avant.) */
    val horsLigneDepuis: Long? = null,
    val echeances: List<EcheanceIgor> = emptyList(),
    /** Les stations devant vous (`car_fuel`), pour Igor ; null : pas demandées ou pas de réponse. */
    val stations: List<StationRoute>? = null,
    val appel: Boolean = false,
    val parleAIgor: Boolean = false,
    /** Une consigne de guidage est en train d'être dite. */
    val consigneEnCours: Boolean = false,
    /** Le réglage « Croquis des carrefours » (Cet écran) : faux, pas de vue de jonction au milieu. */
    val croquisCarrefours: Boolean = true,
    /** L'ordinateur de bord de la voiture : lu à l'instant, et sa dernière lecture encore montrable. */
    val bord: work.igor.voiture.can.ValeursBord? = null,
    val bordRecent: work.igor.voiture.can.ValeursBord? = null,
    /** L'autonomie lue, moins les kilomètres roulés depuis ; et la consommation qui la change en litres. */
    val autonomieKm: Double? = null,
    val consoAutonomie: Double? = null,
)

/** Le tour d'une seconde : l'écran, et ce que l'hôte doit faire. */
data class TourRoute(
    val vue: RouteVue,
    /** Les phrases du guidage à dire (mode dégradé compris), dans l'ordre. */
    val aDire: List<PhraseADire> = emptyList(),
    /** Ce qu'Igor dit de lui-même ; l'hôte appelle [PiloteRoute.voixFinie] une fois la phrase dite. */
    val igorADire: PhraseIgor? = null,
    /** Le pas du mode dégradé : ses demandes à servir ([ModeDegrade.sert]). */
    val relais: PasRelais = PasRelais(EtatRelais.Inactif),
    /** Un radar arrive, on roule trop vite pour lui, et la voix est coupée : le bip discret, une fois. */
    val bip: Boolean = false,
)

/** Ce qu'un geste de l'écran Route demande à l'hôte, en plus de ce que le pilote a déjà fait. */
data class SuiteGeste(
    /** À envoyer au téléphone par la télécommande. */
    val trajet: GesteTrajet? = null,
    /** Les prix à demander pour la vignette ouverte (`car_fuel`), puis [PiloteRoute.prixRecus]. */
    val prix: DemandePrix? = null,
    /** Ouvrir le carnet. */
    val carnet: Boolean = false,
)

/**
 * Le pilote de l'écran Route (assemblage du bloc p8) : il tient le guidage, le milieu, la frise et sa vignette, la
 * parole, le mode dégradé, Igor sur la route, les rapports, le conseil de passage et la consommation. Rien
 * d'Android : l'hôte lui donne la trame, les messages d'Igor, la voiture et l'heure, et rend [TourRoute.vue] aux écrans.
 *
 * Branchement : [guidage] à chaque trame du flux, [igor] à chaque événement `igor`, [mesure] à chaque état de la
 * voiture, [tour] chaque seconde, [geste] pour les gestes de l'écran Route.
 */
class PiloteRoute(
    val igorRoute: IgorRoute = IgorRoute(),
    val rapports: RapportAppris = RapportAppris(),
    val consommation: Consommation = Consommation(),
    private val zone: TimeZone = TimeZone.getDefault(),
) {
    private val fuseau: ZoneId = zone.toZoneId()
    val guidage = EtatGuidage(fuseau)
    val milieu = VueMilieu()
    val vignettes = Vignettes()
    val parole = Parole()
    val degrade = ModeDegrade()
    /**
     * Depuis quand le lien de l'autoradio est coupé, délai de grâce compris (`GraceLien` : « en direct » est encore
     * montré) ; null : il ne l'est pas, ou l'hôte ne le dit pas ([EntreeRoute.horsLigneDepuis] sert alors).
     */
    var coupeDepuis: Long? = null
    private val conseils = ConseilRapport()
    private val bipRadar = work.igor.commun.explorer.guidage.BipRadar()

    private var engage: Engage = Engage.Inconnu
    private var conseil: work.igor.voiture.conduite.Conseil? = null
    private var relais: EtatRelais = EtatRelais.Inactif
    private var frise: VueFrise? = null
    private val vus = LinkedHashSet<String>()

    /** Les derniers lieux choisis ; l'hôte les garde d'un lancement à l'autre. */
    var recents: List<LieuChoisi> = emptyList()

    /** Une trame du téléphone. Rend la phrase à dire tout de suite, s'il y en a une. */
    fun guidage(t: TrameGuidage, maintenant: Long, voix: ModeVoix): PhraseADire? {
        if (!guidage.recoit(t, maintenant)) return null
        return parole.entend(t, guidage.recueA, maintenant, voix)
    }

    /**
     * Un événement `igor` du site. Le site redonne ses 20 derniers messages à l'ouverture du flux : un `id` déjà vu est
     * ignoré, un message périmé jeté ([MessagesSite.versIgor]). Faux : rien de nouveau.
     */
    fun igor(o: JsonObject, maintenant: Long): Boolean {
        val m = MessagesSite.lit(o) ?: return false
        if (!vus.add(m.id)) return false
        while (vus.size > VUS_MAX) vus.remove(vus.first())
        return igorRoute.recoit(m, maintenant)
    }

    /** Un nouvel état de la voiture : le rapport, le conseil, le milieu (moteur, conso). */
    fun mesure(e: EtatVoiture, maintenant: Long) {
        if (!Regles.enLecture(e)) {
            engage = Engage.Inconnu; conseil = null
            return
        }
        val v = Regles.valeur(e, Pids.VITESSE)
        val regime = Regles.valeur(e, Pids.REGIME)
        val charge = Regles.valeur(e, Pids.CHARGE)
        engage = rapports.mesure(v, regime, maintenant)
        conseil = conseils.evalue(engage, rapports.paliers, regime, charge, v, maintenant)
        milieu.mesure(
            MesuresMoteur(
                v, regime, charge, turboBar = Regles.turboBar(e), eauC = Regles.valeur(e, Pids.EAU), admissionC = Regles.valeur(e, Pids.ADMISSION),
                conseilRapport = conseil?.vers?.toString(), consoL100 = consommation.instant(e.trajet, v)?.takeIf { it.unite == work.igor.voiture.conduite.UniteConso.L100 }?.valeur,
            ),
            maintenant,
        )
    }

    /** La seconde : tout avance, l'écran est recalculé. */
    fun tour(e: EntreeRoute): TourRoute {
        val a = e.maintenant
        val v = e.voiture
        // Celle du boîtier OBD ; s'il se tait, celle du GPS.
        val vitesse = Regles.valeur(v, Pids.VITESSE)
        val allure = vitesse ?: e.vitesseGpsKmh
        val appaire = e.lien != EtatLien.NonAppaire
        val lien = if (e.lien == EtatLien.EnDirect) Lien.EnLigne else Lien.HorsLigne
        // Coupé mais encore « en direct » : le délai de grâce du lien (`GraceLien`) court.
        val coupe = coupeDepuis ?: e.horsLigneDepuis
        val lienCoupe = e.lien == EtatLien.EnDirect && coupe != null
        // La colonne garde la manœuvre en cours pendant que le milieu la dessine (croquis 206) : la jonction ne lui est pas dite.
        fun ambiance() = Ambiance(a, lien, appaire, e.telephonePresent, e.adresse, null, relais, e.relaisPermis, lienCoupe, vitesseObdKmh = vitesse, vitesseGpsKmh = e.vitesseGpsKmh, gpsMuet = e.releve == null)

        // Le mode dégradé suit ce que la colonne voudrait relayer.
        val voulu = guidage.vue(ambiance()).relaisVoulu
        val pas = degrade.pas(voulu, e.releve, vitesse, a)
        relais = pas.etat
        if (pas.arrive) guidage.arrete()
        val aDire = pas.phrases.mapNotNull { parole.relais(it, e.voix, e.voix != ModeVoix.MUET) }

        val g = guidage.vue(ambiance()).let { x -> if (x.limite == null && e.limiteHorsTrajet != null) x.copy(limite = e.limiteHorsTrajet) else x }
        val estDegrade = relais is EtatRelais.Guide
        val m = milieu.vue(EntreeMilieu(a, g.trame, g.trameRecueA, estDegrade, Regles.enLecture(v), null, guidage.nomDestination(), e.croquisCarrefours))
        val f = g.trame?.takeIf { g.frise }?.let { Frise.vue(it, g.trameRecueA, a, allure, fuseau, estDegrade, pisteDp = PlaceFrise.pisteDp(e.largeurPx), groupeDp = PlaceFrise.GROUPE_DP, distances = true) }
        frise = f
        val vignette = vignettes.vue(f, g.trame, allure, a, fuseau)
        val guide = g.etat == EtatColonne.Guide || estDegrade || g.estimee
        val boutons = Boutons.vue(EntreeBoutons(g.etat, e.telephonePresent, guide, guidage.destination(), e.voix, e.maison, e.travail, e.wazeInstalle, e.largeurPx))

        consommation.bord(a, e.bord?.instantL100, v.trajet, vitesse)
        val conso = consommation.instant(v.trajet, vitesse)
        // Repris : le trajet en cours compte depuis le premier départ (distance, durée, carburant, moyenne).
        val montre = work.igor.voiture.trajet.Reprise.trajetAffiche(e.reprise, v.trajet)
        val moyenne = consommation.moyenneTrajet(montre)
        val pauses = e.reprise?.trajet?.texte.orEmpty()
        val croisiere = montre?.takeIf { it.active }?.let { t ->
            VueMilieuRegles.croisiere(consommation.corrige(t)!!, milieu, conso, moyenne, e.prixLitre, a, zone, e.reprise?.trajet?.pausesMs ?: 0, consommation.reelle(t)).let { c ->
                c.copy(droite = if (pauses.isEmpty()) c.droite else c.droite + " · " + pauses, peagesEur = work.igor.commun.voiture.Peages.total(e.peages.filter { it.a >= t.startMs - 5 * 60_000L }))
            }
        }

        val (minute, jour) = EntreeIgor.heureLocale(a, fuseau)
        val s: SortieIgor = igorRoute.avance(
            EntreeIgor(
                a, minute, jour, Regles.moteurTourne(v), vitesse, Regles.valeur(v, Pids.EAU), Regles.tension(v),
                v.defauts?.let { it.codes + it.enAttente }, consommation.corrige(v.trajet), autonomieKm = e.autonomieKm, stations = e.stations, pluie = pluie(f),
                echeances = e.echeances, guidage = GuidageIgor(guide, g.trame?.virage?.m?.toDouble(), e.consigneEnCours), appel = e.appel, parleAIgor = e.parleAIgor,
            ),
        )

        val horsLigne = if (e.lien == EtatLien.EnDirect) null
        else VueHorsLigne(appaire = appaire, depuisMs = coupe?.let { (a - it).coerceAtLeast(0) })

        val reservoir = ReglesStations.reservoir(Regles.valeur(v, Pids.CARBURANT), moyenne.takeIf { consommation.facteur != 1.0 })
            ?: ReglesStations.reservoirBord(e.autonomieKm, e.consoAutonomie)
        val duBord = montre?.takeIf { it.active } ?: v.dernierTrajet
        val litresReels = consommation.reelle(duBord)
        val vue = RouteVue(
            guidage = g, milieu = m, frise = f, vignette = vignette, boutons = boutons, rapport = engage, conseil = conseil, conso = conso,
            moyenne = moyenne, correction = consommation.facteur, croisiere = croisiere, moteur = MoteurEnPlus(conseil, Regles.puissance(v, e.moteur), Regles.couple(v, e.moteur)),
            igor = s, reprise = e.reprise?.question, encartReprise = work.igor.voiture.trajet.Reprise.encart(e.reprise), pauses = pauses, horsLigne = horsLigne, recents = recents,
            meteoArrivee = g.meteoArrivee?.let { "${it.texte} à l'arrivée · ${it.temperature} °C" },
            etapes = guidage.destination()?.etapes.orEmpty(), croquis = e.croquisCarrefours, trajet = VueTrajet.de(g.trame),
            // L'autonomie attend un facteur appris des pleins : sans lui, la consommation calculée est trop loin du vrai.
            reservoir = reservoir,
            bord = work.igor.voiture.ecrans.bord.BordRegles.vue(
                v, e.bord, e.bordRecent, conso, milieu.courbeConso, consommation.corrige(duBord), litresReels, e.prixLitre,
                e.autonomieKm ?: reservoir?.autonomieKm?.toDouble(), reservoir?.let { 100.0 * (1 - it.litresAMettre.toDouble() / ReglesStations.RESERVOIR_L) },
            ),
            carburant = work.igor.voiture.ecrans.bord.BordRegles.carburant(e.bord, e.autonomieKm), consoApprise = e.consoAutonomie,
            litres = consommation.corrige(duBord)?.fuelLitres, litresReels = litresReels,
        )
        val r = g.trame?.radar
        val bip = bipRadar.avance(r?.m?.toDouble(), r?.limite, r?.sansVitesse == true, allure, e.voix, a)
        return TourRoute(vue, aDire, s.aDire, pas, bip)
    }

    /** La voix d'Igor est finie (ou coupée). */
    fun voixFinie(maintenant: Long) = igorRoute.voixFinie(maintenant)

    /** Les prix demandés pour la vignette sont là (null : pas de réponse). */
    fun prixRecus(d: DemandePrix, stations: List<StationPrix>?) = vignettes.prixRecus(d, stations)

    /** Un geste de l'écran Route : ce que le pilote en fait, et ce qu'il reste à l'hôte. */
    fun geste(g: GesteAutoradio, maintenant: Long): SuiteGeste = when (g) {
        // Une alerte ou une aire se montre au milieu (croquis 247) ; les autres points, en vignette.
        is GesteAutoradio.PointFrise -> if (frise?.groupe(g.id)?.seul != false && milieu.alertes.touche(g.id, maintenant)) { vignettes.ferme(); SuiteGeste() }
            else SuiteGeste(prix = vignettes.touchePoint(g.id, frise, maintenant))
        is GesteAutoradio.FermerAlerte -> { milieu.alertes.ferme(g.id); SuiteGeste() }
        GesteAutoradio.ToucheVignette -> { vignettes.toucheVignette(maintenant); SuiteGeste() }
        is GesteAutoradio.Itineraire -> SuiteGeste(trajet = milieu.choisit(g.n, guidage.trame, maintenant))
        GesteAutoradio.BulleIgor -> { igorRoute.toucheBulle(maintenant); SuiteGeste() }
        GesteAutoradio.OeilIgor -> { igorRoute.toucheOeil(maintenant); SuiteGeste() }
        is GesteAutoradio.ActionEncart -> {
            val r = igorRoute.action(g.cle, g.action, maintenant)
            val st = r?.station
            when {
                r == null -> SuiteGeste()
                r.action == ActionIgor.VoirCarnet -> SuiteGeste(carnet = true)
                st != null -> trajet(GesteTrajet.Etape(st.lat, st.lon, Boutons.nom(st.nom)), maintenant)
                else -> SuiteGeste()
            }
        }
        is GesteAutoradio.Trajet -> trajet(g.geste, maintenant)
        GesteAutoradio.EffacerHistorique -> { recents = emptyList(); SuiteGeste() }
        else -> SuiteGeste()
    }

    private fun trajet(t: GesteTrajet, maintenant: Long): SuiteGeste {
        when (t) {
            is GesteTrajet.Aller -> {
                guidage.destinationPosee(t.nom, t.lat, t.lon, maintenant)
                recents = LieuxRecents.ajoute(recents, LieuChoisi(t.nom, t.lat, t.lon))
            }
            // Une étape entre aussi dans l'historique de la fenêtre Chercher.
            is GesteTrajet.Etape -> { milieu.alertes.ferme("a|${t.nom}"); recents = LieuxRecents.ajoute(recents, LieuChoisi(t.nom, t.lat, t.lon)) }
            is GesteTrajet.Contourner -> milieu.alertes.ferme("i|${t.id}")
            GesteTrajet.Arreter -> guidage.arrete()
            GesteTrajet.Ouvrir -> guidage.rouvre(maintenant)
            else -> Unit
        }
        return SuiteGeste(trajet = t)
    }

    /** La première averse de la frise, pour Igor (« pluie vers 18:05 »). */
    private fun pluie(f: VueFrise?): PluieRoute? {
        val b = f?.bandes?.firstOrNull { it.meteo == MeteoRoute.Pluie } ?: return null
        val heure = b.resume.substringAfter("vers ", "").trim()
        return PluieRoute(b.id, heure, (b.de * f.porteeM / 1000).takeIf { it.isFinite() })
    }

    companion object {
        private const val VUS_MAX = 200
    }
}
