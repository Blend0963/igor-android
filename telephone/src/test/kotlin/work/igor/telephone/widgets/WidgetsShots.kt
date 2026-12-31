package work.igor.telephone.widgets

import android.graphics.Color
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.layout.fillMaxSize
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import work.igor.commun.coeur.Agenda
import work.igor.commun.coeur.CalendrierAgenda
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.commun.coeur.SorteCalendrier
import work.igor.commun.meteo.CaseMoment
import work.igor.commun.meteo.CouleurVigilance
import work.igor.commun.meteo.HeureMoment
import work.igor.commun.meteo.JaugeCase
import work.igor.commun.meteo.LieuMeteoMoment
import work.igor.commun.meteo.MeteoMoment
import work.igor.commun.meteo.Moment
import work.igor.commun.meteo.MomentListe
import work.igor.commun.meteo.NiveauMoment
import work.igor.commun.meteo.OuvreMoment
import work.igor.commun.meteo.TonCase
import work.igor.commun.meteo.TypeCase
import work.igor.commun.meteo.VigilanceMoment
import work.igor.telephone.ContenuAgendaWidget
import work.igor.telephone.EtatWidgetAgenda
import java.time.ZoneId
import java.time.ZonedDateTime

/*
 * Les deux widgets du téléphone (conception « widget vivant v2 ») dessinés par le vrai Glance (RemoteViews appliquées),
 * sur un fond d'écran d'accueil sombre, aux tailles et aux moments des croquis 186 et 187. Données inventées.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
class WidgetsShots {
    // 1240 px de large (451 dp) : le widget large de 400 dp et ses marges y tiennent (à 1080, son bord droit était coupé).
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 1720, screenWidth = 1800)), appCompatEnabled = false)

    private val zone = ZoneId.of("Europe/Paris")
    private fun a(j: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, zone).toInstant().toEpochMilli()

    private fun dessine(l: Float, h: Float, contenu: @Composable () -> Unit) {
        val ctx = paparazzi.context
        val d = ctx.resources.displayMetrics.density
        // Sur un téléphone, Android accorde la densité des images à celle de l'écran ; ici, un autre essai a pu la changer.
        android.graphics.Bitmap::class.java.getDeclaredMethod("setDefaultDensity", Int::class.javaPrimitiveType).apply { isAccessible = true }.invoke(null, ctx.resources.displayMetrics.densityDpi)
        val rv = runBlocking { GlanceRemoteViews().compose(ctx, DpSize(l.dp, h.dp)) { contenu() }.remoteViews }
        val fond = FrameLayout(ctx).apply { setBackgroundColor(Color.rgb(10, 10, 10)); setPadding((16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt()) }
        val v = rv.apply(ctx, fond)
        fond.addView(v, FrameLayout.LayoutParams((l * d).toInt(), (h * d).toInt()))
        // Le gabarit : le widget posé sur un écran d'accueil sombre et uni, qui remplit toute la capture (avant, un cadre
        // noir à ses mesures sur l'aplat gris de l'outil : on aurait dit un widget entouré d'un cadre coupé).
        fond.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        paparazzi.snapshot(fond)
    }

    // — Le widget vivant B (4 × 4) —

    private val L = 346f
    private val H = 428f

    private fun moment(niveau: NiveauMoment, phrase: String, mot: String?) = Moment("m", niveau, "journee", phrase, mot, "", 0, emptyList())
    private fun case(id: String, type: TypeCase, ton: TonCase, titre: String, texte: String, apparu: Long = 1, large: Boolean = false,
                     ouvre: OuvreMoment? = null, jauge: JaugeCase? = null, avancement: Double? = null) =
        CaseMoment(id, type, ton, titre, texte, large, apparu, ouvre, jauge, avancement)

    private fun vivant(maintenant: Long, l: MomentListe, tel: TelephoneLocal, agendaPose: Boolean = false, horsLigne: Boolean = false, h: Float = H, l0: Float = L,
                       bourse: List<work.igor.commun.bourse.LigneBourse> = emptyList(),
                       portefeuille: work.igor.commun.bourse.Portefeuille? = null, masque: Boolean = false,
                       transports: work.igor.commun.explorer.BandeFavoris.Bande? = null, comptes: ComptesAffiches? = null, musique: MusiqueAffichee? = null) =
        dessine(l0, h) {
            ContenuVivantWidget(EtatVivantWidget.Pret(l, maintenant - 31 * 60_000, horsLigne), false, DpSize(l0.dp, h.dp), maintenant, zone, "jeton",
                tel, agendaPose, PagesBourse.de(bourse, portefeuille, masque), transports, comptes = comptes, musique = musique, images = pochettes)
        }

    private val valeurs = listOf(
        work.igor.commun.bourse.LigneBourse("S&P 500", "^GSPC", 6012.4, "pts", 0.42, true, listOf(5990.0, 5995.0, 6001.0, 5998.0, 6004.0, 6010.0, 6008.0, 6012.4)),
        work.igor.commun.bourse.LigneBourse("Air Liquide", "AI.PA", 171.32, "€", -0.85, true, listOf(173.0, 172.6, 172.1, 171.9, 171.5, 171.32)),
        work.igor.commun.bourse.LigneBourse("Amundi PEA Emerging", "PAEEM.PA", 33.28, "€", 0.08, true, listOf(33.1, 33.2, 33.12, 33.25, 33.2, 33.3, 33.22, 33.28)),
        work.igor.commun.bourse.LigneBourse("CAC 40", "^FCHI", 8104.0, "pts", 0.21, true, listOf(8080.0, 8092.0, 8085.0, 8099.0, 8104.0)),
    )

    // — Croquis 161 : les transports favoris, près de l'arrêt ; en vert les heures du direct —
    private fun favori(ligne: String, direction: String, mode: String, couleur: String) =
        work.igor.commun.explorer.FavoriTransport("Charles de Gaulle – Étoile", 48.8738, 2.2950, mode, ligne, direction, couleur)
    private fun depart(f: work.igor.commun.explorer.FavoriTransport, t: Long, min: Int, direct: Boolean) =
        work.igor.commun.explorer.Depart(f.mode, f.ligne, f.couleur, "", f.direction, "", min, direct, 0, "", t + min * 60_000L)
    private fun bandeTransports(t: Long, quatre: Boolean): work.igor.commun.explorer.BandeFavoris.Bande {
        val m1 = favori("1", "La Défense", "Métro", "#FFCE00")
        val a = favori("A", "Saint-Germain-en-Laye", "RER", "#E2231A")
        val b30 = favori("30", "Gare de l'Est", "Bus", "#6E8494")
        val m6 = favori("6", "Nation", "Métro", "#83C491")
        val favs = listOf(m1, a, b30) + if (quatre) listOf(m6) else emptyList()
        val s = work.igor.commun.explorer.ZoneFavoris.StationProche("Charles de Gaulle – Étoile", m1.position, if (quatre) 320 else 180, favs)
        val d = listOf(depart(m1, t, 1, true), depart(m1, t, 5, true), depart(a, t, 2, false), depart(a, t, 9, false),
            depart(b30, t, 6, true), depart(b30, t, 21, false)) + if (quatre) listOf(depart(m6, t, 12, true)) else emptyList()
        return work.igor.commun.explorer.BandeFavoris.de(s, d, t)!!
    }

    @Test fun vivantTransportsFavoris() { val (t, l) = matin(); vivant(t, l, TelephoneLocal(92, false, false), transports = bandeTransports(t, false)) }

    /** Relecture : un widget bas avec la Bourse ; la bande garde ce qui tient, rien n'est rogné en bas. */
    @Test fun vivantTransportsPetit() { val (t, l) = matin(); vivant(t, l, TelephoneLocal(92, false, false), h = 300f, bourse = valeurs, transports = bandeTransports(t, true)) }

    @Test fun vivantTransportsUnAutre() { val (t, l) = matin(); vivant(t, l, TelephoneLocal(92, false, false), transports = bandeTransports(t, true)) }

    /** 16 décembre : la bande Bourse sous la météo, deux cases ; la place libre se partage, rien n'est étiré. */
    @Test fun vivantBourse() { val (t, l) = matin(); vivant(t, l.copy(cases = l.cases.take(2)), TelephoneLocal(92, false, false), bourse = valeurs) }

    private val portefeuille = work.igor.commun.bourse.Portefeuille(
        listOf(work.igor.commun.bourse.LigneCalculee("Air Liquide", 42.5, 112.64, 4787.2, 7281.1, 2493.9, 52.1, -0.85, "EUR"),
            work.igor.commun.bourse.LigneCalculee("Nvidia", 3.0, 90.0, 270.0, null, null, null, null, null)),
        work.igor.commun.bourse.TotalPortefeuille(4787.2, 7281.1, 2493.9, 52.1, -0.85), 1, "EUR")

    /** Croquis 145 E : le portefeuille en tête de la bande, une valeur sans cours (« sans 1 valeur »). */
    @Test fun vivantPortefeuille() { val (t, l) = matin(); vivant(t, l.copy(cases = l.cases.take(2)), TelephoneLocal(92, false, false), bourse = valeurs, portefeuille = portefeuille) }

    /** « Masquer les montants » : seuls les pourcentages restent. */
    @Test fun vivantPortefeuilleMasque() { val (t, l) = matin(); vivant(t, l.copy(cases = l.cases.take(2)), TelephoneLocal(92, false, false), bourse = valeurs, portefeuille = portefeuille, masque = true) }

    /** 16 décembre (capture de l'utilisateur, 11 h 22) : grand widget, une case, la bourse ; la météo ne prend plus tout. */
    @Test fun vivantGrandBourse() {
        val (t, l) = matin()
        vivant(t, l.copy(liste = listOf(moment(NiveauMoment.JOURNEE, "Il fait 3 °C, ciel couvert, sans pluie probable avant ce soir. Premier rendez-vous à 10:30.", "sans pluie")),
            cases = l.cases.take(1)), TelephoneLocal(92, false, false), h = 520f, bourse = valeurs)
    }

    private fun matin(): Pair<Long, MomentListe> {
        val t = a(11, 7, 42)
        val pluie = mapOf(13 to 1.2, 14 to 2.0, 15 to 0.9, 16 to 0.2, 12 to 0.3)
        val meteo = MeteoMoment(4.0, "Couvert", LieuMeteoMoment.MAISON, (7..18).map { h -> HeureMoment(h, 4.0 + (if (h < 14) (h - 7) * 0.9 else (21 - h) * 0.7), pluie[h] ?: 0.0,
            code = when { (pluie[h] ?: 0.0) >= 0.5 -> 63; h < 9 -> 2; h < 12 -> 3; else -> 1 }, jour = h in 8..16) }, 12.0, null)
        return t to MomentListe(t, listOf(moment(NiveauMoment.JOURNEE, "Bonjour. 4° et pluie vers 13 h : prenez le parapluie. Premier rendez-vous à 10:30.", "pluie vers 13 h")), meteo, listOf(
            case("rdv", TypeCase.RDV, TonCase.CALME, "10:30", "Prochain rendez-vous", ouvre = OuvreMoment.Agenda),
            case("piles", TypeCase.PILES, TonCase.SAVOIR, "15 %", "Pile capteur cave", apparu = t - 3 * 60_000),
            case("maison", TypeCase.MAISON, TonCase.CALME, "Tout fermé", "20° dedans"),
            case("lv", TypeCase.APPAREIL, TonCase.CALME, "Fini", "Lave-vaisselle"),
        ), 2)
    }

    @Test fun vivantMatinCalme() { val (t, l) = matin(); vivant(t, l, TelephoneLocal(92, false, false)) }

    @Test fun vivantSoireeTele() {
        val t = a(11, 21, 14)
        val meteo = MeteoMoment(6.0, "nuit sèche", LieuMeteoMoment.MAISON, (21..32).map { h -> HeureMoment(h % 24, 6.0 - (h - 21) * 0.3, 0.0, code = if (h < 26) 0 else 45, jour = false) }, 8.0, null)
        vivant(t, MomentListe(t, listOf(moment(NiveauMoment.LOISIRS, "Au salon, « Les Carnets du large » : encore 25 min. Léa vous a écrit, et le téléphone est à 23 %.", "« Les Carnets du large »")), meteo, listOf(
            case("tv", TypeCase.MEDIA, TonCase.LOISIRS, "Les Carnets du large", "Salon · épisode 4 · encore 25 min", large = true, avancement = 0.62),
            case("msg", TypeCase.MESSAGES, TonCase.CALME, "3 messages", "Léa · 2 · SMS · 1", apparu = t - 2 * 60_000, ouvre = OuvreMoment.Conversation),
            case("bat", TypeCase.BATTERIE, TonCase.SAVOIR, "23 %", "À brancher"),
        ), 2), TelephoneLocal(23, false, false))
    }

    @Test fun vivantAlerte() {
        val t = a(11, 14, 5)
        val pluie = listOf(0.6, 0.8, 0.9, 1.0, 2.2, 2.6, 3.0, 2.4, 2.0, 1.6, 1.4, 1.2)
        val meteo = MeteoMoment(11.0, "Venteux", LieuMeteoMoment.ICI, (0 until 12).map { i -> HeureMoment((14 + i) % 24, 11.0 - i * 0.4, pluie[i], code = if (i in 6..8) 95 else 81, jour = i < 4) }, 64.0,
            VigilanceMoment(CouleurVigilance.ORANGE, "Vigilance orange vent · maison · 18 h → 6 h"))
        vivant(t, MomentListe(t, listOf(moment(NiveauMoment.ALERTE, "Le serveur du homelab est à 84 °C et grimpe. Vigilance orange vent dès 18 h à la maison.", "serveur du homelab")), meteo, listOf(
            case("homelab", TypeCase.JAUGE, TonCase.ALERTE, "Homelab 84 °C", "Normal 55 °C · ventilateur à fond", apparu = t - 4 * 60_000, large = true,
                ouvre = OuvreMoment.Conversation, jauge = JaugeCase(84.0, 55.0, "°C", 20.0, 100.0, listOf(55.0, 56.0, 58.0, 60.0, 64.0, 70.0, 74.0, 78.0, 80.0, 82.0, 83.0, 84.0))),
            case("volets", TypeCase.MAISON, TonCase.ALERTE, "Ouverts", "Volets du salon", apparu = t - 60_000),
            case("console", TypeCase.MEDIA, TonCase.LOISIRS, "2 h 10", "Console · Astral Drift"),
        ), 2), TelephoneLocal(64, true, true))
    }

    // — Croquis 186, planche A : une composition par taille ; croquis 187 : la place selon le moment —

    private fun calme(): Pair<Long, MomentListe> {
        val t = a(10, 15, 38)
        val meteo = MeteoMoment(10.0, "Couvert", LieuMeteoMoment.ICI, (0 until 12).map { i -> val h = (15 + i) % 24
            HeureMoment(h, listOf(10.0, 11.0, 11.0, 11.0, 10.0, 10.0, 10.0, 9.0, 9.0, 9.0, 9.0, 9.0)[i], 0.0, code = when { i < 4 -> 3; i < 8 -> 2; else -> 0 }, jour = i < 3) }, 12.0, null)
        return t to MomentListe(t, listOf(moment(NiveauMoment.JOURNEE, "Il fait 10 °C avec un ciel couvert ; pas de pluie probable dans les 12 prochaines heures.", null)), meteo, listOf(
            case("rdv", TypeCase.RDV, TonCase.CALME, "10:30", "Prochain rendez-vous", ouvre = OuvreMoment.Agenda),
            case("piles", TypeCase.PILES, TonCase.SAVOIR, "15 %", "Pile capteur cave")), 2)
    }
    private val tel = TelephoneLocal(92, false, false)

    // — Croquis 243 : la musique sur l'écran d'accueil. Titres, artistes et pochettes inventés —

    private val pochettes: Map<String, android.graphics.Bitmap> by lazy {
        fun art(haut: Long, bas: Long, dessin: android.graphics.Canvas.(android.graphics.Paint) -> Unit) = android.graphics.Bitmap.createBitmap(400, 400, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
            val c = android.graphics.Canvas(b); val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.shader = android.graphics.LinearGradient(0f, 0f, 400f, 400f, haut.toInt(), bas.toInt(), android.graphics.Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 400f, 400f, p); p.shader = null
            c.scale(4f, 4f); c.dessin(p)
        }
        fun trace(d: String) = androidx.core.graphics.PathParser.createPathFromPathData(d)
        mapOf(
            "marees" to art(0xFF3C2F63, 0xFFD9775B) { p -> p.color = 0xFFF3C98B.toInt(); drawCircle(62f, 40f, 20f, p); p.color = 0xFF241B3F.toInt(); drawPath(trace("M0 74q25 -22 50 -6t50 -10v42H0z"), p) },
            "digue" to art(0xFF17424A, 0xFF5FB7A6) { p -> p.color = 0xFF0F2A30.toInt(); drawPath(trace("M0 80L30 38l20 24 18 -30 32 48v20H0z"), p) },
            "heures" to art(0xFF5A2A38, 0xFFE0A15C) { p -> p.color = 0xFF2C131C.toInt(); p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 11f; drawPath(trace("M20 100V30M40 100V50M60 100V20M80 100V44"), p) },
        )
    }
    private fun titre(n: String, a: String, image: String?) = work.igor.voiture.musique.ElementMusique("deezer://track/$n", work.igor.voiture.musique.TypeMusique.Titre, n, a, image = image, favori = true)
    private val marees = MusiqueAffichee("media_player.auto", work.igor.voiture.musique.GenreEnceinte.Voiture, "Autoradio", false, true, "Les Marées lentes", "Nora Vasseur", 232, 84, 0, "marees",
        courant = titre("Les Marées lentes", "Nora Vasseur", "marees"), suite = listOf(titre("Vers la digue", "Atelier Six", "digue"), titre("Quatre heures", "Les Voix du quai", "heures"), titre("Bois flotté", "Nora Vasseur", null)))
    private fun playlist(n: String, image: String?) = RaccourciMusique(n, image, work.igor.voiture.musique.ElementMusique("library://playlist/$n", work.igor.voiture.musique.TypeMusique.Playlist, n, image = image))
    private val raccourcis = listOf(playlist("Trajet du soir", "digue"), playlist("Favoris", "heures"), RaccourciMusique("Mix du jour", cle = "mois"), playlist("Nora Vasseur", "marees"),
        playlist("Dimanche au bord de l'eau", "digue"), playlist("Cuisine", null))
    private fun musique(l: Float, h: Float, e: EtatMusiqueWidget) = dessine(l, h) { ContenuMusiqueWidget(e, pochettes, DpSize(l.dp, h.dp), 0, IntentionsMusique.AUCUNE) }
    private fun avec(m: MusiqueAffichee = marees) = EtatMusiqueWidget(musique = m)
    private val pause = marees.copy(joue = false, ici = true, nom = "Téléphone", genre = work.igor.voiture.musique.GenreEnceinte.Telephone)
    private val longue = marees.copy(titre = "La très longue traversée des marais salants, deuxième mouvement", artiste = "Orchestre imaginaire de la baie des Trépassés", nom = "Salle à manger et véranda + 2", genre = work.igor.voiture.musique.GenreEnceinte.Maison, pochette = null)

    private fun igorMusique(h: Float, m: MusiqueAffichee = marees, l0: Float = L) { val (t, l) = calme(); vivant(t, l.copy(cases = emptyList()), tel, h = h, l0 = l0, bourse = valeurs, musique = m.copy(recueA = t)) }
    @Test fun igorMusique43() = igorMusique(276f)
    @Test fun igorMusique44() = igorMusique(H)
    @Test fun igorMusique42() = igorMusique(176f)
    @Test fun igorMusiquePause() = igorMusique(276f, pause)
    @Test fun igorMusiqueLongue() = igorMusique(H, longue)
    @Test fun igorMusiqueLarge() = igorMusique(286f, l0 = 570f)
    @Test fun musique41() = musique(346f, 92f, avec())
    @Test fun musique22() = musique(166f, 166f, avec())
    @Test fun musique42() = musique(346f, 176f, avec())
    @Test fun musique44() = musique(346f, 428f, avec())
    @Test fun musique43() = musique(346f, 276f, avec())
    @Test fun musique45() = musique(346f, 540f, avec())
    @Test fun musique41Pause() = musique(346f, 92f, avec(pause))
    @Test fun musique21() = musique(166f, 80f, avec())
    @Test fun musiqueEtroite42() = musique(250f, 130f, avec())
    @Test fun musiqueLongue41() = musique(346f, 92f, avec(longue))
    @Test fun musiqueLongue22() = musique(166f, 166f, avec(longue))
    @Test fun musiqueLongue42() = musique(346f, 176f, avec(longue))
    @Test fun musiqueLongue44() = musique(300f, 400f, avec(longue))
    /** Une radio : ni durée, ni cœur, ni mix. */
    @Test fun musiqueRadio44() = musique(346f, 428f, avec(marees.copy(titre = "Radio des Dunes", artiste = null, dureeS = null, positionS = null, courant = null, suite = emptyList())))
    @Test fun raccourcis42() = musique(346f, 176f, EtatMusiqueWidget(raccourcis = raccourcis))
    @Test fun raccourcis44() = musique(346f, 428f, EtatMusiqueWidget(raccourcis = raccourcis))
    @Test fun raccourcis22() = musique(166f, 166f, EtatMusiqueWidget(raccourcis = raccourcis))
    @Test fun raccourcis41() = musique(346f, 92f, EtatMusiqueWidget(raccourcis = raccourcis))
    @Test fun raccourcisVide() = musique(346f, 176f, EtatMusiqueWidget())
    @Test fun musiqueNonAppaire() = musique(346f, 176f, EtatMusiqueWidget(permis = false))

    @Test fun igor42() { val (t, l) = calme(); vivant(t, l, tel, h = 176f, bourse = valeurs) }
    @Test fun igor43() { val (t, l) = calme(); vivant(t, l.copy(cases = emptyList()), tel, h = 276f, bourse = valeurs) }
    @Test fun igor43Pluie() {
        val t = a(10, 7, 42)
        val mm = mapOf(11 to 1.2, 12 to 2.0, 13 to 3.4, 14 to 2.8, 15 to 2.1)
        val m = MeteoMoment(8.0, "Pluie", LieuMeteoMoment.ICI, (7..18).map { h -> HeureMoment(h, if (h == 13) 10.0 else if (h in 9..15) 9.0 else 8.0, mm[h] ?: 0.0, code = if (h in mm) 63 else 3, jour = h in 8..17) }, 70.0,
            VigilanceMoment(CouleurVigilance.JAUNE, "Vigilance jaune · vent"))
        vivant(t, MomentListe(t, listOf(moment(NiveauMoment.SAVOIR, "8 °C. Pluie de 11 h à 16 h et vent fort : prenez le parapluie, pas le vélo.", "Pluie de 11 h à 16 h")), m, emptyList(), 2), tel, h = 276f)
    }
    @Test fun igor44() { val (t, l) = calme(); vivant(t, l.copy(cases = emptyList()), tel, bourse = valeurs) }
    @Test fun igor45() { val (t, l) = calme(); vivant(t, l, tel, h = 540f, bourse = valeurs) }
    /** Croquis 189 A : les comptes en une ligne (proposition 1), côte à côte quand il y a la place (proposition 2), masqués. */
    private fun comptes(h: Float, masque: Boolean) { val (t, l) = calme(); vivant(t, l.copy(liste = listOf(moment(NiveauMoment.JOURNEE, "Rien à signaler. Pas de pluie avant demain.", null)), cases = emptyList()), tel, h = h, bourse = valeurs.take(2),
        comptes = ComptesAffiches(work.igor.commun.ComptesCourants(listOf("Personnel" to 1840.0, "Commun" to 1400.0)), masque)) }
    @Test fun igorComptes() = comptes(H, false)
    @Test fun igorComptesLigne() = comptes(382f, false)
    @Test fun igorComptesMasques() = comptes(H, true)
    @Test fun igorLarge() { val (t, l) = calme(); vivant(t, l, tel, h = 286f, l0 = 570f, bourse = valeurs) }
    @Test fun igorMatinTransports() { val (t, l) = matin(); vivant(t, l.copy(liste = listOf(moment(NiveauMoment.JOURNEE, "Bonjour. Pluie vers 13 h : prenez le parapluie.", "Pluie vers 13 h")), cases = emptyList()), tel, bourse = valeurs, transports = bandeTransports(t, false)) }
    @Test fun igorUrgence() {
        val t = a(10, 15, 38); val (_, l) = calme()
        val fuite = Moment("eau", NiveauMoment.SECURITE, "maison", "Fuite d'eau détectée à la cave", null, "Capteur de la cave", t - 60_000, listOf(work.igor.commun.meteo.ActionMoment("Demander à Igor", OuvreMoment.Demander)))
        vivant(t, l.copy(liste = listOf(fuite), meteo = l.meteo!!.copy(vent = 70.0, vigilance = VigilanceMoment(CouleurVigilance.JAUNE, "Vent violent"))), tel, bourse = valeurs, transports = bandeTransports(t, false))
    }
    @Test fun igorSoir() {
        val t = a(10, 21, 10); val (_, l) = calme()
        val m = MeteoMoment(7.0, "Ciel clair", LieuMeteoMoment.MAISON, (0 until 12).map { i -> HeureMoment((21 + i) % 24, 7.0 - i * 0.2, 0.0, code = if (i < 6) 0 else 2, jour = i > 10) }, 8.0, null)
        vivant(t, l.copy(liste = listOf(moment(NiveauMoment.JOURNEE, "Demain, premier rendez-vous à 09:00. La maison est fermée.", "09:00")), meteo = m, cases = listOf(
            case("rdv", TypeCase.RDV, TonCase.CALME, "09:00", "Demain · Point d'équipe"), case("maison", TypeCase.MAISON, TonCase.CALME, "Maison", "Tout fermé"),
            case("bat", TypeCase.BATTERIE, TonCase.SAVOIR, "18 %", "Téléphone à brancher"))), tel, bourse = valeurs)
    }

    /** Hors ligne : la dernière lecture, « dernier relevé » ; l'agenda posé retire la case du rendez-vous. */
    @Test fun vivantHorsLigneAgendaPose() { val (t, l) = matin(); vivant(t, l, TelephoneLocal(92, false, false), agendaPose = true, horsLigne = true) }

    /** Un site plus ancien (paquet v1) : la phrase seule, sans météo ni cases. */
    @Test fun vivantPaquetV1() {
        val (t, l) = matin()
        val autres = listOf(Moment("p", NiveauMoment.SAVOIR, "maison", "La pile du capteur de la cave est à 15 %.", null, "", 0, emptyList()),
            Moment("j", NiveauMoment.LOISIRS, "loisirs", "Astral Drift sur la console depuis 1 h 40.", null, "", 0, emptyList()))
        vivant(t, MomentListe(t, l.liste + autres), TelephoneLocal(81, false, false), h = 250f)
    }

    /** 12 décembre (capture de l'utilisateur) : grand widget, aucune case, phrase longue : plus de « … », la bande remplit. */
    @Test fun vivantSansCases() {
        val (t, l) = matin()
        vivant(t, l.copy(liste = listOf(moment(NiveauMoment.JOURNEE, "Il fait 3 °C et le ciel est couvert ; aucune pluie n'est prévue dans les 12 prochaines heures, " +
            "mais une averse est possible vers 20 h. Couvrez-vous si vous sortez ce soir.", "aucune pluie")), cases = emptyList()), TelephoneLocal(92, false, false), h = 480f)
    }

    /** Une phrase trop longue pour la place : elle défile au doigt (les premières lignes se voient). */
    @Test fun vivantPhraseQuiDefile() {
        val (t, l) = matin()
        vivant(t, l.copy(liste = listOf(moment(NiveauMoment.JOURNEE, "Bonjour. 4° et pluie vers 13 h : prenez le parapluie. Premier rendez-vous à 10:30 au cabinet, " +
            "comptez vingt minutes de trajet avec la pluie. Le lave-vaisselle a fini, la pile du capteur de la cave est à 15 %, et la maison est toute fermée.", "pluie vers 13 h"))),
            TelephoneLocal(92, false, false), h = 330f)
    }

    @Test fun vivantBas() { val (t, l) = matin(); vivant(t, l, TelephoneLocal(92, false, false), h = 270f) }

    @Test fun widgetRetire() = dessine(250f, 110f) { CarteWidget(androidx.glance.GlanceModifier.fillMaxSize()) { OuvrezIgorWidget("Igor", WidgetRetire.MESSAGE) } }

    // — L'agenda dans l'habit de B —

    private val agenda = Agenda("Europe/Paris", listOf(
        CalendrierAgenda("perso", "Perso", 0xFFE2A94AL, SorteCalendrier.LOCAL, true, true, true),
        CalendrierAgenda("famille", "Famille", 0xFF5CC28FL, SorteCalendrier.LOCAL, true, true, false),
        CalendrierAgenda("travail", "Travail", 0xFFA98BF0L, SorteCalendrier.LOCAL, true, true, false),
    ), null)

    private fun o(id: String, cal: String, titre: String, de: Long, fin: Long, journee: Boolean = false) = OccurrenceAgenda(id, id, cal, titre, de, fin, journee)

    private val mois = listOf(
        o("e1", "travail", "Point d'équipe", a(1, 9), a(1, 10)), o("e2", "perso", "Coiffeur", a(4, 11), a(4, 12)),
        o("e3", "famille", "Anniversaire de Jules", a(5, 0), a(6, 0), journee = true), o("e4", "travail", "Revue", a(7, 14), a(7, 15)),
        o("e5", "travail", "Point d'équipe", a(8, 9), a(8, 10)),
        o("banque", "perso", "Banque : le prêt", a(10, 10, 30), a(10, 11, 15)), o("dej", "famille", "Déjeuner avec Léa", a(10, 12, 30), a(10, 13, 45)),
        o("guitare", "perso", "Cours de guitare", a(10, 18), a(10, 19)),
        o("equipe", "travail", "Point d'équipe", a(11, 9), a(11, 10)), o("ciné", "famille", "Cinéma", a(11, 20), a(11, 22)),
        o("noel", "famille", "Marché de Noël", a(13, 0), a(14, 0), journee = true), o("p14", "travail", "Point d'équipe", a(14, 9), a(14, 10)),
        o("chantier", "travail", "Réunion de chantier", a(15, 14), a(15, 15)), o("garage", "perso", "Garage : pneus hiver", a(15, 16, 30), a(15, 17)),
        o("diner", "famille", "Dîner chez Marc", a(15, 19, 30), a(15, 22)), o("train", "travail", "Train pour Lyon", a(16, 8, 30), a(16, 10)),
        o("e6", "perso", "Dentiste", a(17, 17), a(17, 18)), o("e7", "travail", "Atelier", a(18, 10), a(18, 12)), o("e8", "famille", "Repas", a(18, 20), a(18, 22)),
        o("e9", "perso", "Sport", a(24, 18), a(24, 19)), o("e10", "famille", "Réveillon", a(24, 20), a(25, 1)),
    )

    private fun agendaShot(maintenant: Long, l: Float, h: Float, masque: Boolean = false, nouveaux: Map<String, Long> = emptyMap()) {
        val occ = if (masque) work.igor.telephone.WidgetAgendaChoix.masque(mois) else mois
        dessine(l, h) { ContenuAgendaWidget(EtatWidgetAgenda.Pret(agenda, occ, emptySet(), masque, nouveaux), DpSize(l.dp, h.dp), maintenant, null) }
    }

    // Croquis 186, planche B.
    @Test fun agenda22() = agendaShot(a(10, 7, 42), 166f, 166f)
    @Test fun agenda42() = agendaShot(a(10, 7, 42), 346f, 176f)
    @Test fun agenda43() = agendaShot(a(10, 7, 42), 346f, 276f)
    @Test fun agenda44() = agendaShot(a(10, 7, 42), 346f, 428f)
    @Test fun agenda45() = agendaShot(a(10, 7, 42), 346f, 540f)
    @Test fun agenda43EnCours() = agendaShot(a(15, 14, 20), 346f, 276f)
    @Test fun agenda44EnCours() = agendaShot(a(15, 14, 20), 346f, 428f, nouveaux = mapOf("garage" to a(15, 14, 18)))
    @Test fun agenda45EnCours() = agendaShot(a(15, 14, 20), 346f, 540f, nouveaux = mapOf("garage" to a(15, 14, 18)))
    @Test fun agenda44JourLibre() = agendaShot(a(12, 10, 5), 346f, 428f)
    @Test fun agenda43Verrou() = agendaShot(a(10, 7, 42), 346f, 276f, masque = true)
    @Test fun agendaBas() = agendaShot(a(15, 14, 20), 346f, 84f)
    @Test fun agendaEtroit() = agendaShot(a(10, 7, 42), 166f, 340f)
    @Test fun agendaLarge() = agendaShot(a(10, 7, 42), 570f, 286f)
}
