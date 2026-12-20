package work.igor.voiture.ecrans.lanceurs

import work.igor.voiture.ecrans.ApplicationVue
import work.igor.voiture.ecrans.GenreApplication
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.route.TracesRoute

/*
 * Les lanceurs du bas de l'écran Route (croquis 68, écran 8 ; décision du 5 décembre, question 4) : « Parler à Igor »
 * fixé en premier, « Plus » en dernier, six places libres entre les deux, qu'on peut laisser vides (la barre de Route
 * n'en montre alors que moins, en tuiles plus larges). Chaque place prend un écran d'Igor ou une application de
 * l'autoradio.
 *
 * Tout est pur : l'hôte garde la barre d'un lancement à l'autre par [MemoireLanceurs] (un texte court, relu avec
 * prudence : ce qui est inconnu ou abîmé devient une place vide).
 */

/** Les écrans d'Igor qu'un lanceur peut ouvrir ; [cle] est celle du texte gardé (ne jamais la changer). */
enum class EcranLanceur(val cle: String, val nom: String) {
    Telephone("telephone", "Téléphone"), Chercher("chercher", "Chercher"), Stations("stations", "Stations"),
    Telemetrie("telemetrie", "Télémétrie"), Diagnostic("diagnostic", "Diagnostic"), Carnet("carnet", "Carnet"), Reglages("reglages", "Réglages"),
}

sealed interface Lanceur {
    data class Ecran(val ecran: EcranLanceur) : Lanceur
    /** [id] : le nom du paquet Android ([ApplicationVue.id]). */
    data class Application(val id: String) : Lanceur
}

/** Un lanceur tel qu'on le montre ; [genre] : null pour un écran d'Igor ; [picto] : celui choisi, sinon celui du genre. */
data class LanceurVu(val lanceur: Lanceur, val nom: String, val genre: GenreApplication?, val picto: PictoLanceur? = null)

/**
 * Les pictogrammes qu'on peut donner à un lanceur : ceux d'Igor (jamais un logo). [cle] est celle du texte gardé
 * (ne jamais la changer).
 */
enum class PictoLanceur(val cle: String, val nom: String, val trace: String) {
    Telephone("telephone", "Téléphone", Icone.Telephone.trace), Navigation("navigation", "Navigation", Icone.Navigation.trace),
    Lieu("lieu", "Lieu", TracesRoute.LIEU), Maison("maison", "Maison", TracesRoute.MAISON), Travail("travail", "Travail", TracesRoute.TRAVAIL),
    Chercher("chercher", "Chercher", TracesRoute.CHERCHER), Pompe("pompe", "Station", TracesRoute.POMPE),
    Musique("musique", "Musique", Icone.Musique.trace), Radio("radio", "Radio", Icone.Radio.trace), Video("video", "Vidéo", Icone.Video.trace),
    Son("son", "Son", Icone.Son.trace), Voiture("voiture", "Voiture", Icone.Vehicule.trace), Jauge("jauge", "Jauge", Icone.Jauge.trace),
    Moteur("moteur", "Moteur", Icone.Moteur.trace), Journal("journal", "Carnet", Icone.Journal.trace), Meteo("meteo", "Météo", Icone.Meteo.trace),
    Horloge("horloge", "Horloge", Icone.Horloge.trace), Chrono("chrono", "Chrono", Icone.Chrono.trace), Cloche("cloche", "Cloche", Icone.Cloche.trace),
    Bluetooth("bluetooth", "Bluetooth", Icone.Bluetooth.trace), Ecran("ecran", "Écran", Icone.Ecran.trace), Liste("liste", "Liste", Icone.Liste.trace),
    Reglages("reglages", "Réglages", Icone.Reglages.trace), Application("application", "Application", Icone.Application.trace);

    companion object { fun de(c: String?): PictoLanceur? = entries.firstOrNull { it.cle == c } }
}

/** Ce que la personne a choisi pour un lanceur : son nom ([NOM_MAX] caractères) et son pictogramme ; null : celui d'origine. */
data class PersoLanceur(val nom: String? = null, val picto: PictoLanceur? = null) {
    val vide: Boolean get() = nom == null && picto == null

    companion object {
        const val NOM_MAX = 18
        /** Sans caractère de contrôle ni « ; » « | » (ceux du texte gardé), espaces resserrés, [NOM_MAX] au plus ; vide : null. */
        fun nomNet(t: String?): String? = t?.filter { !it.isISOControl() && it != ';' && it != '|' && Character.getType(it) != Character.FORMAT.toInt() }
            ?.replace(Regex("\\s+"), " ")?.trim()?.take(NOM_MAX)?.trim()?.takeIf { it.isNotEmpty() }
    }
}

/** Où l'hôte garde la barre (préférences de l'application). */
interface MemoireLanceurs {
    fun lit(): String?
    fun ecrit(texte: String)
}

data class BarreLanceurs(val places: List<Lanceur?>, val perso: Map<Lanceur, PersoLanceur> = emptyMap()) {
    init { require(places.size == PLACES) { "$PLACES places" } }

    /** Les places, avec les choix des lanceurs qui y sont encore (un lanceur qui sort de la barre perd les siens). */
    private fun avec(p: List<Lanceur?>) = BarreLanceurs(p, perso.filterKeys { it in p })

    private fun change(i: Int, f: (PersoLanceur) -> PersoLanceur): BarreLanceurs {
        val l = places.getOrNull(i) ?: return this
        val n = f(perso[l] ?: PersoLanceur())
        return copy(perso = if (n.vide) perso - l else perso + (l to n))
    }

    /** Le nom de la place [i] ; vide : celui d'origine revient. */
    fun renomme(i: Int, nom: String): BarreLanceurs = change(i) { it.copy(nom = PersoLanceur.nomNet(nom)) }
    /** Le pictogramme de la place [i] ; null : celui d'origine revient. */
    fun pictogramme(i: Int, p: PictoLanceur?): BarreLanceurs = change(i) { it.copy(picto = p) }
    /** Nom et pictogramme d'origine. */
    fun retablit(i: Int): BarreLanceurs = change(i) { PersoLanceur() }

    val pleine: Boolean get() = places.none { it == null }
    fun ou(l: Lanceur): Int = places.indexOf(l)

    /** À la première place vide ; déjà là, ou plus de place : inchangée. */
    fun ajoute(l: Lanceur): BarreLanceurs {
        if (ou(l) >= 0) return this
        val i = places.indexOf(null)
        return if (i < 0) this else place(i, l)
    }

    /** À la place [i] (ce qui y était s'en va) ; s'il était ailleurs, il quitte son ancienne place. */
    fun place(i: Int, l: Lanceur): BarreLanceurs {
        if (i !in places.indices) return this
        val p = places.map { if (it == l) null else it }.toMutableList()
        p[i] = l
        return avec(p)
    }

    fun retire(i: Int): BarreLanceurs = if (i !in places.indices) this else avec(places.toMutableList().also { it[i] = null })

    /** Vers la gauche (vers « Parler à Igor »). */
    fun avance(i: Int): BarreLanceurs = echange(i, i - 1)
    fun recule(i: Int): BarreLanceurs = echange(i, i + 1)

    private fun echange(i: Int, j: Int): BarreLanceurs {
        if (i !in places.indices || j !in places.indices) return this
        val p = places.toMutableList()
        p[i] = places[j]; p[j] = places[i]
        return avec(p)
    }

    /**
     * Un toucher sur un écran ou une application du catalogue : une place choisie le reçoit (« remplacer ») ; sinon,
     * déjà dans la barre, il en sort ; sinon il prend la première place vide (rien si la barre est pleine).
     */
    fun touche(l: Lanceur, choisie: Int?): BarreLanceurs = when {
        choisie != null -> place(choisie, l)
        ou(l) >= 0 -> retire(ou(l))
        else -> ajoute(l)
    }

    /** Ce que la barre de Route montre entre « Parler à Igor » et « Plus » : les places vides et les applications désinstallées disparaissent. */
    fun visibles(applications: List<ApplicationVue>): List<LanceurVu> = places.mapNotNull { it?.let { l -> vu(l, applications) } }

    /** Le lanceur tel qu'on le montre, avec le nom et le pictogramme choisis ; null : application désinstallée. */
    fun vu(l: Lanceur, applications: List<ApplicationVue>): LanceurVu? = Catalogue.vu(l, applications)?.let { v ->
        val p = perso[l] ?: return@let v
        v.copy(nom = p.nom ?: v.nom, picto = p.picto)
    }

    companion object {
        const val PLACES = 6
        private const val VERSION = "2"
        private val PAQUET = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
        val VIDE = BarreLanceurs(List(PLACES) { null })

        /** La première fois : le téléphone, puis les applications que l'autoradio met en raccourci (comme avant). */
        fun parDefaut(applications: List<ApplicationVue>): BarreLanceurs {
            val l = listOf<Lanceur>(Lanceur.Ecran(EcranLanceur.Telephone)) + applications.filter { it.raccourci }.map { Lanceur.Application(it.id) }
            return BarreLanceurs((l.take(PLACES) + List(PLACES) { null }).take(PLACES))
        }

        /** « 2;e:telephone;;a:org.exemple.app|Route|lieu;;e:carnet; » : après « | », le nom puis le pictogramme choisis. */
        fun ecrit(b: BarreLanceurs): String = (listOf(VERSION) + b.places.map { l ->
            val base = when (l) {
                null -> ""
                is Lanceur.Ecran -> "e:${l.ecran.cle}"
                is Lanceur.Application -> "a:${l.id}"
            }
            val p = l?.let { b.perso[it] }
            if (p == null || p.vide) base else "$base|${PersoLanceur.nomNet(p.nom).orEmpty()}|${p.picto?.cle.orEmpty()}"
        }).joinToString(";")

        /** Relit [ecrit] ; null : rien de gardé (ou une autre version) → l'hôte prend [parDefaut]. */
        fun lit(texte: String?): BarreLanceurs? {
            val champs = texte?.split(';') ?: return null
            if (champs.firstOrNull() !in setOf("1", VERSION)) return null
            val vus = mutableSetOf<Lanceur>()
            val perso = mutableMapOf<Lanceur, PersoLanceur>()
            val places = champs.drop(1).take(PLACES).map { brut ->
                val morceaux = brut.split('|')
                val c = morceaux[0]
                val l: Lanceur? = when {
                    c.startsWith("e:") -> EcranLanceur.entries.firstOrNull { it.cle == c.substring(2) }?.let { Lanceur.Ecran(it) }
                    c.startsWith("a:") -> c.substring(2).takeIf { it.length <= 200 && PAQUET.matches(it) }?.let { Lanceur.Application(it) }
                    else -> null
                }
                l?.takeIf { vus.add(it) }?.also {
                    val p = PersoLanceur(PersoLanceur.nomNet(morceaux.getOrNull(1)), PictoLanceur.de(morceaux.getOrNull(2)))
                    if (!p.vide) perso[it] = p
                }
            }
            return BarreLanceurs(places + List(PLACES - places.size) { null }, perso)
        }
    }
}

/** Les filtres du catalogue (puces au-dessus de la liste). */
enum class FiltreLanceurs(val nom: String) {
    Tous("toutes"), Igor("Igor"), Musique("musique"), Navigation("navigation"), Video("vidéo"), Outils("outils");

    fun garde(g: GenreApplication?): Boolean = when (this) {
        Tous -> true
        Igor -> g == null
        Musique -> g == GenreApplication.Musique || g == GenreApplication.Radio
        Navigation -> g == GenreApplication.Navigation
        Video -> g == GenreApplication.Video
        Outils -> g != null && g !in setOf(GenreApplication.Musique, GenreApplication.Radio, GenreApplication.Navigation, GenreApplication.Video)
    }
}

/** Ce qu'on peut mettre dans la barre : les écrans d'Igor, puis les applications de l'autoradio. */
object Catalogue {
    fun vu(l: Lanceur, applications: List<ApplicationVue>): LanceurVu? = when (l) {
        is Lanceur.Ecran -> LanceurVu(l, l.ecran.nom, null)
        is Lanceur.Application -> applications.firstOrNull { it.id == l.id }?.let { LanceurVu(l, it.nom, it.genre) }
    }

    fun entrees(applications: List<ApplicationVue>, filtre: FiltreLanceurs): List<LanceurVu> =
        (EcranLanceur.entries.map { LanceurVu(Lanceur.Ecran(it), it.nom, null) } + applications.map { LanceurVu(Lanceur.Application(it.id), it.nom, it.genre) })
            .filter { filtre.garde(it.genre) }

    /** Les filtres qui gardent au moins une entrée. */
    fun filtres(applications: List<ApplicationVue>): List<FiltreLanceurs> = FiltreLanceurs.entries.filter { f -> entrees(applications, f).isNotEmpty() }

    /** Le genre en un mot, sous le nom. */
    fun mot(g: GenreApplication?): String = when (g) {
        null -> "Igor"
        GenreApplication.Navigation -> "navigation"
        GenreApplication.Musique -> "musique"
        GenreApplication.Radio -> "radio"
        GenreApplication.Video -> "vidéo"
        GenreApplication.Son -> "son"
        GenreApplication.Vehicule -> "voiture"
        GenreApplication.Navigateur -> "navigateur"
        GenreApplication.Boutique -> "boutique"
        GenreApplication.Reglages -> "réglages"
        GenreApplication.Autre -> "outil"
    }
}
