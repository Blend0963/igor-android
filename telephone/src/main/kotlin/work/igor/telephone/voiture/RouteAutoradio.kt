package work.igor.telephone.voiture

import work.igor.commun.explorer.guidage.Geodesie
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import work.igor.commun.ActionOutcome
import work.igor.commun.PhoneAction
import work.igor.commun.SiteClient
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.RaisonGeo
import work.igor.commun.explorer.RegleRecherche
import work.igor.commun.explorer.guidage.LectureGuidage
import work.igor.commun.explorer.guidage.ChoixVoix
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.explorer.guidage.RefusVoix
import work.igor.commun.explorer.guidage.Radar
import work.igor.commun.explorer.guidage.Releve
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.TrameGuidage
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Memoire
import work.igor.voiture.SourceGps
import work.igor.voiture.conduite.Boite
import work.igor.voiture.conduite.Consommation
import work.igor.voiture.conduite.PleinFait
import work.igor.voiture.envoi.Carnet
import work.igor.voiture.conduite.RapportAppris
import work.igor.voiture.ecrans.EtatLien
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.Interrupteur
import work.igor.voiture.ecrans.Pids
import work.igor.voiture.ecrans.ReglagesAutoradio
import work.igor.voiture.ecrans.Regles
import work.igor.voiture.ecrans.RouteVue
import work.igor.voiture.ecrans.lanceurs.BarreLanceurs
import work.igor.voiture.ecrans.parler.Sensibilite
import work.igor.voiture.ecrans.route.Carburant
import work.igor.voiture.ecrans.route.ChercheurLieux
import work.igor.voiture.ecrans.route.EntreeRoute
import work.igor.voiture.ecrans.route.LieuTrouve
import work.igor.voiture.ecrans.route.PiloteRoute
import work.igor.voiture.ecrans.route.PrixStations
import work.igor.voiture.ecrans.route.ReponseGeo
import work.igor.commun.guidage.frise.DemandePrix
import work.igor.voiture.guidage.DemandeRelais
import work.igor.voiture.guidage.LieuChoisi
import work.igor.voiture.guidage.ServicesRelais
import work.igor.voiture.igor.EcheanceIgor
import work.igor.voiture.igor.IgorRoute
import work.igor.voiture.igor.MemoireIgor
import work.igor.voiture.igor.ReglagesIgor
import work.igor.voiture.igor.StationRoute
import work.igor.commun.reprise.PontReprise
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.trajet.PasReprise
import work.igor.voiture.trajet.Reprise
import work.igor.voiture.trajet.SuiviReprise
import work.igor.voiture.voix.QuiParle

/** Ce que la route demande au reste de l'autoradio ([Autoradio]). */
interface HoteRoute {
    fun client(): SiteClient?
    fun lien(): EtatLien
    /** Depuis quand le lien est coupé, délai de grâce compris ([GraceLien]) ; null : il ne l'est pas. */
    fun coupeDepuis(): Long? = null
    fun reglages(): ReglagesAutoradio
    fun telephonePresent(): Boolean
    /** Le réglage « Proposer de reprendre le trajet ». */
    fun proposeReprise(): Boolean
    fun echeances(): List<EcheanceIgor>
    /** Le prix du litre du dernier plein du carnet, s'il est connu. */
    fun prixLitre(): Double?
    /** L'autonomie suivie depuis la dernière lecture de la voiture, et la consommation qui la change en litres. */
    fun autonomie(): Pair<Double, Double?>? = null
    /** Les péages du trajet en cours, comptés par le téléphone. */
    fun peages(): List<work.igor.commun.voiture.Peage> = emptyList()
    /** Déposer le geste « reprendre » dans la file du carnet (la reprise du trajet). */
    fun reprendre()
    /** Un appel est en cours (rien n'est dit par-dessus). */
    fun appelEnCours(): Boolean = false
    fun signale(texte: String)
    /** Les réglages de la route ont changé : les écrans les relisent. */
    fun change()
}

/**
 * La route guidée sur l'autoradio (assemblage du bloc p8) : le pilote de l'écran Route ([PiloteRoute]) nourri par le
 * flux du site (trame de guidage, messages d'Igor), la voiture et l'heure ; la voix ; Chercher et Stations par la porte
 * geo signée ; Waze ; les réglages de la route. Ici, seulement Android et le réseau : la logique est dans le pilote.
 */
@SuppressLint("StaticFieldLeak")
object RouteAutoradio {
    private const val CLE_VOIX = "route.voix"
    private const val CLE_VOIX_GUIDAGE = "route.voix.qui"
    private const val CLE_LANCEURS = "route.lanceurs"
    private const val CLE_SENSIBILITE = "route.sensibilite"
    private const val CLE_IGOR = "igor.reglages"
    private const val CLE_IGOR_MEMOIRE = "igor.memoire"
    private const val CLE_RAPPORTS = "route.rapports"
    private const val CLE_CARBURANT = "route.carburant"
    private const val CLE_RECENTS = "route.recents"
    /** La zone de la maison (reprise du trajet), dans le stockage protégé comme les derniers lieux. */
    private const val CLE_MAISON = "route.maison"
    private const val STATIONS_MS = 5 * 60_000L
    private const val GPS_FRAIS_MS = 10_000L

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var app: Context
    private lateinit var memoire: Memoire
    /** Les derniers lieux : dans le stockage protégé par le verrou de l'appareil (comme le carnet), illisible avant le premier déverrouillage. */
    private lateinit var lieux: Memoire
    private var lieuxLus = false
    private lateinit var hote: HoteRoute
    private lateinit var pilote: PiloteRoute
    private lateinit var reprise: SuiviReprise
    private var voix: VoixRoute? = null
    @Volatile private var demarre = false

    private val _route = MutableStateFlow(RouteVue())
    val route: StateFlow<RouteVue> = _route.asStateFlow()

    private var dernierFini: Long? = null
    private var horsLigneDepuis: Long? = null
    private var stations: List<StationRoute>? = null
    private var stationsA = 0L
    /** La carte de l'écran déporté, redite au téléphone (réglage « Carte de l'écran déporté »). */
    private var memoireIgor = ""
    private var consigne = false
    private var maison: PointGeo? = null
    private var maisonLue = false
    /** Le dernier essai de lecture au site, et s'il a donné la maison ([RepriseAutoradio.relireMaison]). */
    private var maisonA = 0L
    private var maisonDonnee = false

    /** Démarré avec les écrans de l'autoradio (une fois par processus). */
    fun demarre(context: Context, m: Memoire, lieuxProteges: Memoire, h: HoteRoute) {
        if (demarre) return
        app = context.applicationContext
        memoire = m
        hote = h
        val igor = IgorRoute(ReglagesIgor.lit(m.lit(CLE_IGOR)), MemoireIgor.lit(m.lit(CLE_IGOR_MEMOIRE)))
        pilote = PiloteRoute(igor, RapportAppris(m, manuels = m.lit(CLE_RAPPORTS)?.let(Boite::lit)), Consommation(m))
        carnet?.let(::applique)
        lieux = lieuxProteges
        // Une ancienne copie dans le stockage lisible avant déverrouillage s'en va.
        runCatching { m.ecrit(CLE_RECENTS, null) }
        litLieux()
        reprise = SuiviReprise(m)
        voix = runCatching { VoixRoute(app, { hote.client() }, { voixGuidage() }, ::noteRefusVoix, ::phraseDite) }.getOrNull()
        demarre = true
        portee.launch { work.igor.voiture.android.Voiture.etat.collect(::voiture) }
        portee.launch {
            while (true) {
                // Le délai de grâce du lien (GraceLien) : depuis quand il est coupé, même encore montré « en direct ».
                runCatching { pilote.coupeDepuis = hote.coupeDepuis() }
                runCatching { tour() }
                delay(1_000)
            }
        }
    }

    // ── Le flux du site ─────────────────────────────────────────────────────────────────────────────────────────────

    /** Une trame de guidage du téléphone (relayée par le site). */
    fun guidage(t: TrameGuidage) {
        if (!demarre) return
        portee.launch {
            val p = pilote.guidage(t, System.currentTimeMillis(), modeVoix()) ?: return@launch
            consigne = true
            voix?.dit(p.texte, "guidage:${t.seq}")
        }
    }

    @Volatile private var carnet: Carnet? = null

    /** Le carnet (reçu ou gardé) : la correction de la consommation, et les pleins notés ailleurs. */
    fun carnet(c: Carnet) {
        carnet = c
        if (demarre) portee.launch { applique(c) }
    }

    private fun applique(c: Carnet) {
        pilote.consommation.correction = c.correction ?: 1.0
        pilote.consommation.pleinsDuCarnet(c.carburant?.pleins.orEmpty().map { it.date }, System.currentTimeMillis(), java.time.ZoneId.systemDefault())
    }

    /** Un plein vient d'être noté à l'autoradio. */
    fun plein(km: Int) { if (demarre) portee.launch { pilote.consommation.plein(PleinFait(System.currentTimeMillis(), km.toDouble())) } }

    /** Un message d'Igor pour l'autoradio (`event: igor`). */
    fun igor(o: JsonObject) {
        if (!demarre) return
        portee.launch { pilote.igor(o, System.currentTimeMillis()) }
    }

    private fun phraseDite(cle: String) {
        portee.launch {
            if (cle.startsWith("igor:")) pilote.voixFinie(System.currentTimeMillis()) else consigne = false
        }
    }

    // ── La voiture, à chaque état ──────────────────────────────────────────────────────────────────────────────────

    private fun voiture(e: EtatVoiture) {
        val a = System.currentTimeMillis()
        pilote.mesure(e, a)
        reprise.allure(a, Regles.valeur(e, Pids.VITESSE), null, RepriseAutoradio.position(e, a))
        val d = e.dernierTrajet
        if (d != null && !d.active && d.id != dernierFini) {
            // La reprise voit aussi le trajet fermé au lancement (l'application tuée avec le contact pendant l'arrêt) :
            // elle ignore d'elle-même un trajet déjà vu.
            if (reprise.trajetFini(d)) hote.reprendre()
            pilote.consommation.trajetFini(d)
            dernierFini = d.id
        }
    }

    // ── La seconde ──────────────────────────────────────────────────────────────────────────────────────────────────

    private fun tour() {
        val a = System.currentTimeMillis()
        val e = work.igor.voiture.android.Voiture.etat.value
        litLieux()
        val r = hote.reglages()
        val lien = hote.lien()
        horsLigneDepuis = if (lien == EtatLien.EnDirect) null else horsLigneDepuis ?: a
        litMaison()
        if (lien == EtatLien.EnDirect && RepriseAutoradio.relireMaison(a, maisonA, maisonDonnee && maison != null)) { maisonA = a; maisonDonnee = false; chercheMaison() }
        // La reprise du trajet tourne toujours (le réglage coupé ne fait que supprimer la question).
        val guidageReprise = RepriseAutoradio.guidage(pilote.guidage.destination(), _route.value.guidage.etat == EtatColonne.Arrivee)
        val pas: PasReprise? = if (Regles.enLecture(e) || e.trajet != null || e.dernierTrajet != null)
            runCatching { reprise.pas(a, e.trajet?.takeIf { it.active }, guidageReprise, maison, hote.proposeReprise()) }.getOrNull() else null
        if (pas?.envoyerReprise == true) hote.reprendre()
        // L'encart, aussi pour Explorer ouvert sur l'autoradio (la carte).
        PontReprise.pose(Reprise.encart(pas), ::reprise)
        RepriseAutoradio.phrase(pas, modeVoix(), runCatching { hote.appelEnCours() }.getOrDefault(true))?.let { voix?.dit(it, "reprise:$a") }
        val gps = e.position?.takeIf { it.source == SourceGps.Usb || it.source == SourceGps.Autoradio }?.takeIf { a - it.a < GPS_FRAIS_MS }
        val limiteSeule = limiteHorsTrajet(a, e, lien)
        val releve = gps?.let { Releve(PointGeo(it.lat, it.lon), null, Regles.valeur(e, Pids.VITESSE)?.let { v -> v / 3.6 } ?: it.vitesse ?: 0.0, null, it.a) }
        val vitesseGps = e.position?.takeIf { a - it.a < GPS_FRAIS_MS }?.vitesse?.let { it * 3.6 }
        val autonomie = runCatching { hote.autonomie() }.getOrNull()
        val t = pilote.tour(
            EntreeRoute(
                maintenant = a, voiture = e, lien = lien, telephonePresent = hote.telephonePresent(), releve = releve, vitesseGpsKmh = vitesseGps, limiteHorsTrajet = limiteSeule,
                voix = modeVoix(), wazeInstalle = r.wazeInstalle, maison = RepriseAutoradio.favoriMaison(maison), largeurPx = app.resources.displayMetrics.widthPixels,
                relaisPermis = releve != null, prixLitre = hote.prixLitre(), peages = hote.peages(), moteur = r.moteur, reprise = pas, horsLigneDepuis = horsLigneDepuis,
                echeances = hote.echeances(), stations = stations, consigneEnCours = consigne,
                croquisCarrefours = Interrupteur.SansCroquisCarrefours !in r.allumes,
                bord = BoutonsVolant.lu.direct(a), bordRecent = BoutonsVolant.lu.recent(a), autonomieKm = autonomie?.first, consoAutonomie = autonomie?.second,
            ),
        )
        _route.value = t.vue
        for (p in t.aDire) voix?.dit(p.texte, "relais:$a:${p.texte.hashCode()}")
        if (t.bip && !runCatching { hote.appelEnCours() }.getOrDefault(true)) voix?.bip()
        t.igorADire?.let { voix?.dit(it.texte, "igor:${it.cle}") }
        if (t.relais.demandes.isNotEmpty()) portee.launch { runCatching { pilote.degrade.sert(t.relais, relais, System::currentTimeMillis) } }
        if (t.relais.arrive) hote.change()
        // La mémoire d'Igor (creux de batterie, jours faibles…) gardée d'un lancement à l'autre.
        val mi = pilote.igorRoute.memoire.ecrit()
        if (mi != memoireIgor) { memoireIgor = mi; memoire.ecrit(CLE_IGOR_MEMOIRE, mi) }
        // Les stations devant vous, pour Igor (« la moins chère sur la route ») : toutes les 5 minutes en roulant.
        if (lien == EtatLien.EnDirect && Regles.moteurTourne(e) && a - stationsA > STATIONS_MS) { stationsA = a; chercheStationsIgor(r.carburant) }
    }

    // ── La limitation même sans trajet (lue par l'autoradio lui-même) ───────────────────────────────────────────────

    private val limiteur = work.igor.commun.explorer.guidage.Limiteur()
    @Volatile private var limiteEnCours = false
    private var trajetLimite: Any? = null
    /** Le dernier point d'où le cap a été tiré (au moins 20 m avant), et ce cap. */
    private var capDe: PointGeo? = null
    private var capVoiture: Double? = null

    /**
     * La limitation de la route où roule la voiture, demandée à igor-geo (car_limit) par l'autoradio quand le téléphone
     * ne la donne pas (pas de trajet) : au rythme du [work.igor.commun.explorer.guidage.Limiteur] (5 s, 150 m, gardée
     * 500 m, redemandée tout de suite quand on roule bien plus vite). Avec le cap de la voiture : sans lui, TomTom peut
     * prendre la route voisine (la bretelle à 90 le long de l'autoroute). Position : celle de la voiture (GPS de
     * l'autoradio, sinon celle que donne le téléphone).
     */
    private fun limiteHorsTrajet(a: Long, e: EtatVoiture, lien: EtatLien): Int? {
        val pos = e.position?.takeIf { a - it.a < GPS_FRAIS_MS } ?: return null
        val ici = PointGeo(pos.lat, pos.lon)
        val id = e.trajet?.id
        if (id != trajetLimite) { trajetLimite = id; limiteur.nouveauTrajet() }
        val de = capDe
        if (de == null) capDe = ici
        else if (Geodesie.distance(de, ici) >= 20) { capVoiture = Geodesie.cap(de, ici); capDe = ici }
        val vitesse = Regles.valeur(e, Pids.VITESSE)?.let { it / 3.6 }
        val duTelephone = _route.value.guidage.trame?.route?.limite
        if (duTelephone == null && lien == EtatLien.EnDirect && !limiteEnCours && limiteur.doitDemander(a, ici, vitesse)) {
            limiteEnCours = true
            val cap = capVoiture
            portee.launch {
                try {
                    val r = geo("car_limit", buildJsonObject {
                        put("latitude", ici.lat); put("longitude", ici.lon); cap?.let { put("heading", ((it % 360) + 360) % 360) }
                    }).getOrNull()
                    limiteur.recois(r?.let { runCatching { LectureGuidage.limite(it) }.getOrNull() }, ici)
                } finally { limiteEnCours = false }
            }
        }
        return limiteur.limitation(null, false, ici, 0.0).kmh
    }

    // ── Les gestes de l'écran Route ─────────────────────────────────────────────────────────────────────────────────

    /** Un geste de l'écran Route : le pilote le fait, puis ce qu'il reste part au téléphone ou à igor-geo. */
    fun route(g: GesteAutoradio) {
        if (!demarre) return
        val a = System.currentTimeMillis()
        val historique = g is GesteAutoradio.Trajet || g == GesteAutoradio.EffacerHistorique
        // L'historique relu avant le geste : sinon une relecture tardive effacerait le lieu ajouté (ou rendrait l'effacé).
        if (historique) litLieux()
        val s = pilote.geste(g, a)
        s.trajet?.let(::envoieTrajet)
        s.prix?.let(::prixVignette)
        if (historique) { runCatching { lieux.ecrit(CLE_RECENTS, Recents.ecrit(pilote.recents)) } }
    }

    /** « Reprendre le trajet ? » : oui (le geste « reprendre » part dans la file), nouveau trajet, ou null : la croix. */
    fun reprise(oui: Boolean?) {
        if (!demarre) return
        // Le geste « reprendre » part au pas suivant, une fois passé le temps de changer d'avis.
        val a = System.currentTimeMillis()
        if (oui == null) reprise.ferme(a) else reprise.repond(oui, a)
    }

    /** La maison gardée, relue une fois le stockage protégé lisible. */
    private fun litMaison() {
        if (maisonLue) return
        val texte = runCatching { lieux.lit(CLE_MAISON) }.getOrElse { return }
        maisonLue = true
        maison = RepriseAutoradio.litMaison(texte)
    }

    /** La zone de la maison, relue au site (les états, comme Explorer) ; gardée pour servir hors ligne. */
    private fun chercheMaison() {
        portee.launch {
            val etats = withContext(Dispatchers.IO) {
                val c = hote.client() ?: return@withContext null
                try { c.states() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            } ?: return@launch
            maisonDonnee = RepriseAutoradio.maison(etats) != null
            val m = RepriseAutoradio.maisonGardee(maison, etats)
            if (m != maison) { maison = m; runCatching { lieux.ecrit(CLE_MAISON, RepriseAutoradio.ecritMaison(m)) } }
        }
    }

    /** Relus une fois le stockage protégé lisible (après le premier déverrouillage). */
    private fun litLieux() {
        if (lieuxLus) return
        val texte = runCatching { lieux.lit(CLE_RECENTS) }.getOrElse { return }
        lieuxLus = true
        pilote.recents = Recents.lit(texte)
    }

    /** L'appareil est oublié : les derniers lieux, la mémoire d'Igor et la reprise s'en vont. */
    fun oublie() {
        carnet = null
        if (!demarre) return
        // La correction venait des pleins de cette maison.
        pilote.consommation.correction = 1.0
        pilote.consommation.etalon.oublie()
        pilote.recents = emptyList()
        runCatching { lieux.ecrit(CLE_RECENTS, null) }
        pilote.igorRoute.oublieMemoire()
        memoireIgor = ""
        runCatching { memoire.ecrit(CLE_IGOR_MEMOIRE, null) }
        runCatching { reprise.oublie() }
        maison = null
        runCatching { lieux.ecrit(CLE_MAISON, null) }
    }

    fun trajet(geste: GesteTrajet) = route(GesteAutoradio.Trajet(geste))

    private fun envoieTrajet(geste: GesteTrajet) {
        portee.launch(Dispatchers.IO) {
            val c = hote.client() ?: run { hote.signale("Cet autoradio n'est pas appairé à Igor."); return@launch }
            val r = try { c.remote(PhoneAction.Trajet(geste)) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (r !is ActionOutcome.Ok) {
                withContext(Dispatchers.Main) { pilote.guidage.gesteRefuse(System.currentTimeMillis()) }
                hote.signale("Le téléphone n'a pas répondu.")
            }
        }
    }

    fun waze(lien: String) {
        if (!Aiguillage.lienWaze(lien)) return
        runCatching { app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lien)).setPackage(WAZE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { hote.signale("Waze n'est pas installé sur cet autoradio.") }
    }

    /** Waze est-il installé (voir `<queries>` du manifeste) ? */
    fun wazeInstalle(): Boolean = runCatching { app.packageManager.getPackageInfo(WAZE, 0); true }.getOrDefault(false)

    private const val WAZE = "com.waze"

    // ── Les réglages de la route, gardés sur l'autoradio ────────────────────────────────────────────────────────────

    fun modeVoix(): ModeVoix = runCatching { ModeVoix.valueOf(memoire.lit(CLE_VOIX) ?: "TOUT") }.getOrDefault(ModeVoix.TOUT)
    fun voix(m: ModeVoix) { memoire.ecrit(CLE_VOIX, m.name); if (m == ModeVoix.MUET) voix?.coupe() }

    /** « Voix du guidage » : Igor (par défaut) ou Android. */
    fun voixGuidage(): ChoixVoix = ChoixVoix.lis(if (::memoire.isInitialized) memoire.lit(CLE_VOIX_GUIDAGE) else null)
    fun voixGuidage(c: ChoixVoix) {
        memoire.ecrit(CLE_VOIX_GUIDAGE, c.cle)
        if (c == ChoixVoix.IGOR) voix?.oublie()
        if (demarre) hote.change()
    }

    /** Pourquoi Android parle à la place d'Igor (null : la voix d'Igor est essayée), pour les réglages. */
    @Volatile private var refusVoix: RefusVoix? = null
    private fun noteRefusVoix(r: RefusVoix?) {
        if (r == refusVoix) return
        refusVoix = r
        portee.launch { if (demarre) hote.change() }
    }
    fun lanceurs(b: BarreLanceurs) = memoire.ecrit(CLE_LANCEURS, BarreLanceurs.ecrit(b))
    fun sensibilite(s: Sensibilite) = memoire.ecrit(CLE_SENSIBILITE, s.mot)
    fun sensibilite(): Sensibilite = Sensibilite.de(if (::memoire.isInitialized) memoire.lit(CLE_SENSIBILITE) else null)
    fun reglesIgor(r: ReglagesIgor) { memoire.ecrit(CLE_IGOR, r.ecrit()); if (demarre) pilote.igorRoute.reglages = r }
    fun rapports(k: List<Double>?) { memoire.ecrit(CLE_RAPPORTS, k?.let(Boite::texte)); if (demarre) pilote.rapports.manuels = k }
    fun oublieRapports() { if (demarre) pilote.rapports.oublie() }
    fun carburant(k: Carburant) = memoire.ecrit(CLE_CARBURANT, k.code)

    /** Les réglages de la route, pour les écrans. */
    fun reglages(r: ReglagesAutoradio): ReglagesAutoradio {
        if (!::memoire.isInitialized) return r
        return r.copy(
            lanceurs = BarreLanceurs.lit(memoire.lit(CLE_LANCEURS)),
            sensibilite = Sensibilite.de(memoire.lit(CLE_SENSIBILITE)),
            igor = ReglagesIgor.lit(memoire.lit(CLE_IGOR)),
            rapportsManuels = memoire.lit(CLE_RAPPORTS)?.let(Boite::lit),
            rapportsAppris = if (demarre) pilote.rapports.appris else emptyList(),
            voix = modeVoix(),
            voixGuidage = voixGuidage(),
            quiParleGuidage = QuiParle.texte(voixGuidage(), refusVoix),
            wazeInstalle = wazeInstalle(),
            carburant = Carburant.entries.firstOrNull { it.code == memoire.lit(CLE_CARBURANT) } ?: Carburant.Gazole,
        )
    }

    /** La voix de la route se tait (Parler à Igor s'ouvre). */
    fun tais() { voix?.coupe() }

    /** Une phrase d'Igor à voix haute (la réponse de « Parler à Igor »). */
    fun dit(texte: String) { voix?.dit(texte, "reponse:${texte.hashCode()}") }

    // ── igor-geo, par la porte signée ───────────────────────────────────────────────────────────────────────────────

    private fun ici(): PointGeo? = work.igor.voiture.android.Voiture.etat.value.position?.let { PointGeo(it.lat, it.lon) }

    private suspend fun geo(service: String, corps: JsonObject): Result<JsonObject> = withContext(Dispatchers.IO) {
        val c = hote.client() ?: return@withContext Result.failure(IllegalStateException("Cet autoradio n'est pas appairé à Igor."))
        try { Result.success(c.geo().appel(service, corps)) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }

    private fun raison(x: Throwable?): String = when (x) {
        null -> "igor-geo n'a pas répondu."
        is IllegalStateException -> x.message ?: "Cet autoradio n'est pas appairé à Igor."
        else -> RaisonGeo.de(x)
    }

    /** Chercher et Stations : jamais d'exception, un refus dit en clair. */
    val chercheur = object : ChercheurLieux {
        override suspend fun lieux(texte: String): ReponseGeo<List<LieuTrouve>> {
            val ici = ici()
            val r = geo("car_search", RegleRecherche.demande(texte, ici))
            return r.getOrNull()?.let { GeoRoute.lieux(it, ici) } ?: ReponseGeo.Refus(raison(r.exceptionOrNull()))
        }

        override suspend fun stations(carburant: Carburant): ReponseGeo<PrixStations> = coroutineScope {
            val ici = ici() ?: return@coroutineScope ReponseGeo.Refus("Position de la voiture inconnue.")
            val proches = async { geo("car_nearby", buildJsonObject { put("kind", "fuel"); put("count", 15); put("latitude", ici.lat); put("longitude", ici.lon) }) }
            val prix = async { geo("car_fuel", buildJsonObject { put("latitude", ici.lat); put("longitude", ici.lon); put("radius_km", 15) }) }
            val rp = proches.await(); val rf = prix.await()
            if (rp.isFailure && rf.isFailure) return@coroutineScope ReponseGeo.Refus(raison(rp.exceptionOrNull()))
            GeoRoute.stations(rp.getOrNull(), rf.getOrNull(), ici, carburant, System.currentTimeMillis())
        }

        override suspend fun leLong(genres: List<String>): ReponseGeo<List<work.igor.commun.explorer.LieuLeLong>> = withContext(Dispatchers.IO) {
            val c = hote.client() ?: return@withContext ReponseGeo.Refus("Cet autoradio n'est pas appairé à Igor.")
            val (statut, r) = try { c.leLongAutoradio(genres) } catch (e: CancellationException) { throw e } catch (_: Exception) { 0 to null }
            when {
                r != null -> ReponseGeo.Ok(r.lieux)
                statut == 404 -> ReponseGeo.Refus(work.igor.voiture.ecrans.route.ReglesSurLeTrajet.SANS_GUIDAGE)
                statut == 429 -> ReponseGeo.Refus("Trop de recherches : réessayez dans un instant.")
                else -> ReponseGeo.Refus(work.igor.voiture.ecrans.route.ReglesSurLeTrajet.INDISPONIBLE)
            }
        }
    }

    private fun prixVignette(d: DemandePrix) {
        portee.launch {
            val r = geo("car_fuel", buildJsonObject { put("latitude", d.lat); put("longitude", d.lon); put("radius_km", d.rayonKm) })
            pilote.prixRecus(d, r.getOrNull()?.let(GeoRoute::prixVignette))
        }
    }

    /** La station à 50 m au plus de [ou], avec le prix de [k] (croquis 242) ; un échec se distingue d'« aucune ». */
    internal suspend fun stationIci(ou: PointGeo, k: Carburant): Result<work.igor.commun.voiture.StationPlein?> =
        geo("car_fuel", buildJsonObject { put("latitude", ou.lat); put("longitude", ou.lon); put("radius_km", 1) }).map { r ->
            work.igor.commun.voiture.PleinPropose.laPlusProche(LectureGuidage.stationsPrix(r).orEmpty(), ou) { it.position }
                ?.let { s -> work.igor.commun.voiture.StationPlein(s.nom.ifBlank { s.marque }.take(40), s.prix[k.code]) }
        }

    private fun chercheStationsIgor(k: Carburant) {
        val ici = ici() ?: return
        portee.launch {
            val r = geo("car_fuel", buildJsonObject { put("latitude", ici.lat); put("longitude", ici.lon); put("radius_km", 15) })
            stations = r.getOrNull()?.let { GeoRoute.stationsIgor(it, ici, k) }
        }
    }

    /** Le mode dégradé (sans téléphone) : l'itinéraire et les radars, par igor-geo. */
    private val relais = object : ServicesRelais {
        override suspend fun itineraire(d: DemandeRelais.Itineraire): Itineraire? {
            fun p(x: PointGeo) = JsonArray(listOf(JsonPrimitive(x.lat), JsonPrimitive(x.lon)))
            val corps = buildJsonObject {
                put("from", p(d.de)); put("to", p(d.vers)); put("via", JsonArray(d.etapes.take(3).map(::p)))
                put("route_type", "fastest"); put("mode", "car")
                d.cap?.let { put("heading", it) }
            }
            return geo("route", corps).getOrNull()?.let { runCatching { Lecture.itineraires(it).routes.firstOrNull() }.getOrNull() }
        }

        override suspend fun radars(d: DemandeRelais.Radars): List<Radar>? =
            geo("car_cameras", buildJsonObject { put("latitude", d.autour.lat); put("longitude", d.autour.lon); put("radius_km", d.rayonKm) })
                .getOrNull()?.let(LectureGuidage::radars)
    }
}

/** Les derniers lieux, gardés en texte (« nom\tlat\tlon\tdétail » par ligne). */
internal object Recents {
    fun ecrit(l: List<LieuChoisi>): String = l.joinToString("\n") { listOf(it.nom, it.lat, it.lon, it.detail).joinToString("\t") { x -> x.toString().replace('\t', ' ').replace('\n', ' ') } }
    fun lit(s: String?): List<LieuChoisi> = s.orEmpty().lines().mapNotNull { l ->
        val p = l.split('\t')
        if (p.size < 3) return@mapNotNull null
        val lat = p[1].toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return@mapNotNull null
        val lon = p[2].toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return@mapNotNull null
        LieuChoisi(p[0].take(60), lat, lon, p.getOrElse(3) { "" }.take(80))
    }.take(work.igor.voiture.guidage.LieuxRecents.GARDES)
}
