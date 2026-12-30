package work.igor.voiture.guidage

import work.igor.commun.guidage.frise.*

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.ResteTrame
import work.igor.commun.guidage.RouteTrame
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.VirageSuivant
import work.igor.commun.guidage.VirageTrame

/** La colonne de guidage : ses états, la fraîcheur jugée à la réception, la vue prête à dessiner. */
class EtatGuidageTest {
    private fun etat() = EtatGuidage(Trames.UTC)
    private val t0 = 5_000_000L

    @Test fun `nothing received, where are we going`() {
        val v = etat().vue(Ambiance(t0))
        assertEquals(EtatColonne.SansItineraire, v.etat)
        assertEquals("où allons-nous ?", v.titre)
        assertNull(v.attente); assertFalse(v.frise); assertTrue(v.boutonsGps); assertNull(v.trame)
    }

    @Test fun `guided, the turn and the arrival ready to draw`() {
        val e = etat()
        assertTrue(e.recoit(Trames.guidee(1), t0))
        val v = e.vue(Ambiance(t0 + 1000))
        assertEquals(EtatColonne.Guide, v.etat); assertEquals("guidage", v.titre)
        val g = v.virage!!
        assertEquals("arrow-right-top", g.picto); assertEquals("300 m", g.distance); assertEquals("Tournez à droite", g.texte)
        assertEquals("puis tournez à gauche · 150 m", g.puis); assertFalse(g.approx); assertFalse(g.continuez)
        val a = v.arrivee!!
        assertEquals("18:27", a.heure); assertEquals("14 km", a.reste); assertEquals(22, a.minutes)
        assertEquals("+6 min", a.trafic); assertFalse(a.fluide); assertEquals("Maison", a.destination)
        assertEquals(VueMeteo(7, "Pluie", "rainy"), v.meteoArrivee)
        assertTrue(v.frise); assertNotNull(v.trame); assertEquals(t0, v.trameRecueA); assertNull(v.relaisVoulu)
    }

    @Test fun `between two frames the distance goes on at the car's own speed`() {
        val e = etat(); val v = 36.0
        fun tour(t: Long) = e.vue(Ambiance(t, vitesseObdKmh = v)).virage!!
        e.recoit(Trames.guidee(1).copy(a = 1_000), t0)
        val m = tour(t0).metres!!.toDouble()
        assertEquals(m, tour(t0).metresVifs!!, 1e-6); assertEquals(10.0, tour(t0).vitesse!!, 1e-6)
        assertEquals(m - 10, tour(t0 + 1000).metresVifs!!, 1e-6); assertEquals(m - 25, tour(t0 + 2500).metresVifs!!, 1e-6)
        // La suivante a mis 400 ms de plus à venir : la voiture a déjà fait 4 m depuis son envoi.
        e.recoit(Trames.guidee(2).copy(a = 4_000), t0 + 3400)
        assertEquals(m - 4, tour(t0 + 3400).metresVifs!!, 1e-6)
        // L'heure du téléphone a changé : aucun retard n'en est déduit.
        e.recoit(Trames.guidee(3).copy(a = 900_000), t0 + 5000)
        assertEquals(m, tour(t0 + 5000).metresVifs!!, 1e-6)
        assertNull(e.vue(Ambiance(t0 + 6000)).virage!!.metresVifs)
    }

    @Test fun `without the OBD speed the GPS one moves the distance, but never the tunnel estimate`() {
        val e = etat(); e.recoit(Trames.guidee(1).copy(a = 1_000), t0)
        fun tour(t: Long, obd: Double?) = e.vue(Ambiance(t, vitesseObdKmh = obd, vitesseGpsKmh = 36.0)).virage!!
        val m = tour(t0, null).metres!!.toDouble()
        assertEquals(10.0, tour(t0, null).vitesse!!, 1e-6); assertEquals(m - 10, tour(t0 + 1000, null).metresVifs!!, 1e-6)
        // Le boîtier revient : c'est lui qui compte.
        assertEquals(20.0, tour(t0 + 1000, 72.0).vitesse!!, 1e-6); assertEquals(m - 30, tour(t0 + 2000, 72.0).metresVifs!!, 1e-6)
        assertFalse(e.vue(Ambiance(t0 + 26_000, lien = Lien.HorsLigne, gpsMuet = true, vitesseGpsKmh = 36.0)).estimee)
    }

    @Test fun `distances in words as the original`() {
        assertEquals("10 m", Mots.metres(4.0)); assertEquals("40 m", Mots.metres(44.0)); assertEquals("300 m", Mots.metres(320.0))
        assertEquals("1,2 km", Mots.metres(1230.0)); assertEquals("1 km", Mots.metres(1000.0)); assertEquals("14 km", Mots.metres(14_200.0))
    }

    @Test fun `no jam reads fluide, no name reads a dash, a then already written is kept`() {
        val e = etat()
        e.recoit(TrameGuidage(seq = 1, a = 0, guide = true, virage = VirageTrame("arrow-up", 1200, "Continuez sur D 14", puis = "puis à gauche · 120 m", continuez = true, direction = "Pontoise"),
            reste = ResteTrame(900, 20, Trames.A_18H27)), t0)
        val v = e.vue(Ambiance(t0))
        assertEquals("fluide", v.arrivee!!.trafic); assertTrue(v.arrivee!!.fluide); assertEquals("—", v.arrivee!!.destination); assertEquals(1, v.arrivee!!.minutes)
        assertEquals("puis à gauche · 120 m", v.virage!!.puis); assertTrue(v.virage!!.continuez); assertEquals("1,2 km", v.virage!!.distance)
        assertEquals("direction Pontoise", v.virage!!.direction)
    }

    @Test fun `a frame out of order is set aside, a restarted phone is heard after twenty seconds`() {
        val e = etat()
        assertTrue(e.recoit(Trames.guidee(10, m = 300), t0))
        assertFalse(e.recoit(Trames.guidee(9, m = 900), t0 + 500))
        assertFalse(e.recoit(Trames.guidee(10, m = 900), t0 + 600))
        assertEquals("300 m", e.vue(Ambiance(t0 + 700)).virage!!.distance)
        assertTrue(e.recoit(Trames.guidee(1, m = 900), t0 + 21_000))
        assertEquals("900 m", e.vue(Ambiance(t0 + 21_000)).virage!!.distance)
    }

    @Test fun `a heartbeat saying not guided wipes the stale arrow`() {
        val e = etat()
        e.recoit(Trames.guidee(1), t0)
        e.recoit(Trames.battement(2), t0 + 2000)
        val v = e.vue(Ambiance(t0 + 2500))
        assertEquals(EtatColonne.SansItineraire, v.etat); assertNull(v.virage); assertNull(v.attente)
        assertNull(e.destination())
    }

    @Test fun `a destination set here with no guidance back is said after six seconds`() {
        val e = etat()
        e.destinationPosee("Gare", 48.8, 2.2, t0)
        assertNull(e.vue(Ambiance(t0 + 5000)).attente)
        val v = e.vue(Ambiance(t0 + 6500))
        assertEquals(EtatColonne.SansItineraire, v.etat)
        assertEquals("Destination : Gare — la carte du téléphone ne répond pas : ouvrez Igor sur le téléphone.", v.attente)
        // Le téléphone, vivant, dit qu'il n'a rien : la destination posée ici reste, le message aussi.
        e.recoit(Trames.battement(1), t0 + 7000)
        assertNotNull(e.vue(Ambiance(t0 + 7500)).attente)
        // Il la renvoie (il calcule) : plus de message.
        e.recoit(Trames.battement(2).copy(destination = Trames.MAISON.copy(nom = "Gare")), t0 + 8000)
        assertNull(e.vue(Ambiance(t0 + 20_000)).attente)
        e.arrete()
        assertNull(e.destination())
    }

    @Test fun `a refused gesture says to dock the phone at once`() {
        val e = etat()
        e.destinationPosee("Gare", 48.8, 2.2, t0)
        e.gesteRefuse(t0 + 100)
        assertEquals("Destination : Gare — itinéraire refusé par le téléphone : « Télécommande de l'autoradio » et « Je monte en voiture » à allumer dans Igor, sur le téléphone.", e.vue(Ambiance(t0 + 200)).attente)
    }

    @Test fun `phone away and no trip, on the road with the street and the town`() {
        val e = etat()
        val v = e.vue(Ambiance(t0, telephonePresent = false, adresse = AdresseVoiture("Rue des Essais", "12", "Villeneuve", "95000")))
        assertEquals(EtatColonne.SurLaRoute, v.etat); assertEquals("sur la route", v.titre)
        assertEquals(VueSurLaRoute("12 Rue des Essais", "95000 Villeneuve"), v.surLaRoute)
        assertEquals(VueSurLaRoute("Position inconnue", ""), e.vue(Ambiance(t0, telephonePresent = false)).surLaRoute)
    }

    @Test fun `silent twenty seconds while guided, the trip is cut and the relay is wanted`() {
        val e = etat()
        e.recoit(Trames.guidee(1), t0)
        assertEquals(EtatColonne.Guide, e.vue(Ambiance(t0 + 19_000)).etat)
        val v = e.vue(Ambiance(t0 + 20_000))
        assertEquals(EtatColonne.Interrompu, v.etat); assertEquals("guidage interrompu", v.titre)
        assertEquals("Vers Maison", v.interrompu!!.vers)
        assertEquals("La carte du téléphone ne répond plus (appli fermée, écran éteint, batterie…).", v.interrompu!!.raison)
        assertTrue(v.waze); assertFalse(v.frise); assertEquals(Trames.MAISON, v.relaisVoulu); assertNull(v.trame)
        assertEquals("Le téléphone n'est plus connecté en Bluetooth : sa carte ne guide plus.", e.vue(Ambiance(t0 + 21_000, telephonePresent = false)).interrompu!!.raison)
        assertEquals("L'autoradio calcule l'itinéraire pour reprendre le guidage…", e.vue(Ambiance(t0 + 21_000, relais = EtatRelais.Calcule)).interrompu!!.raison)
        assertNull(e.vue(Ambiance(t0 + 21_000, relaisPermis = false)).relaisVoulu)
    }

    @Test fun `phone away but its frames still fresh, the guidance stays`() {
        val e = etat()
        e.recoit(Trames.guidee(1), t0)
        assertEquals(EtatColonne.Guide, e.vue(Ambiance(t0 + 1000, telephonePresent = false)).etat)
    }

    @Test fun `offline or not paired, the vehicle only`() {
        val e = etat()
        e.recoit(Trames.guidee(1), t0)
        val v = e.vue(Ambiance(t0 + 60_000, lien = Lien.HorsLigne))
        assertEquals(EtatColonne.VehiculeSeul, v.etat); assertFalse(v.boutonsGps); assertFalse(v.frise); assertNull(v.relaisVoulu); assertNull(v.trame)
        assertEquals(EtatColonne.VehiculeSeul, e.vue(Ambiance(t0, appaire = false)).etat)
    }

    @Test fun `the head unit guides alone, then the phone comes back`() {
        val e = etat()
        e.recoit(Trames.guidee(1), t0)
        val relais = EtatRelais.Guide(Trames.guidee(0, m = 800, virage = VirageTrame("arrow-left-top", 800, "Tournez à gauche", rue = "Rue Neuve")))
        val v = e.vue(Ambiance(t0 + 30_000, relais = relais, adresse = AdresseVoiture("Rue Vieille", ville = "Villeneuve")))
        assertEquals(EtatColonne.Degrade, v.etat)
        assertTrue(v.virage!!.approx); assertEquals("800 m", v.virage!!.distance); assertEquals("Rue Neuve", v.virage!!.puis)
        assertEquals(VueDegrade("mode dégradé", "GPS de l'autoradio", "annonces un peu plus tôt, distances arrondies"), v.degrade)
        assertTrue(v.waze); assertTrue(v.frise); assertEquals(relais.trame, v.trame); assertEquals(Trames.MAISON, v.relaisVoulu)
        assertEquals(VuePlaque("Rue Vieille", "Villeneuve"), v.plaque)
        // Hors ligne pendant qu'il guide : il continue (l'itinéraire est sur l'autoradio).
        assertEquals(EtatColonne.Degrade, e.vue(Ambiance(t0 + 31_000, lien = Lien.HorsLigne, relais = relais)).etat)
        e.recoit(Trames.guidee(2), t0 + 40_000)
        val retour = e.vue(Ambiance(t0 + 40_000, relais = relais))
        assertEquals(EtatColonne.Guide, retour.etat); assertNull(retour.relaisVoulu)
        assertEquals("✓ téléphone connecté · sa carte reprend le guidage vers Maison", retour.bandeauRetour)
        assertNotNull(e.vue(Ambiance(t0 + 45_000)).bandeauRetour)
        e.recoit(Trames.guidee(3), t0 + 46_000)
        assertNull(e.vue(Ambiance(t0 + 46_500)).bandeauRetour)
    }

    @Test fun `our own link cut for a moment - no degraded mode, the reason is said, a relay already guiding goes on`() {
        val e = etat()
        e.recoit(Trames.guidee(1), t0)
        val v = e.vue(Ambiance(t0 + 21_000, lienCoupe = true))
        assertEquals(EtatColonne.Interrompu, v.etat)
        assertNull(v.relaisVoulu)
        assertEquals(EtatGuidage.LIEN_COUPE, v.interrompu!!.raison)
        // Le lien revenu sans trame : le mode dégradé est voulu, comme avant.
        assertEquals(Trames.MAISON, e.vue(Ambiance(t0 + 22_000)).relaisVoulu)
        val relais = EtatRelais.Guide(Trames.guidee(0, m = 800, virage = VirageTrame("arrow-left-top", 800, "Tournez à gauche")))
        val d = e.vue(Ambiance(t0 + 23_000, relais = relais, lienCoupe = true))
        assertEquals(EtatColonne.Degrade, d.etat); assertEquals(Trames.MAISON, d.relaisVoulu)
    }

    @Test fun `croquis 144 - the phone in the car but its map silent offers to reopen it, never when gone or our link is cut`() {
        val e = etat()
        e.recoit(Trames.guidee(1), t0)
        assertFalse(e.vue(Ambiance(t0 + 1_000)).rouvrir)
        assertTrue(e.vue(Ambiance(t0 + 21_000)).rouvrir)
        assertFalse(e.vue(Ambiance(t0 + 21_000, telephonePresent = false)).rouvrir)
        assertFalse(e.vue(Ambiance(t0 + 21_000, lienCoupe = true)).rouvrir)
        val relais = EtatRelais.Guide(Trames.guidee(0, m = 800, virage = VirageTrame("arrow-left-top", 800, "Tournez à gauche")))
        assertTrue(e.vue(Ambiance(t0 + 30_000, relais = relais)).rouvrir)
        assertFalse(e.vue(Ambiance(t0 + 31_000, relais = relais, telephonePresent = false)).rouvrir)
    }

    @Test fun `after Rouvrir the button waits 30 s for the phone, then says nothing came, and a guided trame clears it`() {
        val e = etat()
        e.recoit(Trames.guidee(1), t0)
        assertTrue(e.vue(Ambiance(t0 + 21_000)).rouvrir)
        e.rouvre(t0 + 22_000)
        val attente = e.vue(Ambiance(t0 + 23_000))
        assertFalse(attente.rouvrir)
        assertEquals(EtatGuidage.ROUVERTE_ATTENTE, attente.interrompu!!.raison)
        val apres = e.vue(Ambiance(t0 + 53_000))
        assertTrue(apres.rouvrir)
        assertEquals(EtatGuidage.ROUVERTE_RIEN, apres.interrompu!!.raison)
        e.recoit(Trames.guidee(2), t0 + 54_000)
        assertEquals(EtatColonne.Guide, e.vue(Ambiance(t0 + 54_500)).etat)
        // La trame revenue efface la réouverture : une nouvelle coupure repart du message ordinaire.
        assertEquals("La carte du téléphone ne répond plus (appli fermée, écran éteint, batterie…).", e.vue(Ambiance(t0 + 80_000)).interrompu!!.raison)
    }

    @Test fun `the relay failing leaves the cut trip`() {
        val e = etat()
        e.recoit(Trames.guidee(1), t0)
        val v = e.vue(Ambiance(t0 + 30_000, relais = EtatRelais.Echec))
        assertEquals(EtatColonne.Interrompu, v.etat)
        assertEquals("La carte du téléphone ne répond plus (appli fermée, écran éteint, batterie…).", v.interrompu!!.raison)
    }

    @Test fun `arrival is shown, held eight seconds, then the idle block`() {
        val e = etat()
        e.recoit(Trames.guidee(1), t0)
        e.recoit(TrameGuidage(seq = 2, a = 0, guide = true, destination = Trames.MAISON, virage = VirageTrame("flag-checkered", 0, "Vous êtes arrivé : Maison")), t0 + 2000)
        val v = e.vue(Ambiance(t0 + 2000))
        assertEquals(EtatColonne.Arrivee, v.etat); assertEquals("Vous êtes arrivé : Maison", v.arrive); assertFalse(v.frise)
        e.recoit(Trames.battement(3), t0 + 4000)
        assertEquals(EtatColonne.Arrivee, e.vue(Ambiance(t0 + 5000)).etat)
        assertEquals(EtatColonne.SansItineraire, e.vue(Ambiance(t0 + 10_500)).etat)
        // Loin de l'arrivée, le drapeau n'est que « plus de virage devant » : on guide encore.
        val f = etat()
        f.recoit(Trames.guidee(1, virage = VirageTrame("flag-checkered", 900, "Maison"), resteM = 900), t0)
        assertEquals(EtatColonne.Guide, f.vue(Ambiance(t0)).etat)
    }

    @Test fun `while the junction view is on, the column tells what comes after`() {
        val e = etat()
        e.recoit(Trames.guidee(1), t0)
        fun jx(modele: String) = JonctionAffichee(JonctionTrame(modele, 380, suivant = VirageSuivant("arrow-left-top", "Tournez à gauche", 220)), 180.0)
        val v = e.vue(Ambiance(t0, jonction = jx("rond_point"))).virage!!
        assertEquals("arrow-left-top", v.picto); assertEquals("400 m", v.distance); assertEquals("après le rond-point · Tournez à gauche", v.texte)
        assertEquals("", v.puis); assertTrue(v.apresJonction)
        assertEquals("après la sortie · Tournez à gauche", e.vue(Ambiance(t0, jonction = jx("sortie_droite"))).virage!!.texte)
        assertEquals("après la sortie · Tournez à gauche", e.vue(Ambiance(t0, jonction = jx("echangeur"))).virage!!.texte)
        assertEquals("après la bifurcation · Tournez à gauche", e.vue(Ambiance(t0, jonction = jx("bifurcation"))).virage!!.texte)
        assertEquals("après le carrefour · Tournez à gauche", e.vue(Ambiance(t0, jonction = jx("carrefour"))).virage!!.texte)
        // Dans la jonction (distance négative) : la distance du suivant seule.
        assertEquals("200 m", e.vue(Ambiance(t0, jonction = jx("rond_point").copy(m = -30.0))).virage!!.distance)
        // Sans suivant : le virage reste.
        assertEquals("Tournez à droite", e.vue(Ambiance(t0, jonction = JonctionAffichee(JonctionTrame("carrefour", 100), 100.0))).virage!!.texte)
    }

    @Test fun `the plate takes the phone's street, the town from the head unit, and the limit is passed on`() {
        val e = etat()
        e.recoit(Trames.guidee(1).copy(route = RouteTrame("Rue de la Trame", 50)), t0)
        val v = e.vue(Ambiance(t0, adresse = AdresseVoiture("Rue du Capteur", ville = "Villeneuve")))
        assertEquals(VuePlaque("Rue de la Trame", "Villeneuve"), v.plaque); assertEquals(50, v.limite)
        e.recoit(Trames.guidee(2), t0 + 1000)
        assertEquals(VuePlaque("Rue du Capteur", "Villeneuve"), e.vue(Ambiance(t0 + 1000, adresse = AdresseVoiture("Rue du Capteur", ville = "Villeneuve"))).plaque)
        assertNull(e.vue(Ambiance(t0 + 1000)).plaque)
    }

    @Test fun `the next stop and its time`() {
        val e = etat()
        e.recoit(Trames.guidee(1).let { it.copy(reste = it.reste!!.copy(etape = work.igor.commun.guidage.EtapeReste("Station", Trames.A_18H27 - 600_000))) }, t0)
        assertEquals(VueEtape("Station", "18:17"), e.vue(Ambiance(t0)).etape)
    }

    @Test fun `off guidance, the fresh frame still feeds the middle`() {
        val e = etat()
        e.recoit(Trames.battement(1), t0)
        assertNotNull(e.vue(Ambiance(t0 + 1000)).trame)
        assertNull(e.vue(Ambiance(t0 + 21_000)).trame)
    }

    // --- Le tunnel : plus de réseau, la trame du téléphone avance à la vitesse OBD (conception « GPS fluide »). ---

    /** Une trame guidée reçue à t0, puis une vue par seconde à [kmh] (OBD), lien [lien], jusqu'à t0 + [s] secondes. */
    private fun roule(e: EtatGuidage, s: Int, kmh: Double?, lien: Lien = Lien.HorsLigne): VueGuidage {
        var v = e.vue(Ambiance(t0, gpsMuet = true, vitesseObdKmh = kmh))
        for (i in 1..s) {
            val a = Ambiance(t0 + i * 1000L, lien = lien, gpsMuet = true, vitesseObdKmh = kmh)
            v = e.vue(a); v = e.vue(a)  // appelée deux fois par seconde par le pilote : une seule fois comptée
        }
        return v
    }

    @Test fun `tunnel - offline, the turn and the remaining distance keep going down at the OBD speed`() {
        val e = etat()
        e.recoit(Trames.guidee(1, m = 1000, resteM = 10_000), t0)
        val v = roule(e, 25, 72.0)  // 20 m/s pendant 25 s : 500 m
        assertEquals(EtatColonne.Degrade, v.etat)
        assertEquals("position estimée", v.degrade!!.etiquette)
        assertEquals("vitesse OBD", v.degrade!!.source)
        assertEquals(500, v.virage!!.metres)
        assertTrue(v.virage!!.approx)
        assertEquals(9_500, v.trame!!.reste!!.m)
        assertEquals(t0 + 25_000, v.trameRecueA)
        assertTrue(v.estimee)
        assertTrue(v.frise)
    }

    @Test fun `tunnel - the phone silent while online, also estimated`() {
        val e = etat()
        e.recoit(Trames.guidee(1, m = 1000), t0)
        val v = roule(e, 25, 36.0, Lien.EnLigne)  // 10 m/s : 250 m
        assertEquals(EtatColonne.Degrade, v.etat)
        assertEquals(750, v.virage!!.metres)
        // Le mode dégradé de l'autoradio est toujours demandé : s'il guide, il passe devant l'estime.
        assertEquals("Maison", v.relaisVoulu!!.nom)
    }

    @Test fun `tunnel - without the OBD speed, offline is still vehicle only`() {
        val e = etat()
        e.recoit(Trames.guidee(1, m = 1000), t0)
        assertEquals(EtatColonne.VehiculeSeul, roule(e, 5, null).etat)
    }

    @Test fun `tunnel - a fresh frame from the phone takes over again`() {
        val e = etat()
        e.recoit(Trames.guidee(1, m = 1000), t0)
        roule(e, 25, 72.0)
        e.recoit(Trames.guidee(2, m = 420), t0 + 26_000)
        val v = e.vue(Ambiance(t0 + 26_000, gpsMuet = true, vitesseObdKmh = 72.0))
        assertEquals(EtatColonne.Guide, v.etat)
        assertEquals(420, v.virage!!.metres)
        assertFalse(v.estimee)
    }

    @Test fun `tunnel - not past 15 minutes, nor when the phone left the car`() {
        val e = etat()
        e.recoit(Trames.guidee(1, m = 100_000, resteM = 200_000), t0)
        roule(e, 10, 50.0)
        val tard = e.vue(Ambiance(t0 + 16 * 60_000L, lien = Lien.HorsLigne, gpsMuet = true, vitesseObdKmh = 50.0))
        assertEquals(EtatColonne.VehiculeSeul, tard.etat)
        val f = etat()
        f.recoit(Trames.guidee(1, m = 1000), t0)
        f.vue(Ambiance(t0, gpsMuet = true, vitesseObdKmh = 50.0))
        assertFalse(f.vue(Ambiance(t0 + 5_000, lien = Lien.HorsLigne, telephonePresent = false, gpsMuet = true, vitesseObdKmh = 50.0)).estimee)
    }

    @Test fun `tunnel - the autoradio GPS still working means no tunnel, no estimate`() {
        val e = etat()
        e.recoit(Trames.guidee(1, m = 1000), t0)
        var v = e.vue(Ambiance(t0, vitesseObdKmh = 72.0))
        for (i in 1..25) v = e.vue(Ambiance(t0 + i * 1000L, lien = Lien.HorsLigne, gpsMuet = false, vitesseObdKmh = 72.0))
        assertEquals(EtatColonne.VehiculeSeul, v.etat)
    }

    @Test fun `tunnel - once past the last known turn, the estimate stops (nothing guessed)`() {
        val e = etat()
        // 300 m puis « puis … 150 m » sans flèche : rien de connu au-delà de 300 m.
        e.recoit(Trames.guidee(1, m = 300), t0)
        assertEquals(EtatColonne.Degrade, roule(e, 15, 72.0).etat)  // 300 m : au virage
        val f = etat()
        f.recoit(Trames.guidee(1, m = 300), t0)
        assertEquals(EtatColonne.VehiculeSeul, roule(f, 25, 72.0).etat)  // 500 m : 200 m au-delà de ce qu'on sait
    }

    @Test fun `tunnel - online, the estimate starts when the strip stops extrapolating (12 s), not at 20 s`() {
        val e = etat()
        e.recoit(Trames.guidee(1, m = 1000), t0)
        assertEquals(EtatColonne.Guide, roule(e, 11, 72.0, Lien.EnLigne).etat)
        val v = e.vue(Ambiance(t0 + 13_000, gpsMuet = true, vitesseObdKmh = 72.0))
        assertTrue(v.estimee)
        assertEquals(740, v.virage!!.metres)
    }
}
