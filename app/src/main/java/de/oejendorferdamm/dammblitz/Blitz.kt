package de.oejendorferdamm.dammblitz

import kotlin.random.Random

/** Rote und blaue Plättchen wie in DammZahlen: die ersten fünf rot, die nächsten fünf blau („Kraft der Fünf“) */
enum class Farbe { ROT, BLAU }

/** Ein Punkt in einem Feld von 0..1 × 0..1 */
data class Punkt(val x: Float, val y: Float, val farbe: Farbe)

/** Ein Bild zum Blitzblick: die Punkte, dazu leere Plätze (Zehner-/Zwanzigerfeld) und das Seitenverhältnis */
/** [radius] relativ zur Höhe des Bildes */
data class Bild(val punkte: List<Punkt>, val leer: List<Punkt> = emptyList(), val breiteZuHoehe: Float = 1f, val radius: Float = 0.075f)

enum class Anordnung(val titel: String, val hoechstens: Int) {
    ZEHNERFELD("Zehnerfeld", 10),
    ZWANZIGERFELD("Zwanzigerfeld", 20),
    WUERFEL("Würfelbild", 12),
    REIHE("Fünferreihe", 20),
    GESTREUT("Gestreut", 12),
}

object Blitz {
    /** Feld mit [spalten] × [zeilen] Plätzen, zeilenweise gefüllt; je Zeile erst fünf rot, dann fünf blau */
    private fun feld(n: Int, spalten: Int, zeilen: Int): Bild {
        val plaetze = (0 until zeilen).flatMap { z -> (0 until spalten).map { s -> z to s } }
        fun punkt(z: Int, s: Int) = Punkt((s + 0.5f) / spalten, (z + 0.5f) / zeilen, if (s < 5) Farbe.ROT else Farbe.BLAU)
        // Zehnerfeld (5 × 2): obere Reihe rot, untere blau
        fun zehner(z: Int, s: Int) = Punkt((s + 0.5f) / spalten, (z + 0.5f) / zeilen, if (z == 0) Farbe.ROT else Farbe.BLAU)
        val f = if (spalten == 5) ::zehner else ::punkt
        return Bild(plaetze.take(n).map { (z, s) -> f(z, s) }, plaetze.drop(n).map { (z, s) -> f(z, s) }, spalten.toFloat() / zeilen, 0.19f)
    }

    /** Würfelaugen 1–6 in einem Quadrat */
    private val augen = mapOf(
        1 to listOf(1 to 1), 2 to listOf(0 to 0, 2 to 2), 3 to listOf(0 to 0, 1 to 1, 2 to 2),
        4 to listOf(0 to 0, 0 to 2, 2 to 0, 2 to 2), 5 to listOf(0 to 0, 0 to 2, 1 to 1, 2 to 0, 2 to 2),
        6 to listOf(0 to 0, 1 to 0, 2 to 0, 0 to 2, 1 to 2, 2 to 2),
    )

    private fun wuerfel(n: Int): Bild {
        // bis 6 ein Würfel, darüber zwei: der erste voll (6, rot), der zweite den Rest (blau)
        val teile = if (n <= 6) listOf(n) else listOf(6, n - 6)
        val breite = teile.size
        val punkte = teile.flatMapIndexed { i, a ->
            augen.getValue(a).map { (s, z) -> Punkt((i + 0.2f + s * 0.3f) / breite, 0.2f + z * 0.3f, if (i == 0) Farbe.ROT else Farbe.BLAU) }
        }
        return Bild(punkte, breiteZuHoehe = breite.toFloat(), radius = 0.11f)
    }

    /** Eine Reihe in Fünfergruppen mit Lücke: ●●●●● ●●●●● ●●… */
    private fun reihe(n: Int): Bild {
        val gruppen = (n + 4) / 5
        val breite = gruppen * 5 + (gruppen - 1) * 0.8f
        val punkte = (0 until n).map { i ->
            val g = i / 5
            Punkt((i + g * 0.8f + 0.5f) / breite, 0.5f, if (g % 2 == 0) Farbe.ROT else Farbe.BLAU)
        }
        return Bild(punkte, breiteZuHoehe = breite, radius = 0.38f)
    }

    /** Frei gestreut, ohne dass sich Punkte berühren */
    private fun gestreut(n: Int, zufall: Random): Bild {
        val punkte = mutableListOf<Punkt>()
        var versuche = 0
        while (punkte.size < n && versuche < 5000) {
            versuche++
            val x = 0.1f + zufall.nextFloat() * 0.8f
            val y = 0.1f + zufall.nextFloat() * 0.8f
            if (punkte.all { (it.x - x) * (it.x - x) + (it.y - y) * (it.y - y) > 0.17f * 0.17f }) punkte += Punkt(x, y, Farbe.ROT)
        }
        return Bild(punkte)
    }

    fun bild(n: Int, a: Anordnung, zufall: Random = Random.Default): Bild = when (a) {
        Anordnung.ZEHNERFELD -> feld(n, 5, 2)
        Anordnung.ZWANZIGERFELD -> feld(n, 10, 2)
        Anordnung.WUERFEL -> wuerfel(n)
        Anordnung.REIHE -> reihe(n)
        Anordnung.GESTREUT -> gestreut(n, zufall)
    }

    /** Nächste Zahl: 1 … [bis], nie zweimal dieselbe hintereinander; Zahlen mit Fehlern in [fehler] kommen öfter */
    fun naechste(bis: Int, vorher: Int?, zufall: Random = Random.Default, fehler: Map<Int, Int> = emptyMap()): Int {
        val moeglich = (1..bis).filter { it != vorher }.ifEmpty { listOf(1) }
        val gewicht = moeglich.map { 1 + 2 * (fehler[it] ?: 0).coerceAtMost(3) }
        var w = zufall.nextInt(gewicht.sum())
        for ((i, g) in gewicht.withIndex()) { if (w < g) return moeglich[i]; w -= g }
        return moeglich.last()
    }

    /** Mitwachsen: nach drei richtigen in Folge kürzer zeigen, nach einem Fehler wieder länger (0,3–3 s) */
    fun anpassen(zeigenMs: Long, serie: Int, richtig: Boolean): Long = when {
        !richtig -> (zeigenMs * 1.25).toLong()
        serie > 0 && serie % 3 == 0 -> (zeigenMs * 0.8).toLong()
        else -> zeigenMs
    }.coerceIn(300, 3000) / 50 * 50

    /** Für „Zeig mal!“ und „Ergänzen“ braucht es ein Feld mit Plätzen */
    fun feldFuer(bis: Int) = if (bis <= 10) Anordnung.ZEHNERFELD else Anordnung.ZWANZIGERFELD
}

enum class Uebung(val titel: String, val text: String) {
    WIE_VIELE("Wie viele?", "Punkte blitzen kurz auf – wie viele waren es?"),
    ZEIG_MAL("Zeig mal!", "Eine Zahl erscheint – lege so viele Punkte ins Feld."),
    ERGAENZEN("Wie viele fehlen?", "Wie viele Punkte fehlen, bis das Feld voll ist?"),
}

/** Einstellungen einer Runde */
data class Regeln(
    val uebung: Uebung = Uebung.WIE_VIELE,
    val anordnung: Anordnung = Anordnung.ZEHNERFELD,
    val bis: Int = 10,
    /** Wie lange die Punkte zu sehen sind */
    val zeigenMs: Long = 1000,
    /** Aufgaben je Runde – oder auf Zeit */
    val aufgaben: Int = 10,
    val aufZeit: Boolean = false,
    val sekunden: Int = 60,
    /** Anzeigezeit passt sich an */
    val mitwachsen: Boolean = false,
    val ton: Boolean = true,
) {
    /** Die Anordnung, die wirklich gezeigt wird (Zeig mal / Ergänzen brauchen ein Feld) */
    val bildArt get() = if (uebung == Uebung.WIE_VIELE) anordnung else Blitz.feldFuer(bis)
    val grenze get() = minOf(bis, bildArt.hoechstens) - if (uebung == Uebung.ERGAENZEN) 1 else 0
    /** Plätze im Feld (für Ergänzen) */
    val plaetze get() = if (bildArt == Anordnung.ZEHNERFELD) 10 else 20
}

/** Ein Ergebnis für die Bestenliste */
data class Ergebnis(val name: String, val richtig: Int, val gesamt: Int, val dauerMs: Long, val wann: Long, val art: String)
