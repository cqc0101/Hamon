package dev.hamon.wifi.data

import dev.hamon.wifi.domain.WifiNetworkInfo
import java.util.Locale

data class RecentSnapshot(val networks: List<WifiNetworkInfo>, val retainedBssids: Set<String>)

/** Short in-memory continuity across partial scans. Original observation timestamps never advance. */
class RecentWifiObservations(private val retentionMicros: Long = 180_000_000) {
    private data class Entry(val network: WifiNetworkInfo, val receivedMicros: Long)
    private val observations = linkedMapOf<String, Entry>()
    fun clear() = observations.clear()
    fun merge(incoming: List<WifiNetworkInfo>, nowMicros: Long): RecentSnapshot {
        observations.entries.removeAll { (_, entry) ->
            val seen = entry.network.lastSeenElapsedRealtimeMicros ?: entry.receivedMicros
            nowMicros - seen > retentionMicros || seen > nowMicros
        }
        val present = mutableSetOf<String>()
        incoming.filter { it.bssid.isNotBlank() }.forEach { network ->
            val key = network.bssid.lowercase(Locale.ROOT)
            present += key
            val seen = network.lastSeenElapsedRealtimeMicros
            if (seen != null && (seen > nowMicros || nowMicros - seen > retentionMicros)) return@forEach
            val old = observations[key]
            if (old == null || seen == null || old.network.lastSeenElapsedRealtimeMicros == null ||
                seen >= old.network.lastSeenElapsedRealtimeMicros) observations[key] = Entry(network, nowMicros)
        }
        return RecentSnapshot(observations.values.map { it.network }.sortedByDescending { it.rssiDbm },
            observations.keys.filter { it !in present }.toSet())
    }
}
