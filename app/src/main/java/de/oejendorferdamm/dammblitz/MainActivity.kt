package de.oejendorferdamm.dammblitz

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

// DammZeit-Optik: heller Grund, weiße Karten, rote Akzentfarbe
private val Grund = Color(0xFFECEEF1)
private val Karte = Color.White
private val Text1 = Color(0xFF1F2124)
private val Text2 = Color(0xFF6B7078)
private val Rot = Color(0xFFE01E3C)
private val Blau = Color(0xFF1A73E8)
private val Gruen = Color(0xFF2EA043)
private val Flaeche = Color(0xFFE1E4E8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val speicher = Speicher(this)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Rot, background = Grund, surface = Karte, onSurface = Text1, secondaryContainer = Flaeche)) {
                App(speicher)
            }
        }
    }
}

private sealed interface Schirm {
    data object Start : Schirm
    data class Spiel(val name: String, val regeln: Regeln) : Schirm
    data class Ende(val e: Ergebnis, val regeln: Regeln, val bestwert: Boolean) : Schirm
}

@Composable
private fun App(speicher: Speicher) {
    var schirm by remember { mutableStateOf<Schirm>(Schirm.Start) }
    BackHandler(schirm != Schirm.Start) { schirm = Schirm.Start }
    Box(Modifier.fillMaxSize().background(Grund).safeDrawingPadding()) {
        AnimatedContent(schirm, label = "schirm") { s ->
            when (s) {
                Schirm.Start -> StartSeite(speicher) { name, r -> speicher.regeln = r; schirm = Schirm.Spiel(name, r) }
                is Schirm.Spiel -> SpielSeite(s.name, s.regeln, abbrechen = { schirm = Schirm.Start }) { e ->
                    val vorher = speicher.ergebnisse
                    val best = s.regeln.aufZeit && e.richtig > 0 && vorher.filter { it.name == e.name && it.art == e.art }.all { e.richtig > it.richtig }
                    speicher.ergebnisse = vorher + e
                    schirm = Schirm.Ende(e, s.regeln, best)
                }
                is Schirm.Ende -> EndeSeite(s, nochmal = { schirm = Schirm.Spiel(s.e.name, s.regeln) }) { schirm = Schirm.Start }
            }
        }
    }
}

/** Kurzbeschreibung einer Runde, auch als Schlüssel für die Bestenliste */
private fun art(r: Regeln) = "${r.anordnung.titel} bis ${r.grenze} · ${"%.1f".format(r.zeigenMs / 1000.0).replace('.', ',')} s · " +
    if (r.aufZeit) "${r.sekunden} s" else "${r.aufgaben} Aufgaben"

// MARK: Start

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartSeite(speicher: Speicher, los: (String, Regeln) -> Unit) {
    var namen by remember { mutableStateOf(speicher.namen) }
    var gewaehlt by remember { mutableStateOf(namen.firstOrNull() ?: GAST) }
    var neu by remember { mutableStateOf("") }
    var loeschen by remember { mutableStateOf<String?>(null) }
    var r by remember { mutableStateOf(speicher.regeln) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            Text("DammBlitz", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Text1)
            Text("Blitzblick: Wie viele Punkte waren das?", color = Text2)
        }
        Kasten("Wer spielt?") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (namen + GAST).forEach { n ->
                    FilterChip(gewaehlt == n, { gewaehlt = n }, { Text(n, fontSize = 18.sp) },
                        trailingIcon = if (gewaehlt == n && n != GAST) {{ Text("✕", Modifier.clip(RoundedCornerShape(8.dp)).clickable { loeschen = n }.padding(4.dp), color = Text2) }} else null)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(neu, { neu = it.take(20) }, Modifier.weight(1f), placeholder = { Text("Neuer Name") }, singleLine = true)
                FilledTonalButton({
                    val n = neu.trim()
                    if (n.isNotEmpty() && n != GAST && n !in namen) { namen = (namen + n).sorted(); speicher.namen = namen }
                    if (n.isNotEmpty()) gewaehlt = n
                    neu = ""
                }, enabled = neu.isNotBlank()) { Text("Dazu") }
            }
        }
        Kasten("Punkte") {
            Auswahl(Anordnung.entries.map { it.titel }, r.anordnung.ordinal) { r = r.copy(anordnung = Anordnung.entries[it]) }
            Text("Zahlenraum", color = Text2)
            val raeume = listOf(5, 10, 20)
            Auswahl(raeume.map { "bis $it" }, raeume.indexOf(r.bis).coerceAtLeast(0)) { r = r.copy(bis = raeume[it]) }
            if (r.bis > r.anordnung.hoechstens) Text("${r.anordnung.titel} zeigt höchstens ${r.anordnung.hoechstens}.", color = Text2, fontSize = 13.sp)
            Text("Zu sehen: ${"%.1f".format(r.zeigenMs / 1000.0).replace('.', ',')} Sekunden", color = Text2)
            Slider(r.zeigenMs.toFloat(), { r = r.copy(zeigenMs = (it / 100).toLong() * 100) }, valueRange = 300f..3000f, steps = 26)
        }
        Kasten("Runde") {
            val runden = listOf("10 Aufgaben" to Regeln(aufgaben = 10), "20 Aufgaben" to Regeln(aufgaben = 20),
                "1 Minute" to Regeln(aufZeit = true, sekunden = 60), "2 Minuten" to Regeln(aufZeit = true, sekunden = 120))
            val jetzt = runden.indexOfFirst { (_, x) -> x.aufZeit == r.aufZeit && (if (r.aufZeit) x.sekunden == r.sekunden else x.aufgaben == r.aufgaben) }
            Auswahl(runden.map { it.first }, jetzt.coerceAtLeast(0)) { val x = runden[it].second; r = r.copy(aufZeit = x.aufZeit, aufgaben = x.aufgaben, sekunden = x.sekunden) }
        }
        Button({ los(gewaehlt, r) }, Modifier.fillMaxWidth().height(64.dp), shape = RoundedCornerShape(20.dp)) {
            Text("Los, $gewaehlt!", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Bestenliste(speicher.ergebnisse, gewaehlt, art(r))
    }

    loeschen?.let { n ->
        AlertDialog({ loeschen = null }, title = { Text("„$n“ entfernen?") }, text = { Text("Die Ergebnisse bleiben in der Liste.") },
            confirmButton = { TextButton({ namen = namen - n; speicher.namen = namen; if (gewaehlt == n) gewaehlt = GAST; loeschen = null }) { Text("Entfernen") } },
            dismissButton = { TextButton({ loeschen = null }) { Text("Abbrechen") } })
    }
}

private const val GAST = "Gast"

@Composable
private fun Bestenliste(alle: List<Ergebnis>, name: String, art: String) {
    val gleich = alle.filter { it.art == art }
    val beste = gleich.groupBy { it.name }.map { (_, l) -> l.maxWith(compareBy<Ergebnis> { it.richtig }.thenBy { -it.dauerMs }) }
        .sortedWith(compareByDescending<Ergebnis> { it.richtig }.thenBy { it.dauerMs }).take(10)
    val meine = alle.filter { it.name == name }.takeLast(5).reversed()
    if (beste.isEmpty() && meine.isEmpty()) return
    Kasten("Bestenliste · $art") {
        if (beste.isEmpty()) Text("Für diese Einstellung noch niemand.", color = Text2)
        beste.forEachIndexed { i, e ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}.", Modifier.width(32.dp), color = Text2)
                Text(e.name, Modifier.weight(1f), fontWeight = if (e.name == name) FontWeight.Bold else null)
                Text("${e.richtig} von ${e.gesamt}", fontWeight = FontWeight.SemiBold)
            }
        }
        if (meine.isNotEmpty()) {
            Text("Zuletzt von $name", color = Text2, modifier = Modifier.padding(top = 8.dp))
            meine.forEach { e ->
                Text("${DateFormat.getDateInstance(DateFormat.SHORT).format(Date(e.wann))}: ${e.richtig} von ${e.gesamt} · ${e.art}", fontSize = 14.sp, color = Text2)
            }
        }
    }
}

@Composable
private fun Kasten(titel: String, inhalt: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Karte).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(titel, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Text1)
        inhalt()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Auswahl(texte: List<String>, aktiv: Int, f: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        texte.forEachIndexed { i, t -> FilterChip(i == aktiv, { f(i) }, { Text(t) }) }
    }
}

// MARK: Spiel

private enum class Phase { ACHTUNG, ZEIGEN, FRAGE, RICHTIG, FALSCH }

@Composable
private fun SpielSeite(name: String, r: Regeln, abbrechen: () -> Unit, fertig: (Ergebnis) -> Unit) {
    val start = remember { System.currentTimeMillis() }
    var zahl by remember { mutableIntStateOf(Blitz.naechste(r.grenze, null)) }
    var bild by remember { mutableStateOf(Blitz.bild(zahl, r.anordnung)) }
    var phase by remember { mutableStateOf(Phase.ACHTUNG) }
    var eingabe by remember { mutableStateOf("") }
    var richtig by remember { mutableIntStateOf(0) }
    var gesamt by remember { mutableIntStateOf(0) }
    var rest by remember { mutableIntStateOf(r.sekunden) }

    fun vorbei() = if (r.aufZeit) System.currentTimeMillis() - start >= r.sekunden * 1000L else gesamt >= r.aufgaben

    fun pruefen() {
        val z = eingabe.toIntOrNull() ?: return
        gesamt++
        if (z == zahl) richtig++
        phase = if (z == zahl) Phase.RICHTIG else Phase.FALSCH
    }

    // Ablauf: kurz „Achtung“, dann die Punkte für die eingestellte Zeit, dann die Frage
    LaunchedEffect(phase) {
        when (phase) {
            Phase.ACHTUNG -> { delay(600); phase = Phase.ZEIGEN }
            Phase.ZEIGEN -> { delay(r.zeigenMs); phase = Phase.FRAGE }
            Phase.RICHTIG, Phase.FALSCH -> {
                delay(if (phase == Phase.RICHTIG) 700 else 1600)
                if (vorbei()) fertig(Ergebnis(name, richtig, gesamt, System.currentTimeMillis() - start, System.currentTimeMillis(), art(r)))
                else { zahl = Blitz.naechste(r.grenze, zahl); bild = Blitz.bild(zahl, r.anordnung); eingabe = ""; phase = Phase.ACHTUNG }
            }
            Phase.FRAGE -> {}
        }
    }
    if (r.aufZeit) LaunchedEffect(Unit) {
        while (true) { rest = (r.sekunden - (System.currentTimeMillis() - start) / 1000).toInt().coerceAtLeast(0); delay(250) }
    }

    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(abbrechen) { Text("✕ Aufhören", color = Text2) }
            Spacer(Modifier.weight(1f))
            Text(name, fontWeight = FontWeight.Bold, color = Text1)
            Spacer(Modifier.width(16.dp))
            Text(if (r.aufZeit) "${rest / 60}:${"%02d".format(rest % 60)}" else "${minOf(gesamt + 1, r.aufgaben)} / ${r.aufgaben}", color = Text2, fontSize = 18.sp)
            Spacer(Modifier.width(16.dp))
            Text("✓ $richtig", color = Gruen, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        if (!r.aufZeit) LinearProgressIndicator({ gesamt / r.aufgaben.toFloat() }, Modifier.fillMaxWidth(), color = Rot, trackColor = Flaeche)
        else LinearProgressIndicator({ rest / r.sekunden.toFloat() }, Modifier.fillMaxWidth(), color = Blau, trackColor = Flaeche)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(28.dp)).background(Karte), contentAlignment = Alignment.Center) {
            val quer = maxWidth > maxHeight
            when (phase) {
                Phase.ACHTUNG -> Text("Achtung …", fontSize = 28.sp, color = Text2)
                Phase.ZEIGEN -> PunktBild(bild, Modifier.padding(24.dp))
                Phase.FRAGE -> Text("Wie viele?", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Text1)
                Phase.RICHTIG, Phase.FALSCH -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // zur Kontrolle das Bild noch einmal, mit der richtigen Zahl
                    PunktBild(bild, Modifier.padding(horizontal = 24.dp).fillMaxHeight(if (quer) 0.6f else 0.5f))
                    Text(if (phase == Phase.RICHTIG) "Richtig! $zahl" else "Das waren $zahl.", fontSize = 32.sp, fontWeight = FontWeight.Bold,
                        color = if (phase == Phase.RICHTIG) Gruen else Rot)
                }
            }
        }
        Text(if (phase == Phase.FRAGE) eingabe.ifEmpty { "–" } else " ", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Text1)
        Ziffernblock(aktiv = phase == Phase.FRAGE, kannOk = eingabe.isNotEmpty(),
            ziffer = { d ->
                eingabe = (eingabe + d).trimStart('0').take(2).ifEmpty { "0" }
                // bis 9 reicht eine Ziffer; zwei Ziffern sind immer fertig
                if (r.grenze < 10 || eingabe.length == 2) pruefen()
            },
            weg = { eingabe = eingabe.dropLast(1) }, ok = { pruefen() })
    }
}

@Composable
private fun Ziffernblock(aktiv: Boolean, kannOk: Boolean, ziffer: (Int) -> Unit, weg: () -> Unit, ok: () -> Unit) {
    val reihen = listOf(listOf("1", "2", "3", "4", "5"), listOf("6", "7", "8", "9", "0"))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        reihen.forEach { reihe ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                reihe.forEach { t ->
                    FilledTonalButton({ ziffer(t.toInt()) }, Modifier.weight(1f).height(60.dp), enabled = aktiv, shape = RoundedCornerShape(16.dp)) { Text(t, fontSize = 26.sp) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(weg, Modifier.weight(1f).height(56.dp), enabled = aktiv && kannOk, shape = RoundedCornerShape(16.dp)) { Text("⌫", fontSize = 22.sp) }
            Button(ok, Modifier.weight(2f).height(56.dp), enabled = aktiv && kannOk, shape = RoundedCornerShape(16.dp)) { Text("Fertig", fontSize = 22.sp) }
        }
    }
}

/** Die Punkte; beim Zehner-/Zwanzigerfeld auch die leeren Plätze mit Rahmen */
@Composable
private fun PunktBild(b: Bild, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().aspectRatio(b.breiteZuHoehe.coerceIn(0.5f, 12f), matchHeightConstraintsFirst = b.breiteZuHoehe < 1.5f)) {
        val h = size.height
        val rad = b.radius * h
        if (b.leer.isNotEmpty() || b.radius >= 0.19f) {
            drawRoundRect(Flaeche, cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.08f), style = Stroke(h * 0.02f))
        }
        b.leer.forEach { drawCircle(Flaeche, rad, Offset(it.x * size.width, it.y * h)) }
        b.punkte.forEach {
            val c = Offset(it.x * size.width, it.y * h)
            drawCircle(Color(0x22000000), rad, c + Offset(0f, rad * 0.12f))
            drawCircle(if (it.farbe == Farbe.ROT) Rot else Blau, rad, c)
        }
    }
}

// MARK: Ende

@Composable
private fun EndeSeite(s: Schirm.Ende, nochmal: () -> Unit, fertig: () -> Unit) {
    val e = s.e
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Text(e.name, fontSize = 26.sp, color = Text2)
        Text("${e.richtig} von ${e.gesamt}", fontSize = 64.sp, fontWeight = FontWeight.Bold, color = Text1)
        Text(when {
            s.bestwert -> "Neuer Bestwert!"
            e.gesamt > 0 && e.richtig == e.gesamt -> "Alles richtig!"
            else -> "richtig erkannt"
        }, fontSize = 24.sp, color = if (s.bestwert || e.richtig == e.gesamt) Gruen else Text2)
        Text("${e.dauerMs / 1000} Sekunden · ${e.art}", color = Text2, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(fertig, Modifier.height(56.dp), shape = RoundedCornerShape(18.dp)) { Text("Fertig", fontSize = 20.sp) }
            Button(nochmal, Modifier.height(56.dp), shape = RoundedCornerShape(18.dp)) { Text("Nochmal", fontSize = 20.sp) }
        }
    }
}
