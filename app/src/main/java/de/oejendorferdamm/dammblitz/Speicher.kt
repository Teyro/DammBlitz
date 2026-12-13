package de.oejendorferdamm.dammblitz

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Namen, Ergebnisse und die letzten Regeln – nur auf diesem Gerät */
class Speicher(context: Context) {
    private val p = context.getSharedPreferences("dammblitz", Context.MODE_PRIVATE)

    /** Selbst nach Updates suchen (sonst kümmert sich der DammLauncher) */
    var autoUpdate: Boolean
        get() = p.getBoolean("autoUpdate", false)
        set(v) = p.edit().putBoolean("autoUpdate", v).apply()

    var namen: List<String>
        get() = p.getString("namen", null)?.let { s -> JSONArray(s).let { a -> List(a.length()) { a.getString(it) } } } ?: emptyList()
        set(v) = p.edit().putString("namen", JSONArray(v).toString()).apply()

    var ergebnisse: List<Ergebnis>
        get() = p.getString("ergebnisse", null)?.let { s ->
            JSONArray(s).let { a -> List(a.length()) { a.getJSONObject(it) } }.map {
                Ergebnis(it.getString("name"), it.getInt("richtig"), it.getInt("gesamt"), it.getLong("dauer"), it.getLong("wann"), it.optString("art"))
            }
        } ?: emptyList()
        set(v) = p.edit().putString("ergebnisse", JSONArray(v.takeLast(500).map {
            JSONObject().put("name", it.name).put("richtig", it.richtig).put("gesamt", it.gesamt).put("dauer", it.dauerMs).put("wann", it.wann).put("art", it.art)
        }).toString()).apply()

    var regeln: Regeln
        get() = Regeln(
            anordnung = runCatching { Anordnung.valueOf(p.getString("anordnung", null)!!) }.getOrDefault(Anordnung.ZEHNERFELD),
            bis = p.getInt("bis", 10), zeigenMs = p.getLong("zeigen", 1000), aufgaben = p.getInt("aufgaben", 10),
            aufZeit = p.getBoolean("aufZeit", false), sekunden = p.getInt("sekunden", 60),
            uebung = runCatching { Uebung.valueOf(p.getString("uebung", null)!!) }.getOrDefault(Uebung.WIE_VIELE),
            mitwachsen = p.getBoolean("mitwachsen", false), ton = p.getBoolean("ton", true),
        )
        set(r) = p.edit().putString("anordnung", r.anordnung.name).putInt("bis", r.bis).putLong("zeigen", r.zeigenMs)
            .putInt("aufgaben", r.aufgaben).putBoolean("aufZeit", r.aufZeit).putInt("sekunden", r.sekunden)
            .putString("uebung", r.uebung.name).putBoolean("mitwachsen", r.mitwachsen).putBoolean("ton", r.ton).apply()

    /** Je Kind und Zahl: richtig / gesamt (über alle Runden) */
    fun statistik(name: String): Map<Int, Pair<Int, Int>> {
        val o = p.getString("statistik", null)?.let { JSONObject(it) }?.optJSONObject(name) ?: return emptyMap()
        return o.keys().asSequence().associate { k -> o.getJSONArray(k).let { k.toInt() to (it.getInt(0) to it.getInt(1)) } }
    }

    fun merken(name: String, antworten: List<Pair<Int, Boolean>>) {
        if (antworten.isEmpty()) return
        val alle = p.getString("statistik", null)?.let { JSONObject(it) } ?: JSONObject()
        val o = alle.optJSONObject(name) ?: JSONObject()
        for ((zahl, ok) in antworten) {
            val a = o.optJSONArray(zahl.toString())
            o.put(zahl.toString(), JSONArray(listOf((a?.getInt(0) ?: 0) + if (ok) 1 else 0, (a?.getInt(1) ?: 0) + 1)))
        }
        p.edit().putString("statistik", alle.put(name, o).toString()).apply()
    }

    fun vergessen(name: String) {
        val alle = p.getString("statistik", null)?.let { JSONObject(it) } ?: return
        alle.remove(name); p.edit().putString("statistik", alle.toString()).apply()
        ergebnisse = ergebnisse.filter { it.name != name }
    }
}
