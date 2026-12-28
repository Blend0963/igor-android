package work.igor.commun

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

private const val RID = "3f2b8c1e-5a7d-4e2f-9b1c-0d4e6f8a2b3c"

private fun flux(event: String, data: String): Event? {
    val p = SseParser()
    p.feed("event: $event")
    p.feed("data: $data")
    return p.feed("")
}

private class Scripte(vararg reponses: Pair<Int, String>) : Transport {
    val bodies = mutableListOf<String>()
    val urls = mutableListOf<String>()
    private val file = ArrayDeque(reponses.toList())
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        bodies += body?.decodeToString() ?: ""
        urls += url
        val (s, t) = file.removeFirst()
        return Answer(s, t)
    }
}

private fun clientEssai(t: Transport): SiteClient {
    val cles = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    return SiteClient(SiteAddress("igor.example", "https://igor.example"), JcaSigner(cles.private, cles.public), t, "0123456789abcdef01234567", clock = { 1_000L }, clockOffset = 500)
}

private fun fix(at: Long, accuracy: Double = 12.0, lat: Double = 45.2, lon: Double = 6.1) = Fix(lat, lon, accuracy, null, null, null, at)

/** « Retrouver mon téléphone » (Igor sur le PC, lot 1) : les règles, sans Android. Coordonnées inventées. */
class RetrouverTest {
    // ----- L'ordre « silence » -----

    @Test fun lOrdreSilenceEstLuCommeLeSiteLEnvoie() {
        assertEquals(Event.Order(RID, 5, DeviceOrder.Silence), flux("ordre", """{"id":"$RID","kind":"silence","value":null,"at":5}"""))
        assertEquals(Event.Order(RID, 5, DeviceOrder.Silence), flux("ordre", """{"id":"$RID","kind":"silence","at":5}"""))
        // Sans heure : seulement acquitté, comme les autres ordres.
        assertEquals(Event.Ignored(RID), flux("ordre", """{"id":"$RID","kind":"silence","value":null}"""))
        assertEquals("Arrêter la sonnerie", DeviceOrder.Silence.label)
    }

    // ----- « Je l'ai » : le site le sait -----

    @Test fun laFinDUneSonnerieDemandeeParIgorSeDitAuSite() = runTest {
        val t = Scripte(200 to "{}", 404 to "{}")
        val c = clientEssai(t)
        assertEquals(Delivery.Done, c.sendSonnerieFinie())
        assertEquals("{}", t.bodies.single())
        assertTrue(t.urls.single().endsWith("/site/app/sonnerie/finie"))
        // Un site plus ancien ne connaît pas la route : rien ne casse.
        assertTrue(c.sendSonnerieFinie() is Delivery.Failed)
        assertTrue(SonnerieRegles.ditLaFin(CauseSonnerie.IGOR))
        assertFalse(SonnerieRegles.ditLaFin(CauseSonnerie.MONTRE))
        assertFalse(SonnerieRegles.ditLaFin(null))
    }

    // ----- La durée de la sonnerie -----

    @Test fun seulLeTelephoneSonneDeuxMinutes() {
        assertEquals(120_000L, SonnerieRegles.dureeMs(CauseSonnerie.IGOR, DeviceRules.PHONE, vues = false))
        assertEquals(20_000L, SonnerieRegles.dureeMs(CauseSonnerie.IGOR, DeviceRules.TABLET, vues = false))
        assertEquals(20_000L, SonnerieRegles.dureeMs(CauseSonnerie.IGOR, DeviceRules.CAR, vues = false))
        // Un rôle inconnu, ou un téléphone aux vues imposées (un mur) : comme avant, 20 secondes.
        assertEquals(20_000L, SonnerieRegles.dureeMs(CauseSonnerie.IGOR, null, vues = false))
        assertEquals(20_000L, SonnerieRegles.dureeMs(CauseSonnerie.IGOR, DeviceRules.PHONE, vues = true))
        // La montre ne cherche que son téléphone : deux minutes, comme avant.
        assertEquals(120_000L, SonnerieRegles.dureeMs(CauseSonnerie.MONTRE, null, vues = false))
    }

    @Test fun lEcranJeLAiNEstQuePourLeTelephone() {
        assertTrue(SonnerieRegles.pleinEcran(CauseSonnerie.IGOR, DeviceRules.PHONE, vues = false))
        assertFalse(SonnerieRegles.pleinEcran(CauseSonnerie.IGOR, DeviceRules.TABLET, vues = false))
        assertFalse(SonnerieRegles.pleinEcran(CauseSonnerie.IGOR, DeviceRules.CAR, vues = false))
        assertFalse(SonnerieRegles.pleinEcran(CauseSonnerie.IGOR, DeviceRules.PHONE, vues = true))
        assertTrue(SonnerieRegles.pleinEcran(CauseSonnerie.MONTRE, null, vues = false))
    }

    @Test fun lesMotsDeLaSonnerieSelonQuiCherche() {
        assertEquals("Igor fait sonner ce téléphone", SonnerieRegles.titre(CauseSonnerie.IGOR, pleinEcran = true))
        assertEquals("Je l'ai", SonnerieRegles.bouton(CauseSonnerie.IGOR, pleinEcran = true))
        assertEquals("Igor fait sonner cet appareil", SonnerieRegles.titre(CauseSonnerie.IGOR, pleinEcran = false))
        assertEquals("Arrêter", SonnerieRegles.bouton(CauseSonnerie.IGOR, pleinEcran = false))
        assertEquals("Votre montre cherche le téléphone", SonnerieRegles.titre(CauseSonnerie.MONTRE, pleinEcran = true))
        assertEquals("Arrêter", SonnerieRegles.bouton(CauseSonnerie.MONTRE, pleinEcran = true))
    }

    // ----- Le mode de sonnerie dans l'état -----

    @Test fun leModeDeSonnerieSeLitDAndroid() {
        assertEquals(ModeSonnerie.SILENCIEUX, ModeSonnerie.deAndroid(0))
        assertEquals(ModeSonnerie.VIBREUR, ModeSonnerie.deAndroid(1))
        assertEquals(ModeSonnerie.NORMAL, ModeSonnerie.deAndroid(2))
        assertNull(ModeSonnerie.deAndroid(7))
        assertNull(ModeSonnerie.deAndroid(null))
        assertEquals(listOf("normal", "vibreur", "silencieux"), ModeSonnerie.entries.map { it.wire })
    }

    @Test fun lEtatPorteLeModeDeSonnerie() {
        val corps = Json.parseToJsonElement(String(DeviceStateWire.body(DeviceState(80, true, false, ringer = ModeSonnerie.VIBREUR))!!)).jsonObject
        assertEquals("vibreur", corps["ringer"]!!.jsonPrimitive.content)
        assertTrue(corps["ringer"]!!.jsonPrimitive.isString)
        // Inconnu : le champ est absent (il est facultatif), le reste part comme avant.
        val sans = Json.parseToJsonElement(String(DeviceStateWire.body(DeviceState(80, true, false))!!)).jsonObject
        assertFalse(sans.containsKey("ringer"))
        // Le mode seul suffit à faire un état.
        assertEquals("""{"ringer":"silencieux"}""", String(DeviceStateWire.body(DeviceState(null, null, null, ringer = ModeSonnerie.SILENCIEUX))!!))
    }

    @Test fun unChangementDeModeDeSonnerieEstDitToutDeSuite() {
        val p = StatePolicy()
        val normal = DeviceState(80, false, true, ringer = ModeSonnerie.NORMAL)
        assertTrue(p.shouldSend(normal, 0)); p.sent(normal, 0)
        // Rien n'a changé : rien ne part.
        assertFalse(p.shouldSend(normal, 60_000))
        // Passé en silencieux : dit sans attendre les 5 minutes (mais jamais deux fois en 5 s).
        assertTrue(p.shouldSend(normal.copy(ringer = ModeSonnerie.SILENCIEUX), 60_000))
        assertFalse(p.shouldSend(normal.copy(ringer = ModeSonnerie.SILENCIEUX), 2_000))
    }

    @Test fun unSiteQuiNeConnaitPasLeModeDeSonnerieRecoitQuandMemeLEtat() = runTest {
        // Un site plus ancien (schéma strict) refuse le champ inconnu : l'état repart sans lui, une seule fois.
        val t = Scripte(400 to "{}", 200 to "{}", 200 to "{}")
        val c = clientEssai(t)
        assertEquals(Delivery.Done, c.sendState(DeviceState(80, true, false, ringer = ModeSonnerie.NORMAL)))
        assertEquals(2, t.bodies.size)
        assertTrue((Json.parseToJsonElement(t.bodies[0]) as JsonObject).containsKey("ringer"))
        assertFalse((Json.parseToJsonElement(t.bodies[1]) as JsonObject).containsKey("ringer"))
        // Ce client s'en souvient : la fois suivante, le champ ne part plus.
        assertEquals(Delivery.Done, c.sendState(DeviceState(79, true, false, ringer = ModeSonnerie.NORMAL)))
        assertEquals(3, t.bodies.size)
        assertFalse((Json.parseToJsonElement(t.bodies[2]) as JsonObject).containsKey("ringer"))
    }

    @Test fun unRefusSansModeDeSonnerieNEstPasRetente() = runTest {
        val t = Scripte(400 to "{}")
        val c = clientEssai(t)
        assertTrue(c.sendState(DeviceState(80, true, false)) is Delivery.Failed)
        assertEquals(1, t.bodies.size)
    }

    // ----- « Ne pas déranger » -----

    @Test fun nePasDerangerNEstLeveQueSIlCoupeLesAlarmes() {
        assertTrue(NePasDerangerRegles.coupeLesAlarmes(FiltreDnd.RIEN, alarmesPermises = true))
        assertTrue(NePasDerangerRegles.coupeLesAlarmes(FiltreDnd.PRIORITE, alarmesPermises = false))
        assertFalse(NePasDerangerRegles.coupeLesAlarmes(FiltreDnd.PRIORITE, alarmesPermises = true))
        assertFalse(NePasDerangerRegles.coupeLesAlarmes(FiltreDnd.ALARMES, alarmesPermises = false))
        assertFalse(NePasDerangerRegles.coupeLesAlarmes(FiltreDnd.TOUT, alarmesPermises = false))
        // Illisible : on n'y touche pas.
        assertFalse(NePasDerangerRegles.coupeLesAlarmes(null, alarmesPermises = false))
    }

    @Test fun nePasDerangerNEstLeveQuAvecLAccordEtLAcces() {
        fun leve(sdk: Int = 34, voulu: Boolean = true, acces: Boolean = true, filtre: FiltreDnd? = FiltreDnd.RIEN) =
            NePasDerangerRegles.aLever(sdk, voulu, acces, filtre, alarmesPermises = false)
        assertTrue(leve())
        assertFalse(leve(voulu = false))
        assertFalse(leve(acces = false))
        assertFalse(leve(filtre = FiltreDnd.TOUT))
        // Android 15 et plus : une application ne peut plus lever « Ne pas déranger » ; on n'essaie pas.
        assertFalse(leve(sdk = 35))
        assertFalse(leve(sdk = 36))
        assertTrue(NePasDerangerRegles.possible(34))
        assertFalse(NePasDerangerRegles.possible(35))
    }

    @Test fun leFiltreDAvantNEstRemisQueSiPersonneNYAToucheEntreTemps() {
        // Igor pose « alarmes seulement » ; à l'arrêt, il remet le filtre d'avant…
        assertEquals(FiltreDnd.ALARMES, NePasDerangerRegles.POSE)
        assertEquals(FiltreDnd.RIEN, NePasDerangerRegles.aRemettre(avant = FiltreDnd.RIEN.android, actuel = FiltreDnd.ALARMES))
        assertEquals(FiltreDnd.PRIORITE, NePasDerangerRegles.aRemettre(avant = FiltreDnd.PRIORITE.android, actuel = FiltreDnd.ALARMES))
        // … sauf si la personne l'a changé pendant la sonnerie : son choix reste.
        assertNull(NePasDerangerRegles.aRemettre(avant = FiltreDnd.RIEN.android, actuel = FiltreDnd.TOUT))
        assertNull(NePasDerangerRegles.aRemettre(avant = FiltreDnd.RIEN.android, actuel = null))
        // Une valeur gardée illisible, ou qui ne coupait rien : rien à remettre.
        assertNull(NePasDerangerRegles.aRemettre(avant = 99, actuel = FiltreDnd.ALARMES))
        assertNull(NePasDerangerRegles.aRemettre(avant = FiltreDnd.TOUT.android, actuel = FiltreDnd.ALARMES))
    }

    @Test fun lesFiltresSeLisentDAndroid() {
        assertEquals(FiltreDnd.TOUT, FiltreDnd.deAndroid(1))
        assertEquals(FiltreDnd.PRIORITE, FiltreDnd.deAndroid(2))
        assertEquals(FiltreDnd.RIEN, FiltreDnd.deAndroid(3))
        assertEquals(FiltreDnd.ALARMES, FiltreDnd.deAndroid(4))
        assertNull(FiltreDnd.deAndroid(0))
    }

    // ----- L'action « position » -----

    private fun demande(args: String = "{}") =
        (flux("action", """{"id":"$RID","nom":"position","arguments":$args,"at":1000,"expire":21000}""") as Event.Action).request

    @Test fun lActionPositionEstLueSansArgument() {
        assertEquals(PhoneAction.Position, demande().action)
        // Un argument inconnu : hors du contrat.
        assertNull(demande("""{"precise":true}""").action)
        assertNull(ActionName.Position.capability)
        // L'autoradio ne la demande pas.
        assertFalse(ActionName.Position.remote)
        assertEquals("position" to JsonObject(emptyMap()), Actions.encode(PhoneAction.Position))
    }

    @Test fun laReponseDitUnePositionFraicheOuAncienne() {
        val fraiche = PositionDemandee.reponse(fix(1_700_000_000_000), derniere = fix(1_600_000_000_000)) as ActionOutcome.Ok
        assertEquals(setOf("fraiche", "lat", "lon", "accuracy", "at"), fraiche.result.keys)
        assertTrue(fraiche.result["fraiche"]!!.jsonPrimitive.boolean)
        assertEquals(45.2, fraiche.result["lat"]!!.jsonPrimitive.double, 0.0)
        assertEquals(6.1, fraiche.result["lon"]!!.jsonPrimitive.double, 0.0)
        assertEquals(12.0, fraiche.result["accuracy"]!!.jsonPrimitive.double, 0.0)
        assertEquals(1_700_000_000_000, fraiche.result["at"]!!.jsonPrimitive.long)
        // Rien de frais : la dernière connue, dite comme telle, avec son heure à elle.
        val ancienne = PositionDemandee.reponse(null, derniere = fix(1_600_000_000_000)) as ActionOutcome.Ok
        assertFalse(ancienne.result["fraiche"]!!.jsonPrimitive.boolean)
        assertEquals(1_600_000_000_000, ancienne.result["at"]!!.jsonPrimitive.long)
    }

    @Test fun sansAucunePositionLaReponseEstUneErreurPropre() {
        assertEquals(ActionOutcome.Err(ActionError.NotFound, "Aucune position connue sur ce téléphone."), PositionDemandee.reponse(null, null))
        // Une position hors des bornes du site n'est pas une position.
        assertEquals(ActionError.NotFound, (PositionDemandee.reponse(fix(1_700_000_000_000, lat = 123.0), null) as ActionOutcome.Err).error)
        assertEquals(ActionError.NotFound, (PositionDemandee.reponse(null, fix(1_700_000_000_000, accuracy = Double.NaN)) as ActionOutcome.Err).error)
        // Fraîche illisible, ancienne lisible : l'ancienne.
        assertFalse((PositionDemandee.reponse(fix(0), fix(1_600_000_000_000)) as ActionOutcome.Ok).result["fraiche"]!!.jsonPrimitive.boolean)
    }

    @Test fun laPositionNEstDonneeQueSiLaPersonneLEnvoieDeja() {
        assertNull(PositionDemandee.refus(DeviceRules.PHONE, envoyee = true, autorisee = true))
        assertEquals("La position de ce téléphone n'est pas envoyée à Igor (réglage éteint).", PositionDemandee.refus(DeviceRules.PHONE, envoyee = false, autorisee = true))
        assertEquals("Android n'a pas accordé la position à Igor.", PositionDemandee.refus(DeviceRules.PHONE, envoyee = true, autorisee = false))
        // Jamais la tablette ni l'autoradio.
        assertEquals("Cet appareil n'envoie pas sa position.", PositionDemandee.refus(DeviceRules.TABLET, envoyee = true, autorisee = true))
        assertEquals("Cet appareil n'envoie pas sa position.", PositionDemandee.refus(DeviceRules.CAR, envoyee = true, autorisee = true))
    }

    @Test fun leGpsFinitLaRechercheToutDeSuite() {
        val r = RecherchePosition(debut = 100_000)
        assertEquals(fix(101_000), r.recu(fix(101_000), gps = true, maintenant = 101_000))
    }

    @Test fun leReseauAttendLeGpsHuitSecondesPuisSuffit() {
        val r = RecherchePosition(debut = 100_000)
        // À 2 s, le réseau répond : gardé, le GPS a encore sa chance.
        assertNull(r.recu(fix(102_000, accuracy = 400.0), gps = false, maintenant = 102_000))
        assertEquals(6_000L, r.attente(102_000))
        assertNull(r.echue(107_999))
        // À 8 s sans GPS : le réseau suffit.
        assertEquals(fix(102_000, accuracy = 400.0), r.echue(108_000))
        // Un réseau qui arrive après la patience finit la recherche à l'instant.
        val tard = RecherchePosition(debut = 100_000)
        assertEquals(20_000L, tard.attente(100_000))
        assertEquals(fix(109_000, accuracy = 300.0), tard.recu(fix(109_000, accuracy = 300.0), gps = false, maintenant = 109_000))
    }

    @Test fun laRechercheDureVingtSecondesAuPlus() {
        val r = RecherchePosition(debut = 100_000)
        assertEquals(20_000L, RecherchePosition.RECHERCHE_MS)
        assertFalse(r.finie(119_999))
        assertTrue(r.finie(120_000))
        assertEquals(0L, r.attente(125_000))
        assertNull(r.echue(120_000))
    }

    @Test fun unePositionDAvantLaDemandeNEstPasFraiche() {
        val r = RecherchePosition(debut = 100_000)
        // Android redonne parfois une vieille position à l'abonnement : elle ne finit rien.
        assertNull(r.recu(fix(40_000), gps = true, maintenant = 100_500))
        assertNull(r.recu(fix(40_000), gps = false, maintenant = 110_000))
        assertNull(r.echue(110_000))
    }

    @Test fun unePositionDeMoinsDeCinqSecondesRepondSansChercher() {
        assertTrue(RecherchePosition.suffit(fix(96_000), maintenant = 100_000))
        assertTrue(RecherchePosition.suffit(fix(100_400), maintenant = 100_000))
        assertFalse(RecherchePosition.suffit(fix(94_999), maintenant = 100_000))
        assertFalse(RecherchePosition.suffit(null, maintenant = 100_000))
        // Datée loin dans le futur : une horloge fausse, pas une position fraîche.
        assertFalse(RecherchePosition.suffit(fix(200_000), maintenant = 100_000))
    }

    @Test fun lActionPositionALeTempsDeChercher() = runTest {
        var repondu: ActionOutcome? = null
        val d = ActionDispatcher(
            capabilities = { emptySet() },
            execute = { a -> delay(if (a is PhoneAction.Position) 21_000 else 13_000); ActionOutcome.Ok(JsonObject(emptyMap())) },
            reply = { _, o -> repondu = o }, siteNow = { 1_000 + currentTime },
        )
        // 20 s de recherche tiennent dans le délai de l'action (les autres gardent leurs 12 s).
        d.handle(demande())
        assertTrue(repondu is ActionOutcome.Ok)
        assertEquals(21_000, currentTime)
    }

    // ----- La rubrique des réglages -----

    private fun etat(connexion: Boolean = true, position: Boolean = true, toujours: Boolean = true, dndVoulu: Boolean = true, dndAcces: Boolean = true, sdk: Int = 34) =
        EtatRetrouver(connexion, position, toujours, dndVoulu, dndAcces, sdk)

    @Test fun lesTroisConditionsToutesRemplies() {
        val l = RetrouverConditions.de(etat())
        assertEquals(listOf("Connexion permanente", "Position", "Ne pas déranger"), l.map { it.nom })
        assertTrue(l.all { it.ok })
        assertEquals(listOf("Allumée.", "Envoyée, même l'application fermée.", "Levé le temps de sonner, puis remis."), l.map { it.dit })
    }

    @Test fun chaqueConditionManquanteEstDite() {
        val c = RetrouverConditions.de(etat(connexion = false))[0]
        assertFalse(c.ok); assertEquals("Éteinte : rien n'arrive à ce téléphone, il ne sonnera pas.", c.dit)
        val sans = RetrouverConditions.de(etat(position = false))[1]
        assertFalse(sans.ok); assertEquals("Non envoyée : il sonnera, mais ne se verra pas sur la carte.", sans.dit)
        val ouverte = RetrouverConditions.de(etat(toujours = false))[1]
        assertFalse(ouverte.ok); assertEquals("Autorisation « Toujours » à donner dans Android, sinon rien ne part l'application fermée.", ouverte.dit)
        val eteint = RetrouverConditions.de(etat(dndVoulu = false))[2]
        assertFalse(eteint.ok); assertEquals("En silence total, ce téléphone ne sonnera pas. Allumé, Igor le lève le temps de sonner, puis le remet.", eteint.dit)
        val acces = RetrouverConditions.de(etat(dndAcces = false))[2]
        assertFalse(acces.ok); assertEquals("Accès « Ne pas déranger » à donner dans Android : touchez ici.", acces.dit)
        val ferme = RetrouverConditions.de(etat(sdk = 35))[2]
        assertFalse(ferme.ok); assertEquals("Android 15 et plus ne laisse plus une application le lever : en silence total, ce téléphone ne sonnera pas.", ferme.dit)
    }
}
