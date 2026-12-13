package de.oejendorferdamm.dammblitz

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

// DammZeit-Optik: heller Grund, weiße Karten, rote Akzentfarbe; Plättchen rot und blau wie in DammZahlen
private val Grund = Color(0xFFECEEF1)
private val Karte = Color.White
private val Text1 = Color(0xFF1F2124)
private val Text2 = Color(0xFF6B7078)
private val Rot = Color(0xFFE01E3C)
private val Blau = Color(0xFF1A73E8)
private val Gruen = Color(0xFF2EA043)
private val Gelb = Color(0xFFF2B705)
private val Flaeche = Color(0xFFE1E4E8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val speicher = Speicher(this)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Rot, onPrimary = Color.White, background = Grund, surface = Karte, onSurface = Text1,
                secondaryContainer = Flaeche, onSecondaryContainer = Text1, surfaceVariant = Flaeche)) {
                App(speicher)
            }
        }
    }
}

private sealed interface Schirm {
    data object Start : Schirm
    data class Spiel(val name: String, val regeln: Regeln, val runde: Int) : Schirm
    data class Ende(val e: Ergebnis, val regeln: Regeln, val bestwert: Boolean, val fehler: List<Int>) : Schirm
}

@Composable
private fun App(speicher: Speicher) {
    var schirm by remember { mutableStateOf<Schirm>(Schirm.Start) }
    var runde by remember { mutableIntStateOf(0) }
    BackHandler(schirm != Schirm.Start) { schirm = Schirm.Start }
    Box(Modifier.fillMaxSize().background(Grund).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        AnimatedContent(schirm, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "schirm") { s ->
            when (s) {
                Schirm.Start -> StartSeite(speicher) { name, r -> speicher.regeln = r; schirm = Schirm.Spiel(name, r, ++runde) }
                is Schirm.Spiel -> SpielSeite(s.name, s.regeln, abbrechen = { schirm = Schirm.Start }) { e, antworten ->
                    val vorher = speicher.ergebnisse
                    val best = s.regeln.aufZeit && e.richtig > 0 && vorher.filter { it.name == e.name && it.art == e.art }.all { e.richtig > it.richtig }
                    speicher.ergebnisse = vorher + e
                    if (e.name != GAST) speicher.merken(e.name, antworten)
                    schirm = Schirm.Ende(e, s.regeln, best, antworten.filter { !it.second }.map { it.first }.distinct().sorted())
                }
                is Schirm.Ende -> EndeSeite(s, nochmal = { schirm = Schirm.Spiel(s.e.name, s.regeln, ++runde) }) { schirm = Schirm.Start }
            }
        }
    }
}

private fun sekunden(ms: Long) = "%.1f".format(ms / 1000.0).replace('.', ',')

/** Kurzbeschreibung einer Runde, auch als Schlüssel für die Bestenliste */
private fun art(r: Regeln) = when (r.uebung) {
    Uebung.WIE_VIELE -> "${r.anordnung.titel} bis ${r.grenze} · ${if (r.mitwachsen) "mitwachsend" else sekunden(r.zeigenMs) + " s"}"
    Uebung.ZEIG_MAL -> "Zeig mal bis ${r.grenze}"
    Uebung.ERGAENZEN -> "Ergänzen bis ${r.plaetze} · ${if (r.mitwachsen) "mitwachsend" else sekunden(r.zeigenMs) + " s"}"
} + " · " + if (r.aufZeit) "${r.sekunden / 60} min" else "${r.aufgaben} Aufgaben"

/** Breite begrenzen: auf Boards und Tablets mittig statt über die ganze Breite */
private val Spalte = Modifier.widthIn(max = 980.dp).fillMaxWidth()

// MARK: Start

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartSeite(speicher: Speicher, los: (String, Regeln) -> Unit) {
    var namen by remember { mutableStateOf(speicher.namen) }
    var gewaehlt by remember { mutableStateOf(namen.firstOrNull() ?: GAST) }
    var neuOffen by remember { mutableStateOf(false) }
    var statistik by remember { mutableStateOf(false) }
    var r by remember { mutableStateOf(speicher.regeln) }
    var ergebnisse by remember { mutableStateOf(speicher.ergebnisse) }

    // „Los“ bleibt unten fest stehen – auf Boards und im Querformat sonst erst nach langem Wischen zu sehen
    Column(Spalte.fillMaxHeight()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Logo()
            Column {
                Text("DammBlitz", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Text1)
                Text("Mengen auf einen Blick erkennen", color = Text2, fontSize = 16.sp)
            }
        }
        var autoUpdate by remember { mutableStateOf(speicher.autoUpdate) }
        if (autoUpdate) UpdateHinweis()

        Kasten("Wer übt?") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (namen + GAST).forEach { n -> NamenKachel(n, gewaehlt == n) { gewaehlt = n } }
                Box(Modifier.clip(RoundedCornerShape(18.dp)).border(2.dp, Flaeche, RoundedCornerShape(18.dp)).clickable { neuOffen = true }
                    .padding(horizontal = 18.dp, vertical = 15.dp)) { Text("＋ Name", fontSize = 18.sp, color = Text2) }
            }
            if (gewaehlt != GAST) TextButton({ statistik = true }) { Text("Übersicht von $gewaehlt ›") }
        }

        Kasten("Übung") {
            Uebung.entries.forEach { u ->
                val an = r.uebung == u
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (an) Rot.copy(alpha = 0.08f) else Grund)
                    .border(2.dp, if (an) Rot else Color.Transparent, RoundedCornerShape(18.dp)).clickable { r = r.copy(uebung = u) }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    MiniBild(u)
                    Column(Modifier.weight(1f)) {
                        Text(u.titel, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Text1)
                        Text(u.text, color = Text2, fontSize = 14.sp)
                    }
                    RadioButton(an, { r = r.copy(uebung = u) })
                }
            }
        }

        Kasten("Einstellungen") {
            if (r.uebung == Uebung.WIE_VIELE) {
                Beschriftung("Anordnung")
                Auswahl(Anordnung.entries.map { it.titel }, r.anordnung.ordinal) { r = r.copy(anordnung = Anordnung.entries[it]) }
            }
            Beschriftung("Zahlenraum")
            val raeume = listOf(5, 10, 20)
            Auswahl(raeume.map { "bis $it" }, raeume.indexOf(r.bis).coerceAtLeast(0)) { r = r.copy(bis = raeume[it]) }
            if (r.uebung == Uebung.WIE_VIELE && r.bis > r.anordnung.hoechstens) Hinweis("${r.anordnung.titel} zeigt höchstens ${r.anordnung.hoechstens}.")
            if (r.uebung != Uebung.WIE_VIELE) Hinweis("Geübt wird im ${r.bildArt.titel}.")
            if (r.uebung != Uebung.ZEIG_MAL) {
                Schalter("Mitwachsen", "Wird's sicher, blitzen die Punkte kürzer – nach Fehlern wieder länger.", r.mitwachsen) { r = r.copy(mitwachsen = it) }
                Beschriftung(if (r.mitwachsen) "Anfangs zu sehen: ${sekunden(r.zeigenMs)} s" else "Zu sehen: ${sekunden(r.zeigenMs)} Sekunden")
                Slider(r.zeigenMs.toFloat(), { r = r.copy(zeigenMs = (it / 100).toLong() * 100) }, valueRange = 300f..3000f, steps = 26)
            }
            Beschriftung("Runde")
            val runden = listOf("10 Aufgaben" to Regeln(aufgaben = 10), "20 Aufgaben" to Regeln(aufgaben = 20),
                "1 Minute" to Regeln(aufZeit = true, sekunden = 60), "2 Minuten" to Regeln(aufZeit = true, sekunden = 120))
            val jetzt = runden.indexOfFirst { (_, x) -> x.aufZeit == r.aufZeit && (if (r.aufZeit) x.sekunden == r.sekunden else x.aufgaben == r.aufgaben) }
            Auswahl(runden.map { it.first }, jetzt.coerceAtLeast(0)) { val x = runden[it].second; r = r.copy(aufZeit = x.aufZeit, aufgaben = x.aufgaben, sekunden = x.sekunden) }
            Schalter("Ton und Vibration", "Kurzer Ton bei richtig und falsch.", r.ton) { r = r.copy(ton = it) }
        }

        Bestenliste(ergebnisse, gewaehlt, art(r))
        // einheitlicher Update-Bereich aller Damm-Apps (damm-core) – normalerweise kümmert sich der DammLauncher
        Kasten("Updates") {
            de.oejendorferdamm.core.m3.EinstellungenThema {
                de.oejendorferdamm.core.update.UpdateBereich(app = "DammBlitz", version = BuildConfig.VERSION_NAME, quelle = update,
                    autoUpdate = autoUpdate, onAutoUpdate = { autoUpdate = it; speicher.autoUpdate = it })
            }
        }
        Text("DammBlitz ${BuildConfig.VERSION_NAME} · freie Software (GPL) · Namen und Ergebnisse bleiben auf diesem Gerät", color = Text2, fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
    Button({ los(gewaehlt, r) }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).height(68.dp), shape = RoundedCornerShape(22.dp),
        elevation = ButtonDefaults.buttonElevation(4.dp)) {
        Text("Los geht's, $gewaehlt!", fontSize = 23.sp, fontWeight = FontWeight.Bold)
    }
    }

    if (neuOffen) NeuerName({ neuOffen = false }) { n ->
        neuOffen = false
        if (n != GAST && n !in namen) { namen = (namen + n).sortedBy { it.lowercase() }; speicher.namen = namen }
        gewaehlt = n
    }
    if (statistik) UebersichtDialog(gewaehlt, speicher.statistik(gewaehlt), ergebnisse.filter { it.name == gewaehlt }, { statistik = false }) {
        // Name entfernen, mit allen Ergebnissen
        speicher.vergessen(gewaehlt); ergebnisse = speicher.ergebnisse
        namen = namen - gewaehlt; speicher.namen = namen; gewaehlt = GAST; statistik = false
    }
}

private const val GAST = "Gast"

@Composable
private fun Logo() {
    Canvas(Modifier.size(56.dp).shadow(4.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(Karte)) {
        val r = size.width * 0.07f
        for (i in 0 until 5) drawCircle(Rot, r, Offset(size.width * (0.18f + i * 0.16f), size.height * 0.38f))
        for (i in 0 until 3) drawCircle(Blau, r, Offset(size.width * (0.18f + i * 0.16f), size.height * 0.64f))
    }
}

@Composable
private fun NamenKachel(name: String, an: Boolean, f: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(18.dp)).background(if (an) Rot else Grund).clickable(onClick = f).padding(start = 8.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(if (an) Color.White.copy(alpha = 0.25f) else Karte), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), fontWeight = FontWeight.Bold, color = if (an) Color.White else Text1, fontSize = 18.sp)
        }
        Text(name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = if (an) Color.White else Text1)
    }
}

/** Kleines Vorschaubild je Übung */
@Composable
private fun MiniBild(u: Uebung) {
    Box(Modifier.size(width = 76.dp, height = 44.dp).clip(RoundedCornerShape(10.dp)).background(Karte), contentAlignment = Alignment.Center) {
        when (u) {
            Uebung.WIE_VIELE -> PunktBild(Blitz.bild(7, Anordnung.ZEHNERFELD), Modifier.padding(5.dp))
            Uebung.ZEIG_MAL -> Text("7 → ●", fontWeight = FontWeight.Bold, color = Rot)
            Uebung.ERGAENZEN -> PunktBild(Blitz.bild(6, Anordnung.ZEHNERFELD), Modifier.padding(5.dp))
        }
    }
}

@Composable
private fun NeuerName(schliessen: () -> Unit, fertig: (String) -> Unit) {
    var t by remember { mutableStateOf("") }
    AlertDialog(schliessen, title = { Text("Wer übt?") },
        text = { OutlinedTextField(t, { t = it.take(20) }, placeholder = { Text("Vorname") }, singleLine = true) },
        confirmButton = { TextButton({ fertig(t.trim()) }, enabled = t.isNotBlank()) { Text("Dazu") } },
        dismissButton = { TextButton(schliessen) { Text("Abbrechen") } })
}

/** Übersicht eines Kindes: welche Zahlen sicher sind, welche noch geübt werden – dazu die letzten Runden */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UebersichtDialog(name: String, stat: Map<Int, Pair<Int, Int>>, runden: List<Ergebnis>, schliessen: () -> Unit, entfernen: () -> Unit) {
    var sicher by remember { mutableStateOf(false) }
    AlertDialog(schliessen, title = { Text("Übersicht: $name") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (stat.isEmpty()) Text("Noch keine Aufgaben gelöst.", color = Text2)
            else {
                Text("Grün = sicher, gelb = fast, rot = üben", color = Text2, fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (z in 1..20) {
                        val (ok, alle) = stat[z] ?: (0 to 0)
                        val quote = if (alle == 0) -1f else ok / alle.toFloat()
                        val farbe = when { quote < 0 -> Flaeche; quote >= 0.9f -> Gruen; quote >= 0.6f -> Gelb; else -> Rot }
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(farbe), contentAlignment = Alignment.Center) {
                            Text("$z", fontWeight = FontWeight.Bold, color = if (quote < 0) Text2 else Color.White)
                        }
                    }
                }
                val ueben = stat.filter { (_, v) -> v.second >= 2 && v.first / v.second.toFloat() < 0.6f }.keys.sorted()
                if (ueben.isNotEmpty()) Text("Noch üben: ${ueben.joinToString(", ")}", fontWeight = FontWeight.SemiBold)
            }
            if (runden.isNotEmpty()) {
                Text("Letzte Runden", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                runden.takeLast(8).reversed().forEach { e ->
                    Text("${DateFormat.getDateInstance(DateFormat.SHORT).format(Date(e.wann))}: ${e.richtig} von ${e.gesamt} · ${e.art}", fontSize = 13.sp, color = Text2)
                }
            }
        }
    }, confirmButton = { TextButton(schliessen) { Text("Schließen") } }, dismissButton = {
        if (sicher) TextButton(entfernen) { Text("Wirklich entfernen", color = Rot) } else TextButton({ sicher = true }) { Text("Name entfernen", color = Text2) }
    })
}

@Composable
private fun Bestenliste(alle: List<Ergebnis>, name: String, art: String) {
    val beste = alle.filter { it.art == art }.groupBy { it.name }.map { (_, l) -> l.maxWith(compareBy<Ergebnis> { it.richtig }.thenBy { -it.dauerMs }) }
        .sortedWith(compareByDescending<Ergebnis> { it.richtig }.thenBy { it.dauerMs }).take(10)
    Kasten("Bestenliste") {
        Text(art, color = Text2, fontSize = 13.sp)
        if (beste.isEmpty()) Text("Für diese Einstellung noch niemand – wer ist zuerst dran?", color = Text2)
        beste.forEachIndexed { i, e ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (e.name == name) Rot.copy(alpha = 0.08f) else Color.Transparent).padding(vertical = 6.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(listOf("🥇", "🥈", "🥉").getOrElse(i) { "${i + 1}." }, Modifier.width(36.dp), color = Text2)
                Text(e.name, Modifier.weight(1f), fontWeight = if (e.name == name) FontWeight.Bold else null)
                Text("${e.richtig} von ${e.gesamt}", fontWeight = FontWeight.SemiBold)
                Text("  ${e.dauerMs / 1000} s", color = Text2, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun Kasten(titel: String, inhalt: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().shadow(1.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).background(Karte).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(titel, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Text1)
        inhalt()
    }
}

@Composable private fun Beschriftung(t: String) = Text(t, color = Text2, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
@Composable private fun Hinweis(t: String) = Text(t, color = Text2, fontSize = 13.sp)

@Composable
private fun Schalter(titel: String, text: String, an: Boolean, f: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(titel, fontSize = 17.sp, color = Text1); Text(text, fontSize = 13.sp, color = Text2) }
        Switch(an, f)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Auswahl(texte: List<String>, aktiv: Int, f: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        texte.forEachIndexed { i, t ->
            FilterChip(i == aktiv, { f(i) }, { Text(t, fontSize = 16.sp) }, shape = RoundedCornerShape(14.dp),
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Rot, selectedLabelColor = Color.White))
        }
    }
}

// MARK: Spiel

private enum class Phase { ACHTUNG, ZEIGEN, FRAGE, RICHTIG, FALSCH }

@Composable
private fun SpielSeite(name: String, r: Regeln, abbrechen: () -> Unit, fertig: (Ergebnis, List<Pair<Int, Boolean>>) -> Unit) {
    val start = remember { System.currentTimeMillis() }
    val antworten = remember { mutableStateListOf<Pair<Int, Boolean>>() }
    val fehler = remember { mutableStateMapOf<Int, Int>() }
    var zahl by remember { mutableIntStateOf(Blitz.naechste(r.grenze, null)) }
    var bild by remember { mutableStateOf(Blitz.bild(zahl, r.bildArt)) }
    var phase by remember { mutableStateOf(Phase.ACHTUNG) }
    var eingabe by remember { mutableStateOf("") }
    var gelegt by remember { mutableStateOf(setOf<Int>()) }
    var zeigen by remember { mutableLongStateOf(r.zeigenMs) }
    var serie by remember { mutableIntStateOf(0) }
    var rest by remember { mutableIntStateOf(r.sekunden) }
    var beendet by remember { mutableStateOf(false) }
    val view = LocalView.current
    val ton = remember { if (r.ton) runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 60) }.getOrNull() else null }
    DisposableEffect(Unit) { onDispose { ton?.release() } }

    val loesung = if (r.uebung == Uebung.ERGAENZEN) r.plaetze - zahl else zahl
    val hoechsteLoesung = if (r.uebung == Uebung.ERGAENZEN) r.plaetze - 1 else r.grenze
    val richtig = antworten.count { it.second }

    fun ende() {
        if (beendet) return
        beendet = true
        fertig(Ergebnis(name, antworten.count { it.second }, antworten.size, System.currentTimeMillis() - start, System.currentTimeMillis(), art(r)), antworten.toList())
    }

    fun pruefen(wert: Int) {
        if (phase != Phase.FRAGE || beendet) return
        val ok = wert == loesung
        antworten += zahl to ok
        if (!ok) fehler[zahl] = (fehler[zahl] ?: 0) + 1
        serie = if (ok) serie + 1 else 0
        if (r.mitwachsen) zeigen = Blitz.anpassen(zeigen, serie, ok)
        if (r.ton) {
            ton?.startTone(if (ok) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_NACK, 150)
            view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) (if (ok) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.REJECT) else HapticFeedbackConstants.KEYBOARD_TAP)
        }
        phase = if (ok) Phase.RICHTIG else Phase.FALSCH
    }

    // Ablauf: kurz „Achtung“, dann die Punkte für die eingestellte Zeit, dann die Frage; bei „Zeig mal!“ gleich die Frage
    LaunchedEffect(phase) {
        when (phase) {
            Phase.ACHTUNG -> { delay(600); phase = if (r.uebung == Uebung.ZEIG_MAL) Phase.FRAGE else Phase.ZEIGEN }
            Phase.ZEIGEN -> { delay(zeigen); phase = Phase.FRAGE }
            Phase.RICHTIG, Phase.FALSCH -> {
                delay(if (phase == Phase.RICHTIG) 800 else 1800)
                val vorbei = if (r.aufZeit) System.currentTimeMillis() - start >= r.sekunden * 1000L else antworten.size >= r.aufgaben
                if (vorbei) ende()
                else {
                    zahl = Blitz.naechste(r.grenze, zahl, fehler = fehler)
                    bild = Blitz.bild(zahl, r.bildArt); eingabe = ""; gelegt = emptySet(); phase = Phase.ACHTUNG
                }
            }
            Phase.FRAGE -> {}
        }
    }
    // auf Zeit: läuft die Zeit ab, ist Schluss – auch mitten in einer Aufgabe (die zählt dann nicht)
    if (r.aufZeit) LaunchedEffect(Unit) {
        while (!beendet) {
            rest = (r.sekunden - (System.currentTimeMillis() - start) / 1000).toInt().coerceAtLeast(0)
            if (rest == 0 && phase != Phase.RICHTIG && phase != Phase.FALSCH) ende()
            delay(250)
        }
    }

    BoxWithConstraints(Spalte.fillMaxHeight().padding(20.dp)) {
        val quer = maxWidth > maxHeight * 1.1f
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(abbrechen) { Text("✕  Aufhören", color = Text2, fontSize = 16.sp) }
                Spacer(Modifier.weight(1f))
                NamenKachel(name, true) {}
                Spacer(Modifier.width(14.dp))
                Text(if (r.aufZeit) "${rest / 60}:${"%02d".format(rest % 60)}" else "${minOf(antworten.size + 1, r.aufgaben)} / ${r.aufgaben}",
                    color = Text1, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(14.dp))
                Text("✓ $richtig", color = Gruen, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
            LinearProgressIndicator({ if (r.aufZeit) rest / r.sekunden.toFloat() else antworten.size / r.aufgaben.toFloat() },
                Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = if (r.aufZeit) Blau else Rot, trackColor = Flaeche, drawStopIndicator = {})

            val buehne: @Composable (Modifier) -> Unit = { m ->
                Box(m.shadow(2.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(Karte), contentAlignment = Alignment.Center) {
                    Buehne(r, phase, zahl, loesung, bild, gelegt) { i -> if (phase == Phase.FRAGE) gelegt = if (i in gelegt) gelegt - i else gelegt + i }
                }
            }
            val eingabeTeil: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom)) {
                    if (r.uebung == Uebung.ZEIG_MAL) {
                        Text(if (phase == Phase.FRAGE) "Gelegt: ${gelegt.size}" else " ", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 26.sp, color = Text2)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton({ gelegt = emptySet() }, Modifier.weight(1f).height(64.dp), enabled = phase == Phase.FRAGE && gelegt.isNotEmpty(), shape = RoundedCornerShape(18.dp)) { Text("Leeren", fontSize = 20.sp) }
                            Button({ pruefen(gelegt.size) }, Modifier.weight(2f).height(64.dp), enabled = phase == Phase.FRAGE && gelegt.isNotEmpty(), shape = RoundedCornerShape(18.dp)) { Text("Fertig", fontSize = 22.sp) }
                        }
                    } else {
                        Text(if (phase == Phase.FRAGE) eingabe.ifEmpty { "?" } else " ", Modifier.fillMaxWidth().semantics { contentDescription = "Eingabe" },
                            textAlign = TextAlign.Center, fontSize = 52.sp, fontWeight = FontWeight.Bold, color = if (eingabe.isEmpty()) Flaeche else Text1)
                        Ziffernblock(aktiv = phase == Phase.FRAGE, kannOk = eingabe.isNotEmpty(),
                            ziffer = { d ->
                                eingabe = (eingabe + d).trimStart('0').take(2).ifEmpty { "0" }
                                // gleich prüfen, sobald keine zweite Ziffer mehr passt (bis 10: alles außer „1“)
                                if (eingabe.length == 2 || eingabe.toInt() * 10 > hoechsteLoesung) pruefen(eingabe.toInt())
                            },
                            weg = { eingabe = eingabe.dropLast(1) }, ok = { eingabe.toIntOrNull()?.let { pruefen(it) } })
                    }
                }
            }
            if (quer) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                buehne(Modifier.weight(1.5f).fillMaxHeight())
                eingabeTeil(Modifier.weight(1f).fillMaxHeight())
            } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                buehne(Modifier.fillMaxWidth().weight(1f))
                eingabeTeil(Modifier.fillMaxWidth())
            }
        }
    }
}

/** Mitte des Spiels: Achtung, Punkte, Frage, Rückmeldung – bei „Zeig mal!“ das Feld zum Legen */
@Composable
private fun Buehne(r: Regeln, phase: Phase, zahl: Int, loesung: Int, bild: Bild, gelegt: Set<Int>, tippen: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically)) {
        when {
            phase == Phase.ACHTUNG -> Text(if (r.uebung == Uebung.ZEIG_MAL) "Gleich kommt eine Zahl …" else "Achtung …", fontSize = 30.sp, color = Text2)
            phase == Phase.ZEIGEN -> PunktBild(bild)
            r.uebung == Uebung.ZEIG_MAL -> {
                Text("$zahl", fontSize = 84.sp, fontWeight = FontWeight.Bold, color = Text1)
                LegeFeld(r.bildArt, gelegt, phase == Phase.FRAGE, tippen)
                if (phase != Phase.FRAGE) Rueckmeldung(phase, if (phase == Phase.RICHTIG) "Richtig, $zahl!" else "Gelegt: ${gelegt.size} – richtig wäre $zahl.")
            }
            phase == Phase.FRAGE -> {
                Text(if (r.uebung == Uebung.ERGAENZEN) "Wie viele fehlen bis ${r.plaetze}?" else "Wie viele?",
                    fontSize = 42.sp, fontWeight = FontWeight.Bold, color = Text1, textAlign = TextAlign.Center)
                Text("Tippe die Zahl.", color = Text2, fontSize = 18.sp)
            }
            else -> {
                // zur Kontrolle das Bild noch einmal
                PunktBild(bild, Modifier.fillMaxWidth(0.9f))
                Rueckmeldung(phase, when {
                    phase == Phase.RICHTIG && r.uebung == Uebung.ERGAENZEN -> "Richtig! $zahl + $loesung = ${r.plaetze}"
                    phase == Phase.RICHTIG -> "Richtig! Das sind $zahl."
                    r.uebung == Uebung.ERGAENZEN -> "Es fehlen $loesung: $zahl + $loesung = ${r.plaetze}"
                    else -> "Das waren $zahl."
                })
            }
        }
    }
}

@Composable
private fun Rueckmeldung(phase: Phase, text: String) {
    val ok = phase == Phase.RICHTIG
    Text(text, Modifier.clip(RoundedCornerShape(18.dp)).background((if (ok) Gruen else Rot).copy(alpha = 0.12f)).padding(horizontal = 20.dp, vertical = 10.dp),
        fontSize = 28.sp, fontWeight = FontWeight.Bold, color = if (ok) Gruen else Rot, textAlign = TextAlign.Center)
}

@Composable
private fun Ziffernblock(aktiv: Boolean, kannOk: Boolean, ziffer: (Int) -> Unit, weg: () -> Unit, ok: () -> Unit) {
    val reihen = listOf(listOf(1, 2, 3, 4, 5), listOf(6, 7, 8, 9, 0))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        reihen.forEach { reihe ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                reihe.forEach { z ->
                    Button({ ziffer(z) }, Modifier.weight(1f).height(68.dp), enabled = aktiv, shape = RoundedCornerShape(18.dp), contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Karte, contentColor = Text1, disabledContainerColor = Grund, disabledContentColor = Text2.copy(alpha = 0.4f)),
                        border = BorderStroke(2.dp, Flaeche), elevation = ButtonDefaults.buttonElevation(2.dp)) { Text("$z", fontSize = 30.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(weg, Modifier.weight(1f).height(64.dp), enabled = aktiv && kannOk, shape = RoundedCornerShape(18.dp)) { Text("⌫", fontSize = 24.sp) }
            Button(ok, Modifier.weight(2f).height(64.dp), enabled = aktiv && kannOk, shape = RoundedCornerShape(18.dp)) { Text("Fertig", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** Die Punkte; beim Zehner-/Zwanzigerfeld auch die leeren Plätze mit Rahmen */
@Composable
private fun PunktBild(b: Bild, modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(b.breiteZuHoehe.coerceIn(0.5f, 12f), matchHeightConstraintsFirst = b.breiteZuHoehe < 1.5f).semantics { contentDescription = "Punkte" }) {
        val h = size.height
        val rad = b.radius * h
        if (b.leer.isNotEmpty() || b.radius >= 0.19f) {
            drawRoundRect(Flaeche, cornerRadius = CornerRadius(h * 0.08f), style = Stroke(h * 0.02f))
            // Zwanzigerfeld: Linie nach fünf (Kraft der Fünf)
            if (b.breiteZuHoehe > 4f && b.radius >= 0.19f) drawLine(Flaeche, Offset(size.width / 2, h * 0.06f), Offset(size.width / 2, h * 0.94f), h * 0.02f)
        }
        b.leer.forEach { drawCircle(Flaeche, rad, Offset(it.x * size.width, it.y * h)) }
        b.punkte.forEach {
            val c = Offset(it.x * size.width, it.y * h)
            drawCircle(Color(0x22000000), rad, c + Offset(0f, rad * 0.12f))
            drawCircle(if (it.farbe == Farbe.ROT) Rot else Blau, rad, c)
            drawCircle(Color.White.copy(alpha = 0.25f), rad * 0.35f, c + Offset(-rad * 0.3f, -rad * 0.3f))
        }
    }
}

/** „Zeig mal!“: leeres Feld, ein Tipp legt bzw. nimmt ein Plättchen */
@Composable
private fun LegeFeld(art: Anordnung, gelegt: Set<Int>, aktiv: Boolean, tippen: (Int) -> Unit) {
    val leer = remember(art) { Blitz.bild(0, art) }
    val plaetze = leer.leer
    Canvas(Modifier.fillMaxWidth().aspectRatio(leer.breiteZuHoehe).semantics { contentDescription = "Legefeld" }.pointerInput(aktiv, plaetze) {
        if (aktiv) detectTapGestures { p ->
            val i = plaetze.indices.minByOrNull { val dx = plaetze[it].x * size.width - p.x; val dy = plaetze[it].y * size.height - p.y; dx * dx + dy * dy }
            if (i != null) tippen(i)
        }
    }) {
        val h = size.height
        val rad = leer.radius * h
        drawRoundRect(Flaeche, cornerRadius = CornerRadius(h * 0.08f), style = Stroke(h * 0.02f))
        plaetze.forEachIndexed { i, p ->
            val c = Offset(p.x * size.width, p.y * h)
            if (i in gelegt) {
                drawCircle(Color(0x22000000), rad, c + Offset(0f, rad * 0.12f))
                drawCircle(if (p.farbe == Farbe.ROT) Rot else Blau, rad, c)
            } else drawCircle(Flaeche, rad, c)
        }
    }
}

// MARK: Ende

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EndeSeite(s: Schirm.Ende, nochmal: () -> Unit, fertig: () -> Unit) {
    val e = s.e
    val alles = e.gesamt > 0 && e.richtig == e.gesamt
    Column(Spalte.fillMaxHeight().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Column(Modifier.fillMaxWidth().shadow(2.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(Karte).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(e.name, fontSize = 26.sp, color = Text2)
            Text("${e.richtig} von ${e.gesamt}", fontSize = 68.sp, fontWeight = FontWeight.Bold, color = Text1)
            // Sterne: ab 60 %, 80 % und 100 %
            val quote = if (e.gesamt == 0) 0f else e.richtig / e.gesamt.toFloat()
            Text(listOf(0.6f, 0.8f, 1f).joinToString(" ") { if (quote >= it) "★" else "☆" }, fontSize = 44.sp, color = Gelb)
            Text(when {
                s.bestwert -> "Neuer Bestwert!"
                alles -> "Alles richtig!"
                quote >= 0.8f -> "Super gemacht!"
                else -> "Weiter üben – du schaffst das!"
            }, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = if (s.bestwert || alles) Gruen else Text1)
            Text("${e.dauerMs / 1000} Sekunden · ${e.art}", color = Text2, textAlign = TextAlign.Center)
            if (s.fehler.isNotEmpty()) {
                Text("Diese Zahlen noch einmal üben:", color = Text2)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.fehler.forEach { z -> Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Rot.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) { Text("$z", fontWeight = FontWeight.Bold, color = Rot, fontSize = 20.sp) } }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(fertig, Modifier.height(60.dp), shape = RoundedCornerShape(20.dp)) { Text("Fertig", fontSize = 20.sp) }
            Button(nochmal, Modifier.height(60.dp), shape = RoundedCornerShape(20.dp)) { Text("Nochmal", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// MARK: Update (gemeinsamer Weg aus damm-core)

private val update = de.oejendorferdamm.core.update.GithubUpdate("DammBlitz")

/** Neue Version auf GitHub? Nur in Pausen, vor 8 und nach 13:30 Uhr gesucht (UpdateZeit) – nie mitten in einer Übung. */
@Composable
private fun UpdateHinweis() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<de.oejendorferdamm.core.update.GithubUpdate.Info?>(null) }
    var text by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        if (de.oejendorferdamm.core.update.UpdateZeit.erlaubt()) info = update.pruefen()?.takeIf { update.istNeuer(it.version, BuildConfig.VERSION_NAME) }
    }
    val i = info ?: return
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Blau.copy(alpha = 0.10f)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text("DammBlitz ${i.version} ist da", fontWeight = FontWeight.Bold, color = Text1)
            Text(text.ifEmpty { "Antippen lädt und installiert die neue Version." }, color = Text2, fontSize = 13.sp)
        }
        Button({
            scope.launch {
                val g = de.oejendorferdamm.core.update.GithubUpdate
                if (!g.darfInstallieren(context)) { g.erlaubnisOeffnen(context); text = "Bitte „Apps installieren“ erlauben, dann noch einmal tippen."; return@launch }
                text = "Lädt …"
                runCatching { update.laden(context, i) { p -> text = "Lädt … ${(p * 100).toInt()} %" } }
                    .onSuccess { g.installieren(context, it); text = "" }
                    .onFailure { text = it.message ?: "Herunterladen fehlgeschlagen" }
            }
        }, colors = ButtonDefaults.buttonColors(containerColor = Blau)) { Text("Installieren") }
    }
}
