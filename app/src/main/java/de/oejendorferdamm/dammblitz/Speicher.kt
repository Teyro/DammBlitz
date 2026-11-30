package de.oejendorferdamm.dammblitz

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Namen, Ergebnisse und die letzten Regeln – nur auf diesem Gerät */
class Speicher(context: Context) {
    private val p = context.getSharedPreferences("dammblitz", Context.MODE_PRIVATE)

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
        )
        set(r) = p.edit().putString("anordnung", r.anordnung.name).putInt("bis", r.bis).putLong("zeigen", r.zeigenMs)
            .putInt("aufgaben", r.aufgaben).putBoolean("aufZeit", r.aufZeit).putInt("sekunden", r.sekunden).apply()
}
