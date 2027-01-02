package app.gymlog.wear

import org.json.JSONArray
import org.json.JSONObject

/** Вправа поточного тренування, як її описує телефон у kv/live. */
data class Item(val id: String, val name: String, val name2: String, val code: String, val reps: List<Int>, val alt: String, val ss: String)

/**
 * Поточне тренування: опис із телефона (live) і саме тренування (s — той самий JSON, що зберігає телефон).
 * Усі зміни робимо прямо в s, решту полів не чіпаємо, щоб нічого з телефона не загубити.
 */
class Workout(val key: String, val dayName: String, val restSec: Int, val lang: String, val items: List<Item>, val s: JSONObject) {

    companion object {
        fun parse(liveJ: String, sessionJ: String?): Workout {
            val o = JSONObject(liveJ)
            val arr = o.optJSONArray("items") ?: JSONArray()
            val items = (0 until arr.length()).map { i ->
                val x = arr.getJSONObject(i)
                val r = x.optJSONArray("r") ?: JSONArray()
                Item(x.getString("id"), x.optString("n"), x.optString("n2"), x.optString("mc"),
                    (0 until r.length()).map { r.optInt(it) }, x.optString("g"), x.optString("ss"))
            }
            val s = if (sessionJ != null) JSONObject(sessionJ) else o.getJSONObject("s")
            return Workout(o.getString("key"), o.optString("dn"), o.optInt("rest", 60), o.optString("lang", "uk"), items, s)
        }
    }

    val finished: Boolean get() = s.optLong("finished", 0) > 0
    val updated: Long get() = s.optLong("updated", 0)

    private fun sets(id: String): JSONArray = s.optJSONObject("ex")?.optJSONArray(id) ?: JSONArray()
    private fun list(id: String): List<JSONObject> { val a = sets(id); return (0 until a.length()).map { a.getJSONObject(it) } }

    fun doneCount(id: String) = list(id).count { it.optBoolean("done") }
    fun total(id: String) = sets(id).length()
    fun complete(id: String) = total(id) > 0 && doneCount(id) >= total(id)
    fun started(id: String) = doneCount(id) > 0 || (s.optJSONObject("st")?.has(id) ?: false)

    /** Вправи, які ще показуємо: без невибраних варіантів (alt). */
    fun visible(): List<Item> {
        val altSel = s.optJSONObject("alt")
        return items.filter { it.alt.isEmpty() || altSel == null || !altSel.has(it.alt) || altSel.optString(it.alt) == it.id }
            .filter { s.optJSONObject("ex")?.has(it.id) == true }
    }

    /** Та сама логіка, що й велика плитка на телефоні: розпочата й незавершена, інакше перша незавершена; у суперсеті — де менше зроблено. */
    fun activeId(): String? {
        val v = visible().filter { !complete(it.id) }
        val a = v.firstOrNull { started(it.id) } ?: v.firstOrNull() ?: return null
        if (a.ss.isNotEmpty()) {
            val grp = v.filter { it.ss == a.ss }
            if (grp.size > 1) return grp.minByOrNull { doneCount(it.id) }!!.id
        }
        return a.id
    }

    fun nextSetIndex(id: String): Int = list(id).indexOfFirst { !it.optBoolean("done") }

    fun weightOf(id: String, i: Int): Double = list(id).getOrNull(i)?.optDouble("w", 0.0) ?: 0.0

    fun repsOf(id: String, i: Int): Int {
        val x = list(id).getOrNull(i)
        if (x != null && x.has("r") && !x.isNull("r")) return x.optInt("r")
        val me = items.firstOrNull { x2 -> x2.id == id } ?: return 0
        return me.reps.getOrNull(i) ?: me.reps.lastOrNull() ?: 0
    }

    fun totalDone() = visible().sumOf { doneCount(it.id) }
    fun totalSets() = visible().sumOf { total(it.id) }

    /** Таймер: {end} — відпочинок до часу, {set} — підхід триває з часу. */
    fun restEnd(): Long = s.optJSONObject("rest")?.optLong("end", 0) ?: 0
    fun setStart(): Long = s.optJSONObject("rest")?.optLong("set", 0) ?: 0

    private fun setRest(o: JSONObject?) { if (o == null) s.remove("rest") else s.put("rest", o) }

    private fun order(): JSONArray {
        var o = s.optJSONArray("order")
        if (o == null) { o = JSONArray(); items.forEach { o.put(it.id) }; s.put("order", o) }
        return o
    }

    /** Як на телефоні: вправу, яку почали не за чергою, ставимо одразу після розпочатих. */
    private fun jump(id: String) {
        val cur = order()
        val ids = (0 until cur.length()).map { cur.getString(it) }.toMutableList()
        if (!ids.contains(id)) return
        val grp = items.firstOrNull { it.id == id }?.let { me ->
            when {
                me.ss.isNotEmpty() -> items.filter { it.ss == me.ss }.map { it.id }
                me.alt.isNotEmpty() -> items.filter { it.alt == me.alt }.map { it.id }
                else -> listOf(id)
            }
        } ?: listOf(id)
        val startedIds = ids.filter { it !in grp && (doneCount(it) > 0 || (s.optJSONObject("st")?.has(it) ?: false)) }
        val inGrp = ids.filter { it in grp }
        val rest = ids.filter { it !in grp && it !in startedIds }
        val before = ids.subList(0, ids.indexOf(inGrp.first()))
        if (before.all { it in startedIds }) return
        val res = JSONArray(); (startedIds + inGrp + rest).forEach { res.put(it) }
        s.put("order", res)
    }

    private fun touch(now: Long) { s.put("updated", now); s.remove("draft") }

    /** «Готово»: відмітити наступний підхід вправи id. Повертає id вправи, до якої переходимо (суперсет), або null. */
    fun markDone(id: String, now: Long): String? {
        val i = nextSetIndex(id); if (i < 0) return null
        val firstHit = doneCount(id) == 0
        val x = sets(id).getJSONObject(i)
        x.put("done", true); x.put("t", now)
        val me = items.firstOrNull { x2 -> x2.id == id }
        if (me != null && me.alt.isNotEmpty()) {
            val a = s.optJSONObject("alt") ?: JSONObject().also { o -> s.put("alt", o) }
            a.put(me.alt, id)
        }
        if (firstHit) jump(id)
        // суперсет: у парі цей підхід ще не зроблено — одразу до неї, без відпочинку
        var next: String? = null
        if (me != null && me.ss.isNotEmpty()) {
            next = visible().firstOrNull { o -> o.ss == me.ss && o.id != id && list(o.id).getOrNull(i)?.optBoolean("done") == false }?.id
        }
        if (next != null) setRest(null)
        else if (totalDone() < totalSets()) setRest(JSONObject().put("end", now + restSec * 1000L))
        else setRest(null)
        touch(now)
        return next
    }

    /** Скасувати останній відмічений підхід (за часом). */
    fun undoLast(now: Long): Boolean {
        var best: JSONObject? = null; var bt = -1L
        visible().forEach { v -> list(v.id).forEach { x -> if (x.optBoolean("done") && x.optLong("t", 0) > bt) { bt = x.optLong("t", 0); best = x } } }
        val b = best ?: return false
        b.put("done", false); b.remove("t")
        setRest(null); touch(now)
        return true
    }

    /** «Далі»: закінчити відпочинок і рахувати тривалість підходу; без таймера — ще й розпочати вправу. Під час підходу — сховати. */
    fun next(id: String?, now: Long) {
        when {
            setStart() > 0 -> setRest(null)
            restEnd() > 0 -> setRest(JSONObject().put("set", now))
            else -> {
                if (id != null && !started(id)) {
                    val st = s.optJSONObject("st") ?: JSONObject().also { s.put("st", it) }
                    st.put(id, now); jump(id)
                }
                setRest(JSONObject().put("set", now))
            }
        }
        touch(now)
    }

    fun json(): String = s.toString()
}
