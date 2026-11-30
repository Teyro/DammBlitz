package de.oejendorferdamm.dammblitz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BlitzTest {
    @Test fun zehnerfeldKraftDerFuenf() {
        val b = Blitz.bild(7, Anordnung.ZEHNERFELD)
        assertEquals(7, b.punkte.size)
        assertEquals(3, b.leer.size)
        assertEquals(5, b.punkte.count { it.farbe == Farbe.ROT })   // obere Reihe rot
        assertEquals(2, b.punkte.count { it.farbe == Farbe.BLAU })
    }

    @Test fun zwanzigerfeld() {
        val b = Blitz.bild(13, Anordnung.ZWANZIGERFELD)
        assertEquals(13, b.punkte.size); assertEquals(7, b.leer.size)
        assertEquals(8, b.punkte.count { it.farbe == Farbe.ROT })    // 5 oben + 3 unten
    }

    @Test fun alleAnordnungenZeigenDieZahl() {
        for (a in Anordnung.entries) for (n in 1..a.hoechstens) {
            val b = Blitz.bild(n, a, Random(n))
            assertEquals("$a $n", n, b.punkte.size)
            assertTrue(b.punkte.all { it.x in 0f..1f && it.y in 0f..1f })
            assertEquals("doppelt: $a $n", n, b.punkte.map { it.x to it.y }.toSet().size)
        }
    }

    @Test fun nieZweimalDieselbe() {
        val z = Random(1)
        var v: Int? = null
        repeat(200) { val n = Blitz.naechste(10, v, z); assertNotEquals(v, n); assertTrue(n in 1..10); v = n }
    }

    @Test fun grenze() {
        assertEquals(12, Regeln(anordnung = Anordnung.WUERFEL, bis = 20).grenze)
        assertEquals(5, Regeln(bis = 5).grenze)
    }
}

class UebungTest {
    @Test fun mitwachsen() {
        assertEquals(800L, Blitz.anpassen(1000, 3, true))
        assertEquals(1000L, Blitz.anpassen(1000, 2, true))
        assertEquals(1250L, Blitz.anpassen(1000, 0, false))
        assertEquals(300L, Blitz.anpassen(300, 3, true))
        assertEquals(3000L, Blitz.anpassen(3000, 0, false))
    }

    @Test fun ergaenzenNieVolleZehn() {
        val r = Regeln(uebung = Uebung.ERGAENZEN, bis = 10)
        assertEquals(Anordnung.ZEHNERFELD, r.bildArt); assertEquals(9, r.grenze); assertEquals(10, r.plaetze)
        val z = Regeln(uebung = Uebung.ZEIG_MAL, bis = 20)
        assertEquals(Anordnung.ZWANZIGERFELD, z.bildArt); assertEquals(20, z.grenze)
    }

    @Test fun fehlerKommenOefter() {
        val z = Random(3)
        val n = (1..3000).count { Blitz.naechste(10, null, z, mapOf(7 to 3)) == 7 }
        assertTrue("7 sollte deutlich öfter kommen: $n", n > 3000 / 10 * 2)
    }
}
