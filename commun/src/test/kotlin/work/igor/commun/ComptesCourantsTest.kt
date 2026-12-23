package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Les comptes courants du widget (croquis 189 A) : lus dans la carte Banque d'un tableau. */
class ComptesCourantsTest {
    private fun tableau(cartes: String) = Board.of(RawBoard("T", (Json.parseToJsonElement("""[{"path":"a","cards":$cartes}]""") as JsonArray).toList(), emptyMap()))
    private fun e(id: String, v: String) = EntityState(id, v, JsonObject(emptyMap()))

    @Test fun `la carte qui montre le plus de comptes, sans l'epargne ni un solde en double`() {
        val b = tableau("""[{"type":"custom:igor-bank-card","total":"sensor.t","accounts":[{"name":"Seul","balance":"sensor.a"}]},
            {"type":"custom:igor-bank-card","total":"sensor.t","accounts":[{"name":"Personnel","balance":"sensor.a"},{"name":"Commun","balance":"sensor.b"},{"name":"Livret A","balance":"sensor.c"},{"name":"Bis","balance":"sensor.a"}]}]""")
        assertEquals(listOf(BankAccount("Personnel", "sensor.a"), BankAccount("Commun", "sensor.b")), ComptesCourants.trouve(b))
        assertEquals(emptyList<BankAccount>(), ComptesCourants.trouve(tableau("[]")))
    }

    @Test fun `l'ecart et le total, un solde illisible est laisse de cote`() {
        val l = listOf(BankAccount("Personnel", "sensor.a"), BankAccount("Commun", "sensor.b"))
        val c = ComptesCourants.de(l, listOf(e("sensor.a", "1840"), e("sensor.b", "1400")))!!
        assertEquals(3240.0, c.total, 1e-9); assertEquals(440.0, c.ecart!!, 1e-9)
        assertEquals(c, ComptesCourants.lis(ComptesCourants.ecris(c)))
        val un = ComptesCourants.de(l, listOf(e("sensor.a", "unavailable"), e("sensor.b", "1400")))!!
        assertEquals(1, un.comptes.size); assertNull(un.ecart)
        assertNull(ComptesCourants.de(l, emptyList())); assertNull(ComptesCourants.lis("[]")); assertNull(ComptesCourants.lis("oups"))
    }
}
