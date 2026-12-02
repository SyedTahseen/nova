package com.novavpn.app.data

import android.content.Context
import com.novavpn.app.core.ServerLink
import com.novavpn.app.core.XrayConfigBuilder
import com.novavpn.app.core.XrayCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket

object RegionRepository {

    /** Reads the server list bundled in assets/regions.json. */
    fun load(context: Context): List<Region> {
        val text = runCatching {
            context.assets.open("regions.json").bufferedReader().use { it.readText() }
        }.getOrDefault("[]")
        // A broken bundled list should leave the app empty rather than crash it on launch.
        return runCatching {
            val arr = JSONArray(text)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Region(
                    id = o.getString("id"),
                    city = o.getString("city"),
                    country = o.getString("country"),
                    code = o.getString("code"),
                    lat = o.getDouble("lat"),
                    lon = o.getDouble("lon"),
                    premium = o.optBoolean("premium", false),
                    link = o.getString("link"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private const val KEY_CUSTOM = "custom_regions"

    /** Servers the user added from the Regions screen. */
    fun loadCustom(context: Context): List<Region> {
        val text = Prefs.of(context)
            .getString(KEY_CUSTOM, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(text)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Region(
                    id = o.getString("id"),
                    city = o.getString("city"),
                    country = o.getString("country"),
                    code = o.optString("code", ""),
                    lat = o.optDouble("lat", 0.0),
                    lon = o.optDouble("lon", 0.0),
                    premium = false,
                    link = o.getString("link"),
                    custom = true,
                    group = o.optString("group", "").ifBlank { MANUAL_GROUP },
                    subId = o.optString("subId", "").takeIf { it.isNotBlank() },
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustom(context: Context, regions: List<Region>) {
        val arr = JSONArray()
        regions.filter { it.custom }.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id).put("city", r.city).put("country", r.country)
                    .put("code", r.code).put("lat", r.lat).put("lon", r.lon)
                    .put("link", r.link).put("group", r.group).put("subId", r.subId ?: ""),
            )
        }
        Prefs.of(context)
            .edit().putString(KEY_CUSTOM, arr.toString()).apply()
    }

    const val MANUAL_GROUP = "My servers"
    private const val KEY_SUBS = "subscriptions"

    fun loadSubscriptions(context: Context): List<Subscription> {
        val text = Prefs.of(context)
            .getString(KEY_SUBS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(text)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Subscription(
                    o.getString("id"), o.getString("name"), o.getString("url"), o.optLong("updatedAt", 0L),
                    o.optJSONObject("info")?.let(::infoFromJson),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveSubscriptions(context: Context, subs: List<Subscription>) {
        val arr = JSONArray()
        subs.forEach {
            val o = JSONObject().put("id", it.id).put("name", it.name).put("url", it.url).put("updatedAt", it.updatedAt)
            it.info?.let { info -> o.put("info", infoToJson(info)) }
            arr.put(o)
        }
        Prefs.of(context).edit().putString(KEY_SUBS, arr.toString()).apply()
    }

    private fun infoToJson(i: SubscriptionInfo) = JSONObject().apply {
        i.usedBytes?.let { put("used", it) }
        i.totalBytes?.let { put("total", it) }
        i.expireAt?.let { put("expire", it) }
        i.title?.let { put("title", it) }
        i.announce?.let { put("announce", it) }
        i.supportUrl?.let { put("support", it) }
        i.webUrl?.let { put("web", it) }
        i.updateHours?.let { put("hours", it) }
    }

    private fun infoFromJson(o: JSONObject) = SubscriptionInfo(
        usedBytes = if (o.has("used")) o.getLong("used") else null,
        totalBytes = if (o.has("total")) o.getLong("total") else null,
        expireAt = if (o.has("expire")) o.getLong("expire") else null,
        title = o.optString("title").ifBlank { null },
        announce = o.optString("announce").ifBlank { null },
        supportUrl = o.optString("support").ifBlank { null },
        webUrl = o.optString("web").ifBlank { null },
        updateHours = if (o.has("hours")) o.getInt("hours") else null,
    )

    /** Every server whose link can be read can be tested: the real test also works for UDP transports. */
    fun canProbe(region: Region): Boolean =
        runCatching { ServerLink.parse(region.link) }.isSuccess

    /** Pages that answer HTTP 204 with no body; the same two v2rayNG uses. */
    private const val TEST_URL = "https://www.gstatic.com/generate_204"
    private const val TEST_URL_FALLBACK = "https://www.google.com/generate_204"

    /** Servers that don't even accept a TCP connection in this time are reported as failed without starting a core. */
    private const val TCP_PRECHECK_MS = 1500

    /**
     * Delay to a server in ms, or null if it failed.
     *
     * [real] = true (the default) is a real test, like v2rayNG's "real delay": a quick TCP check first, then a
     * temporary core that sends an HTTPS request through the server and times it. That proves the server really
     * forwards traffic (right UUID, keys, SNI, transport), which a plain TCP connect cannot.
     * [fallbackUrl] retries a failed request once against a second page, so one blocked test page does not
     * mark a good server as dead. Use it for single tests, not for big batches.
     * [real] = false is only the TCP connect time (cheap, for bulk checks).
     */
    suspend fun ping(context: Context, region: Region, real: Boolean = true, fallbackUrl: Boolean = false): Int? =
        withContext(Dispatchers.IO) {
            runCatching {
                val server = ServerLink.parse(region.link)
                if (!real) return@runCatching if (server.isUdpOnly) null else tcpTime(server, 2500)

                // UDP transports (WireGuard, kcp) can't be checked with TCP, so they go straight to the real test.
                if (!server.isUdpOnly && tcpTime(server, TCP_PRECHECK_MS) == null) return@runCatching null

                val probe = XrayConfigBuilder.buildProbe(server)
                var ms = XrayCore.measureOutboundDelay(context, probe, TEST_URL)
                    // This libv2ray build has no real test: fall back to the TCP time rather than showing nothing.
                    ?: return@runCatching if (server.isUdpOnly) null else tcpTime(server, 2500)
                if (ms < 0 && fallbackUrl) ms = XrayCore.measureOutboundDelay(context, probe, TEST_URL_FALLBACK) ?: -1L
                ms.takeIf { it >= 0 }?.toInt()
            }.getOrNull()
        }

    /** TCP connect time to the server in ms, or null if it didn't answer in [timeoutMs]. */
    private fun tcpTime(server: ServerLink, timeoutMs: Int): Int? = runCatching {
        val start = System.nanoTime()
        Socket().use { it.connect(InetSocketAddress(server.host, server.port), timeoutMs) }
        ((System.nanoTime() - start) / 1_000_000).toInt()
    }.getOrNull()
}
