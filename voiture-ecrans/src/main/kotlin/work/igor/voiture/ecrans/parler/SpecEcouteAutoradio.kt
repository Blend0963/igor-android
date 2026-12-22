package work.igor.voiture.ecrans.parler

/*
 * Croquis 170 (choix de l'utilisateur, 21 décembre 2026) : « Parler à Igor » sur l'autoradio prend le geste A2 du mur
 * (croquis 168, style S1 Liquide), un peu plus vif. La tuile s'étire sur toute la rangée du bas sur un ressort, les
 * autres lanceurs se dissolvent, l'écran passe derrière une vitre ; la vitesse reste nette par-dessus, et la manœuvre
 * aussi pendant un guidage (V2b). En roulant, une seule ligne à lire ; Stop en bas à droite.
 *
 * Le flou de Compose (`RenderEffect`) n'existe qu'à partir d'Android 12 (API 31) ; l'autoradio affiche « Android 13 »
 * mais tourne en vrai sous Android 10 ou 11 : le palier se choisit par `Build.VERSION.SDK_INT` (VC). Tout est pur ici
 * (essayé sur la JVM) ; le dessin (ZoneParler.kt, Vitre.kt) ne fait que lire ces valeurs. Durées non essayées sur le
 * vrai autoradio.
 */

/** Palier 1 : le vrai flou ; palier 2 : voile sombre, désaturé, léger recul (Android 10 et 11). */
enum class PalierVitre { Flou, Voile }

/** [flouDp] : rayon du flou ; [voile] : opacité du noir posé dessus ; [saturation] : 1 = intacte ; [recul] : échelle. */
data class ValeursVitre(val flouDp: Float, val voile: Float, val saturation: Float, val recul: Float)

/** Ce qui reste net par-dessus la vitre. */
enum class Nette { Vitesse, Manoeuvre }

/** Ce que montre la zone. */
enum class SorteZone { Ecoute, Musique, Reflechit, Repond, Echec }

/** Ce que fait un toucher sur la zone (hors de ses boutons). */
enum class AppuiZone { Annuler, Rien }

object SpecEcouteAutoradio {
    // ── Le geste (ms) ──
    const val LANCEURS_MS = 200
    const val VITRE_MS = 320
    const val MONTE_MS = 500
    const val RETOUR_MS = 300
    const val LIBELLE_MS = 1_500L
    const val REDUIT_MS = 150
    /** Le ressort de la tuile : ζ 0,74, ω 18 rad/s (raideur ω²), il dépasse d'environ 3 % et se pose en ≈ 380 ms. */
    const val RESSORT_AMORTI = 0.74f
    const val RESSORT_RAIDEUR = 324f
    /** Les lanceurs se dissolvent : ils descendent de 16 dp, floutés de 6 dp (vrai flou seulement). */
    const val LANCEURS_DESCENTE_DP = 16f
    const val LANCEURS_FLOU_DP = 6f

    // ── Les tailles (dp de la planche 1024 × 600, agrandies d'un bloc à 1280 × 720) ──
    // Croquis 172, planche C : la rangée des lanceurs fait 76, à 12 des bords, 8 entre deux tuiles ; un bouton fait 64.
    const val RANGEE = 76
    /** La réponse d'une seule ligne : la zone monte d'un cran, « Arrêter » sur la même rangée. */
    const val RANGEE_REPONSE = 92
    const val MARGE = 12
    const val ECART_TUILES = 8f
    const val LIGNE = 34
    const val STOP_L = 220
    const val STOP_H = 64
    /** La zone ne monte jamais plus haut : la vitesse et la manœuvre restent au-dessus. */
    const val HAUTEUR_MAX = 230
    const val MANOEUVRE_PROCHE_M = 300

    fun duree(ms: Int, reduits: Boolean): Int = if (reduits) REDUIT_MS else ms

    fun palier(sdk: Int): PalierVitre = if (sdk >= 31) PalierVitre.Flou else PalierVitre.Voile

    fun vitre(p: PalierVitre, guidage: Boolean): ValeursVitre = when (p) {
        // Croquis 175 (« .c-vi ») : flou de 5, saturation à 35 %, luminosité à 50 %, en guidage ou non.
        PalierVitre.Flou -> ValeursVitre(5f, 0.50f, 0.35f, 0.985f)
        PalierVitre.Voile -> ValeursVitre(0f, 0.62f, 0.30f, 0.985f)
    }

    fun nettes(guidage: Boolean): Set<Nette> = if (guidage) setOf(Nette.Vitesse, Nette.Manoeuvre) else setOf(Nette.Vitesse)

    /** À l'arrêt seulement si l'OBD lit une vitesse nulle ; sans vitesse lue, on compte en roulant (une ligne). */
    fun enRoulant(vitesseKmh: Double?): Boolean = vitesseKmh == null || vitesseKmh > 0.5

    fun lignesReponse(enRoulant: Boolean): Int = if (enRoulant) 1 else 3

    /** La hauteur de la zone (dp) : une rangée, sauf pour répondre (elle monte d'un cran), et jamais près d'une manœuvre. */
    fun hauteurZone(s: SorteZone, lignes: Int, proche: Boolean, boutons: Boolean = false): Int = when {
        s != SorteZone.Repond -> RANGEE
        // À moins de 300 m d'une manœuvre, la réponse tient sur une rangée (croquis 172 : 92 de haut).
        proche || reponseEnRang(lignes, boutons) -> RANGEE_REPONSE
        else -> (16 + lignes.coerceIn(1, 3) * LIGNE + 12 + STOP_H + 12 + 14).coerceAtMost(HAUTEUR_MAX)
    }

    /** La réponse tient sur une rangée (« Arrêter » à droite) : une seule ligne à lire, et aucun autre bouton à poser. */
    fun reponseEnRang(lignes: Int, boutons: Boolean): Boolean = lignes <= 1 && !boutons

    /** « 300 m », « 1,2 km », « ≈ 250 m » → des mètres ; null : pas une distance. */
    fun metres(d: String?): Int? {
        val m = Regex("""(\d+(?:[.,]\d+)?)\s*(km|m)\b""").find(d ?: return null) ?: return null
        val n = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        return Math.round(if (m.groupValues[2] == "km") n * 1000 else n).toInt()
    }

    fun manoeuvreProche(distance: String?): Boolean = metres(distance)?.let { it <= MANOEUVRE_PROCHE_M } ?: false

    fun appui(s: SorteZone): AppuiZone = when (s) {
        SorteZone.Ecoute, SorteZone.Musique, SorteZone.Reflechit -> AppuiZone.Annuler
        SorteZone.Repond, SorteZone.Echec -> AppuiZone.Rien
    }

    /** Le mot laissé 1,5 s dans la tuile après un arrêt à la main. */
    fun motFin(s: SorteZone): String = if (appui(s) == AppuiZone.Annuler) "Annulé" else "Arrêté"

    /** Les mots entendus sur une ligne : la fin, au début d'un mot, après « … ». */
    fun motsEcoute(p: String, max: Int = 56): String {
        val t = p.trim()
        if (t.length <= max) return t
        val depart = t.length - max
        val mot = t.indexOf(' ', depart).takeIf { it in depart until depart + 16 }?.plus(1) ?: depart
        return "… " + t.substring(mot)
    }

    /** La largeur d'une tuile de la rangée de [n] tuiles sur [largeur] dp. */
    fun largeurTuile(largeur: Float, n: Int): Float = if (n <= 1) largeur else (largeur - ECART_TUILES * (n - 1)) / n

    fun sorte(e: EtatParler): SorteZone = when (e) {
        is EtatParler.Ecoute -> SorteZone.Ecoute
        is EtatParler.Musique -> SorteZone.Musique
        is EtatParler.Reflechit -> SorteZone.Reflechit
        is EtatParler.Repond -> SorteZone.Repond
        is EtatParler.Echec -> SorteZone.Echec
    }
}
