package work.igor.telephone.voiture

import work.igor.commun.ButtonAction
import work.igor.commun.ButtonSpec
import work.igor.commun.LinkStatus
import work.igor.commun.MediaCommand
import work.igor.commun.PhoneState
import work.igor.voiture.android.Adaptateur
import work.igor.voiture.android.Lien
import work.igor.voiture.android.Niveaux
import work.igor.voiture.ecrans.AdaptateurVu
import work.igor.voiture.ecrans.CarnetVu
import work.igor.voiture.ecrans.ChampMoteur
import work.igor.voiture.ecrans.ChiffresMoteur
import work.igor.voiture.ecrans.CodeIgnore
import work.igor.voiture.ecrans.CommandeMusique
import work.igor.voiture.ecrans.DernierTrajetVu
import work.igor.voiture.ecrans.EcheanceVue
import work.igor.voiture.ecrans.EtatLien
import work.igor.voiture.ecrans.GenreApplication
import work.igor.voiture.ecrans.GesteCarnet
import work.igor.voiture.ecrans.MesureReglee
import work.igor.voiture.ecrans.MoisVu
import work.igor.voiture.ecrans.MoteurUsine
import work.igor.voiture.ecrans.MusiqueVue
import work.igor.voiture.ecrans.PleinVu
import work.igor.voiture.ecrans.Regles
import work.igor.voiture.ecrans.TelephoneVu
import work.igor.voiture.envoi.Carnet
import work.igor.voiture.envoi.EtatEcheance
import work.igor.voiture.envoi.Meteo
import work.igor.voiture.envoi.Vehicule
import work.igor.voiture.obd.ObdProtocol
import work.igor.voiture.obd.PidRegistry
import work.igor.voiture.trajet.KmVu
import kotlin.math.abs
import kotlin.math.roundToInt
import work.igor.voiture.ecrans.EtatEcheance as EtatVu

/*
 * L'assemblage de l'autoradio (plan 7, § 5), sa partie sans Android : ce que l'application garde (lots A1 à A4), mis
 * dans la forme que les écrans lisent (lot A5). Rien ici ne lit le réseau ni l'heure : tout est donné, tout est essayé
 * (ConversionsTest).
 */
/** Où va une commande de musique. */
enum class CibleMusique { Locale, Telephone, Aucune }

object Conversions {
    /** La commande va à la musique montrée (`Regles.musique`) : celle de l'autoradio, sinon celle du téléphone (appairé). */
    fun cibleMusique(locale: MusiqueVue?, telephone: MusiqueVue?, appaire: Boolean): CibleMusique {
        val montree = Regles.musique(locale, telephone)
        return when {
            locale != null && montree === locale -> CibleMusique.Locale
            appaire -> CibleMusique.Telephone
            else -> CibleMusique.Aucune
        }
    }

    /**
     * Le lanceur d'origine parmi les écrans d'accueil d'Android ([candidats] : paquet et activité) : ni Igor ([nous]),
     * ni l'écran de secours des réglages d'Android (`FallbackHome`, qui ne lance rien) ; null s'il n'y en a pas.
     */
    fun ancienAccueil(candidats: List<Pair<String, String>>, nous: String): Pair<String, String>? =
        candidats.firstOrNull { (paquet, activite) -> paquet != nous && !activite.endsWith(".FallbackHome") }

    /** « Bientôt » à 1 000 km, comme le site (site/voiture-carnet.ts). */
    private const val BIENTOT_KM = 1000

    /**
     * Le carnet reçu du site, pour les écrans ; [recu] : l'heure de l'appareil quand la copie est arrivée. [km] : le
     * kilométrage vivant (KmVivant) : il remplace celui du carnet, et chaque « reste N km » baisse de ce qui a été
     * roulé depuis la lecture (l'état d'une échéance peut alors s'aggraver, jamais s'améliorer).
     */
    fun carnet(c: Carnet, recu: Long, km: KmVu? = null): CarnetVu = CarnetVu(
        a = recu,
        km = (km?.km ?: c.km)?.roundToInt(),
        echeances = c.echeances.map {
            val reste = it.resteKm?.let { r -> r - (km?.depuisLecture ?: 0.0) }?.roundToInt()
            val etat = when (it.etat) {
                EtatEcheance.Ok -> EtatVu.Ok
                EtatEcheance.Bientot -> EtatVu.Bientot
                EtatEcheance.Depasse -> EtatVu.Depasse
            }
            val parKm = when {
                reste == null -> EtatVu.Ok
                reste < 0 -> EtatVu.Depasse
                reste <= BIENTOT_KM -> EtatVu.Bientot
                else -> EtatVu.Ok
            }
            EcheanceVue(it.nom, reste, it.resteJours?.roundToInt(), maxOf(etat, parKm))
        },
        moisEur = c.carburant.moisEur,
        // Une ligne sans montant, un plein sans date, un trajet sans heure de fin : rien à dessiner, rien d'inventé
        mois = c.carburant.mois.mapNotNull { m -> m.eur?.let { MoisVu(m.mois, it) } },
        pleins = c.carburant.pleins.mapNotNull { p -> p.date?.let { PleinVu(it, p.litres, p.eur) } },
        dernierTrajet = c.dernierTrajet?.let { t -> t.fin?.let { DernierTrajetVu(it, t.distanceKm, t.dureeMin?.roundToInt(), t.litres, t.eur) } },
        gestes = c.gestes.mapNotNull { g -> GesteCarnet.entries.firstOrNull { it.mot == g.mot } },
        recalage = c.recalage,
        kmVoiture = km?.voiture == true,
        plein = c.plein,
        roule = (km?.depuisLecture ?: 0.0).roundToInt().coerceAtLeast(0),
        recalageEnAttente = km?.recalageEnAttente,
    )

    /** Au-delà, la météo gardée avec le carnet n'est plus montrée : elle ne dit plus le temps qu'il fait. */
    const val METEO_MAX_MS = 30 * 60_000L

    /**
     * La météo du bandeau : « 12 °C · couvert », suivie de « · pluie vers 15 h » quand le site l'annonce (le bandeau
     * retire cette suite si la place manque). [recu] : l'heure de l'appareil quand le carnet est arrivé. null : rien
     * à montrer (pas de météo, ni température ni condition connue, ou copie de plus de [METEO_MAX_MS]).
     */
    fun meteo(m: Meteo?, recu: Long, maintenant: Long): String? {
        if (m == null || abs(maintenant - recu) > METEO_MAX_MS) return null
        val present = listOfNotNull(m.temp?.let { "$it °C" }, motMeteo(m.condition))
        if (present.isEmpty()) return null
        return (present + listOfNotNull(m.bientot.trim().ifEmpty { null })).joinToString(" · ")
    }

    /** La condition de Home Assistant, en français ; null si elle n'est pas connue (la température est alors montrée seule). */
    fun motMeteo(condition: String?): String? = when (condition) {
        "clear-night" -> "dégagé"
        "sunny" -> "ensoleillé"
        "partlycloudy" -> "éclaircies"
        "cloudy" -> "couvert"
        "fog" -> "brouillard"
        "rainy" -> "pluie"
        "pouring" -> "forte pluie"
        "snowy" -> "neige"
        "snowy-rainy" -> "pluie et neige"
        "lightning", "lightning-rainy" -> "orage"
        "windy" -> "vent"
        "hail" -> "grêle"
        else -> null
    }

    /** Le nom de la voiture dans le bandeau : celui que le site donne, sinon celui réglé sur l'appareil ([regle]). */
    fun vehicule(v: Vehicule?, regle: String): String = v?.nom?.takeIf { it.isNotBlank() } ?: regle

    /** Les chiffres d'usine du moteur, seulement si le site donne les quatre : rien n'est estimé avec un chiffre deviné. */
    fun moteur(v: Vehicule?): MoteurUsine? = ChiffresMoteur.fusion(emptyMap(), chiffresIgor(v))

    /** Les chiffres d'usine du carnet, champ par champ (ceux hors bornes sont laissés) : ils ne remplissent que les champs vides de l'autoradio. */
    fun chiffresIgor(v: Vehicule?): Map<ChampMoteur, Int> {
        if (v == null) return emptyMap()
        return listOf(ChampMoteur.Chevaux to v.chevaux, ChampMoteur.RegimePuissance to v.regimePuissance, ChampMoteur.Couple to v.coupleNm, ChampMoteur.RegimeCouple to v.regimeCouple)
            .mapNotNull { (c, n) -> n?.takeIf(c::valide)?.let { c to it } }.toMap()
    }

    /** Les chiffres réglés sur l'autoradio, gardés champ par champ (`usine.<champ>`) ; un texte abîmé ou hors bornes est laissé. */
    fun chiffresLocaux(lit: (String) -> String?): Map<ChampMoteur, Int> =
        ChampMoteur.entries.mapNotNull { c -> lit(cleChiffre(c))?.toIntOrNull()?.takeIf(c::valide)?.let { c to it } }.toMap()

    fun cleChiffre(c: ChampMoteur): String = "usine." + c.name

    /**
     * Le téléphone du propriétaire, d'après ce que le site pousse à l'autoradio (`event: telephone` : l'appel, la
     * musique et, si le téléphone les lit dans la voiture, les messages). Le site ne le pousse que pour un téléphone qui
     * répond : il est dit « relié », sauf [present] faux (état « absent » reçu, ou plus de nouvelles depuis
     * [work.igor.commun.CarReport.SILENCE_MS]). La carte ne montre des messages que le nombre et « qui · application » du plus
     * récent, jamais le texte (dit à voix haute seulement). [lectureAuto] : le réglage de l'autoradio.
     */
    fun telephone(s: PhoneState?, lectureAuto: Boolean = false, present: Boolean = s?.absent == false): TelephoneVu? {
        if (s == null) return null
        // Sorti de la voiture (ou muet trop longtemps) : « absent », rien de ce qu'il disait ne reste à l'écran.
        if (!present) return TelephoneVu(present = false, messages = 0, dernierMessage = null, lectureAuto = lectureAuto, musique = null)
        val m = s.media
        val musique = if (m.app == null && m.title == null && m.artist == null && !m.playing) null else MusiqueVue(m.app, m.title, m.artist, m.playing)
        val dernier = s.messages?.liste?.maxByOrNull { it.a }?.let(work.igor.voiture.ecrans.messages.MotsMessage::carte)
        return TelephoneVu(present = true, messages = s.messages?.nonLus ?: 0, dernierMessage = dernier, lectureAuto = lectureAuto, musique = musique, socle = s.socle)
    }

    /**
     * Le lien avec le site. [joint] : le dernier envoi de la voiture a-t-il atteint le site (null : aucun essai) ; il
     * compte même sans la connexion permanente, et un échec l'emporte sur un flux qui se croit encore ouvert.
     */
    fun lien(appaire: Boolean, connexion: LinkStatus, joint: Boolean?): EtatLien = when {
        !appaire -> EtatLien.NonAppaire
        joint == false -> EtatLien.HorsLigne
        joint == true || connexion == LinkStatus.Connected -> EtatLien.EnDirect
        else -> EtatLien.HorsLigne
    }

    /** Le protocole gardé (nom de `ObdProtocol`) → son numéro ELM327 ; null : automatique (ou nom inconnu). */
    fun numeroProtocole(nom: String?): Int? = protocole(nom)?.takeIf { it != ObdProtocol.AUTO }?.code?.toIntOrNull()

    /** Un numéro ELM327 → le nom à garder ; null s'il n'est pas de la liste. */
    fun nomProtocole(numero: Int): String? = ObdProtocol.entries.firstOrNull { it != ObdProtocol.AUTO && it.code == numero.toString() }?.name

    fun protocole(nom: String?): ObdProtocol? = ObdProtocol.entries.firstOrNull { it.name == nom }

    /** Les mesures que la voiture connaît, avec leur nom et leur cadence. */
    fun mesures(connues: Set<Int>, rapides: Set<Int>): List<MesureReglee> = connues.sorted().map { pid ->
        val d = PidRegistry.getOrUnknown(pid)
        MesureReglee(pid, d.name, d.unit, pid in rapides)
    }

    private val CODE = Regex("^[PCBU][0-9A-F]{4}$")
    private const val IGNORES_MAX = 60

    fun codeValide(code: String): Boolean = CODE.matches(code)

    /** Les codes ignorés, gardés « CODE:heure,CODE:,… » ; ce qui n'a pas la forme d'un code est jeté. */
    fun ignores(brut: String?): List<CodeIgnore> = brut.orEmpty().split(",").mapNotNull { e ->
        val code = e.substringBefore(':')
        if (!codeValide(code)) null else CodeIgnore(code, e.substringAfter(':', "").toLongOrNull())
    }.distinctBy { it.code }.take(IGNORES_MAX)

    fun ecritIgnores(l: List<CodeIgnore>): String? = l.takeIf { it.isNotEmpty() }?.joinToString(",") { "${it.code}:${it.depuis ?: ""}" }

    /** Ignore un code (sa date reste s'il l'était déjà) ou cesse de l'ignorer. */
    fun ignore(l: List<CodeIgnore>, code: String, ignore: Boolean, maintenant: Long): List<CodeIgnore> = when {
        !ignore -> l.filter { it.code != code }
        !codeValide(code) || l.any { it.code == code } -> l
        else -> (l + CodeIgnore(code, maintenant)).takeLast(IGNORES_MAX)
    }

    fun commande(c: CommandeMusique): MediaCommand = when (c) {
        CommandeMusique.Precedent -> MediaCommand.Previous
        CommandeMusique.LecturePause -> MediaCommand.Toggle
        CommandeMusique.Suivant -> MediaCommand.Next
    }

    /**
     * Les adaptateurs à montrer. L'identifiant d'une ligne est son adresse Bluetooth : il ne quitte pas l'application
     * (il revient par le geste « choisir »), et ni le nom ni le détail ne la montrent.
     */
    fun adaptateurs(connus: List<Adaptateur>, choisi: Adaptateur?): List<AdaptateurVu> {
        val tous = if (choisi != null && connus.none { it.adresse == choisi.adresse }) connus + choisi else connus
        return tous.distinctBy { it.adresse }.map { a ->
            val genre = if (a.ble || a.lien == Lien.BLE) "BLE" else "classique"
            AdaptateurVu(a.adresse, a.nom?.takeIf { it.isNotBlank() } ?: "Appareil sans nom", "${if (a.associe) "associé" else "trouvé"} · $genre", a.adresse == choisi?.adresse)
        }
    }

    /** Les catégories qu'Android donne aux applications (`ApplicationInfo.category`). */
    const val CATEGORIE_AUDIO = 1
    const val CATEGORIE_VIDEO = 2
    const val CATEGORIE_CARTES = 6

    /**
     * Cette application a-t-elle besoin d'Internet (l'avertissement avant de quitter le tunnel) ? Celles de l'autoradio
     * lui-même (réglages, son, radio, véhicule) demandent souvent la permission sans s'en servir.
     */
    fun internet(permission: Boolean, systeme: Boolean, genre: GenreApplication): Boolean = permission && when (genre) {
        GenreApplication.Navigation, GenreApplication.Video, GenreApplication.Navigateur, GenreApplication.Boutique -> true
        GenreApplication.Reglages, GenreApplication.Vehicule, GenreApplication.Radio, GenreApplication.Son -> false
        else -> !systeme
    }

    /** Le pictogramme d'une application : d'après sa catégorie d'Android, sinon quelques mots de son nom ; jamais un logo. */
    fun genre(categorie: Int, paquet: String, nom: String): GenreApplication {
        val mots = "$paquet $nom".lowercase()
        fun a(vararg m: String) = m.any { it in mots }
        return when {
            categorie == CATEGORIE_CARTES || a("navigation", "maps", "gps", "cartes") -> GenreApplication.Navigation
            a("radio") -> GenreApplication.Radio
            categorie == CATEGORIE_AUDIO || a("music", "musique", "audio") -> GenreApplication.Musique
            categorie == CATEGORIE_VIDEO || a("video", "vidéo") -> GenreApplication.Video
            a("settings", "paramètres", "réglages") -> GenreApplication.Reglages
            a("equalizer", "égaliseur", "dsp") -> GenreApplication.Son
            a("browser", "navigateur") -> GenreApplication.Navigateur
            a("store", "market", "boutique") -> GenreApplication.Boutique
            a("vehicle", "véhicule", "canbus") -> GenreApplication.Vehicule
            else -> GenreApplication.Autre
        }
    }

    /** Les échéances du carnet, pour Igor sur la route (« vidange dans 800 km »). */
    fun echeancesIgor(c: work.igor.voiture.ecrans.CarnetVu?): List<work.igor.voiture.igor.EcheanceIgor> =
        c?.echeances.orEmpty().map { work.igor.voiture.igor.EcheanceIgor(it.nom, it.resteKm?.toDouble(), it.resteJours?.toDouble()) }

    /** Le prix du litre du dernier plein dont on connaît les litres et le montant ; null : aucun. */
    fun prixLitre(c: work.igor.voiture.ecrans.CarnetVu?): Double? = c?.pleins.orEmpty()
        .filter { (it.litres ?: 0.0) > 0.0 && (it.eur ?: 0.0) > 0.0 }
        .maxByOrNull { it.date }
        ?.let { it.eur!! / it.litres!! }
}

/**
 * Les permissions à demander depuis l'écran, d'après le niveau réel d'Android (`Build.VERSION.SDK_INT`) : un autoradio
 * qui affiche « Android 13 » est souvent un Android 10 ou 11, où le Bluetooth est accordé à l'installation.
 */
object Permissions {
    private const val LOCALISATION = "android.permission.ACCESS_FINE_LOCATION"

    /** Pour lire la voiture : rien avant Android 12. */
    fun lecture(sdk: Int): List<String> = Niveaux.permissionsBluetooth(sdk)

    /** Pour chercher un adaptateur : avant Android 12, la recherche Bluetooth exige la localisation. */
    fun recherche(sdk: Int): List<String> = if (sdk >= Niveaux.S) Niveaux.permissionsBluetooth(sdk) else listOf(LOCALISATION)

    fun manquantes(voulues: List<String>, accordee: (String) -> Boolean): List<String> = voulues.filterNot(accordee)
}

/** Les tuiles du tableau que l'application ouvre elle-même au lieu d'aller sur le site. */
object Tuiles {
    private const val ICONE_MAJ = "mdi:update"

    /** La tuile « Mises à jour » du tableau Système (son icône la désigne) ouvre l'écran natif, si cet appareil y a droit. */
    fun ouvreMaj(b: ButtonSpec, permis: Boolean): Boolean = permis && b.action == ButtonAction.Elsewhere && b.icon == ICONE_MAJ

    private const val ICONE_FILS = "mdi:message-text"

    /** Le bouton « Discussions » d'un tableau (son icône le désigne) ouvre les fils d'Igor (lot T du cœur). */
    fun ouvreFils(b: ButtonSpec): Boolean = b.action == ButtonAction.Elsewhere && b.icon == ICONE_FILS
}
