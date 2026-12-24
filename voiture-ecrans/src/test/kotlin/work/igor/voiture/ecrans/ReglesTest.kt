package work.igor.voiture.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.CodeDefaut
import work.igor.voiture.EtatLiaison
import work.igor.voiture.Mesure
import work.igor.voiture.envoi.ArretFile

class ReglesTest {
    private val t = Jeu.MAINTENANT

    @Test fun `les nombres sont ecrits a la francaise`() {
        assertEquals("123 456", Textes.entier(123_456))
        assertEquals("55,9", Textes.nombre(55.94, 1))
        assertEquals("9,67", Textes.nombre(9.666, 2))
        assertEquals("0,00", Textes.nombre(0.0, 2))
        assertEquals("—", Textes.nombre(null, 1))
        assertEquals("—", Textes.nombre(Double.NaN))
        assertEquals("17:00", Textes.heure(t, Jeu.ZONE))
        assertEquals("25/11", Textes.jourDe("2026-11-25"))
        assertEquals("nov", Textes.mois("2026-11"))
    }

    @Test fun `le temps passe se dit court et une horloge fausse ne donne rien de negatif`() {
        assertEquals("à l'instant", Textes.ilYA(t, t))
        assertEquals("il y a 12 s", Textes.ilYA(t - 12_000, t))
        assertEquals("il y a 3 min", Textes.ilYA(t - 185_000, t))
        assertEquals("il y a 2 h", Textes.ilYA(t - 7_300_000, t))
        assertEquals("à l'instant", Textes.ilYA(t + 60_000, t))
    }

    @Test fun `la meteo du bandeau se coupe a un separateur, jamais au milieu d'un mot`() {
        assertEquals(listOf("12 °C", "12 °C · couvert", "12 °C · couvert · pluie vers 15 h"), Regles.coupesMeteo("12 °C · couvert · pluie vers 15 h"))
        assertEquals(listOf("7 °C", "7 °C · couvert"), Regles.coupesMeteo("7 °C · couvert"))
        assertEquals(listOf("brouillard"), Regles.coupesMeteo("  brouillard "))
        assertTrue(Regles.coupesMeteo(null).isEmpty())
        assertTrue(Regles.coupesMeteo("  ").isEmpty())
        // La plus longue coupe qui tient dans la place ; la plus courte si aucune ne tient (elle finira par « … »).
        val largeurs = listOf(40, 110, 230)
        assertEquals(2, Regles.coupeMeteo(largeurs, 230))
        assertEquals(1, Regles.coupeMeteo(largeurs, 229))
        assertEquals(1, Regles.coupeMeteo(largeurs, 140))
        assertEquals(0, Regles.coupeMeteo(largeurs, 100))
        assertEquals(0, Regles.coupeMeteo(largeurs, 10))
        assertEquals(-1, Regles.coupeMeteo(emptyList(), 500))
    }

    @Test fun `hors lecture les ecrans de conduite ne montrent pas une vieille valeur`() {
        assertEquals(87.0, Regles.valeur(Jeu.LECTURE, Pids.VITESSE)!!, 0.0)
        for (e in listOf(Jeu.COUPEE, Jeu.MOTEUR_COUPE, Jeu.ARRET, Jeu.RECHERCHE)) assertNull(Regles.valeur(e, Pids.VITESSE))
    }

    @Test fun `le bandeau dit l'etat de la voiture`() {
        assertEquals("en route", Regles.phraseBandeau(Jeu.LECTURE))
        assertEquals("prête", Regles.phraseBandeau(Jeu.CONTACT))
        assertEquals("à l'arrêt", Regles.phraseBandeau(Jeu.ARRET))
        assertEquals("recherche", Regles.phraseBandeau(Jeu.RECHERCHE))
        assertEquals("moteur coupé", Regles.phraseBandeau(Jeu.MOTEUR_COUPE))
        assertEquals("liaison coupée", Regles.phraseBandeau(Jeu.COUPEE))
    }

    @Test fun `on n'efface que contact mis et moteur arrete`() {
        assertNull(Regles.blocageEffacement(Jeu.CONTACT))
        assertNull(Regles.blocageEffacement(Jeu.MOTEUR_COUPE))
        assertNull(Regles.blocageEffacement(Jeu.CONTACT.copy(mesures = emptyMap())))
        assertTrue(Regles.blocageEffacement(Jeu.LECTURE)!!.contains("moteur tourne"))
        assertNotNull(Regles.blocageEffacement(Jeu.COUPEE))
        assertNotNull(Regles.blocageEffacement(Jeu.ARRET))
        assertNotNull(Regles.blocageEffacement(Jeu.RECHERCHE))
        assertNotNull(Regles.blocageEffacement(Jeu.CONTACT.copy(liaison = EtatLiaison.Scan)))
    }

    @Test fun `le bilan compte quatre points et un code ignore ne compte pas`() {
        val b = Regles.bilan(Jeu.CONTACT, setOf("P1351"), t)
        assertEquals(4, b.total); assertEquals(4, b.bons); assertEquals(Niveau.Ok, b.niveau)
        assertEquals("Moteur sain", b.titre)
        assertEquals("aucun nouveau · 1 ignoré", b.points[1].detail)
        assertEquals("5 prêts sur 5", b.points[2].detail)
    }

    @Test fun `un code montre son endroit sur la voiture`() {
        // Les deux codes du croquis 201 : le moteur.
        for (c in listOf("P0401", "P0299", "P1351", "P0300")) assertEquals(c, ZoneVoiture.Moteur, Regles.zoneDuCode(c))
        for (c in listOf("P0420", "P0135", "P2002", "P2463", "p0430")) assertEquals(c, ZoneVoiture.Echappement, Regles.zoneDuCode(c))
        for (c in listOf("P0442", "P0460")) assertEquals(c, ZoneVoiture.Reservoir, Regles.zoneDuCode(c))
        for (c in listOf("U0100", "B1000", "C0035", "")) assertEquals(c, ZoneVoiture.Planche, Regles.zoneDuCode(c))
    }

    @Test fun `les defauts a voir jamais les ignores ni deux fois le meme`() {
        val d = Jeu.EN_DEFAUT.copy(enAttente = Jeu.EN_DEFAUT.enAttente + CodeDefaut("P0401", "x") + CodeDefaut("P1351", "x"))
        assertEquals(listOf("P0401" to true, "P0299" to false), Regles.nouveauxDefauts(d, setOf("P1351")).map { it.first.code to it.second })
        assertTrue(Regles.nouveauxDefauts(null, emptySet()).isEmpty())
    }

    @Test fun `chaque echeance trouve son geste et son nom`() {
        val g = mapOf("Vidange" to GesteCarnet.Vidange, "CT" to GesteCarnet.Controle, "Contrôle technique" to GesteCarnet.Controle, "Filtre à air" to GesteCarnet.FiltreAir,
            "Filtre gasoil" to GesteCarnet.FiltreGasoil, "Filtre à gazole" to GesteCarnet.FiltreGasoil, "Distribution" to GesteCarnet.Distribution, "Pneus" to null, "Filtre d'habitacle" to null)
        for ((nom, attendu) in g) assertEquals(nom, attendu, Regles.gesteEcheance(nom))
        assertEquals("Contrôle technique", Regles.nomEcheance("CT")); assertEquals("Filtre à gazole", Regles.nomEcheance("Filtre gasoil")); assertEquals("Pneus", Regles.nomEcheance("Pneus"))
        assertEquals("en novembre", Textes.enMois("2026-11")); assertEquals("ce mois", Textes.enMois(null))
    }

    @Test fun `un code non ignore est une alerte`() {
        val b = Regles.bilan(Jeu.CONTACT, emptySet(), t)
        assertEquals(Niveau.Alerte, b.niveau); assertEquals(3, b.bons)
        assertEquals("1 nouveau", b.points[1].detail)
    }

    @Test fun `des defauts presents se comptent et le voyant allume alerte`() {
        val b = Regles.bilan(Jeu.DEFAUTS, setOf("P1351"), t)
        assertEquals(Niveau.Alerte, b.niveau); assertEquals(1, b.bons)
        assertEquals("allumé", b.points[0].detail)
        assertEquals("2 nouveaux · 1 ignoré", b.points[1].detail)
        assertEquals("3 prêts sur 5", b.points[2].detail)
        assertEquals("2 points à voir", b.titre)
    }

    @Test fun `un code seulement en attente est a surveiller`() {
        val d = Jeu.SAIN.copy(codes = emptyList(), enAttente = listOf(CodeDefaut("P0299", "x")))
        val b = Regles.bilan(Jeu.CONTACT.copy(defauts = d), emptySet(), t)
        assertEquals(Niveau.Surveiller, b.niveau); assertEquals("1 en attente", b.points[1].detail)
    }

    @Test fun `liaison coupee le bilan garde les dernieres valeurs et le dit`() {
        val b = Regles.bilan(Jeu.COUPEE, setOf("P1351"), t)
        assertEquals(3, b.bons); assertEquals(Niveau.Surveiller, b.niveau)
        assertEquals("Moteur sain · 1 point à surveiller", b.titre)
        assertTrue(b.sousTitre.contains("liaison coupée")); assertTrue(b.sousTitre.contains("dernières valeurs"))
    }

    @Test fun `sans aucune lecture le bilan ne pretend rien`() {
        val b = Regles.bilan(Jeu.ARRET, emptySet(), t)
        assertEquals(0, b.bons); assertEquals("Pas encore de lecture des défauts", b.titre)
        assertFalse(b.points.any { it.niveau == Niveau.Alerte })
    }

    @Test fun `la carte du trajet montre le trajet en cours sinon le dernier avec le cout du carnet`() {
        val enCours = Regles.trajet(Jeu.LECTURE, Jeu.CARNET, Jeu.ZONE)!!
        assertTrue(enCours.enCours); assertEquals(31.4, enCours.distanceKm!!, 0.0); assertNull(enCours.eur)
        val dernier = Regles.trajet(Jeu.CONTACT, Jeu.CARNET, Jeu.ZONE)!!
        assertFalse(dernier.enCours); assertEquals(9.67, dernier.eur!!, 0.0); assertEquals(97.0, dernier.dureeMin!!, 0.01)
        // Le carnet parle d'un autre trajet : pas de coût emprunté.
        val autre = Jeu.CARNET.copy(dernierTrajet = Jeu.CARNET.dernierTrajet!!.copy(fin = t))
        assertNull(Regles.trajet(Jeu.CONTACT, autre, Jeu.ZONE)!!.eur)
        // Sans mémoire de l'application, le carnet gardé suffit ; sans rien, rien.
        assertEquals(55.9, Regles.trajet(Jeu.ARRET, Jeu.CARNET, Jeu.ZONE)!!.distanceKm!!, 0.0)
        assertNull(Regles.trajet(Jeu.ARRET, null, Jeu.ZONE))
    }

    @Test fun `la prochaine echeance est la plus pressee`() {
        assertEquals("Vidange", Regles.prochaineEcheance(Jeu.CARNET)!!.nom)
        assertEquals("8 800 km", Regles.resteEcheance(Regles.prochaineEcheance(Jeu.CARNET)!!))
        val p = Regles.prochaineEcheance(Jeu.CARNET_PROCHE)!!
        assertEquals("Vidange", p.nom); assertEquals("dépassée de 200 km", Regles.resteEcheance(p))
        assertEquals("dans 21 j", Regles.resteEcheance(Jeu.CARNET_PROCHE.echeances[1]))
        assertNull(Regles.prochaineEcheance(null))
    }

    @Test fun `hors ligne la file dit ce qui attend sans jamais d'alerte`() {
        val p = Regles.phraseFile(Jeu.FILE_HORS_LIGNE, EtatLien.HorsLigne)
        assertEquals("hors ligne · 3 envois en attente", p.texte); assertEquals(Niveau.Surveiller, p.niveau)
        assertEquals("tout est envoyé", Regles.phraseFile(Jeu.FILE_VIDE, EtatLien.EnDirect).texte)
        assertEquals("1 envoi en attente", Regles.phraseFile(Jeu.FILE_VIDE.copy(enAttente = 1), EtatLien.EnDirect).texte)
        assertEquals("appareil non appairé", Regles.phraseFile(Jeu.FILE_VIDE, EtatLien.NonAppaire).texte)
        for (lien in EtatLien.entries) assertFalse(Regles.phraseFile(Jeu.FILE_HORS_LIGNE, lien).niveau == Niveau.Alerte)
        assertEquals("3 en attente", Regles.motFile(Jeu.FILE_HORS_LIGNE, EtatLien.HorsLigne))
        assertEquals("à jour", Regles.motFile(Jeu.FILE_VIDE, EtatLien.EnDirect))
    }

    @Test fun `un refus du site se dit en clair dans l'envoi et a la place du carnet`() {
        val refusee = Jeu.FILE_VIDE.copy(enAttente = 2, arret = ArretFile.NonRegle)
        assertEquals("refusé : non réglé sur la VM d'Igor (503) · 2 envois en attente", Regles.phraseFile(refusee, EtatLien.EnDirect).texte)
        assertEquals("refusé", Regles.motFile(refusee.copy(enAttente = 0), EtatLien.EnDirect))
        assertEquals("● refusé : pas autorisé (403)", Regles.etatIgor(refusee.copy(arret = ArretFile.NonAutorise), EtatLien.EnDirect).texte)
        assertEquals(Niveau.Alerte, Regles.etatIgor(refusee, EtatLien.EnDirect).niveau)
        // Hors ligne reste « hors ligne », sans alerte ; un envoi allé au bout efface la raison
        assertEquals("● hors ligne", Regles.etatIgor(Jeu.FILE_HORS_LIGNE.copy(arret = ArretFile.HorsLigne), EtatLien.HorsLigne).texte)
        assertEquals("● en direct", Regles.etatIgor(Jeu.FILE_VIDE, EtatLien.EnDirect).texte)
        assertEquals("● appareil non appairé", Regles.etatIgor(refusee, EtatLien.NonAppaire).texte)
        // Le carnet : la raison remplace « pas encore reçu »
        assertEquals("carnet pas encore reçu d'Igor", Regles.phraseCarnet(null))
        assertEquals("carnet : maison injoignable (502)", Regles.phraseCarnet(ArretFile.MaisonInjoignable))
        assertEquals("carnet : site d'Igor trop ancien (404)", Regles.phraseCarnet(ArretFile.SiteTropAncien))
        assertEquals("carnet : hors ligne", Regles.phraseCarnet(ArretFile.HorsLigne))
    }

    @Test fun `le couple et la puissance sont ceux du calculateur sinon une estimation sinon rien`() {
        assertNull(Regles.couple(Jeu.LECTURE, null))
        val estime = Regles.couple(Jeu.LECTURE, Jeu.MOTEUR)!!
        assertTrue(estime > 100 && estime < 340)
        assertEquals(estime * 2150 / 7023, Regles.puissance(Jeu.LECTURE, Jeu.MOTEUR)!!, 0.001)
        val reel = Jeu.LECTURE.copy(mesures = Jeu.MESURES + mapOf(Pids.COUPLE_REEL to Mesure(Pids.COUPLE_REEL, 50.0, t), Pids.COUPLE_REFERENCE to Mesure(Pids.COUPLE_REFERENCE, 400.0, t)))
        assertEquals(200.0, Regles.couple(reel, null)!!, 0.001)
        // La courbe d'usine passe par ses deux chiffres.
        assertEquals(340.0, Regles.coupleUsine(Jeu.MOTEUR, 1750.0), 0.001)
        assertEquals(150.0, Regles.coupleUsine(Jeu.MOTEUR, 4000.0) * 4000 / 7023, 0.001)
    }

    @Test fun `les paves du regime`() {
        assertEquals(0, Regles.pavesRegime(null)); assertEquals(0, Regles.pavesRegime(0.0))
        assertEquals(2, Regles.pavesRegime(850.0)); assertEquals(16, Regles.pavesRegime(9000.0))
    }

    @Test fun `l'historique garde soixante secondes et ne compte pas deux fois la meme lecture`() {
        val h = HistoriqueMesures(60)
        assertTrue(h.ajoute(Mesure(Pids.REGIME, 800.0, 0)))
        assertFalse(h.ajoute(Mesure(Pids.REGIME, 800.0, 0)))
        assertFalse(h.ajoute(Mesure(Pids.REGIME, 900.0, -5)))
        for (s in 1..100) h.ajoute(Mesure(Pids.REGIME, 800.0 + s, s * 1000L))
        val serie = h.serie(Pids.REGIME)
        assertEquals(61, serie.size); assertEquals(40_000L, serie.first().first); assertEquals(900.0, h.max(Pids.REGIME)!!, 0.0)
        assertTrue(h.serie(Pids.VITESSE).isEmpty()); assertNull(h.max(Pids.VITESSE))
    }

    @Test fun `l'effacement attend le compte rendu suivant puis revient au repos`() {
        val enCours = EtatEffacement.EnCours(t, avant = null)
        assertEquals(enCours, ReglesEffacement.suit(enCours, Jeu.SAIN.effacement, t + 2_000))
        val reussi = ReglesEffacement.suit(enCours, ReglesEffacement.compteRendu(Jeu.efface(true, "Défauts effacés.")), t + 3_000)
        assertEquals(EtatEffacement.Reussi("Défauts effacés.", t + 3_000), reussi)
        val rate = ReglesEffacement.suit(enCours, ReglesEffacement.compteRendu(Jeu.efface(false, "Refusé par le calculateur.")), t + 3_000)
        assertEquals(EtatEffacement.Rate("Refusé par le calculateur.", t + 3_000), rate)
        // Un vieux compte rendu (celui d'avant la demande) n'est pas pris pour la réponse.
        val vieux = ReglesEffacement.compteRendu(Jeu.efface(true, "ancien", t - 86_400_000L))
        assertEquals(EtatEffacement.EnCours(t, t - 86_400_000L), ReglesEffacement.suit(EtatEffacement.EnCours(t, t - 86_400_000L), vieux, t + 3_000))
        // Sans réponse : raté, dit simplement.
        assertTrue(ReglesEffacement.suit(enCours, Jeu.SAIN.effacement, t + 46_000) is EtatEffacement.Rate)
        assertEquals(EtatEffacement.Repos, ReglesEffacement.suit(reussi, null, t + 40_000))
        assertEquals(reussi, ReglesEffacement.suit(reussi, null, t + 10_000))
    }

    @Test fun `un effacement rate sans lecture ne fait pas dire aucun defaut`() {
        // La voiture publie le compte rendu à part : les défauts restent « pas encore lus »
        val e = Jeu.CONTACT.copy(defauts = null, effacement = work.igor.voiture.Effacement(false, "Le calculateur ne répond pas.", t + 2_000))
        val rate = ReglesEffacement.suit(EtatEffacement.EnCours(t, avant = null), ReglesEffacement.compteRendu(e), t + 3_000)
        assertEquals(EtatEffacement.Rate("Le calculateur ne répond pas.", t + 3_000), rate)
        val bilan = Regles.bilan(e, emptySet(), t + 3_000)
        assertEquals("Pas encore de lecture des défauts", bilan.titre)
        assertEquals(listOf("non lu", "non lus"), bilan.points.take(2).map { it.detail })
        // Le plus récent des deux comptes rendus compte (celui du relevé peut dater d'avant)
        val deux = Jeu.efface(true, "ancien", t - 1_000).copy(effacement = work.igor.voiture.Effacement(false, "nouveau", t + 1_000))
        assertEquals("nouveau", ReglesEffacement.compteRendu(deux)?.message)
    }

    @Test fun `un chrono se montre avec le meilleur temps de la voiture`() {
        assertEquals("—", Regles.chrono(null, null))
        assertEquals("9,8 s", Regles.chrono(9.84, null))
        assertEquals("meilleur 8,9 s", Regles.chrono(null, 8.91))
        assertEquals("9,8 s · meilleur 8,9", Regles.chrono(9.84, 8.91))
        // Le trajet en cours a fait le meilleur temps
        assertEquals("8,9 s · meilleur", Regles.chrono(8.91, 8.91))
    }

    @Test fun `le turbo est relatif a l'air du dehors et jamais negatif`() {
        fun avec(vararg m: Pair<Int, Double>) = Jeu.LECTURE.copy(mesures = Jeu.MESURES + m.associate { (pid, v) -> pid to Mesure(pid, v, t) })
        // Sans baromètre : 101,3 kPa
        assertEquals(0.607, Regles.turboBar(Jeu.LECTURE)!!, 0.001)
        // Avec le baromètre (PID 0x33)
        assertEquals(0.70, Regles.turboBar(avec(Pids.BAROMETRE to 92.0))!!, 0.001)
        // Au ralenti, le collecteur est sous l'air du dehors : 0, pas un nombre négatif
        assertEquals(0.0, Regles.turboBar(avec(Pids.COLLECTEUR to 98.0))!!, 0.0)
        assertNull(Regles.turboBar(Jeu.COUPEE))
        // Les jauges : 2 bar relatifs pour le turbo, 1 800 bar pour la rampe (comme l'original)
        assertEquals(0.3035f, Regles.partTurbo(0.607), 0.001f)
        assertEquals(1f, Regles.partTurbo(2.4), 0f)
        assertEquals(840.0, Regles.rampeBar(Jeu.LECTURE)!!, 0.001)
        assertEquals(840f / 1800f, Regles.partRampe(840.0), 0.001f)
        assertEquals(0f, Regles.partRampe(null), 0f)
    }

    @Test fun `la musique qui joue sur l'autoradio passe avant celle du telephone`() {
        val locale = MusiqueVue("Lecteur", "Morceau d'ici", null, true)
        val tel = MusiqueVue("Musique", "Morceau du téléphone", null, true)
        assertEquals(locale, Regles.musique(locale, tel))
        assertEquals(tel, Regles.musique(locale.copy(joue = false), tel))
        assertEquals(locale.copy(joue = false), Regles.musique(locale.copy(joue = false), tel.copy(joue = false)))
        assertEquals(tel, Regles.musique(null, tel))
        assertNull(Regles.musique(null, null))
    }

    @Test fun `le mot de la prochaine echeance suit son etat`() {
        assertEquals("rien d'urgent", Regles.motEcheance(EtatEcheance.Ok))
        assertEquals("bientôt", Regles.motEcheance(EtatEcheance.Bientot))
        assertEquals("dépassée", Regles.motEcheance(EtatEcheance.Depasse))
    }
}
