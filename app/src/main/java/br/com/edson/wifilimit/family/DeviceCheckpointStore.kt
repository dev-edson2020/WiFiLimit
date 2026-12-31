package br.com.edson.wifilimit.family

import android.content.Context
import br.com.edson.wifilimit.domain.WeeklySchedule
import org.json.JSONObject
import java.util.UUID

/** Only metadata from the explicitly linked device; no invitation secret,
 * bearer token, child name, traffic, SSID or location is persisted here.
 * This adapter is not connected to the live monitor in the local build. */
class DeviceCheckpointStore(context: Context) : CheckpointPersistence {
    private val prefs = context.applicationContext.getSharedPreferences("family_device_checkpoint_v1", Context.MODE_PRIVATE)

    override fun read(): DeviceCheckpoint? = synchronized(gate) {
        val raw = prefs.getString("checkpoint", null) ?: return@synchronized null
        decode(raw)
    }

    /** Commit the entire revision and sequence atomically before using them. */
    override fun save(expected: DeviceCheckpoint?, next: DeviceCheckpoint): Boolean = synchronized(gate) {
        if (read() != expected) return@synchronized false
        if (expected == null && next != DeviceCheckpoint(next.linkId)) return@synchronized false
        if (expected != null) {
            if (expected.linkId != next.linkId || next.appliedRevision < expected.appliedRevision ||
                next.reportSequence < expected.reportSequence ||
                (next.cachedPolicy?.revision ?: 0) < (expected.cachedPolicy?.revision ?: 0) ||
                (next.cachedPolicy?.revision == expected.cachedPolicy?.revision && next.cachedPolicy != expected.cachedPolicy)) return@synchronized false
        }
        prefs.edit().putString("checkpoint", encode(next)).commit()
    }

    override fun clear(expected: DeviceCheckpoint): Boolean = synchronized(gate) {
        if (read() != expected) return@synchronized false
        prefs.edit().remove("checkpoint").commit()
    }

    companion object {
        private val gate = Any()
        internal fun encode(c: DeviceCheckpoint): String = JSONObject().apply {
            put("link", c.linkId.toString()); put("applied", c.appliedRevision.toString()); put("seq", c.reportSequence.toString())
            val p = c.cachedPolicy
            put("policy", if (p == null) JSONObject.NULL else JSONObject().apply {
                put("revision", p.revision.toString()); put("limit", p.limitMinutes); put("pause", p.manualPause)
                p.bonus?.let { b ->
                    put("bonus",b.minutes); put("date",b.day.toString())
                    put("zone",b.zone.id); put("until",b.until.toString())
                }
                put("enabled", p.schedule.enabled); put("days", p.schedule.daysMask)
                put("start", p.schedule.startMinute); put("end", p.schedule.endMinute)
            })
        }.toString()

        internal fun decode(raw: String): DeviceCheckpoint {
            // A corrupt record is not silently treated as a new, revivable link.
            val j = JSONObject(raw)
            fun decimal(obj: JSONObject, key: String): Long {
                val s = obj.get(key) as String
                require(Regex("0|[1-9][0-9]{0,18}").matches(s))
                return s.toLong()
            }
            fun exactInt(obj: JSONObject, key: String): Int = (obj.get(key) as Int)
            fun flag(obj: JSONObject, key: String): Boolean = (obj.get(key) as Boolean)
            val id = UUID.fromString(j.get("link") as String)
            require(j.has("policy"))
            val p = if (j.isNull("policy")) null else j.getJSONObject("policy").let {
                DevicePolicy(decimal(it, "revision"), exactInt(it, "limit"),
                    WeeklySchedule(flag(it, "enabled"), exactInt(it, "days"), exactInt(it, "start"), exactInt(it, "end")), flag(it, "pause"),
                    if (it.has("bonus")) DailyBonus(exactInt(it,"bonus"), java.time.LocalDate.parse(it.getString("date")),
                        java.time.ZoneId.of(it.getString("zone")), java.time.Instant.parse(it.getString("until"))) else null)
            }
            return DeviceCheckpoint(id, p, decimal(j, "applied"), decimal(j, "seq"))
        }
    }
}
