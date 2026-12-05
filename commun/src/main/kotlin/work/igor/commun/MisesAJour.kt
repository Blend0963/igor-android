package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

/*
 * « Mises à jour » (plan 7, § 1.3, lot A6) : le client de l'écran, construit sur la porte signée (Porte.kt), hors de
 * SiteClient. Trois parties : [ClientMaj] (les appels), [MajWire] (décodage strict : listes fermées, bornes, lien de
 * l'APK au préfixe fixe, https seulement) et [MajRegles] (suivi, « tout installer », phrases). Rien d'Android ici.
 *
 * Calé sur le site réel (site/app-maj.ts, maj-igor.ts, maj-maison.ts). Rien de ce que le site rend n'est montré tel
 * quel : un mot hors liste fait refuser la réponse, un texte est nettoyé et borné, un lien qui n'est pas celui prévu
 * est oublié. Les jetons de confirmation ne figurent dans aucun message ni aucun toString.
 *
 * Droit : rôle d'appareil administrateur et appareil confirmé ; sinon le site répond 403 `not allowed`.
 * Refus : une SiteException, dont `status` est le statut du site et `error` son mot (liste fermée du § 1.3).
 */

/** Les mots fermés du § 1.3 : tout autre mot reçu est refusé au décodage. */
object MajMots {
    val PHASES = setOf("repos", "demandee", "telechargement", "redemarrage", "verification", "retour", "fait", "echec", "panne")
    val CODES = setOf("ok", "deja-a-jour", "plus-ancienne", "version-changee", "version-illisible", "image-absente", "trop-tot",
        "disque", "intervention", "sante", "retour-fait", "retour-echoue", "interrompue")
    val SERVICES = setOf("pret", "absent", "ancien")
    val RETOURS = setOf("aucun", "fait", "echoue")
    val GENRES = setOf("coeur", "systeme", "superviseur", "module", "integration", "appareil", "autre")
    val VERSION = Regex("^[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,4}$")
    /** Le seul début d'adresse accepté pour la page de téléchargement de l'APK. */
    const val LIEN_APK = "https://github.com/Blend0963/igor-android/releases/tag/v"
}

/** `GET /site/app/maj` : l'écran entier. [application] : null quand la publication est inconnue. */
data class MajTout(val a: Long, val igor: MajIgor, val application: MajApplication?, val maison: MajMaisonResume)

/** Le bloc `igor` (aussi rendu seul par `GET /site/app/maj/igor/etat`). [disponible], [etat] : null quand ils sont inconnus. */
data class MajIgor(
    val installee: String?, val disponible: String?, val verifieeA: Long?, val aJour: Boolean,
    /** [MajMots.SERVICES]. */
    val service: String,
    val etat: MajEtat?,
    /** 10 lignes au plus. */
    val journal: List<MajLigneJournal>,
)

/** La dernière mise à jour d'Igor, ou celle en cours : [phase] de [MajMots.PHASES], [code] de [MajMots.CODES], [retour] de [MajMots.RETOURS]. */
data class MajEtat(val id: String, val phase: String, val code: String, val de: String?, val vers: String?, val depuis: Long, val retour: String)

data class MajLigneJournal(val a: Long, val code: String, val de: String?, val vers: String?, val par: String?)

/** Le dernier APK publié ; [lien] : sous [MajMots.LIEN_APK] seulement, sinon null. */
data class MajApplication(val disponible: String, val publieeA: Long?, val lien: String?)

data class MajMaisonResume(val joignable: Boolean, val disponibles: Int, val enCours: Int)

/** `POST /site/app/maj/igor/preparer` : ce qui serait installé, et le jeton à usage unique (120 s, lié à l'appareil et à [vers]). */
data class PretIgor(val jeton: String, val de: String, val vers: String, val expireDansS: Int) {
    override fun toString() = "PretIgor($de → $vers, jeton masqué)"
}

/** `POST /site/app/maj/igor/lancer` (202) : l'identifiant à suivre dans l'état. */
data class LanceIgor(val id: String, val vers: String)

/** Une mise à jour de Home Assistant (`GET /site/app/maj/maison`) ; [genre] de [MajMots.GENRES] ; [lien] : https seulement, sinon null. */
data class MajMaison(
    val id: String, val nom: String, val genre: String, val installee: String?, val nouvelle: String?,
    val enCours: Boolean, val progression: Int?, val resume: String?, val lien: String?,
    val installable: Boolean, val sauvegarde: Boolean, val redemarre: Boolean, val notes: Boolean, val ignoree: Boolean,
)

/** Une ligne de la confirmation, dans l'ordre où le site installera. */
data class LigneMaison(val id: String, val nom: String, val installee: String?, val nouvelle: String?, val sauvegarde: Boolean, val redemarre: Boolean)

data class RefusMaison(val id: String, val raison: String)

/** `POST /site/app/maj/maison/preparer` : la feuille de confirmation montre exactement [lignes]. */
data class PretMaison(val jeton: String, val expireDansS: Int, val lignes: List<LigneMaison>, val refusees: List<RefusMaison>) {
    override fun toString() = "PretMaison(lignes=$lignes, refusees=$refusees, jeton masqué)"
}

/** `GET /site/app/maj/maison` en entier : les lignes, et le nombre d'éléments suivis qui n'ont rien à installer. */
data class MajMaisonVue(val a: Long, val aJour: Int, val lignes: List<MajMaison>)

/** `POST /site/app/maj/maison/installer` (202). */
data class LanceMaison(val lancees: List<String>, val refusees: List<RefusMaison>)

class ClientMaj(private val porte: Porte) {
    /** `GET /site/app/maj`. 404 : site trop ancien. */
    suspend fun tout(): MajTout = MajWire.tout(appel("GET", TOUT, null))

    /** `GET /site/app/maj/igor/etat` : relu toutes les 3 s pendant une mise à jour (10 min au plus). */
    suspend fun etatIgor(): MajIgor = MajWire.etatIgor(appel("GET", ETAT_IGOR, null))

    /** `POST /site/app/maj/igor/preparer`. Refus : 409 `à jour`, `en cours`, `intervention` ; 502 `version illisible` ; 503 `service absent` ; 429. */
    suspend fun prepareIgor(): PretIgor = MajWire.pretIgor(appel("POST", PREPARER_IGOR, MajWire.corpsVide()))

    /** `POST /site/app/maj/igor/lancer` `{"jeton"}` (202). Refus : 403 `jeton refusé` ; 409 `en cours` ; 503 `service absent` ; 429. */
    suspend fun lanceIgor(jeton: String): LanceIgor {
        if (!MajWire.JETON.matches(jeton)) throw SiteException(0, MajRegles.refus(403, "jeton refusé"), "jeton refusé")
        return MajWire.lanceIgor(appel("POST", LANCER_IGOR, MajWire.corpsJeton(jeton), 202))
    }

    /** `GET /site/app/maj/maison` : 200 lignes au plus, dans l'ordre du site. 502 : Home Assistant ne répond pas. */
    suspend fun maison(): List<MajMaison> = maisonVue().lignes

    /** La même lecture, avec le nombre d'éléments à jour (« Tout est à jour · N éléments suivis »). */
    suspend fun maisonVue(): MajMaisonVue = MajWire.maison(appel("GET", MAISON, null))

    /** `POST /site/app/maj/maison/notes` `{"id"}` : du texte (20 000 caractères au plus), jamais rendu autrement. 404 `inconnue`. */
    suspend fun notes(id: String): String {
        if (!MajWire.ID_MAISON.matches(id)) throw SiteException(0, MajRegles.refus(404, "inconnue"), "inconnue")
        return MajWire.notes(appel("POST", NOTES, MajWire.corpsId(id)))
    }

    /** `POST /site/app/maj/maison/preparer` `{"ids"}` (1 à 30, sans doublon). Refus : 400 ; 409 `rien à installer` ; 502 ; 429. */
    suspend fun prepareMaison(ids: List<String>): PretMaison {
        val bien = ids.size in 1..MajWire.IDS_MAX && ids.all(MajWire.ID_MAISON::matches) && ids.toSet().size == ids.size
        if (!bien) throw SiteException(0, MajRegles.refus(400, "requête refusée"), "requête refusée")
        return MajWire.pretMaison(appel("POST", PREPARER_MAISON, MajWire.corpsIds(ids)), ids)
    }

    /** `POST /site/app/maj/maison/installer` `{"jeton","sauvegarde"}` (202). Refus : 403 `jeton refusé` ; 502 ; 429. */
    suspend fun installeMaison(jeton: String, sauvegarde: Boolean): LanceMaison {
        if (!MajWire.JETON.matches(jeton)) throw SiteException(0, MajRegles.refus(403, "jeton refusé"), "jeton refusé")
        return MajWire.lanceMaison(appel("POST", INSTALLER_MAISON, MajWire.corpsInstaller(jeton, sauvegarde), 202))
    }

    /** Un appel par la porte : le statut attendu rend le corps ; tout autre devient une [SiteException] en français. */
    private suspend fun appel(methode: String, chemin: String, corps: ByteArray?, attendu: Int = 200): String {
        val a = porte.appel(methode, chemin, corps)
        if (a.status == attendu) return a.body
        if (a.status in 200..299) throw SiteException(a.status, MajWire.ILLISIBLE)
        val mot = MajWire.mot(a.body)
        throw SiteException(a.status, MajRegles.refus(a.status, mot), mot)
    }

    companion object {
        const val TOUT = "/site/app/maj"
        const val ETAT_IGOR = "/site/app/maj/igor/etat"
        const val PREPARER_IGOR = "/site/app/maj/igor/preparer"
        const val LANCER_IGOR = "/site/app/maj/igor/lancer"
        const val MAISON = "/site/app/maj/maison"
        const val NOTES = "/site/app/maj/maison/notes"
        const val PREPARER_MAISON = "/site/app/maj/maison/preparer"
        const val INSTALLER_MAISON = "/site/app/maj/maison/installer"
    }
}

/** Le décodage strict du § 1.3 : une réponse qui n'a pas la forme prévue est refusée (« Réponse du site illisible. »). */
object MajWire {
    const val ILLISIBLE = "Réponse du site illisible."
    const val LIGNES_MAX = 200
    const val IDS_MAX = 30
    const val NOTES_MAX = 20_000
    const val JOURNAL_MAX = 10
    val ID_MAISON = Regex("^update\\.[a-z0-9_]{1,200}$")
    val JETON = Regex("^[0-9a-f]{32}$")
    val ID_IGOR = Regex("^[0-9a-f]{16}$")

    /** Les raisons d'un refus ligne par ligne (maj-maison.ts) ; une autre devient « refusée ». */
    val RAISONS = setOf("inconnue", "à jour", "en cours", "non installable", "version changée")

    /** Les mots d'erreur du site (§ 1.0 et § 1.3) : un autre texte n'est jamais gardé. */
    val MOTS = setOf(
        "requête refusée", "not allowed", "too soon", "maison injoignable", "non réglé", "à jour", "en cours", "intervention",
        "version illisible", "service absent", "jeton refusé", "inconnue", "rien à installer", "refused", "replayed", "clock", "no role",
    )

    private val json = Json { ignoreUnknownKeys = true }
    private fun illisible(): Nothing = throw SiteException(200, ILLISIBLE)

    private fun objet(corps: String): JsonObject {
        val o = runCatching { json.parseToJsonElement(corps) as? JsonObject }.getOrNull() ?: illisible()
        if (o.bool("ok") != true) illisible()
        return o
    }
    private fun JsonObject.absent(k: String) = this[k] == null || this[k] is JsonNull
    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
    private fun JsonObject.nombre(k: String): Double? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
    /** Un entier dans ses bornes, ou null. */
    private fun JsonObject.entier(k: String, min: Long, max: Long): Long? =
        nombre(k)?.takeIf { it == Math.floor(it) && it >= min && it <= max }?.toLong()
    private fun JsonObject.heure(k: String): Long? = entier(k, 0, 99_999_999_999_999)
    private fun JsonObject.objet(k: String): JsonObject? = this[k] as? JsonObject
    private fun JsonObject.liste(k: String): JsonArray? = this[k] as? JsonArray

    /** Une version du contrat, ou null si le champ est absent ; une version mal formée fait refuser la réponse. */
    private fun JsonObject.version(k: String): String? {
        if (absent(k)) return null
        return str(k)?.takeIf(MajMots.VERSION::matches) ?: illisible()
    }
    /** « 0.0.0 » : ce que le service écrit quand il ne sait pas. */
    private fun connue(v: String?) = v?.takeIf { it != "0.0.0" }

    /** Du texte à montrer : sans caractère de commande ni de sens d'écriture forcé, sur une ligne (ou plusieurs), borné. */
    fun propre(s: String?, max: Int, lignes: Boolean = false): String {
        if (s == null) return ""
        // Ni sens d'écriture forcé (U+202A à U+202E, U+2066 à U+2069), ni espace invisible (U+200B).
        val sans = s.filter { c -> c.code !in 0x202A..0x202E && c.code !in 0x2066..0x2069 && c.code != 0x200B }
        return (if (lignes) sans.filter { !it.isISOControl() || it == '\n' || it == '\t' }
        else sans.map { if (it.isISOControl()) ' ' else it }.joinToString("").replace(Regex("\\s+"), " ")).trim().take(max)
    }

    /** Un lien `https://` ordinaire (un hôte, pas d'identifiants, pas d'espace), sinon null. */
    fun lienHttps(s: String?): String? {
        if (s == null || s.length > 2000 || s.any { it.isWhitespace() || it.isISOControl() } || !s.startsWith("https://")) return null
        val u = runCatching { java.net.URI(s) }.getOrNull() ?: return null
        return s.takeIf { u.scheme == "https" && !u.host.isNullOrEmpty() && u.userInfo == null }
    }

    /** Le mot d'erreur d'un refus, s'il est l'un de ceux du site. */
    fun mot(corps: String): String? =
        runCatching { (json.parseToJsonElement(corps) as? JsonObject)?.str("error") }.getOrNull()?.takeIf { it in MOTS }

    fun tout(corps: String): MajTout {
        val o = objet(corps)
        val maison = o.objet("maison") ?: illisible()
        return MajTout(
            a = o.heure("at") ?: illisible(),
            igor = igor(o.objet("igor") ?: illisible()),
            application = application(o.objet("application")),
            maison = MajMaisonResume(
                joignable = maison.bool("joignable") ?: illisible(),
                disponibles = maison.entier("disponibles", 0, LIGNES_MAX.toLong())?.toInt() ?: illisible(),
                enCours = maison.entier("en_cours", 0, LIGNES_MAX.toLong())?.toInt() ?: illisible(),
            ),
        )
    }

    fun etatIgor(corps: String): MajIgor = igor(objet(corps).objet("igor") ?: illisible())

    private fun igor(o: JsonObject): MajIgor {
        val service = o.str("service")?.takeIf { it in MajMots.SERVICES } ?: illisible()
        val etat = if (o.absent("etat")) null else etat(o.objet("etat") ?: illisible())
        val journal = (o.liste("journal") ?: illisible()).take(JOURNAL_MAX).mapNotNull { (it as? JsonObject)?.let(::ligneJournal) }
        return MajIgor(
            installee = connue(o.version("installee")), disponible = connue(o.version("disponible")),
            verifieeA = if (o.absent("verifiee_a")) null else o.heure("verifiee_a") ?: illisible(),
            aJour = o.bool("a_jour") ?: illisible(), service = service, etat = etat, journal = journal,
        )
    }

    private fun etat(o: JsonObject) = MajEtat(
        id = o.str("id")?.takeIf { it.isEmpty() || ID_IGOR.matches(it) } ?: illisible(),
        phase = o.str("phase")?.takeIf { it in MajMots.PHASES } ?: illisible(),
        code = o.str("code")?.takeIf { it in MajMots.CODES } ?: illisible(),
        de = connue(o.version("de")), vers = connue(o.version("vers")),
        depuis = o.heure("depuis") ?: illisible(),
        retour = o.str("retour")?.takeIf { it in MajMots.RETOURS } ?: illisible(),
    )

    /** Une ligne du journal ; une ligne mal formée est laissée de côté (les autres restent lisibles). */
    private fun ligneJournal(o: JsonObject): MajLigneJournal? {
        val code = o.str("code")?.takeIf { it in MajMots.CODES } ?: return null
        val de = o.str("de")?.takeIf(MajMots.VERSION::matches) ?: return null
        val vers = o.str("vers")?.takeIf(MajMots.VERSION::matches) ?: return null
        return MajLigneJournal(a = o.heure("at") ?: return null, code = code, de = connue(de), vers = connue(vers), par = propre(o.str("par"), 80).ifEmpty { null })
    }

    /** L'annonce de l'APK : la version, et le lien seulement s'il est exactement celui de la publication de cette version. */
    private fun application(o: JsonObject?): MajApplication? {
        val version = o?.str("disponible")?.takeIf(MajMots.VERSION::matches) ?: return null
        return MajApplication(version, o.heure("publiee_a"), o.str("lien")?.takeIf { it == MajMots.LIEN_APK + version })
    }

    fun pretIgor(corps: String): PretIgor {
        val o = objet(corps)
        return PretIgor(
            jeton = o.str("jeton")?.takeIf(JETON::matches) ?: illisible(),
            de = o.version("de") ?: illisible(), vers = o.version("vers") ?: illisible(),
            expireDansS = o.entier("expire_dans_s", 1, 600)?.toInt() ?: illisible(),
        )
    }

    fun lanceIgor(corps: String): LanceIgor {
        val o = objet(corps)
        return LanceIgor(id = o.str("id")?.takeIf(ID_IGOR::matches) ?: illisible(), vers = o.version("vers") ?: illisible())
    }

    fun maison(corps: String): MajMaisonVue {
        val o = objet(corps)
        val lignes = (o.liste("mises_a_jour") ?: illisible()).take(LIGNES_MAX).mapNotNull { (it as? JsonObject)?.let(::ligne) }.distinctBy { it.id }
        return MajMaisonVue(a = o.heure("at") ?: illisible(), aJour = o.entier("a_jour", 0, 100_000)?.toInt() ?: illisible(), lignes = lignes)
    }

    /** Une ligne de Home Assistant ; identifiant ou genre hors liste, drapeau absent : la ligne n'est pas montrée (donc pas installable d'ici). */
    private fun ligne(o: JsonObject): MajMaison? {
        val id = o.str("id")?.takeIf(ID_MAISON::matches) ?: return null
        val genre = o.str("genre")?.takeIf { it in MajMots.GENRES } ?: return null
        val enCours = o.bool("en_cours") ?: return null
        return MajMaison(
            id = id, nom = propre(o.str("nom"), 120).ifEmpty { id }, genre = genre,
            installee = propre(o.str("installee"), 60).ifEmpty { null }, nouvelle = propre(o.str("nouvelle"), 60).ifEmpty { null },
            enCours = enCours, progression = if (enCours) o.entier("progression", 0, 100)?.toInt() else null,
            resume = propre(o.str("resume"), 500).ifEmpty { null }, lien = lienHttps(o.str("lien")),
            installable = o.bool("installable") ?: return null, sauvegarde = o.bool("sauvegarde") ?: return null,
            redemarre = (o.bool("redemarre") ?: return null) || genre == "coeur" || genre == "systeme",
            notes = o.bool("notes") ?: return null, ignoree = o.bool("ignoree") ?: return null,
        )
    }

    fun notes(corps: String): String = propre(objet(corps).str("notes") ?: illisible(), NOTES_MAX, lignes = true)

    private fun refus(o: JsonObject?): RefusMaison? {
        val id = o?.str("id")?.takeIf(ID_MAISON::matches) ?: return null
        return RefusMaison(id, o.str("raison")?.takeIf { it in RAISONS } ?: "refusée")
    }

    /**
     * La feuille de confirmation : les lignes dans l'ordre du site. [demandes] : ce que l'application a demandé ; une
     * ligne que personne n'a demandée, ou donnée deux fois, fait refuser la réponse entière (rien ne s'installe par surprise).
     */
    fun pretMaison(corps: String, demandes: List<String>): PretMaison {
        val o = objet(corps)
        val lignes = (o.liste("lignes") ?: illisible()).map { e ->
            val l = e as? JsonObject ?: illisible()
            LigneMaison(
                id = l.str("id")?.takeIf { ID_MAISON.matches(it) && it in demandes } ?: illisible(),
                nom = propre(l.str("nom"), 120).ifEmpty { l.str("id")!! },
                installee = propre(l.str("installee"), 60).ifEmpty { null }, nouvelle = propre(l.str("nouvelle"), 60).ifEmpty { null },
                sauvegarde = l.bool("sauvegarde") ?: illisible(), redemarre = l.bool("redemarre") ?: illisible(),
            )
        }
        if (lignes.isEmpty() || lignes.size > IDS_MAX || lignes.map { it.id }.toSet().size != lignes.size) illisible()
        return PretMaison(
            jeton = o.str("jeton")?.takeIf(JETON::matches) ?: illisible(),
            expireDansS = o.entier("expire_dans_s", 1, 600)?.toInt() ?: illisible(),
            lignes = lignes,
            refusees = (o.liste("refusees") ?: illisible()).take(IDS_MAX).mapNotNull { refus(it as? JsonObject) },
        )
    }

    fun lanceMaison(corps: String): LanceMaison {
        val o = objet(corps)
        return LanceMaison(
            lancees = (o.liste("lancees") ?: illisible()).take(IDS_MAX).mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.takeIf(ID_MAISON::matches) },
            refusees = (o.liste("refusees") ?: illisible()).take(IDS_MAX).mapNotNull { refus(it as? JsonObject) },
        )
    }

    private fun corps(vararg champs: Pair<String, kotlinx.serialization.json.JsonElement>): ByteArray =
        JsonObject(mapOf("v" to JsonPrimitive(1)) + champs).toString().toByteArray()
    fun corpsVide(): ByteArray = corps()
    fun corpsJeton(jeton: String): ByteArray = corps("jeton" to JsonPrimitive(jeton))
    fun corpsId(id: String): ByteArray = corps("id" to JsonPrimitive(id))
    fun corpsIds(ids: List<String>): ByteArray = corps("ids" to JsonArray(ids.map(::JsonPrimitive)))
    fun corpsInstaller(jeton: String, sauvegarde: Boolean): ByteArray = corps("jeton" to JsonPrimitive(jeton), "sauvegarde" to JsonPrimitive(sauvegarde))
}

/** Où en est la mise à jour d'Igor que l'écran suit. */
sealed interface SuiviIgor {
    /** La demande est déposée ; le service de la machine ne l'a pas encore prise. */
    data object Demandee : SuiviIgor
    /** [phase] : `demandee`, `telechargement`, `redemarrage` ou `verification`. */
    data class EnCours(val phase: String) : SuiviIgor
    /** Le site ne répond pas : attendu pendant le redémarrage. */
    data object Redemarre : SuiviIgor
    /** La nouvelle version ne tient pas : l'ancienne est en train d'être remise. */
    data object RetourArriere : SuiviIgor
    /** Une phase en cours depuis plus de 20 min, ou une demande jamais prise. */
    data object SansNouvelles : SuiviIgor
    data class Fait(val vers: String?) : SuiviIgor
    /** [retour] : `fait` quand l'ancienne version est revenue ([revenuEn]). */
    data class Echec(val code: String, val retour: String, val revenuEn: String?) : SuiviIgor
    /** Igor est arrêté ou malade : il faut la main. */
    data class Panne(val code: String) : SuiviIgor
    /** Le site est muet depuis 10 min. */
    data object Secours : SuiviIgor

    /** Plus rien à attendre : l'écran cesse de relire. */
    val fini: Boolean get() = this is Fait || this is Echec || this is Panne || this is Secours || this is SansNouvelles
}

enum class EtatEtape { Faite, EnCours, AVenir, Ratee }

/** Une ligne du compte rendu (croquis 66, écrans 3 et 4). */
data class MajEtape(val etat: EtatEtape, val titre: String, val detail: String = "")

object MajRegles {
    /** Le site muet plus longtemps que cela : message de secours. */
    const val MUET_MAX_MS = 10 * 60_000L
    /** Une phase en cours plus longtemps que cela : « sans nouvelles ». */
    const val PHASE_MAX_MS = 20 * 60_000L
    /** Entre deux lancements (maj-igor.ts). */
    const val ENTRE_DEUX_MS = 10 * 60_000L
    const val SUIVI_TOUTES_LES_MS = 3_000L
    const val MAISON_TOUTES_LES_MS = 5_000L
    val EN_COURS = setOf("demandee", "telechargement", "redemarrage", "verification", "retour")

    /** a est-elle plus récente que b ? Faux si l'une des deux n'est pas une version du contrat. */
    fun plusRecente(a: String?, b: String?): Boolean {
        if (a == null || b == null || !MajMots.VERSION.matches(a) || !MajMots.VERSION.matches(b)) return false
        val x = a.split(".").map(String::toInt)
        val y = b.split(".").map(String::toInt)
        for (i in 0..2) if (x[i] != y[i]) return x[i] > y[i]
        return false
    }

    /** Une mise à jour d'Igor est-elle en cours, d'après l'état rendu par le site ? */
    fun enCours(igor: MajIgor?): Boolean = igor?.etat?.phase in EN_COURS

    /**
     * Où en est la mise à jour [id] (vers [vers]). [etat] : la dernière réponse du site, ou null s'il ne répond pas
     * depuis [sansReponseMs] (attendu pendant le redémarrage, jusqu'à [MUET_MAX_MS]). [depuisLancementMs] : depuis le
     * lancement vu par cet écran ; [maintenant] : l'heure du site, pour repérer une phase qui n'avance plus.
     */
    fun suivi(etat: MajIgor?, id: String?, sansReponseMs: Long, vers: String? = null, depuisLancementMs: Long = 0, maintenant: Long? = null): SuiviIgor {
        if (etat == null) return if (sansReponseMs >= MUET_MAX_MS) SuiviIgor.Secours else SuiviIgor.Redemarre
        val e = etat.etat
        if (e == null || id == null || e.id != id) {
            // L'état n'est pas (ou plus) celui de cette demande : faite si la version voulue est en service, sinon on attend.
            return when {
                vers != null && etat.installee == vers -> SuiviIgor.Fait(vers)
                depuisLancementMs >= MUET_MAX_MS -> SuiviIgor.SansNouvelles
                else -> SuiviIgor.Demandee
            }
        }
        val vieille = maintenant != null && maintenant - e.depuis > PHASE_MAX_MS
        return when (e.phase) {
            "fait" -> SuiviIgor.Fait(e.vers ?: vers)
            "echec" -> SuiviIgor.Echec(e.code, e.retour, if (e.retour == "fait") e.de ?: etat.installee else null)
            "panne" -> SuiviIgor.Panne(e.code)
            "retour" -> if (vieille) SuiviIgor.SansNouvelles else SuiviIgor.RetourArriere
            "repos" -> if (vers != null && etat.installee == vers) SuiviIgor.Fait(vers) else SuiviIgor.Demandee
            else -> if (vieille) SuiviIgor.SansNouvelles else SuiviIgor.EnCours(e.phase)
        }
    }

    /** Le compte rendu, étape par étape ; vide quand on ne sait plus où en est la machine. */
    fun etapes(s: SuiviIgor): List<MajEtape> {
        val titres = listOf("Demande reçue", "Nouvelle version téléchargée", "Redémarrage", "Contrôle de santé")
        val details = listOf("", "", "une à trois minutes sans site", "le site répond, la porte des applications est ouverte, la carte répond")
        /** Les quatre étapes : [faites] sont passées, puis celle d'après prend [etat]. */
        fun jusqua(faites: Int, etat: EtatEtape?, detail: String? = null) = titres.mapIndexed { i, t ->
            when {
                i < faites -> MajEtape(EtatEtape.Faite, t)
                i == faites && etat != null -> MajEtape(etat, t, detail ?: details[i])
                else -> MajEtape(EtatEtape.AVenir, t, details[i])
            }
        }
        val retour = "Retour à l'ancienne version"
        return when (s) {
            SuiviIgor.Demandee -> jusqua(0, EtatEtape.EnCours, "le service de la machine la prend dans quelques secondes")
            is SuiviIgor.EnCours -> when (s.phase) {
                "demandee" -> jusqua(1, EtatEtape.EnCours, "vérifications, puis téléchargement")
                "telechargement" -> jusqua(1, EtatEtape.EnCours, "en cours")
                "redemarrage" -> jusqua(2, EtatEtape.EnCours)
                else -> jusqua(3, EtatEtape.EnCours)
            }
            SuiviIgor.Redemarre -> jusqua(2, EtatEtape.EnCours)
            SuiviIgor.RetourArriere -> jusqua(3, EtatEtape.Ratee, phrase("sante")) + MajEtape(EtatEtape.EnCours, retour, "en cours")
            is SuiviIgor.Fait -> jusqua(4, null)
            is SuiviIgor.Echec -> when {
                s.retour == "fait" || s.code == "retour-fait" ->
                    jusqua(3, EtatEtape.Ratee, phrase("sante")) + MajEtape(EtatEtape.Faite, retour, (s.revenuEn?.let { "$it répond · " } ?: "") + "rien n'a été perdu")
                else -> listOf(MajEtape(EtatEtape.Faite, titres[0]), MajEtape(EtatEtape.Ratee, "Arrêtée avant tout changement", phrase(s.code)))
            }
            is SuiviIgor.Panne ->
                if (s.code == "retour-echoue") jusqua(3, EtatEtape.Ratee, phrase("sante")) + MajEtape(EtatEtape.Ratee, retour, "le retour arrière a échoué aussi")
                else jusqua(3, EtatEtape.Ratee, phrase("sante")) + MajEtape(EtatEtape.Ratee, retour, "aucune version précédente où revenir")
            SuiviIgor.SansNouvelles, SuiviIgor.Secours -> emptyList()
        }
    }

    /** Le titre du compte rendu. */
    fun titre(s: SuiviIgor): String = when (s) {
        SuiviIgor.Demandee -> "Demande déposée…"
        is SuiviIgor.EnCours -> when (s.phase) {
            "demandee", "telechargement" -> "Téléchargement…"
            "redemarrage" -> "Igor redémarre…"
            else -> "Contrôle de santé…"
        }
        SuiviIgor.Redemarre -> "Igor redémarre…"
        SuiviIgor.RetourArriere -> "Retour à l'ancienne version…"
        SuiviIgor.SansNouvelles -> "Sans nouvelles de la mise à jour"
        is SuiviIgor.Fait -> "Igor est à jour"
        is SuiviIgor.Echec -> "La mise à jour n'a pas pris"
        is SuiviIgor.Panne -> "Igor est en panne"
        SuiviIgor.Secours -> "Igor ne répond plus"
    }

    /** Ce que l'écran dit sous le titre. */
    fun explication(s: SuiviIgor): String = when (s) {
        SuiviIgor.Demandee, is SuiviIgor.EnCours ->
            if (s is SuiviIgor.EnCours && s.phase == "redemarrage") MUET
            else if (s is SuiviIgor.EnCours && s.phase == "verification") "Igor a redémarré : la nouvelle version passe son contrôle de santé, trois minutes au plus."
            else "Igor va redémarrer : une à trois minutes sans site, sans voix et sans écrans. Vous pouvez fermer cet écran, la mise à jour continue."
        SuiviIgor.Redemarre -> MUET
        SuiviIgor.RetourArriere -> "La nouvelle version n'a pas répondu : l'ancienne est remise toute seule."
        SuiviIgor.SansNouvelles -> "La machine d'Igor ne donne plus de nouvelles de cette mise à jour depuis longtemps. Si Igor ne marche plus : lancez maj-tout.sh sur l'hôte Proxmox."
        is SuiviIgor.Fait -> if (s.vers != null) "La version ${s.vers} est en service et a passé le contrôle de santé." else "La nouvelle version est en service."
        is SuiviIgor.Echec ->
            if (s.retour == "fait" || s.code == "retour-fait") "La mise à jour n'a pas pris. Igor est revenu${s.revenuEn?.let { " en $it" } ?: " à l'ancienne version"}."
            else if (s.code == "interrompue") phrase(s.code)
            else "La mise à jour n'a pas été faite : Igor n'a pas changé."
        is SuiviIgor.Panne -> phrase(if (s.code == "retour-echoue") s.code else "panne")
        SuiviIgor.Secours -> "Igor ne répond plus depuis dix minutes. S'il ne revient pas : lancez maj-tout.sh sur l'hôte Proxmox."
    }
    private const val MUET = "Le site ne répond pas pendant ce temps : c'est normal. Cet écran attend ; vous pouvez le fermer, la mise à jour continue."

    /** « Tout installer » : ce qui est installable, sauf le cœur et le système (ils redémarrent la maison, un par un), sauf ce qui est ignoré ; 30 au plus. */
    fun toutInstaller(lignes: List<MajMaison>): List<String> =
        lignes.filter { it.installable && !it.enCours && !it.ignoree && !it.redemarre && it.genre != "coeur" && it.genre != "systeme" }
            .map { it.id }.distinct().take(MajWire.IDS_MAX)

    /** Un code du service de la machine ([MajMots.CODES]) → une phrase. */
    fun phrase(code: String): String = when (code) {
        "ok" -> "Mise à jour réussie."
        "deja-a-jour" -> "Igor était déjà à jour : rien n'a été changé."
        "plus-ancienne" -> "La version demandée est plus ancienne que celle en service : refusée."
        "version-changee" -> "La version publiée a changé entre la confirmation et le lancement : rien n'a été changé. Recommencez."
        "version-illisible" -> "La version publiée d'Igor était illisible : rien n'a été changé. Réessayez plus tard."
        "image-absente" -> "L'image de cette version n'est pas encore publiée : rien n'a été changé. Réessayez dans quelques minutes."
        "trop-tot" -> "Trop tôt après la mise à jour précédente : rien n'a été changé. Attendez dix minutes."
        "disque" -> "Il n'y a plus assez de place sur le disque de la machine d'Igor : rien n'a été changé."
        "intervention" -> INTERVENTION
        "sante" -> "La nouvelle version n'a pas répondu au contrôle de santé en trois minutes."
        "retour-fait" -> "La mise à jour n'a pas pris : l'ancienne version a été remise toute seule."
        "retour-echoue" -> "La mise à jour a échoué et le retour arrière aussi : Igor est arrêté ou malade. Lancez maj-tout.sh sur l'hôte Proxmox."
        "interrompue" -> "La mise à jour a été interrompue (la machine s'est arrêtée en route ?)."
        "panne" -> "La nouvelle version ne tient pas et il n'y avait pas de version précédente où revenir. Lancez maj-tout.sh sur l'hôte Proxmox."
        else -> "Raison inconnue."
    }
    const val INTERVENTION = "Cette version change aussi la machine d'Igor. Elle ne s'installe pas d'ici : lancez maj-tout.sh sur l'hôte Proxmox."
    const val SERVICE_ABSENT = "Le service de mise à jour n'est pas installé sur la machine d'Igor (ou n'a encore jamais tourné). Lancez une fois maj-tout.sh sur l'hôte Proxmox : ensuite, les mises à jour se feront d'ici."

    /** Le même code, en deux ou trois mots, pour une ligne du journal. */
    fun court(code: String): String = when (code) {
        "ok" -> "réussie"
        "deja-a-jour" -> "déjà à jour"
        "retour-fait" -> "échec, retour fait"
        "retour-echoue" -> "échec, retour raté"
        "sante" -> "échec au contrôle"
        "interrompue" -> "interrompue"
        "intervention" -> "refusée : maj-tout.sh"
        "trop-tot" -> "refusée : trop tôt"
        "disque" -> "refusée : disque plein"
        "image-absente" -> "refusée : image absente"
        "plus-ancienne", "version-changee", "version-illisible" -> "refusée : version"
        else -> "inconnue"
    }

    /** Une raison de refus ligne par ligne ([MajWire.RAISONS]) → quelques mots. */
    fun raison(mot: String): String = when (mot) {
        "inconnue" -> "n'existe plus dans Home Assistant"
        "à jour" -> "déjà à jour"
        "en cours" -> "déjà en cours d'installation"
        "non installable" -> "ne s'installe pas depuis Home Assistant"
        "version changée" -> "la version proposée a changé depuis la confirmation"
        else -> "refusée par le site"
    }

    /** Un refus du site (statut et mot fermé) → un message pour l'utilisateur. Jamais le texte du site tel quel. */
    fun refus(statut: Int, mot: String?): String = when {
        mot == "jeton refusé" -> "La confirmation a expiré (deux minutes) ou a déjà servi : rien n'a été lancé. Recommencez."
        mot == "à jour" -> "Igor est déjà à jour : la version publiée n'est pas plus récente que celle en service."
        mot == "en cours" -> "Une mise à jour d'Igor est déjà en cours."
        mot == "intervention" -> INTERVENTION
        mot == "version illisible" -> "La version publiée d'Igor est illisible pour l'instant (GitHub ne répond pas ?). Réessayez plus tard."
        mot == "service absent" -> SERVICE_ABSENT
        mot == "rien à installer" -> "Rien à installer : ces mises à jour sont déjà faites, en cours, ou ne s'installent pas d'ici."
        mot == "inconnue" -> "Cette mise à jour n'existe plus dans Home Assistant."
        mot == "maison injoignable" -> "Home Assistant ne répond pas."
        mot == "non réglé" -> "Les mises à jour de la maison ne sont pas branchées sur le site."
        statut == 400 -> "Le site a refusé la demande (forme inattendue) : mettez l'application à jour."
        statut == 401 -> "Ce téléphone n'est pas (ou plus) reconnu par le site."
        statut == 403 -> "Les mises à jour sont réservées à un téléphone administrateur confirmé."
        statut == 404 -> "Le site n'a pas encore les mises à jour : il est trop ancien. Mettez Igor à jour une fois avec maj-tout.sh."
        statut == 429 -> "Trop de demandes rapprochées : réessayez dans quelques minutes (dix minutes entre deux mises à jour d'Igor)."
        statut == 502 -> "Home Assistant ne répond pas."
        statut == 503 -> "Le site n'est pas prêt pour cette demande. Réessayez plus tard."
        else -> "Le site a répondu $statut."
    }
}
