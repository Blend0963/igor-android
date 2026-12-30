package work.igor.voiture.guidage

import work.igor.commun.guidage.frise.*

import work.igor.commun.guidage.DestinationTrame
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.Pictos
import work.igor.commun.guidage.VoieLue
import work.igor.commun.guidage.TrameGuidage
import java.time.ZoneId

/*
 * La colonne de guidage de l'autoradio (igor-guide-card `big: true` de l'original) : la machine d'états et la vue
 * prête à dessiner. Pur Kotlin : on lui donne les trames reçues (avec l'heure de RÉCEPTION, horloge de l'autoradio)
 * et, à chaque battement, ce que l'hôte sait (lien, téléphone, adresse, jonction à l'écran, mode dégradé).
 *
 * Branchement (hôte) :
 *   flux `guidage`      → etat.recoit(trame, maintenant)
 *   toutes les secondes → val v = etat.vue(Ambiance(maintenant, lien, …))
 *   v.relaisVoulu       → non nul : le mode dégradé doit tourner vers cette destination (ModeDegrade) ; nul : l'arrêter
 *   v.trame             → la trame qui nourrit Frise, VueMilieu (celle du téléphone, ou celle du mode dégradé)
 */

enum class Lien { EnLigne, HorsLigne }

/** Les états de la colonne. */
enum class EtatColonne {
    /** « Où allons-nous ? » */
    SansItineraire,
    /** Guidé par le téléphone. */
    Guide,
    /** Téléphone absent, pas de trajet : « sur la route ». */
    SurLaRoute,
    /** Une destination était en cours et le téléphone est parti ou s'est tu. */
    Interrompu,
    /** L'autoradio guide seul, sur son propre GPS. */
    Degrade,
    /** Hors ligne ou non appairé : les informations du véhicule seulement. */
    VehiculeSeul,
    /** Arrivé. */
    Arrivee,
}

/** Où est la voiture, d'après l'autoradio (géocodage inverse fourni par l'hôte). */
data class AdresseVoiture(val rue: String = "", val numero: String = "", val ville: String = "", val codePostal: String = "")

/** La jonction que le milieu de l'écran montre en ce moment ([m] : la distance prolongée, négative une fois dedans). */
data class JonctionAffichee(val jonction: JonctionTrame, val m: Double)

/** Où en est le mode dégradé (ModeDegrade), vu de la colonne. */
sealed interface EtatRelais {
    data object Inactif : EtatRelais
    /** L'itinéraire de secours est demandé. */
    data object Calcule : EtatRelais
    /** Il n'est pas venu : « guidage interrompu », comme avant. */
    data object Echec : EtatRelais
    /** L'autoradio guide : sa trame, de la même forme que celle du téléphone. */
    data class Guide(val trame: TrameGuidage) : EtatRelais
}

/** Ce que l'hôte sait à l'instant. */
data class Ambiance(
    val maintenant: Long,
    val lien: Lien = Lien.EnLigne,
    val appaire: Boolean = true,
    /** Le téléphone est dans la voiture (déclencheur `voiture`). */
    val telephonePresent: Boolean = true,
    val adresse: AdresseVoiture? = null,
    val jonction: JonctionAffichee? = null,
    val relais: EtatRelais = EtatRelais.Inactif,
    /** Le mode dégradé est permis (réglage, GPS de l'autoradio présent). */
    val relaisPermis: Boolean = true,
    /**
     * Le lien de l'autoradio avec le site est coupé depuis peu (délai de grâce, `GraceLien`) : [lien] dit encore
     * « en ligne ». Le silence du téléphone vient alors de cette coupure, pas de lui : le mode dégradé n'est pas lancé.
     */
    val lienCoupe: Boolean = false,
    /** La vitesse lue sur la prise OBD (km/h), null si inconnue : l'estime dans un tunnel avance à cette vitesse. */
    val vitesseObdKmh: Double? = null,
    /** Celle du GPS (km/h) : elle fait avancer la distance quand la prise OBD se tait, mais jamais l'estime du tunnel. */
    val vitesseGpsKmh: Double? = null,
    /**
     * Le GPS de l'autoradio se tait aussi (ou il n'y en a pas). Avec le téléphone muet, c'est la signature d'un tunnel :
     * seule condition où l'estime part (sous un ciel dégagé, une coupure de réseau garde les écrans d'avant).
     */
    val gpsMuet: Boolean = false,
)

/** Une voie de la barre des voies : toutes ses flèches, et celle à suivre quand elle est conseillée (croquis 78). */
typealias VoieFleche = VoieLue

/** Le prochain virage, prêt à dessiner. */
data class VueVirage(
    /** Un nom de la liste fermée (`tourner-droite`…, ou un nom d'avant le croquis 78, toujours lu). */
    val picto: String,
    /** « 300 m », « 1,2 km » ; vide quand elle n'a pas de sens. */
    val distance: String,
    /** Mode dégradé : un « ≈ » petit devant la distance. */
    val approx: Boolean,
    /** La consigne, sur une ligne (elle défile si elle est trop longue, jamais coupée). */
    val texte: String,
    /** « puis tournez à gauche · 150 m » ; en mode dégradé, à défaut, la rue du virage ; vide sinon. */
    val puis: String,
    val rue: String,
    /** « direction Pontoise » : les lieux du panneau. */
    val direction: String,
    val numeros: List<String>,
    val sortie: String,
    val voies: List<VoieFleche>,
    val voiesM: Int?,
    /** Loin du virage : « Continuez », flèche vers le haut. */
    val continuez: Boolean,
    /** La colonne dit ce qui vient APRÈS la jonction montrée au milieu. */
    val apresJonction: Boolean,
    /** Rond-point : le rang de la sortie et son cap ; étape : son numéro. */
    val rang: Int? = null,
    val angle: Int? = null,
    /** Le pictogramme du « puis … » (vide : le téléphone ne l'a pas dit, aucun n'est deviné). */
    val puisPicto: String = "",
    /** La distance au virage en mètres (le halo de la flèche à 50 m) ; nulle quand elle n'a pas de sens. */
    val metres: Int? = null,
    /** La même, avancée du chemin fait (vitesse OBD) depuis la réception de la trame ; négative une fois passée ; nulle sans vitesse. */
    val metresVifs: Double? = null,
    /** La vitesse OBD du moment (m/s) ; nulle : inconnue. */
    val vitesse: Double? = null,
) {
    /** Le côté du numéro de sortie : -1 à gauche, 1 à droite (le cas ordinaire). */
    val coteSortie: Int get() = if (Pictos.cote(picto) < 0) -1 else 1
}

/** La grille « arrivée, reste, trafic, destination ». */
data class VueArrivee(
    val heure: String,
    val reste: String,
    val minutes: Int,
    val bouchonsMin: Int,
    /** « fluide » ou « +6 min ». */
    val trafic: String,
    val fluide: Boolean,
    /** Le nom de la destination, ou « — ». */
    val destination: String,
)

/** La prochaine étape : son nom et l'heure où l'on y sera. */
data class VueEtape(val nom: String, val heure: String)

/** La plaque de rue (bleue) et le panneau de ville (blanc liseré de rouge). */
data class VuePlaque(val rue: String, val ville: String)

/** La météo à l'arrivée. */
data class VueMeteo(val temperature: Int, val texte: String, val condition: String?)

/** « sur la route » : la rue (avec son numéro) et la ville. */
data class VueSurLaRoute(val rue: String, val ville: String)

/** « guidage interrompu ». */
data class VueInterrompu(val vers: String, val raison: String, val reposez: String)

/** Le mode dégradé : son étiquette et son encadré. */
data class VueDegrade(val etiquette: String, val source: String, val note: String)

/** Tout ce que la colonne montre. Un seul des blocs est rempli, selon [etat]. */
data class VueGuidage(
    val etat: EtatColonne,
    /** Le titre du bloc (« où allons-nous ? », « guidage », « sur la route », « guidage interrompu »), vide en véhicule seul. */
    val titre: String,
    val virage: VueVirage? = null,
    val arrivee: VueArrivee? = null,
    val etape: VueEtape? = null,
    val plaque: VuePlaque? = null,
    /** La limite de la route (km/h), pour le panneau de la carte vitesse. */
    val limite: Int? = null,
    val meteoArrivee: VueMeteo? = null,
    /** Sans itinéraire : l'encadré ambre « Destination : X — … ». */
    val attente: String? = null,
    val surLaRoute: VueSurLaRoute? = null,
    val interrompu: VueInterrompu? = null,
    val degrade: VueDegrade? = null,
    /** Arrivée : « Vous êtes arrivé : Maison ». */
    val arrive: String? = null,
    /** Le bandeau vert de 6 s : « ✓ téléphone sur le socle · sa carte reprend le guidage vers X ». */
    val bandeauRetour: String? = null,
    /** La frise « devant vous » se montre. */
    val frise: Boolean = false,
    /** La rangée des boutons du GPS se montre (retirée hors ligne). */
    val boutonsGps: Boolean = true,
    /** « Continuer avec Waze » est proposé (à montrer seulement si Waze est installé). */
    val waze: Boolean = false,
    /** « Rouvrir la carte » est proposé : le téléphone est là mais sa carte ne guide plus (croquis 144). */
    val rouvrir: Boolean = false,
    /** Le mode dégradé doit tourner vers cette destination ; nul : il doit être arrêté. */
    val relaisVoulu: DestinationTrame? = null,
    /** La trame fraîche du téléphone (guidée ou non), ou celle du mode dégradé ; nulle quand elle est périmée : pour Frise, VueMilieu, Parole. */
    val trame: TrameGuidage? = null,
    /** L'heure de réception de [trame] (horloge de l'autoradio). */
    val trameRecueA: Long = 0,
    /** Plus rien du téléphone (un tunnel) : sa dernière trame, avancée à la vitesse OBD ([TrameVieillie]). */
    val estimee: Boolean = false,
)

class EtatGuidage(private val fuseau: ZoneId = ZoneId.systemDefault()) {
    private class EnCours(val nom: String?, val destination: DestinationTrame?, val locale: Boolean, val depuis: Long)

    /** La dernière trame acceptée et l'heure de sa réception. */
    var trame: TrameGuidage? = null; private set
    var recueA: Long = 0; private set

    private var enCours: EnCours? = null
    private var refuseA: Long? = null
    private var arriveA: Long? = null
    private var arriveTexte = ""
    private var etaitDegrade = false
    private var retourA: Long? = null
    private var retourVers = ""
    /** « Rouvrir la carte » touché à cette heure ; effacé par la première trame guidée qui revient. */
    private var rouvertA: Long? = null
    /** Le chemin fait depuis la réception de [trame] (vitesse OBD), et jusqu'à quand il est compté. */
    private var parcouru = 0.0
    private var compteA = 0L
    /** Le plus petit écart vu entre l'envoi d'une trame (heure du téléphone) et sa réception : le trajet le plus court. */
    private var ecartMin: Long? = null

    /**
     * Une trame du flux. Faux : écartée, parce qu'elle arrive dans le désordre (`seq` plus petit ou égal à la dernière).
     * Un `seq` qui repart de plus bas est accepté quand la dernière trame a plus de 20 s (l'application du téléphone
     * a été relancée).
     */
    fun recoit(t: TrameGuidage, maintenant: Long): Boolean {
        val d = trame
        if (d != null && t.seq <= d.seq && maintenant - recueA < Mots.FRAICHEUR_MS) return false
        trame = t; recueA = maintenant
        parcouru = 0.0; compteA = maintenant - retard(t, maintenant)
        val e = enCours
        when {
            t.guide || t.destination != null -> {
                val dest = t.destination ?: e?.destination
                val nom = t.destination?.nom ?: e?.nom
                val meme = e != null && !e.locale && e.nom == nom
                enCours = EnCours(nom, dest, false, if (meme) e!!.depuis else e?.takeIf { it.nom == nom }?.depuis ?: maintenant)
                refuseA = null
            }
            // Le téléphone vivant dit qu'il n'a pas de trajet : la destination venue de lui tombe (arrivée, Stop sur le
            // téléphone) ; celle qu'on vient de poser ici reste (il ne l'a pas encore reçue, ou ne la prend pas).
            e != null && !e.locale -> enCours = null
        }
        val v = t.virage
        if (t.guide && v != null && Pictos.estArrivee(v.picto) && (t.reste == null || t.reste!!.m < ARRIVEE_M)) {
            if (arriveA == null) { arriveA = maintenant; arriveTexte = v.texte }
        } else if (t.guide && v != null) arriveA = null
        return true
    }

    /**
     * De combien cette trame a traîné en route, par rapport à la plus rapide (ms) : la voiture a avancé d'autant. Les
     * deux horloges ne sont pas à la même heure, seul l'écart entre les trames compte ; un grand saut est un réglage d'horloge.
     */
    private fun retard(t: TrameGuidage, maintenant: Long): Long {
        val e = maintenant - t.a; val m = ecartMin
        if (m == null || e < m || e - m > RETARD_MAX_MS) { ecartMin = e; return 0 }
        return e - m
    }

    /** L'autoradio vient d'envoyer `trajet_aller` : la destination est posée ici, on attend le guidage en retour. */
    fun destinationPosee(nom: String, lat: Double, lon: Double, maintenant: Long) {
        enCours = EnCours(nom, DestinationTrame(nom, lat, lon), true, maintenant)
        refuseA = null; arriveA = null
    }

    /** La télécommande a répondu `hors_ligne` ou `refuse` : le message vient tout de suite, sans attendre 6 s. */
    fun gesteRefuse(maintenant: Long) { if (enCours != null) refuseA = maintenant }

    /** « Rouvrir la carte » vient d'être touché : le bouton se tait [ROUVERTE_MS] le temps que le téléphone reprenne. */
    fun rouvre(maintenant: Long) { rouvertA = maintenant }

    /** Stop (ou l'arrivée du mode dégradé) : plus de destination. */
    fun arrete() { enCours = null; refuseA = null }

    /** La destination en cours (pour Waze, pour l'en-tête des itinéraires), ou nul. */
    fun destination(): DestinationTrame? = enCours?.destination
    fun nomDestination(): String? = enCours?.nom

    fun fraiche(maintenant: Long): Boolean = trame != null && maintenant - recueA < Mots.FRAICHEUR_MS

    /** Guidé par le téléphone, à l'instant (trame fraîche, `guide` vrai, un virage). */
    fun guide(maintenant: Long): Boolean = fraiche(maintenant) && trame!!.guide && trame!!.virage != null

    /** La vue du moment. À appeler à chaque trame et au moins toutes les 2 s (le silence est une nouvelle). */
    fun vue(a: Ambiance): VueGuidage {
        compte(a)
        val v = vueSansTrame(a)
        // L'estime garde ce que la colonne voudrait relayer : le mode dégradé (GPS de l'autoradio) peut partir, et passe devant.
        estimee(a)?.let { return it.copy(relaisVoulu = v.relaisVoulu, bandeauRetour = v.bandeauRetour) }
        // Hors guidage aussi, la trame fraîche nourrit le milieu (un radar, une offre d'itinéraires).
        return if (v.trame == null && v.etat != EtatColonne.VehiculeSeul && fraiche(a.maintenant)) v.copy(trame = trame, trameRecueA = recueA) else v
    }

    /** Le chemin fait à la vitesse OBD depuis la dernière vue (une même heure n'est comptée qu'une fois ; 3 s au plus d'un coup). */
    private fun compte(a: Ambiance) {
        val dt = a.maintenant - compteA
        if (dt <= 0) return
        (a.vitesseObdKmh ?: a.vitesseGpsKmh)?.let { parcouru += it.coerceAtLeast(0.0) / 3.6 * minOf(dt, COMPTE_MAX_MS) / 1000.0 }
        compteA = a.maintenant
    }

    /**
     * Le tunnel : le téléphone, dans la voiture, ne joint plus le site (hors ligne, ou sa trame a vieilli) alors qu'il
     * guidait. Sa dernière trame continue, avancée du chemin fait à la vitesse OBD, 15 min au plus. Le mode dégradé de
     * l'autoradio (son GPS) passe devant quand il guide.
     */
    private fun estimee(a: Ambiance): VueGuidage? {
        val t = trame ?: return null
        val now = a.maintenant
        if (!a.appaire || !a.telephonePresent || !a.gpsMuet || a.vitesseObdKmh == null || a.relais is EtatRelais.Guide) return null
        if (!t.guide || t.virage == null || now - recueA > ESTIME_MAX_MS) return null
        // En ligne, elle prend la suite de la frise, qui ne prolonge que 12 s (pas de saut entre les deux).
        if (a.lien != Lien.HorsLigne && now - recueA < ESTIME_EN_LIGNE_MS) return null
        if (arriveA != null) return null
        // Au-delà du dernier virage connu, on ne sait plus où va la route : rien n'est deviné.
        if (TrameVieillie.depassee(t, parcouru)) return null
        val g = TrameVieillie.avance(t, parcouru)
        return VueGuidage(
            etat = EtatColonne.Degrade,
            titre = "guidage",
            virage = virage(g, true, null),
            arrivee = arrivee(g, enCours?.nom),
            etape = g.reste?.etape?.let { VueEtape(it.nom, Mots.heure(it.arrivee, fuseau)) },
            plaque = plaque(null, a.adresse),
            limite = t.route?.limite,
            degrade = VueDegrade("position estimée", "vitesse OBD", "sans GPS ni réseau : la position suit l'itinéraire"),
            frise = true,
            boutonsGps = a.lien == Lien.EnLigne,
            trame = g,
            trameRecueA = now,
            estimee = true,
        )
    }

    private fun vueSansTrame(a: Ambiance): VueGuidage {
        val relaisGuide = a.relais as? EtatRelais.Guide
        if (!a.appaire || (a.lien == Lien.HorsLigne && relaisGuide == null)) {
            // Hors ligne : rien ne vient, de personne ; le silence n'est pas jugé, le mode dégradé pas lancé.
            return VueGuidage(EtatColonne.VehiculeSeul, "", boutonsGps = false)
        }
        val now = a.maintenant
        val frais = fraiche(now)
        val t = trame.takeIf { frais }
        val guideT = t?.takeIf { it.guide && it.virage != null }
        val e = enCours
        val limite = t?.route?.limite
        val meteo = t?.meteoArrivee?.let { VueMeteo(it.temp, it.texte, it.condition) }

        // Le téléphone s'est tu en plein guidage (ou hors ligne pendant que l'autoradio guide déjà).
        val silencieux = (!frais && trame?.guide == true) || (relaisGuide != null && a.lien == Lien.HorsLigne)
        var g = guideT
        var degrade = false
        var relaisVoulu: DestinationTrame? = null
        if (silencieux && e != null) {
            // Coupure courte de notre lien : on attend son retour plutôt que de partir en mode dégradé (déjà parti, il continue).
            relaisVoulu = e.destination.takeIf { a.relaisPermis && (!a.lienCoupe || relaisGuide != null) }
            if (relaisGuide != null && relaisVoulu != null) { g = relaisGuide.trame; degrade = true }
        }
        if (guideT != null) rouvertA = null
        val rouvert = rouvertA
        val enAttente = rouvert != null && now - rouvert < ROUVERTE_MS
        if (guideT != null && etaitDegrade) {
            retourA = now
            retourVers = e?.nom?.takeIf { it != "destination" }.orEmpty()
        }
        etaitDegrade = degrade
        val bandeau = retourA?.takeIf { now - it < RETOUR_MS }?.let {
            "✓ téléphone connecté · sa carte reprend le guidage" + if (retourVers.isNotEmpty()) " vers $retourVers" else ""
        }

        arriveA?.let { quand ->
            val encore = guideT == null || Pictos.estArrivee(guideT.virage!!.picto)
            if (!degrade && encore && now - quand < ARRIVEE_TENUE_MS) {
                return VueGuidage(EtatColonne.Arrivee, "guidage", arrive = arriveTexte, limite = limite, meteoArrivee = meteo, bandeauRetour = bandeau)
            }
        }

        if (g != null) {
            val plaque = plaque(if (degrade) null else t?.route?.rue, a.adresse)
            return VueGuidage(
                etat = if (degrade) EtatColonne.Degrade else EtatColonne.Guide,
                titre = "guidage",
                virage = virage(g, degrade, a.jonction.takeIf { !degrade }).let { if (degrade) it else vif(it, a) },
                arrivee = arrivee(g, e?.nom),
                etape = g.reste?.etape?.let { VueEtape(it.nom, Mots.heure(it.arrivee, fuseau)) },
                plaque = plaque,
                limite = if (degrade) g.route?.limite else limite,
                meteoArrivee = if (degrade) null else meteo,
                degrade = if (degrade) VueDegrade("mode dégradé", "GPS de l'autoradio", "annonces un peu plus tôt, distances arrondies") else null,
                bandeauRetour = bandeau,
                frise = true,
                waze = degrade,
                rouvrir = degrade && a.telephonePresent && !a.lienCoupe && !enAttente,
                relaisVoulu = relaisVoulu,
                trame = g,
                trameRecueA = if (degrade) now else recueA,
            )
        }

        val absent = !a.telephonePresent
        val parti = absent || silencieux
        if (parti && e != null) {
            val raison = when {
                a.lienCoupe && relaisVoulu == null -> LIEN_COUPE
                a.relais == EtatRelais.Calcule && relaisVoulu != null -> "L'autoradio calcule l'itinéraire pour reprendre le guidage…"
                absent -> "Le téléphone n'est plus connecté en Bluetooth : sa carte ne guide plus."
                enAttente -> ROUVERTE_ATTENTE
                rouvert != null -> ROUVERTE_RIEN
                else -> "La carte du téléphone ne répond plus (appli fermée, écran éteint, batterie…)."
            }
            val vers = "Vers " + (e.nom?.takeIf { it.isNotBlank() && it != "destination" } ?: "votre destination")
            return VueGuidage(EtatColonne.Interrompu, "guidage interrompu", interrompu = VueInterrompu(vers, raison, "⇣ téléphone à connecter en Bluetooth : le guidage reprend"),
                limite = limite, waze = true, rouvrir = !absent && !a.lienCoupe && !enAttente, relaisVoulu = relaisVoulu, bandeauRetour = bandeau)
        }
        if (parti) {
            return VueGuidage(EtatColonne.SurLaRoute, "sur la route", surLaRoute = surLaRoute(a.adresse), limite = limite, bandeauRetour = bandeau)
        }

        // Une destination choisie ici, et pas de guidage en retour : dit, pas tu. Rien tant que le téléphone, vivant,
        // montre qu'il l'a reçue (il la renvoie, ou il propose ses itinéraires).
        var attente: String? = null
        if (e != null) {
            val recue = t != null && (t.destination != null || t.itineraires != null)
            if (!recue && (refuseA != null || now - e.depuis > ATTENTE_MS)) {
                attente = "Destination : " + (e.nom ?: "") + " — " + if (refuseA != null) ATTENTE_REFUS else ATTENTE_NE_REPOND_PAS
            }
        }
        return VueGuidage(EtatColonne.SansItineraire, "où allons-nous ?", attente = attente, limite = limite, meteoArrivee = meteo, bandeauRetour = bandeau)
    }

    private fun virage(g: TrameGuidage, degrade: Boolean, jx: JonctionAffichee?): VueVirage {
        val v = g.virage!!
        val suivant = jx?.jonction?.suivant
        if (suivant != null) {
            // La vue de jonction est au milieu : la colonne dit ce qui vient après, jusqu'à ce que la voiture soit passée.
            val modele = jx.jonction.modele
            val apres = when {
                modele == "rond_point" -> "après le rond-point"
                modele.startsWith("sortie") || modele.startsWith("echangeur") -> "après la sortie"
                modele == "bifurcation" -> "après la bifurcation"
                JonctionModele.planDessus(modele) -> "après le carrefour"
                else -> "ensuite"
            }
            return VueVirage(suivant.picto, Mots.metres(maxOf(0.0, jx.m) + suivant.m), false, "$apres · ${suivant.texte}", "", "", "", emptyList(), "",
                emptyList(), null, false, true, metres = (maxOf(0.0, jx.m) + suivant.m).toInt())
        }
        var puis = v.puis.orEmpty()
        if (puis.isNotEmpty()) {
            if (!puis.startsWith("puis ")) puis = "puis " + Mots.minuscule(puis)
            if (v.puisM != null && " · " !in puis) puis += " · " + Mots.metres(v.puisM!!.toDouble())
        } else if (degrade && !v.continuez) puis = v.rue.orEmpty()
        return VueVirage(
            picto = v.picto, distance = Mots.metres(v.m.toDouble()), approx = degrade, texte = v.texte, puis = puis, rue = v.rue.orEmpty(),
            direction = v.direction?.let { if (it.startsWith("direction ")) it else "direction $it" }.orEmpty(), numeros = v.numeros, sortie = v.sortie.orEmpty(),
            voies = JonctionModele.voies(v.voies), voiesM = v.voiesM, continuez = v.continuez, apresJonction = false,
            rang = v.rang, angle = v.angle, puisPicto = if (puis.startsWith("puis ")) v.puisPicto.orEmpty() else "", metres = v.m,
        )
    }

    /** Le virage du téléphone, avec sa distance avancée à la vitesse de la voiture : le décompte ne s'arrête pas entre deux trames. */
    private fun vif(v: VueVirage, a: Ambiance): VueVirage {
        val kmh = (a.vitesseObdKmh ?: a.vitesseGpsKmh)?.takeIf { it.isFinite() } ?: return v
        return v.copy(metresVifs = v.metres?.let { it - parcouru }, vitesse = kmh.coerceAtLeast(0.0) / 3.6)
    }

    private fun arrivee(g: TrameGuidage, nom: String?): VueArrivee? {
        val r = g.reste ?: return null
        val bouchons = r.bouchonsMin ?: 0
        val dest = (g.destination?.nom ?: nom)?.takeIf { it.isNotBlank() && it != "destination" } ?: "—"
        return VueArrivee(Mots.heure(r.arrivee, fuseau), Mots.metres(r.m.toDouble()), Mots.minutes(r.s.toDouble()), bouchons,
            if (bouchons > 0) "+$bouchons min" else "fluide", bouchons <= 0, dest)
    }

    /** La rue vient du téléphone (trame fraîche), sinon de l'adresse de l'autoradio ; la ville, de cette adresse. */
    private fun plaque(rueTelephone: String?, adresse: AdresseVoiture?): VuePlaque? {
        val rue = rueTelephone?.takeIf { it.isNotBlank() } ?: adresse?.rue.orEmpty()
        return if (rue.isBlank()) null else VuePlaque(rue, adresse?.ville.orEmpty())
    }

    private fun surLaRoute(a: AdresseVoiture?): VueSurLaRoute {
        val rue = a?.rue.orEmpty()
        if (rue.isBlank()) return VueSurLaRoute("Position inconnue", "")
        val numero = a!!.numero.takeIf { it.isNotBlank() && !rue.first().isDigit() }?.let { "$it " }.orEmpty()
        return VueSurLaRoute(numero + rue, listOf(a.codePostal, a.ville).filter { it.isNotBlank() }.joinToString(" "))
    }

    companion object {
        const val PICTO_ARRIVEE = Pictos.ARRIVEE
        /** À moins de 40 m, sans virage devant : arrivé. */
        const val ARRIVEE_M = 40
        /** L'arrivée reste montrée 8 s (ajout : l'original retombait tout de suite sur « Où allons-nous ? »). */
        const val ARRIVEE_TENUE_MS = 8_000L
        /** L'estime du tunnel s'arrête 15 min après la dernière trame. */
        const val ESTIME_MAX_MS = 15 * 60_000L
        /** Une trame en retard de plus que cela : c'est l'heure du téléphone qui a changé. */
        const val RETARD_MAX_MS = 3_000L
        const val COMPTE_MAX_MS = 3_000L
        const val ESTIME_EN_LIGNE_MS = (Frise.PROLONGE_S * 1000).toLong()
        /** Une destination posée ici, sans guidage en retour : dit au bout de 6 s. */
        const val ATTENTE_MS = 6_000L
        /** Le bandeau du retour du téléphone. */
        const val RETOUR_MS = 6_000L
        const val LIEN_COUPE = "La connexion à Igor est coupée : le guidage reprend dès son retour."
        const val ATTENTE_REFUS = "itinéraire refusé par le téléphone : « Télécommande de l'autoradio » et « Je monte en voiture » à allumer dans Igor, sur le téléphone."
        /** Après « Rouvrir la carte » : 30 s pour que le téléphone renvoie son guidage. */
        const val ROUVERTE_MS = 30_000L
        const val ROUVERTE_ATTENTE = "Carte du téléphone rouverte : en attente de son guidage…"
        /** Cause non prouvée (18 décembre) : le téléphone n'envoie rien tant qu'il ne se croit pas dans la voiture. */
        const val ROUVERTE_RIEN = "Carte rouverte, mais rien ne revient du téléphone : est-il connecté au Bluetooth de la voiture ?"
        const val ATTENTE_NE_REPOND_PAS = "la carte du téléphone ne répond pas : ouvrez Igor sur le téléphone."
    }
}
