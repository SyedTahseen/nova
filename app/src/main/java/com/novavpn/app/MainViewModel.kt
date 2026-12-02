package com.novavpn.app

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.novavpn.app.core.Countries
import com.novavpn.app.core.ServerLink
import com.novavpn.app.data.AccentChoice
import com.novavpn.app.data.AppLog
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.DnsChoice
import com.novavpn.app.data.Prefs
import com.novavpn.app.data.Region
import com.novavpn.app.data.RegionRepository
import com.novavpn.app.data.Subscription
import com.novavpn.app.data.SubscriptionClient
import com.novavpn.app.data.ThemeChoice
import com.novavpn.app.vpn.RootProxy
import com.novavpn.app.vpn.VpnController
import com.novavpn.app.vpn.VpnStatus
import com.novavpn.app.widget.NovaWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.sync.withPermit
import java.net.URI
import java.util.UUID

enum class SortMode { Default, Ping, Name }

/** How the Regions list is split into sections. */
enum class GroupMode { Source, Country, Protocol, None }

/** Outcome of importing pasted / scanned text. */
data class ImportResult(
    val added: Int,
    val duplicates: Int,
    val error: String?,
    /** Set when the text was a single http(s) URL, i.e. probably a subscription. */
    val subscriptionUrl: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = Prefs.of(app)

    private val bundled: List<Region> = RegionRepository.load(app)

    private val _subs = MutableStateFlow(RegionRepository.loadSubscriptions(app))
    val subscriptions: StateFlow<List<Subscription>> = _subs.asStateFlow()

    // --- settings -----------------------------------------------------------------------------

    private val _theme = MutableStateFlow(AppSettings.theme(app))
    val theme: StateFlow<ThemeChoice> = _theme.asStateFlow()

    private val _accent = MutableStateFlow(AppSettings.accent(app))
    val accent: StateFlow<AccentChoice> = _accent.asStateFlow()

    private val _autoConnect = MutableStateFlow(AppSettings.autoConnect(app))
    val autoConnect: StateFlow<Boolean> = _autoConnect.asStateFlow()

    private val _killSwitch = MutableStateFlow(AppSettings.killSwitch(app))
    val killSwitch: StateFlow<Boolean> = _killSwitch.asStateFlow()

    private val _autoReconnect = MutableStateFlow(AppSettings.autoReconnect(app))
    val autoReconnect: StateFlow<Boolean> = _autoReconnect.asStateFlow()

    private val _dns = MutableStateFlow(AppSettings.dns(app))
    val dns: StateFlow<DnsChoice> = _dns.asStateFlow()

    private val _allowLan = MutableStateFlow(AppSettings.allowLan(app))
    val allowLan: StateFlow<Boolean> = _allowLan.asStateFlow()

    private val _ipv6 = MutableStateFlow(AppSettings.ipv6(app))
    val ipv6: StateFlow<Boolean> = _ipv6.asStateFlow()

    private val _mtu = MutableStateFlow(AppSettings.mtu(app))
    val mtu: StateFlow<Int> = _mtu.asStateFlow()

    private val _netShield = MutableStateFlow(AppSettings.netShield(app))
    val netShield: StateFlow<Boolean> = _netShield.asStateFlow()

    private val _blockAdult = MutableStateFlow(AppSettings.blockAdult(app))
    val blockAdult: StateFlow<Boolean> = _blockAdult.asStateFlow()

    private val _rootMode = MutableStateFlow(AppSettings.rootMode(app))
    val rootMode: StateFlow<Boolean> = _rootMode.asStateFlow()

    private val _rootLanShare = MutableStateFlow(AppSettings.rootLanShare(app))
    val rootLanShare: StateFlow<Boolean> = _rootLanShare.asStateFlow()

    private val _autoUpdateSubs = MutableStateFlow(AppSettings.autoUpdateSubs(app))
    val autoUpdateSubs: StateFlow<Boolean> = _autoUpdateSubs.asStateFlow()

    private fun logSetting(name: String, value: Any) = AppLog.i(getApplication(), "settings", "$name changed to $value")

    fun setTheme(v: ThemeChoice) { _theme.value = v; AppSettings.setTheme(getApplication(), v).also { logSetting("Theme", v) } }
    fun setAccent(v: AccentChoice) { _accent.value = v; AppSettings.setAccent(getApplication(), v).also { logSetting("Accent", v) } }
    fun setAutoConnect(v: Boolean) { _autoConnect.value = v; AppSettings.setAutoConnect(getApplication(), v).also { logSetting("AutoConnect", v) } }
    fun setKillSwitch(v: Boolean) { _killSwitch.value = v; AppSettings.setKillSwitch(getApplication(), v).also { logSetting("KillSwitch", v) } }
    fun setAutoReconnect(v: Boolean) { _autoReconnect.value = v; AppSettings.setAutoReconnect(getApplication(), v).also { logSetting("AutoReconnect", v) } }

    // Network settings shape the tunnel interface, so a change while connected re-establishes it.
    fun setDns(v: DnsChoice) { if (v != _dns.value) { _dns.value = v; AppSettings.setDns(getApplication(), v).also { logSetting("Dns", v) }; reapplyTunnel() } }
    fun setAllowLan(v: Boolean) { if (v != _allowLan.value) { _allowLan.value = v; AppSettings.setAllowLan(getApplication(), v).also { logSetting("AllowLan", v) }; reapplyTunnel() } }
    fun setIpv6(v: Boolean) { if (v != _ipv6.value) { _ipv6.value = v; AppSettings.setIpv6(getApplication(), v).also { logSetting("Ipv6", v) }; reapplyTunnel() } }
    fun setMtu(v: Int) { if (v != _mtu.value) { _mtu.value = v; AppSettings.setMtu(getApplication(), v).also { logSetting("Mtu", v) }; reapplyTunnel() } }

    fun setNetShield(v: Boolean) { if (v != _netShield.value) { _netShield.value = v; AppSettings.setNetShield(getApplication(), v).also { logSetting("NetShield", v) }; reapplyTunnel() } }
    fun setBlockAdult(v: Boolean) { if (v != _blockAdult.value) { _blockAdult.value = v; AppSettings.setBlockAdult(getApplication(), v).also { logSetting("BlockAdult", v) }; reapplyTunnel() } }

    fun setRootLanShare(v: Boolean) {
        if (v != _rootLanShare.value) { _rootLanShare.value = v; AppSettings.setRootLanShare(getApplication(), v).also { logSetting("RootLanShare", v) }; reapplyTunnel() }
    }

    /**
     * Root mode routes traffic with root instead of Android's VPN service. Turning it on first checks
     * that root access is granted ([onResult] gets null on success, otherwise a message). The tunnel is
     * built differently in each mode, so an active session ends; the next connect uses the new mode.
     */
    fun setRootMode(v: Boolean, onResult: (String?) -> Unit = {}) {
        if (v == _rootMode.value) { onResult(null); return }
        if (!v) {
            applyRootMode(false)
            onResult(null)
            return
        }
        viewModelScope.launch {
            val error = RootProxy.ensureRoot(getApplication())
            if (error == null) applyRootMode(true)
            onResult(error)
        }
    }

    private fun applyRootMode(v: Boolean) {
        _rootMode.value = v
        AppSettings.setRootMode(getApplication(), v).also { logSetting("RootMode", v) }
        if (VpnController.state.value.status != VpnStatus.Disconnected) VpnController.disconnect(getApplication())
    }

    fun setAutoUpdateSubs(v: Boolean) {
        if (v == _autoUpdateSubs.value) return
        _autoUpdateSubs.value = v
        AppSettings.setAutoUpdateSubs(getApplication(), v).also { logSetting("AutoUpdateSubs", v) }
        if (v) autoUpdateSubscriptions() // catch up right away on anything that is already due
    }

    /** Reconnects to the current server so changed network / split tunneling settings take effect right away. */
    fun reapplyTunnel() {
        val st = VpnController.state.value
        if (st.status != VpnStatus.Connected && st.status != VpnStatus.Connecting && st.status != VpnStatus.Blocked) return
        val region = _regions.value.firstOrNull { it.id == st.regionId } ?: return
        VpnController.connect(getApplication(), region)
    }

    // --- servers ------------------------------------------------------------------------------

    private val _regions = MutableStateFlow(bundled + RegionRepository.loadCustom(app))
    val regions: StateFlow<List<Region>> = _regions.asStateFlow()

    private val _selectedId = MutableStateFlow(
        prefs.getString(Prefs.KEY_SELECTED, null)?.takeIf { id -> _regions.value.any { it.id == id } }
            ?: _regions.value.firstOrNull()?.id,
    )
    /** Null while the server list is empty. */
    val selectedId: StateFlow<String?> = _selectedId.asStateFlow()

    private val _pings = MutableStateFlow<Map<String, Int?>>(emptyMap())
    val pings: StateFlow<Map<String, Int?>> = _pings.asStateFlow()

    private val _sort = MutableStateFlow(
        runCatching { SortMode.valueOf(prefs.getString(KEY_SORT, "") ?: "") }.getOrDefault(SortMode.Default),
    )
    val sort: StateFlow<SortMode> = _sort.asStateFlow()

    private val _group = MutableStateFlow(
        runCatching { GroupMode.valueOf(prefs.getString(KEY_GROUP, "") ?: "") }.getOrDefault(GroupMode.Source),
    )
    val groupMode: StateFlow<GroupMode> = _group.asStateFlow()

    /** True while a subscription is downloading. */
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** Server ids the user connected to, newest first. */
    private val _recent = MutableStateFlow(
        (prefs.getString(KEY_RECENT, "") ?: "").split(',').filter { it.isNotBlank() },
    )

    /**
     * Pills shown on Home (at most [HOME_PILLS]): up to [HOME_RECENT] recently used servers first (newest first),
     * then the remaining slots are filled with the fastest tested ones, then anything else. The selected server is always included.
     *
     * The last result is saved and shown instantly on the next launch, and ping results only
     * re-sort it after they stop arriving, so the row never visibly "fills in" or shuffles.
     */
    private fun pickPills(regions: List<Region>, recent: List<String>, pings: Map<String, Int?>): List<Region> {
        val byId = regions.associateBy { it.id }
        val recents = recent.mapNotNull { byId[it] }.take(HOME_RECENT)
        val fastest = regions.filter { pings[it.id] != null }.sortedBy { pings[it.id] }
        return (recents + fastest + regions).distinctBy { it.id }.take(HOME_PILLS)
    }

    private fun withSelected(pills: List<Region>, sel: Region?): List<Region> {
        if (sel == null || pills.any { it.id == sel.id }) return pills
        return if (pills.size >= HOME_PILLS) pills.dropLast(1) + sel else pills + sel
    }

    @OptIn(FlowPreview::class)
    private val basePills: StateFlow<List<Region>> = run {
        val byId = regions.value.associateBy { it.id }
        val saved = (prefs.getString(KEY_PILLS, "") ?: "").split(',').mapNotNull { byId[it] }
        val initial = saved.ifEmpty { pickPills(regions.value, _recent.value, emptyMap()) }
        combine(regions, _recent, _pings.debounce(1500)) { regions, recent, pings ->
            pickPills(regions, recent, pings)
        }.onEach { list ->
            prefs.edit().putString(KEY_PILLS, list.joinToString(",") { it.id }).apply()
        }.stateIn(viewModelScope, SharingStarted.Eagerly, initial)
    }

    val homePills: StateFlow<List<Region>> =
        combine(basePills, _selectedId, regions) { base, selId, regions ->
            // Servers that were deleted since the list was saved must not linger.
            val live = regions.associateBy { it.id }
            withSelected(base.mapNotNull { live[it.id] }, selId?.let { live[it] })
        }.stateIn(viewModelScope, SharingStarted.Eagerly, withSelected(basePills.value, region(_selectedId.value)))

    /** Remember [id] as recently used (called when the user connects). */
    fun markRecent(id: String) {
        val next = (listOf(id) + _recent.value.filter { it != id }).take(HOME_RECENT_KEEP)
        _recent.value = next
        prefs.edit().putString(KEY_RECENT, next.joinToString(",")).apply()
    }

    // Subscriptions can hold hundreds of servers. A real test starts a temporary core per server (heavy), a TCP
    // check is just a socket (light), so they get separate limits.
    private val realGate = Semaphore(8)
    private val tcpGate = Semaphore(32)

    init {
        // A previous run may have been killed with root rules still installed; take them out.
        if (AppSettings.rootDirty(app) && VpnController.state.value.status == VpnStatus.Disconnected) RootProxy.clearAsync(app)
        // Only the selected server is tested on launch. Testing every server means a core per server, so that
        // happens when the person asks ("Test all" in Regions).
        _regions.value.firstOrNull { it.id == _selectedId.value }?.let { pingOne(it, real = true, fallbackUrl = true) }
        if (_autoUpdateSubs.value) autoUpdateSubscriptions()
    }

    /** Re-downloads subscriptions that are older than the interval their provider asked for (default 24 h). */
    private fun autoUpdateSubscriptions() {
        val now = System.currentTimeMillis()
        _subs.value
            // Also picks up plan details for subscriptions added before the app read them.
            .filter {
                val age = now - it.updatedAt
                age >= (it.info?.updateHours ?: 24) * 3_600_000L || (it.info == null && age >= 600_000L)
            }
            .forEach { sub ->
                viewModelScope.launch {
                    runCatching {
                        val fetched = SubscriptionClient.fetch(sub.url)
                        applySubscription(sub.copy(updatedAt = System.currentTimeMillis(), info = fetched.info), fetched.links)
                    } // offline or server down: keep what we have
                }
            }
    }

    fun region(id: String?): Region? =
        regions.value.firstOrNull { it.id == id } ?: regions.value.firstOrNull()

    fun select(id: String?) {
        _selectedId.value = id
        prefs.edit().apply { if (id == null) remove(Prefs.KEY_SELECTED) else putString(Prefs.KEY_SELECTED, id) }.apply()
        NovaWidget.refresh(getApplication()) // the widget shows the selected server
    }

    fun setSort(mode: SortMode) {
        _sort.value = mode
        prefs.edit().putString(KEY_SORT, mode.name).apply()
    }

    fun setGroupMode(mode: GroupMode) {
        _group.value = mode
        prefs.edit().putString(KEY_GROUP, mode.name).apply()
    }

    // --- testing ------------------------------------------------------------------------------

    /** "Test all": a real test of every server (see [RegionRepository.ping]). Logs a one-line summary when it ends. */
    fun refreshPings() {
        _pings.value = emptyMap()
        val targets = _regions.value.filter { RegionRepository.canProbe(it) }
        if (targets.isEmpty()) return
        val started = SystemClock.elapsedRealtime()
        val done = AtomicInteger(0)
        val ok = AtomicInteger(0)
        AppLog.i(getApplication(), "test", "testing ${targets.size} server(s) with a real request")
        targets.forEach { r ->
            pingOne(r, real = true) { ms ->
                if (ms != null) ok.incrementAndGet()
                if (done.incrementAndGet() == targets.size) {
                    AppLog.i(
                        getApplication(), "test",
                        "test finished: ${ok.get()} ok, ${targets.size - ok.get()} failed, ${(SystemClock.elapsedRealtime() - started) / 1000}s",
                    )
                }
            }
        }
    }

    private fun pingOne(r: Region, real: Boolean = true, fallbackUrl: Boolean = false, onDone: ((Int?) -> Unit)? = null) {
        if (!RegionRepository.canProbe(r)) return
        viewModelScope.launch {
            val ms = (if (real) realGate else tcpGate).withPermit { RegionRepository.ping(getApplication(), r, real, fallbackUrl) }
            _pings.update { it + (r.id to ms) }
            onDone?.invoke(ms)
        }
    }

    // --- adding servers -----------------------------------------------------------------------

    /**
     * Adds one server from a share link. [name] overrides the name in the link.
     * @return null on success, otherwise a short error message.
     */
    fun addServer(rawLink: String, name: String): String? {
        val r = addLinks(listOf(rawLink.trim()), name, RegionRepository.MANUAL_GROUP, null)
        return when {
            r.added > 0 -> null
            r.duplicates > 0 -> "This server is already in your list"
            else -> r.error ?: "Invalid link"
        }
    }

    /**
     * Changes the link and/or name of a server the user added by hand. The id stays the same, so the
     * selection, the Home pill and the server's place in the list are kept. A changed link is re-tested.
     * @return null on success, otherwise a short error message.
     */
    fun updateServer(id: String, rawLink: String, name: String): String? {
        val old = _regions.value.firstOrNull { it.id == id && it.custom && it.subId == null }
            ?: return "Server not found"
        val link = rawLink.trim()
        if (_regions.value.any { it.id != id && sameServer(it.link, link) }) return "This server is already in your list"
        val updated = try {
            makeRegion(link, name, old.group, old.subId, old.id)
        } catch (e: Exception) {
            return e.message ?: "Invalid link"
        }
        _regions.update { list -> list.map { if (it.id == id) updated else it } }
        AppLog.i(getApplication(), "servers", "server edited")
        persist()
        if (key(old.link) != key(link)) {
            _pings.update { it - id }
            pingOne(updated, real = true, fallbackUrl = true)
        }
        return null
    }

    /** Imports pasted or scanned text: one or more share links, a base64 blob, or a subscription URL. */
    fun importText(text: String): ImportResult {
        val t = text.trim()
        if (t.isEmpty()) return ImportResult(0, 0, "Nothing to import")
        if (HTTP_URL.matches(t)) {
            return ImportResult(0, 0, null, subscriptionUrl = t)
        }
        val raw = t.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val links = SubscriptionClient.extractLinks(t).ifEmpty { raw }
        return addLinks(links, "", RegionRepository.MANUAL_GROUP, null)
    }

    private fun addLinks(links: List<String>, name: String, group: String, subId: String?): ImportResult {
        var dup = 0
        var error: String? = null
        val fresh = mutableListOf<Region>()
        links.forEach { link ->
            if ((_regions.value + fresh).any { sameServer(it.link, link) }) {
                dup++
                return@forEach
            }
            try {
                fresh += makeRegion(link, if (links.size == 1) name else "", group, subId, null)
            } catch (e: Exception) {
                error = e.message ?: "Invalid link"
            }
        }
        if (fresh.isNotEmpty()) {
            AppLog.i(getApplication(), "servers", "added ${fresh.size} server(s)" + if (dup > 0) ", $dup duplicate(s) skipped" else "")
            _regions.update { it + fresh }
            persist()
            if (_selectedId.value == null) select(fresh.first().id)
            // A few servers get a real test; a big import only a quick TCP check (use "Test all" for the rest).
            fresh.forEach { pingOne(it, real = fresh.size <= 3, fallbackUrl = fresh.size == 1) }
        }
        if (fresh.isEmpty() && dup == 0) AppLog.w(getApplication(), "servers", "import failed: ${error ?: "invalid link"}")
        return ImportResult(fresh.size, dup, if (fresh.isEmpty() && dup == 0) error else null)
    }

    /** Builds a Region from a link. Throws with a readable message if the link is invalid. */
    private fun makeRegion(link: String, name: String, group: String, subId: String?, id: String?): Region {
        val parsed = ServerLink.parse(link)
        val title = name.trim().ifBlank { parsed.name?.trim().orEmpty() }.ifBlank { parsed.host }
        // Flag + map position come from the proxy name ("Germany", "🇩🇪 Frankfurt", "DE-01") or its host.
        val country = Countries.detect(title, parsed.host)
        return Region(
            id = id ?: "custom-" + UUID.randomUUID().toString().take(8),
            city = Countries.cleanName(title).ifBlank { title },
            country = country?.name ?: "",
            code = country?.code ?: "",
            lat = country?.lat ?: 0.0,
            lon = country?.lon ?: 0.0,
            premium = false,
            link = link.trim(),
            custom = true,
            group = group,
            subId = subId,
        )
    }

    // --- subscriptions ------------------------------------------------------------------------

    /** Downloads [url] and adds (or updates) its servers. [onResult] gets null on success, else an error. */
    fun addSubscription(name: String, url: String, onResult: (String?) -> Unit) {
        val u = url.trim()
        if (!HTTP_URL.matches(u)) {
            onResult("Enter a valid http:// or https:// URL")
            return
        }
        viewModelScope.launch {
            _busy.value = true
            val error = try {
                val fetched = SubscriptionClient.fetch(u)
                val existing = _subs.value.firstOrNull { it.url == u }
                val sub = Subscription(
                    id = existing?.id ?: UUID.randomUUID().toString().take(8),
                    // Typed name > name the provider gave the profile > earlier name > host.
                    name = name.trim().ifBlank { fetched.info?.title ?: existing?.name ?: hostOf(u) },
                    url = u,
                    updatedAt = System.currentTimeMillis(),
                    info = fetched.info,
                )
                applySubscription(sub, fetched.links)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "subscription download failed: ${e.javaClass.simpleName}")
                AppLog.i(getApplication(), "subscription", "download failed: ${e.javaClass.simpleName}")
                e.message ?: "Couldn't download the subscription"
            } finally {
                _busy.value = false
            }
            onResult(error)
        }
    }

    /** Re-downloads every subscription. [onResult] gets a one-line summary. */
    fun refreshSubscriptions(onResult: (String) -> Unit) {
        val subs = _subs.value
        if (subs.isEmpty()) { onResult("No subscriptions to update"); return }
        viewModelScope.launch {
            _busy.value = true
            var ok = 0
            var failed = 0
            try {
                subs.forEach { sub ->
                    try {
                        val fetched = SubscriptionClient.fetch(sub.url)
                        applySubscription(sub.copy(updatedAt = System.currentTimeMillis(), info = fetched.info), fetched.links)
                        ok++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "subscription refresh failed: ${e.javaClass.simpleName}")
                        AppLog.i(getApplication(), "subscription", "refresh failed: ${e.javaClass.simpleName}")
                        failed++
                    }
                }
            } finally {
                _busy.value = false
            }
            onResult(
                if (failed == 0) "Updated $ok subscription${if (ok > 1) "s" else ""}"
                else "Updated $ok, $failed failed",
            )
        }
    }

    /** Replaces all servers of [sub] with [links], keeping ids (and so selection) for unchanged links. */
    private fun applySubscription(sub: Subscription, links: List<String>) {
        val old = _regions.value.filter { it.subId == sub.id }
        val oldByKey = old.associateBy { key(it.link) }
        val seen = HashSet<String>()
        val fresh = links.mapNotNull { link ->
            val k = key(link)
            if (!seen.add(k)) null
            else runCatching { makeRegion(link, "", sub.name, sub.id, oldByKey[k]?.id) }.getOrNull()
        }
        require(fresh.isNotEmpty()) { "No supported servers found in this subscription" }

        val freshIds = fresh.map { it.id }.toSet()
        _regions.update { list -> list.filter { it.subId != sub.id } + fresh }
        _subs.update { list -> if (list.any { it.id == sub.id }) list.map { if (it.id == sub.id) sub else it } else list + sub }
        val removedIds = old.map { it.id }.toSet() - freshIds
        _pings.update { p -> p.filterKeys { it !in removedIds } }
        persist()

        val sel = _selectedId.value
        if (sel == null) select(fresh.first().id)
        else if (old.any { it.id == sel } && sel !in freshIds) select(_regions.value.firstOrNull()?.id)
        fresh.filter { it.id !in _pings.value }.forEach { pingOne(it, real = false) }
    }

    fun deleteSubscriptions() {
        _subs.value = emptyList()
        deleteWhere { it.subId != null }
    }

    // --- deleting -----------------------------------------------------------------------------

    /** Servers whose last test failed (UDP-only servers are never tested, so never listed). */
    fun unreachableIds(): Set<String> {
        val p = _pings.value
        return _regions.value.filter { it.custom && p.containsKey(it.id) && p[it.id] == null }.map { it.id }.toSet()
    }

    /** Extra copies of the same host + port + credentials (the first one is kept). */
    fun duplicateIds(): Set<String> {
        val seen = HashSet<String>()
        val dups = mutableSetOf<String>()
        _regions.value.forEach { r ->
            val k = runCatching { ServerLink.parse(r.link).let { "${it.protocol}|${it.host}|${it.port}|${it.secret}" } }
                .getOrDefault(r.link)
            if (!seen.add(k) && r.custom) dups += r.id
        }
        return dups
    }

    fun deleteIds(ids: Set<String>) = deleteWhere { it.id in ids }

    fun deleteServer(id: String) = deleteWhere { it.id == id }

    fun deleteManual() = deleteWhere { it.custom && it.subId == null }

    fun deleteAllCustom() {
        _subs.value = emptyList()
        deleteWhere { it.custom }
    }

    private fun deleteWhere(predicate: (Region) -> Boolean) {
        val ids = _regions.value.filter { it.custom && predicate(it) }.map { it.id }.toSet()
        if (ids.isNotEmpty()) {
            AppLog.i(getApplication(), "servers", "deleted ${ids.size} server(s)")
            _regions.update { list -> list.filter { it.id !in ids } }
            _pings.update { it - ids }
            if (_selectedId.value in ids) select(_regions.value.firstOrNull()?.id)
        }
        persist()
    }

    private fun persist() {
        RegionRepository.saveCustom(getApplication(), _regions.value)
        RegionRepository.saveSubscriptions(getApplication(), _subs.value)
    }

    private fun key(link: String) = link.substringBefore('#').trim()

    private fun sameServer(a: String, b: String) = key(a) == key(b)

    private fun hostOf(url: String) = runCatching { URI(url).host }.getOrNull()?.removePrefix("www.") ?: "Subscription"

    private companion object {
        const val TAG = "MainViewModel"
        const val KEY_SORT = "sort_mode"
        const val KEY_GROUP = "group_mode"
        const val KEY_RECENT = "recent_regions"
        const val KEY_PILLS = "home_pills"
        const val HOME_PILLS = 10
        const val HOME_RECENT = 5
        const val HOME_RECENT_KEEP = 20

        /** A single http(s) URL: what a subscription link looks like. */
        val HTTP_URL = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)
    }
}
