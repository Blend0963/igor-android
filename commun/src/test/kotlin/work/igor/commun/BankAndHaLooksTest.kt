package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BankAndHaLooksTest {
    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    private fun st(vararg l: EntityState) = l.associateBy { it.entityId }

    @Test fun `spending by category, the biggest first, against its budget`() {
        val card = BankModeCard(BankShow.Categories, null, categories = listOf(
            BankCategory("Courses", "sensor.c", "mdi:cart", null, null), BankCategory("Resto", "sensor.r", null, null, null), BankCategory("Rien", "sensor.z", null, null, null)))
        val look = bankCategories(card, st(s("sensor.c", "300", """{"budget":400,"previous_month":250}"""), s("sensor.r", "100"), s("sensor.z", "0")))
        assertEquals("400 €", look.side)
        assertEquals(listOf("Courses", "Resto"), look.rows.map { it.name })
        assertEquals("300 € / 400 €", look.rows[0].amount)
        assertEquals(0.75f, look.rows[0].share, 0.001f)
        assertEquals(Level.Ok, look.rows[0].level)
        assertEquals("75 % des dépenses · 250 € le mois dernier", look.rows[0].detail)
        assertEquals(1f / 3f, look.rows[1].share, 0.001f)
    }

    @Test fun `the operations, by day, signed`() {
        val card = BankModeCard(BankShow.Operations, null, entity = "sensor.o", limit = 2)
        val o = s("sensor.o", "3", """{"total":3,"filter":"Courses","period":"ce mois","sum_out":-80.5,"sum_in":0,"recent_transactions":[
            {"date":"2026-12-02","merchant":"Boulangerie","amount":-4.2,"category_name":"Courses","icon":"mdi:bread-slice"},
            {"date":"2026-12-02","label":"VIR","amount":1200,"pending":true},{"date":"2026-12-01","merchant":"X","amount":-1}]}""")
        val look = bankOperations(card, st(o))
        assertEquals("3 opérations", look.side)
        assertEquals("Courses · ce mois · sorties -80,50 € · entrées 0,00 €", look.summary)
        assertEquals(listOf(OpLine.Day("02/12/2026"), OpLine.Op("Boulangerie", "-4,20 €", false, "Courses", "mdi:bread-slice"), OpLine.Op("VIR", "+1 200,00 €", true, "en attente", null)), look.lines)
        assertEquals("Capteur introuvable.", bankOperations(card, emptyMap()).empty)
    }

    @Test fun `one operation in detail`() {
        val o = s("sensor.sel", "Boulangerie", """{"amount":-4.2,"category_name":"Courses","account":"Courant","date":"2026-12-02","pending":false,"position":1,"total":3,"label":"CB BOULANG 02/12","detail":{"booking_date":"2026-12-03"}}""")
        val look = bankSelected(BankModeCard(BankShow.Selected, null, entity = "sensor.sel"), st(o))!!
        assertEquals("-4,20 €", look.amount)
        assertEquals("Courses · Courant", look.sub)
        assertEquals(listOf("date d'achat" to "02/12/2026", "comptabilisée le" to "03/12/2026", "statut" to "comptabilisée", "position" to "1 / 3"), look.facts)
        assertEquals("CB BOULANG 02/12", look.label)
        assertNull(bankSelected(BankModeCard(BankShow.Selected, null, entity = "sensor.x"), emptyMap()))
    }

    @Test fun `what is left of the budgets, the budgets first`() {
        val card = BankModeCard(BankShow.Budgets, null, categories = listOf(
            BankCategory("Courses", "sensor.c", null, null, "number.c"), BankCategory("Resto", "sensor.r", null, null, "number.r")))
        val look = bankBudgets(card, st(s("sensor.c", "300"), s("number.c", "400"), s("sensor.r", "50"), s("number.r", "0")), LocalDate.of(2026, 12, 22))
        assertEquals("il te reste", look.headLabel)
        assertEquals("100 €", look.head)
        assertEquals("300 € dépensés sur 400 € · 10 €/jour jusqu'à la fin du mois", look.headSub)
        assertEquals(listOf("Courses", "Resto"), look.rows.map { it.name })
        assertEquals("reste 100 €", look.rows[0].amount)
        assertEquals("number.c", look.rows[0].budget)
        assertEquals("pas de budget · toucher pour en fixer un", look.rows[1].detail)
        assertEquals("1 budget", look.side)
    }

    @Test fun `each account's spending by category`() {
        val card = BankModeCard(BankShow.Accounts, null, accounts = listOf(BankAccountRef("Courant", "sensor.b", "sensor.t")))
        val look = bankAccounts(card, st(s("sensor.t", "1", """{"month_spent":200,"month_received":1000,"by_category":{"Courses":150,"Resto":50}}""")))
        assertEquals("Courant", look[0].name)
        assertEquals("200 € dépensés · 1 000 € reçus", look[0].sub)
        assertEquals(listOf("Courses" to "150 €", "Resto" to "50 €"), look[0].rows.map { it.first to it.second })
    }

    @Test fun `markdown, titles bold lists and links, never HTML`() {
        val md = markdown("# Titre\nUne **phrase** et [un lien](https://ex.org) et <b>rien</b>\nsuite\n\n- un\n* deux\n![img](https://x/y.png)\n[local](/igor-admin/x) [js](javascript:x)")
        assertEquals(MdBlock(MdKind.Heading, listOf(MdSpan("Titre"))), md[0])
        assertEquals(MdKind.Para, md[1].kind)
        assertEquals(listOf(MdSpan("Une "), MdSpan("phrase", bold = true), MdSpan(" et "), MdSpan("un lien (ex.org)", link = "https://ex.org"), MdSpan(" et <b>rien</b>"), MdSpan("\n"), MdSpan("suite")), md[1].spans)
        assertEquals(MdBlock(MdKind.Item, listOf(MdSpan("un"))), md[2])
        assertEquals(MdBlock(MdKind.Item, listOf(MdSpan("deux"))), md[3])
        assertEquals(listOf(MdSpan("local"), MdSpan(" "), MdSpan("js")), md[4].spans)
        assertEquals(5, md.size)
    }

    @Test fun `a row of entities, switched, set or only read`() {
        assertEquals(RowAct.Toggle, rowAct(s("light.a", "on")))
        assertEquals(RowAct.Text, rowAct(s("text.recherche", "pain")))
        assertEquals(RowAct.Choose, rowAct(s("select.p", "Mois", """{"options":["Mois","Année"]}""")))
        assertEquals(RowAct.Options, rowAct(s("number.b", "4")))
        assertEquals(RowAct.Read, rowAct(s("sensor.t", "4")))
        assertEquals(RowAct.Read, rowAct(s("lock.porte", "locked")))
        assertEquals(RowAct.Read, rowAct(null))
        val c = selectCall(s("select.p", "Mois", """{"options":["Mois","Année"]}"""), "Année")!!
        assertEquals("select.select_option", c.service)
        assertEquals(JsonPrimitive("Année"), c.data["option"])
        assertNull(selectCall(s("select.p", "Mois", """{"options":["Mois"]}"""), "Autre"))
        assertEquals(listOf("Mois", "Année"), selectOptions(s("input_select.p", "Mois", """{"options":["Mois","Année",3]}""")))
        val t = textCall(s("text.r", "", """{"max":5}"""), "boulangerie")
        assertEquals("text.set_value", t.service)
        assertEquals(JsonPrimitive("boula"), t.data["value"])
        assertTrue(rowValue(s("sensor.t", "21.5", """{"unit_of_measurement":"°C"}""")).startsWith("21,5"))
    }
}
