package work.igor.commun.ecran

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Test
import work.igor.commun.Board
import work.igor.commun.RawBoard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class OngletsTelephoneTest {
    private val tableau = run {
        val o = Json.parseToJsonElement(javaClass.getResource("/igor-admin.json")!!.readText()) as JsonObject
        Board.of(RawBoard("Admin", (o["views"] as JsonArray).toList(), emptyMap()))
    }

    @Test fun `chaque vue est reconnue par ce qu'elle contient`() {
        val r = OngletsTelephone.roles(tableau)
        assertEquals(RolePage.ACCUEIL, r["pieces"]); assertEquals(RolePage.MAISON, r["commandes"]); assertEquals(RolePage.MUSIQUE, r["musique"])
        assertEquals(RolePage.SECURITE, r["securite"]); assertEquals(RolePage.NOTIFICATIONS, r["notifs"]); assertEquals(RolePage.MACHINES, r["homelab"])
        assertEquals(RolePage.AUTRE, r["reseau"]); assertEquals(RolePage.AUTRE, r["systeme"])
    }

    @Test fun `l'ordre du croquis, et aucune vue perdue`() {
        val r = OngletsTelephone.roles(tableau)
        val rang = OngletsTelephone.range(tableau.tabs) { r.getValue(it.path) }.map { it.path }
        assertEquals(listOf("pieces", "commandes", "securite", "notifs", "homelab"), rang.take(5))
        // La musique est hors de la rangée (« Tout », la tuile de la page Son) ; toutes les autres y sont.
        assertEquals(tableau.tabs.map { it.path }.toSet() - "musique", rang.toSet())
    }

    @Test fun `un rôle n'est donné qu'une fois`() {
        val deux = tableau.copy(views = tableau.views + tableau.views.first { it.path == "securite" }.copy(path = "securite-2", title = "Garage"))
        val r = OngletsTelephone.roles(deux)
        assertEquals(RolePage.SECURITE, r["securite"]); assertEquals(RolePage.AUTRE, r["securite-2"])
    }

    @Test fun `l'unité du croquis, plié, déplié, et entre les deux`() {
        assertEquals(0.605f, MesuresCroquis.unite(411.4f), 0.001f); assertFalse(MesuresCroquis.deplie(411.4f))
        assertEquals(0.557f, MesuresCroquis.unite(790.9f), 0.001f); assertTrue(MesuresCroquis.deplie(790.9f))
        assertEquals(0.68f, MesuresCroquis.unite(650f), 0.001f)   // jamais plus grosse que lisible
        assertEquals(0.5f, MesuresCroquis.unite(320f), 0.001f)
    }

    @Test fun `la rangée s'arrête sur l'onglet choisi`() {
        assertEquals(0f, MesuresCroquis.defilement(listOf(100f, 50f, 80f), 0, 34f), 0f)
        assertEquals(218f, MesuresCroquis.defilement(listOf(100f, 50f, 80f), 2, 34f), 0f)
    }
}
