package fitwithform.app.workout

import android.content.Context
import fitwithform.core.RepEvent
import fitwithform.core.RepOutcome
import org.json.JSONObject
import java.util.Locale

class FormScore {
    var sum = 0.0
        private set
    var count = 0
        private set
    val average get() = if (count == 0) null else sum / count
    fun clear() { count = 0; sum = 0.0 }
    fun add(event: RepEvent) {
        if (event.outcome != RepOutcome.COMPLETED || event.assessed.isEmpty()) return
        val failed = event.errors.intersect(event.assessed).size
        sum += 100.0 * (event.assessed.size - failed) / event.assessed.size
        count++
    }
}

fun Double?.displayScore() = this?.let { String.format(Locale.US, "%.1f/100", it) } ?: "Unavailable"

data class Record(
    val date: Long, val exercise: String, val view: String, val variant: String,
    val demo: Boolean, val load: Double?, val lead: String?, val totals: Totals,
    val scored: Int, val scoreSum: Double, val duration: Long, val target: String,
    val errors: Map<String, Int>
) {
    val group get() = listOf(exercise, view, variant).joinToString(" • ")
    val score get() = if (scored == 0) null else scoreSum / scored
    companion object {
        fun decode(data: JSONObject): Record {
            val errors = data.optJSONObject("errors") ?: JSONObject()
            return Record(data.getLong("date"), data.getString("exercise"), data.getString("view"),
                data.optString("variant", "Standard"), data.optBoolean("demo"),
                data.optDouble("load").takeIf { it.isFinite() }, data.optString("lead").ifBlank { null },
                Totals(data.optInt("clean"), data.optInt("flagged"), data.optInt("incomplete"), data.optInt("unknown")),
                data.optInt("scored"), data.optDouble("scoreSum", 0.0), data.optLong("duration"),
                data.optString("target"), errors.keys().asSequence().associateWith { errors.getInt(it) })
        }
    }
}

class History(context: Context) {
    private val prefs = context.getSharedPreferences("sessions", Context.MODE_PRIVATE)
    fun save(vm: WorkoutViewModel) {
        if (vm.recorded || vm.stage != Stage.FINISHED) return
        val t = vm.totals
        if (t == Totals()) return
        val data = JSONObject().put("date", System.currentTimeMillis())
            .put("exercise", vm.exercise.title).put("view", vm.view).put("variant", vm.variant)
            .put("demo", vm.demo).put("load", vm.load).put("lead", vm.side.takeIf { vm.exercise.unilateral })
            .put("clean", t.clean).put("flagged", t.flagged).put("incomplete", t.incomplete)
            .put("unknown", t.unknown).put("scored", vm.score.count).put("scoreSum", vm.score.sum)
            .put("duration", vm.elapsedMs).put("errors", JSONObject(vm.errors))
            .put("target", vm.target.toString() + if (vm.dropTarget) "%" else "°")
        prefs.edit().putString(java.util.UUID.randomUUID().toString(), data.toString()).apply()
        vm.recorded = true
    }

    fun read(demo: Boolean) = prefs.all.values.mapNotNull {
        runCatching { Record.decode(JSONObject(it as String)) }.getOrNull()
    }.filter { it.demo == demo }.sortedByDescending { it.date }
}

fun weightedScore(records: List<Record>): Double? {
    val n = records.sumOf { it.scored }
    return if (n == 0) null else records.sumOf { it.scoreSum } / n
}
