package work.igor.telephone.widgets

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.telephone.musique.ReglesPartoutTel
import work.igor.voiture.ecrans.musique.ReglesMusique
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.GenreEnceinte
import work.igor.voiture.musique.SelectionVue
import work.igor.voiture.musique.TypeMusique
import work.igor.voiture.musique.VuePartout

/*
 * La musique sur l'écran d'accueil (croquis 243) : ce que les widgets en montrent, et ce qui se décide sans Android ni
 * réseau (essayé dans MusiqueWidgetTest). La lecture et les gestes sont dans [MusiqueAccueil], le dessin dans [PeintureMusique].
 */

/** Ce qui joue ou attend en pause, où que ce soit ; [positionS] vaut à [recueA] (ms depuis 1970) ; [pauseA] : en pause depuis, 0 : on ne sait pas. */
data class MusiqueAffichee(
    val lecteur: String?, val genre: GenreEnceinte, val nom: String, val ici: Boolean, val joue: Boolean,
    val titre: String, val artiste: String? = null, val dureeS: Int? = null, val positionS: Int? = null, val recueA: Long = 0,
    val pochette: String? = null, val pauseA: Long = 0, val courant: ElementMusique? = null, val suite: List<ElementMusique> = emptyList(),
) {
    val lieu: String get() = if (ici) "Ce téléphone" + nom.removePrefix(nom.substringBefore(" + ")) else nom
    fun position(maintenant: Long): Int? {
        val p = positionS ?: return null
        val s = if (joue) p + ((maintenant - recueA).coerceAtLeast(0) / 1000).toInt() else p
        return dureeS?.let { s.coerceIn(0, it) } ?: s
    }
    /** La part écoutée ; null : une radio, ou la durée n'est pas connue. */
    fun avancee(maintenant: Long): Float? { val d = dureeS?.takeIf { it > 0 } ?: return null; return (position(maintenant) ?: return null) / d.toFloat() }
    val mixable: Boolean get() = courant?.let(ReglesMusique::mixable) == true
    val aimable: Boolean get() = courant?.type == TypeMusique.Titre
}

/** Une playlist, une sélection d'Igor ([cle]) ou une dernière écoute, à lancer d'un toucher. */
data class RaccourciMusique(val nom: String, val image: String? = null, val element: ElementMusique? = null, val cle: String? = null) {
    val id: String get() = cle?.let { "s:$it" } ?: element?.uri.orEmpty()
}

/** Tout ce que le widget Musique sait ; [avis] : pourquoi le dernier geste n'a rien donné, un instant. */
data class EtatMusiqueWidget(val permis: Boolean = true, val musique: MusiqueAffichee? = null, val raccourcis: List<RaccourciMusique> = emptyList(), val avis: String? = null)

/** Ce que joue le téléphone lui-même, à la seconde. */
data class MusiqueLocaleVue(val joue: Boolean, val titre: String, val artiste: String?, val dureeS: Int?, val positionS: Int, val lecteur: String?)

enum class FormatMusique { LIGNE, CARRE, MOYEN, GRAND }

object ReglesMusiqueWidget {
    /** Une musique en pause quitte le widget Igor au bout de ce temps ; le widget Musique la garde. */
    const val PAUSE_MS = 30 * 60_000L
    const val RACCOURCIS = 8

    fun format(l: Float, h: Float): FormatMusique = when {
        h < 120f -> FormatMusique.LIGNE
        l < 230f -> FormatMusique.CARRE
        h < 248f -> FormatMusique.MOYEN
        else -> FormatMusique.GRAND
    }

    fun de(v: VuePartout?, maintenant: Long): MusiqueAffichee? {
        val j = v?.joue?.takeIf(ReglesPartoutTel::active) ?: return null
        return MusiqueAffichee(j.lecteur, j.genre, ReglesPartoutTel.nom(v) ?: j.nom, j.ici, j.etat == EtatLecture.Lecture, j.titre ?: return null, j.artiste, j.dureeS, j.positionS, maintenant, j.pochette)
    }

    /** Ce téléphone sait mieux qu'Igor ce qu'il joue : son état passe devant, sauf en pause quand la musique est ailleurs. */
    fun avecLocal(m: MusiqueAffichee?, l: MusiqueLocaleVue?, maintenant: Long): MusiqueAffichee? {
        if (l == null || !(l.joue || m == null || m.ici)) return m
        val meme = m?.takeIf { it.ici && it.titre == l.titre }
        return MusiqueAffichee(l.lecteur ?: meme?.lecteur, GenreEnceinte.Telephone, meme?.nom ?: "Téléphone", true, l.joue, l.titre, l.artiste, l.dureeS ?: meme?.dureeS, l.positionS, maintenant, meme?.pochette,
            meme?.pauseA ?: 0, meme?.courant, meme?.suite.orEmpty())
    }

    /** Ce qui était su du même morceau reste (la file, le favori) ; la pause se compte depuis qu'on l'a vue commencer. */
    fun suite(avant: MusiqueAffichee?, m: MusiqueAffichee?, maintenant: Long): MusiqueAffichee? {
        if (m == null) return null
        val meme = avant?.takeIf { it.titre == m.titre && it.artiste == m.artiste }
        val pause = when { m.joue -> 0L; meme == null -> 0L; meme.joue -> maintenant; else -> meme.pauseA }
        return m.copy(pauseA = pause, courant = m.courant ?: meme?.courant, suite = m.suite.ifEmpty { meme?.suite.orEmpty() }, pochette = m.pochette ?: meme?.pochette)
    }

    /** La carte du widget Igor : pendant la musique, et un moment après la pause. */
    fun dansIgor(m: MusiqueAffichee?, maintenant: Long): MusiqueAffichee? = m?.takeIf { it.joue || maintenant - it.pauseA in 0 until PAUSE_MS }

    /** Un peu de chaque : deux playlists, une sélection d'Igor, une dernière écoute, et ainsi de suite. */
    fun raccourcis(playlists: List<ElementMusique>, selections: List<SelectionVue>, recents: List<ElementMusique>): List<RaccourciMusique> {
        fun ArrayDeque<RaccourciMusique>.prends(n: Int) = List(minOf(n, size)) { removeFirst() }
        val p = ArrayDeque(playlists.map { RaccourciMusique(it.nom, it.image, it) })
        val s = ArrayDeque(selections.map { RaccourciMusique(it.titre, cle = it.cle) })
        val r = ArrayDeque(recents.map { RaccourciMusique(it.nom, it.image, it) })
        val l = mutableListOf<RaccourciMusique>()
        while (p.isNotEmpty() || s.isNotEmpty() || r.isNotEmpty()) l += p.prends(2) + s.prends(1) + r.prends(1)
        return l.distinctBy { it.id }.filter { it.id.isNotEmpty() }.take(RACCOURCIS)
    }

    // ── La copie gardée sur le téléphone, pour qu'un widget redessiné hors ligne ne soit pas vide ──

    private fun ecris(e: ElementMusique) = JsonObject(buildMap {
        put("uri", JsonPrimitive(e.uri)); put("type", JsonPrimitive(e.type.mot)); put("nom", JsonPrimitive(e.nom))
        e.artiste?.let { put("artiste", JsonPrimitive(it)) }; e.image?.let { put("image", JsonPrimitive(it)) }; if (e.favori) put("favori", JsonPrimitive(true))
    })

    fun ecris(e: EtatMusiqueWidget): String = JsonObject(buildMap {
        e.musique?.let { m -> put("musique", JsonObject(buildMap {
            m.lecteur?.let { put("lecteur", JsonPrimitive(it)) }; put("genre", JsonPrimitive(m.genre.mot)); put("nom", JsonPrimitive(m.nom)); put("ici", JsonPrimitive(m.ici)); put("joue", JsonPrimitive(m.joue))
            put("titre", JsonPrimitive(m.titre)); m.artiste?.let { put("artiste", JsonPrimitive(it)) }; m.dureeS?.let { put("duree", JsonPrimitive(it)) }; m.positionS?.let { put("position", JsonPrimitive(it)) }
            put("a", JsonPrimitive(m.recueA)); m.pochette?.let { put("pochette", JsonPrimitive(it)) }; put("pause", JsonPrimitive(m.pauseA)); m.courant?.let { put("courant", ecris(it)) }; put("suite", JsonArray(m.suite.map(::ecris)))
        })) }
        put("raccourcis", JsonArray(e.raccourcis.map { r -> JsonObject(buildMap { put("nom", JsonPrimitive(r.nom)); r.cle?.let { put("cle", JsonPrimitive(it)) }; r.element?.let { put("element", ecris(it)) } }) }))
    }).toString()

    fun lis(texte: String?): EtatMusiqueWidget? = runCatching {
        val o = Json.parseToJsonElement(texte ?: return null) as JsonObject
        fun JsonObject.p(k: String) = this[k] as? JsonPrimitive
        fun JsonObject.t(k: String) = p(k)?.contentOrNull
        val m = (o["musique"] as? JsonObject)?.let { x ->
            MusiqueAffichee(x.t("lecteur"), GenreEnceinte.entries.first { it.mot == x.t("genre") }, x.t("nom")!!, x.p("ici")?.booleanOrNull == true, x.p("joue")?.booleanOrNull == true, x.t("titre")!!, x.t("artiste"),
                x.p("duree")?.intOrNull, x.p("position")?.intOrNull, x.p("a")?.longOrNull ?: 0, x.t("pochette"), x.p("pause")?.longOrNull ?: 0, (x["courant"] as? JsonObject)?.let(ClientMusique::element),
                (x["suite"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(ClientMusique::element) })
        }
        EtatMusiqueWidget(musique = m, raccourcis = (o["raccourcis"] as? JsonArray).orEmpty().mapNotNull { x ->
            (x as? JsonObject)?.let { val e = (it["element"] as? JsonObject)?.let(ClientMusique::element); RaccourciMusique(it.t("nom") ?: return@let null, e?.image, e, it.t("cle")) }
        })
    }.getOrNull()
}

/**
 * Les changements des lecteurs de la maison, poussés par la connexion permanente : seuls comptent un autre titre, une
 * lecture ou une pause ; le volume et la position ne font rien relire.
 */
class VeilleLecteurs {
    private val vus = object : LinkedHashMap<String, List<String?>>() { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, List<String?>>) = size > 64 }

    /** Vrai : ce que montrent les widgets a pu changer. [montre] : le lecteur montré. */
    @Synchronized fun change(lecteur: String, etat: String, titre: String?, artiste: String?, montre: String?): Boolean {
        val s = listOf(etat, titre, artiste); val connu = lecteur in vus; val avant = vus.put(lecteur, s)
        return if (connu) avant != s else etat == "playing" || etat == "paused" || lecteur == montre
    }
}
