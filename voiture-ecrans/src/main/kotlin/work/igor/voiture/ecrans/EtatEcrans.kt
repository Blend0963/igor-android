package work.igor.voiture.ecrans

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import work.igor.voiture.EtatVoiture
import work.igor.voiture.ecrans.route.Carburant
import work.igor.voiture.ecrans.route.EtatChercher
import work.igor.voiture.ecrans.route.EtatStations
import work.igor.voiture.ecrans.route.EtatSurLeTrajetAutoradio
import work.igor.voiture.guidage.SorteRecherche

/** Les onglets du bandeau. */
enum class Onglet(val nom: String) { Route("Route"), Telemetrie("Télémétrie"), Diagnostic("Diagnostic"), Carnet("Carnet"), Reglages("Réglages") }

/** Les pages des réglages ; [parent] est celle où « retour » ramène. */
enum class PageReglages(val nom: String, val parent: PageReglages?) {
    Accueil("Réglages", null),
    Obd("Voiture · OBD", Accueil),
    Adaptateur("Adaptateur", Obd), Protocole("Protocole", Obd), Mesures("Mesures", Obd), Defauts("Défauts", Obd), Moteur("Chiffres du moteur", Obd),
    Envoi("Envoi à Igor", Obd), Quand("Quand lire", Obd), Journal("Journal", Obd),
    Boite("Rapports de boîte", Obd), Volant("Boutons du volant", Obd), EssaiCan("Tester le boîtier CAN", Obd), SondeCan("Test complet du boîtier CAN", Obd),
    Gps("GPS", Accueil), Igor("Igor", Accueil), Voix("Voix d'Igor", Igor), IgorRoute("Igor sur la route", Igor),
    EssaiMicro("Tester le micro", Igor), Micro("Micro de Parler à Igor", Igor),
    Tunnel("Tunnel", Accueil), Demarrage("Démarrage", Accueil), CetEcran("Cet écran", Accueil), Lanceurs("Lanceurs du bas", CetEcran), Portails("Portails", CetEcran), APropos("À propos", Accueil);

    /** Dans le menu « Voiture · OBD » (sa liste à gauche). */
    val dansObd: Boolean get() = this == Obd || parent == Obd
}

/** Ce qu'on demande avant un geste qui ne se défait pas. */
data class Confirmation(val geste: GesteAutoradio, val titre: String, val detail: String, val bouton: String, val autre: AutreChoix? = null) {
    /** Un second choix, entre renoncer et accepter. */
    data class AutreChoix(val mot: String, val geste: GesteAutoradio)
}

/**
 * L'état des écrans de l'autoradio : où l'on est, ce qui attend une confirmation, l'effacement en cours, les courbes.
 * Rien d'Android : il s'essaie sur la JVM, et les captures le posent dans l'état voulu.
 */
class EtatEcrans(onglet: Onglet = Onglet.Route, page: PageReglages = PageReglages.Accueil) {
    var onglet by mutableStateOf(onglet)
        private set
    var page by mutableStateOf(page)
        private set
    /** L'écran « Plus » (toutes les applications), par-dessus l'onglet. */
    var plus by mutableStateOf(false)
    /** Le panneau « Parler à Igor ». */
    var parler by mutableStateOf(false)
    /** La fenêtre « Chercher » (une adresse, une étape), en plein écran ; null : fermée. */
    var chercher by mutableStateOf<EtatChercher?>(null)
        private set
    /** La fenêtre « Stations », en plein écran ; null : fermée. */
    var stations by mutableStateOf<EtatStations?>(null)
        private set

    /** La fenêtre « Étapes » (croquis 152) : leur ordre, les retirer, en ajouter une. */
    var etapes by mutableStateOf(false)
        private set

    /** La fenêtre « Trajet » (croquis 248) ; null : fermée. */
    var surLeTrajet by mutableStateOf<EtatSurLeTrajetAutoradio?>(null)
        private set

    fun ouvreSurLeTrajet(carburant: String) {
        fermeFenetres()
        surLeTrajet = EtatSurLeTrajetAutoradio(carburant)
    }

    fun ouvreEtapes() {
        fermeFenetres()
        etapes = true
        fenetreEtapes = Any()
    }

    /** Ce qui désigne l'ouverture en cours de la fenêtre « Étapes » (les autres fenêtres ont leur propre état, neuf à chaque fois). */
    var fenetreEtapes = Any()
        private set

    /** Les fenêtres ouvertes en ce moment, chacune désignée par l'objet de CETTE ouverture : rouverte, c'en est une autre. */
    fun fenetresOuvertes(): List<Any> = listOfNotNull(chercher, stations, surLeTrajet, musique, appels, portails, bord, carburant, fenetreEtapes.takeIf { etapes })

    fun ouvreChercher(sorte: SorteRecherche) {
        fermeFenetres()
        chercher = EtatChercher(sorte)
    }

    fun ouvreStations(guide: Boolean, carburant: Carburant) {
        fermeFenetres()
        stations = EtatStations(guide, carburant)
    }

    /** La page Musique (Music Assistant, sur l'autoradio) ; null : fermée. */
    var musique by mutableStateOf<work.igor.voiture.ecrans.musique.EtatMusique?>(null)
        private set

    fun ouvreMusique(e: work.igor.voiture.ecrans.musique.EtatMusique = work.igor.voiture.ecrans.musique.EtatMusique()) {
        fermeFenetres()
        musique = e
    }

    /** La page Téléphone (le téléphone de la voiture, par Igor) ; null : fermée. */
    var appels by mutableStateOf<work.igor.voiture.ecrans.telephone.EtatTelephone?>(null)
        private set

    fun ouvreTelephone(e: work.igor.voiture.ecrans.telephone.EtatTelephone = work.igor.voiture.ecrans.telephone.EtatTelephone()) {
        fermeFenetres()
        appels = e
    }

    /** La fenêtre « Portails », posée sur la page ; null : fermée. Neuve à chaque ouverture. */
    var portails by mutableStateOf<Any?>(null)
        private set

    fun basculePortails() {
        val ouverte = portails != null
        fermeFenetres()
        if (!ouverte) portails = Any()
    }

    /** L'ordinateur de bord (croquis 250), en plein écran ; null : fermé. Neuf à chaque ouverture. */
    var bord by mutableStateOf<Any?>(null)
        private set

    fun ouvreBord() {
        fermeFenetres()
        plus = false
        bord = Any()
    }

    /** La page Carburant (croquis 251), en plein écran ; null : fermée. Neuve à chaque ouverture. */
    var carburant by mutableStateOf<Any?>(null)
        private set

    fun ouvreCarburant() {
        fermeFenetres()
        plus = false
        carburant = Any()
    }

    fun fermeFenetres() {
        bord = null
        carburant = null
        portails = null
        musique = null
        appels = null
        surLeTrajet = null
        chercher = null
        stations = null
        etapes = false
    }
    var confirmation by mutableStateOf<Confirmation?>(null)
        private set
    /** Le pavé « Recaler le kilométrage » : les chiffres tapés ; null : fermé. */
    var saisieKm by mutableStateOf<String?>(null)
        private set

    /** Le pavé s'ouvre à l'arrêt seulement ([refus] dit pourquoi sinon). */
    fun ouvreRecalage(voiture: EtatVoiture) {
        refus = ReglesRecalage.blocage(voiture)
        if (refus == null) saisieKm = ""
    }

    fun tapeKm(t: ToucheKm) { saisieKm = saisieKm?.let { ReglesRecalage.tape(it, t) } }

    fun fermeRecalage() { saisieKm = null }

    /** Le carnet montre l'entretien (échéancier, carburant) ou les derniers trajets (croquis 147, C). */
    var carnetTrajets by mutableStateOf(false)

    /** Le pavé « Plein fait » (croquis 147) ; null : fermé. */
    var saisiePlein by mutableStateOf<SaisiePlein?>(null)
        private set

    /** Le pavé s'ouvre à l'arrêt seulement, prérempli du dernier prix tapé et du compteur vivant ([km]). */
    fun ouvrePlein(voiture: EtatVoiture, km: Int?, dernierPrix: Double?, litres: Double? = null) {
        refus = ReglesPlein.blocage(voiture)
        if (refus == null) saisiePlein = SaisiePlein(
            litres = litres?.let { ReglesPlein.texteDecimal(it, 2).removeSuffix(",00") }.orEmpty(),
            prix = dernierPrix?.takeIf { it in 0.0..4.0 }?.let { ReglesPlein.texteDecimal(it, 3) }.orEmpty(),
            km = km?.takeIf { it in 0..ReglesPlein.KM_MAX }?.toString().orEmpty(),
        )
    }

    fun champPlein(c: ChampPlein) { saisiePlein = saisiePlein?.copy(champ = c) }

    fun tapePlein(t: ToucheKm) {
        val s = saisiePlein ?: return
        saisiePlein = when (s.champ) {
            ChampPlein.Litres -> s.copy(litres = ReglesPlein.tape(s.litres, t, ChampPlein.Litres))
            ChampPlein.Prix -> s.copy(prix = ReglesPlein.tape(s.prix, t, ChampPlein.Prix), prixTouche = true)
            ChampPlein.Km -> s.copy(km = ReglesPlein.tape(s.km, t, ChampPlein.Km))
        }
    }

    /** Le prix de la station où l'on est : il remplace le prix prérempli, jamais un prix tapé. */
    fun prixStation(prix: Double) {
        val s = saisiePlein ?: return
        if (!s.prixTouche && prix in 0.0..4.0) saisiePlein = s.copy(prix = ReglesPlein.texteDecimal(prix, 3))
    }

    /** « Montant exact » de la carte du plein : le pavé du carnet, déjà rempli. Faux : la voiture roule. */
    fun ouvrePlein(voiture: EtatVoiture, p: PleinVoiture): Boolean {
        ReglesPlein.blocage(voiture)?.let { refus = it; return false }
        va(Onglet.Carnet)
        ouvrePlein(voiture, p.km, p.prix, p.litres)
        return true
    }

    fun fermePlein() { saisiePlein = null }
    /** Pourquoi le dernier geste n'est pas parti (« le moteur tourne ») ; effacé au geste suivant. */
    var refus by mutableStateOf<String?>(null)
    var effacement by mutableStateOf<EtatEffacement>(EtatEffacement.Repos)

    val historique = HistoriqueMesures()
    /** Change à chaque point ajouté aux courbes : les écrans se redessinent. */
    var trace by mutableIntStateOf(0)
        private set

    /** Un glissé du doigt a posé la page [i] des onglets (dans l'ordre du bandeau) : on y va, sauf si on y est déjà. */
    fun glisseVers(i: Int) {
        val o = Onglet.entries.getOrNull(i) ?: return
        if (o != onglet) va(o)
    }

    fun va(o: Onglet) {
        onglet = o
        plus = false
        fermeFenetres()
        saisieKm = null
        saisiePlein = null
        refus = null
        if (o == Onglet.Reglages) page = PageReglages.Accueil
    }

    fun ouvre(p: PageReglages) {
        onglet = Onglet.Reglages
        page = p
        plus = false
        refus = null
    }

    /** Le bouton Retour d'Android a quelque chose à refermer ici ; sinon il quitte Igor. */
    val aRefermer: Boolean get() = parler || bord != null || carburant != null || chercher != null || stations != null || surLeTrajet != null || musique != null || appels != null || portails != null || etapes || confirmation != null || plus || onglet != Onglet.Route

    /** Le retour d'Android : ferme ce qui est ouvert, remonte d'un cran ; false : plus rien à fermer (on est sur Route). */
    fun retour(): Boolean {
        when {
            parler -> parler = false
            // Toujours posée par-dessus le reste.
            confirmation != null -> confirmation = null
            bord != null -> bord = null
            carburant != null -> carburant = null
            chercher != null -> chercher = null
            musique != null -> if (musique?.retour() != true) musique = null
            appels != null -> if (appels?.retour() != true) appels = null
            portails != null -> portails = null
            stations != null -> stations = null
            surLeTrajet != null -> fermeFenetres()
            etapes -> etapes = false
            saisieKm != null -> saisieKm = null
            saisiePlein != null -> saisiePlein = null
            plus -> plus = false
            onglet == Onglet.Reglages && page.parent != null -> page = page.parent!!
            onglet != Onglet.Route -> onglet = Onglet.Route
            else -> return false
        }
        return true
    }

    /**
     * Un geste demandé par un écran. Rend le geste à envoyer tout de suite, ou null : il attend une confirmation
     * (effacer les défauts, un geste du carnet, oublier l'appareil) ou il est refusé ([refus] dit pourquoi).
     */
    fun demande(g: GesteAutoradio, voiture: EtatVoiture, reglages: ReglagesAutoradio = ReglagesAutoradio(), maintenant: Long = System.currentTimeMillis()): GesteAutoradio? {
        refus = null
        ReglesTunnel.question(g, reglages)?.let { confirmation = it; return null }
        return when (g) {
            GesteAutoradio.EffacerDefauts -> {
                val blocage = Regles.blocageEffacement(voiture)
                if (blocage != null) refus = blocage
                else if (effacement !is EtatEffacement.EnCours) {
                    confirmation = Confirmation(
                        g, "Effacer les défauts ?",
                        "Contact mis, moteur arrêté. Les codes enregistrés et les contrôles antipollution repartent de zéro.", "Effacer",
                    )
                }
                null
            }
            is GesteAutoradio.Carnet -> {
                confirmation = Confirmation(g, "${nomGeste(g.geste)} ?", "Noté dans le carnet de la voiture. Sans réseau, l'envoi attend et part plus tard.", "Noter")
                null
            }
            is GesteAutoradio.RecalerKm -> {
                val blocage = ReglesRecalage.blocage(voiture) ?: ReglesRecalage.horsBornes(g.km)
                if (blocage != null) refus = blocage
                else {
                    saisieKm = null
                    confirmation = Confirmation(
                        g, "Recaler le kilométrage ?",
                        "${Textes.entier(g.km)} km au compteur. Envoyé à Igor, qui le règle dans le carnet ; sans réseau, l'envoi attend et part plus tard.",
                        "Recaler",
                    )
                }
                null
            }
            is GesteAutoradio.Plein -> {
                val blocage = ReglesPlein.blocage(voiture)
                if (blocage != null) refus = blocage
                else {
                    saisiePlein = null
                    confirmation = Confirmation(g, "Noter le plein ?", ReglesPlein.detail(g), "Noter")
                }
                null
            }
            GesteAutoradio.EffacerHistorique -> {
                confirmation = Confirmation(g, "Effacer l'historique ?", "Les lieux déjà choisis sur l'autoradio s'en vont, ici et sur l'écran Route.", "Effacer")
                null
            }
            GesteAutoradio.OublierAppareil -> {
                confirmation = Confirmation(g, "Oublier cet appareil ?", "L'autoradio ne sera plus relié à Igor : il faudra l'appairer de nouveau.", "Oublier")
                null
            }
            is GesteAutoradio.OuvrirPortail -> {
                confirmation = work.igor.voiture.ecrans.portails.questionPortail(g, reglages.portails, voiture.position, maintenant)
                if (confirmation == null) g else null
            }
            else -> g
        }
    }

    /** « Oui » sur la confirmation : rend le geste à envoyer, ou null si ce n'est plus possible (le moteur a démarré entre-temps). */
    fun confirme(voiture: EtatVoiture, maintenant: Long): GesteAutoradio? {
        val c = confirmation ?: return null
        confirmation = null
        if (c.geste == GesteAutoradio.EffacerDefauts) {
            val blocage = Regles.blocageEffacement(voiture)
            if (blocage != null) {
                refus = blocage
                return null
            }
            effacement = EtatEffacement.EnCours(maintenant, ReglesEffacement.compteRendu(voiture)?.a)
        }
        if (c.geste is GesteAutoradio.RecalerKm) {
            ReglesRecalage.blocage(voiture)?.let { refus = it; return null }
        }
        if (c.geste is GesteAutoradio.Plein) {
            ReglesPlein.blocage(voiture)?.let { refus = it; return null }
        }
        return c.geste
    }

    /** Le second choix de la question posée. */
    fun prendAutre(): GesteAutoradio? = confirmation?.autre?.geste.also { confirmation = null }

    fun annule() {
        confirmation = null
    }

    /** Un nouvel état de la voiture, ou une seconde de plus : l'effacement avance, les courbes s'allongent. */
    fun recoit(voiture: EtatVoiture, moteur: MoteurUsine?, maintenant: Long) {
        effacement = ReglesEffacement.suit(effacement, ReglesEffacement.compteRendu(voiture), maintenant)
        // La voiture repart pendant la saisie : le pavé se ferme.
        if (saisieKm != null) ReglesRecalage.blocage(voiture)?.let { saisieKm = null; refus = it }
        if (saisiePlein != null) ReglesPlein.blocage(voiture)?.let { saisiePlein = null; refus = it }
        if (!Regles.enLecture(voiture)) return
        var change = false
        for (pid in COURBES) voiture.mesures[pid]?.let { if (historique.ajoute(it)) change = true }
        val regime = voiture.mesures[Pids.REGIME]
        if (regime != null) {
            Regles.puissance(voiture, moteur)?.let { if (historique.ajoute(HistoriqueMesures.PUISSANCE, regime.a, it)) change = true }
        }
        // Le turbo relatif, comme le compteur (`Regles.turboBar`)
        voiture.mesures[Pids.COLLECTEUR]?.let { c ->
            Regles.turboBar(voiture.mesures)?.let { if (historique.ajoute(HistoriqueMesures.TURBO_BAR, c.a, it)) change = true }
        }
        if (change) trace++
    }

    companion object {
        private val COURBES = listOf(Pids.REGIME, Pids.VITESSE, Pids.CHARGE)

        fun nomGeste(g: GesteCarnet): String = when (g) {
            GesteCarnet.Plein -> "Plein fait"
            GesteCarnet.Vidange -> "Vidange faite"
            GesteCarnet.FiltreGasoil -> "Filtre gasoil"
            GesteCarnet.FiltreAir -> "Filtre à air"
            GesteCarnet.Distribution -> "Distribution"
            GesteCarnet.Controle -> "Contrôle tech."
            GesteCarnet.Reprendre -> "Reprendre le trajet"
        }
    }
}
