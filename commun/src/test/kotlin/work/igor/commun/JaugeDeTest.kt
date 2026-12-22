package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** La jauge d'une tuile (croquis 172) : lue dans le détail, jamais inventée. */
class JaugeDeTest {
    @Test fun `un pourcentage donne sa part`() {
        assertEquals(.62f, jaugeDe("62 %")!!, 1e-6f); assertEquals(.5f, jaugeDe("vitesse 50 % · oscille")!!, 1e-6f)
        assertEquals(1f, jaugeDe("100%")!!, 1e-6f); assertEquals(0f, jaugeDe("0 %")!!, 1e-6f)
    }

    @Test fun `sans pourcentage, ou hors de 0 a 100, pas de jauge`() {
        assertNull(jaugeDe("éteinte")); assertNull(jaugeDe("")); assertNull(jaugeDe("21,5 °C")); assertNull(jaugeDe("250 %"))
    }
}
