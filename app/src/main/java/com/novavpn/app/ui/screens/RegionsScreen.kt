package com.novavpn.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novavpn.app.GroupMode
import com.novavpn.app.MainViewModel
import com.novavpn.app.SortMode
import com.novavpn.app.data.Region
import com.novavpn.app.ui.QrScannerScreen
import com.novavpn.app.ui.components.EmptyStateCard
import com.novavpn.app.ui.components.LocalNovaToaster
import com.novavpn.app.ui.components.MoreIcon
import com.novavpn.app.ui.components.NovaDialog
import com.novavpn.app.ui.components.NovaDialogText
import com.novavpn.app.ui.components.NovaDropdownMenu
import com.novavpn.app.ui.components.NovaEmptyText
import com.novavpn.app.ui.components.NovaHeader
import com.novavpn.app.ui.components.NovaIconPill
import com.novavpn.app.ui.components.NovaMenuBack
import com.novavpn.app.ui.components.NovaMenuItem
import com.novavpn.app.ui.components.NovaMenuPages
import com.novavpn.app.ui.components.NovaScreen
import com.novavpn.app.ui.components.NovaScreenTitle
import com.novavpn.app.ui.components.NovaSearchField
import com.novavpn.app.ui.components.NovaSubMenuItem
import com.novavpn.app.ui.components.NovaTextButton
import com.novavpn.app.ui.components.NovaTone
import com.novavpn.app.ui.components.PlusIcon
import com.novavpn.app.ui.components.SearchIcon
import com.novavpn.app.ui.components.SectionHeader
import com.novavpn.app.ui.searchTransition
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaLayout
import com.novavpn.app.ui.theme.NovaMenu
import com.novavpn.app.ui.theme.NovaSpace

private data class Confirm(val title: String, val message: String, val action: String, val run: () -> Unit)

private data class Section(val title: String?, val items: List<Region>, val subId: String? = null)

private const val UNKNOWN_COUNTRY = "Unknown location"

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RegionsScreen(
    vm: MainViewModel,
    onSelect: (Region) -> Unit,
    onMoreRegions: () -> Unit,
    startWithAdd: Boolean = false,
) {
    val toaster = LocalNovaToaster.current
    val clipboard = LocalClipboardManager.current

    val regions by vm.regions.collectAsStateWithLifecycle()
    val selectedId by vm.selectedId.collectAsStateWithLifecycle()
    val pings by vm.pings.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val groupMode by vm.groupMode.collectAsStateWithLifecycle()
    val subs by vm.subscriptions.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()

    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var showSub by rememberSaveable { mutableStateOf(false) }
    var subUrl by rememberSaveable { mutableStateOf("") }
    var subError by remember { mutableStateOf<String?>(null) }
    var showManual by rememberSaveable { mutableStateOf(false) }
    var showScanner by rememberSaveable { mutableStateOf(false) }
    // Subscriptions whose plan details are open.
    var expandedSubs by remember { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var editing by remember { mutableStateOf<Region?>(null) }

    // Closes the search field first; a second Back closes the screen (handled in NovaApp).
    BackHandler(enabled = searching) { searching = false; query = "" }

    fun toast(msg: String) = toaster.show(msg)

    fun handleImport(text: String) {
        val r = vm.importText(text)
        when {
            r.subscriptionUrl != null -> { subUrl = r.subscriptionUrl; subError = null; showSub = true }
            r.added > 0 -> toast("Added ${r.added} server${if (r.added > 1) "s" else ""}")
            r.duplicates > 0 -> toast("Already in your list")
            else -> toast(r.error ?: "Nothing to import")
        }
    }

    val q = query.trim().lowercase()
    val filtered = if (q.isEmpty()) regions else regions.filter {
        it.label.lowercase().contains(q) || it.code.lowercase() == q ||
            it.id.lowercase().contains(q) || it.group.lowercase().contains(q) ||
            it.protocolName.lowercase().contains(q)
    }

    val sections = remember(filtered, groupMode, sort, pings, subs) {
        buildSections(filtered, groupMode, sort, pings, subs.map { it.id })
    }

    val unreachable = remember(regions, pings) { vm.unreachableIds() }
    val duplicates = remember(regions) { vm.duplicateIds() }
    val manualCount = regions.count { it.custom && it.subId == null }
    val subServerCount = regions.count { it.subId != null }
    val customCount = regions.count { it.custom }

    @Composable
    fun ServerRow(r: Region, modifier: Modifier = Modifier) {
        RegionRow(
            r, r.id == selectedId, pings[r.id],
            modifier = modifier,
            onClick = { onSelect(r) },
            onCopy = { clipboard.setText(AnnotatedString(r.link)); toast("Link copied") },
            // Subscription servers are rebuilt on every update, so only hand-added ones can be edited.
            onEdit = if (r.custom && r.subId == null) ({ editing = r }) else null,
            onDelete = if (r.custom) ({ vm.deleteServer(r.id); toast("Server removed") }) else null,
        )
    }

    fun plural(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"

    val menu = MoreMenu(
        sort = sort,
        groupMode = groupMode,
        hasSubs = subs.isNotEmpty(),
        unreachable = unreachable.size,
        duplicates = duplicates.size,
        manual = manualCount,
        subscriptions = subs.size,
        custom = customCount,
        onTestAll = { vm.refreshPings(); toast("Testing all servers…") },
        onUpdateSubs = { toast("Updating subscriptions…"); vm.refreshSubscriptions { toast(it) } },
        onSort = vm::setSort,
        onGroup = vm::setGroupMode,
        onDeleteUnreachable = {
            confirm = Confirm(
                "Delete unreachable servers?",
                "${plural(unreachable.size, "server")} that failed the last test will be removed.",
                "Delete",
            ) { vm.deleteIds(unreachable) }
        },
        onDeleteDuplicates = {
            confirm = Confirm(
                "Delete duplicates?",
                "${plural(duplicates.size, "extra copy")} of servers with the same address and credentials will be removed.",
                "Delete",
            ) { vm.deleteIds(duplicates) }
        },
        onDeleteManual = {
            confirm = Confirm(
                "Delete manual servers?",
                "This removes the ${plural(manualCount, "server")} you added by hand. Subscriptions are not affected.",
                "Delete",
            ) { vm.deleteManual() }
        },
        onDeleteSubs = {
            confirm = Confirm(
                "Delete subscriptions?",
                "This removes ${plural(subs.size, "subscription")} and their ${plural(subServerCount, "server")}.",
                "Delete",
            ) { vm.deleteSubscriptions() }
        },
        onDeleteAll = {
            confirm = Confirm(
                "Delete all servers?",
                "This removes all ${plural(customCount, "server")} and subscriptions you added.",
                "Delete all",
            ) { vm.deleteAllCustom() }
        },
    )

    Box(Modifier.fillMaxSize()) {
    NovaScreen(navigationBars = false, ime = true) {
        RegionsHeader(
            searching = searching,
            query = query,
            menu = menu,
            openAddMenuInitially = startWithAdd,
            onQueryChange = { query = it },
            onOpenSearch = { searching = true },
            onCloseSearch = { searching = false; query = "" },
            onSubscription = { subUrl = ""; subError = null; showSub = true },
            onClipboard = { handleImport(clipboard.getText()?.text.orEmpty()) },
            onQr = { showScanner = true },
            onManual = { showManual = true },
        )

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(
                start = NovaLayout.ScreenPadding, end = NovaLayout.ScreenPadding,
                top = NovaLayout.ContentTop, bottom = NovaLayout.ContentBottom,
            ),
            verticalArrangement = Arrangement.spacedBy(NovaLayout.BlockGap),
        ) {
            if (!searching && q.isEmpty()) {
                item { Banner(regions, onMoreRegions) }
                item { Spacer(Modifier.height(NovaSpace.Xs)) }
            }

            if (regions.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No servers yet",
                        message = "Add a vless, vmess, trojan, ss, hysteria2, socks or wireguard link. The flag and location are taken from the proxy name, e.g. Germany.",
                        actionLabel = "Add server",
                        onAction = { showManual = true },
                        modifier = Modifier.padding(top = NovaSpace.Xxl),
                    )
                }
            } else if (filtered.isEmpty()) {
                item {
                    NovaEmptyText(
                        "No servers match \"${query.trim()}\"",
                        Modifier.padding(top = NovaSpace.Xxl),
                    )
                }
            }

            sections.forEach { section ->
                if (section.title != null) {
                    val sub = section.subId?.let { id -> subs.firstOrNull { it.id == id } }
                    item(key = "header-${section.title}") {
                        if (sub != null) {
                            SubscriptionHeader(
                                sub = sub,
                                count = section.items.size,
                                expanded = sub.id in expandedSubs,
                                onToggle = { expandedSubs = if (sub.id in expandedSubs) expandedSubs - sub.id else expandedSubs + sub.id },
                            )
                        } else {
                            SectionHeader(section.title, section.items.size)
                        }
                    }
                }
                items(section.items, key = { it.id }) { r -> ServerRow(r, Modifier.animateItem()) }
            }

            item { Spacer(Modifier.navigationBarsPadding()) }
        }
    }

    if (showScanner) {
        QrScannerScreen(
            onResult = { showScanner = false; handleImport(it) },
            onClose = { showScanner = false },
        )
    }
    }

    if (showSub) {
        SubscriptionDialog(
            url = subUrl,
            busy = busy,
            error = subError,
            onUrlChange = { subUrl = it; subError = null },
            onPaste = { clipboard.getText()?.text.orEmpty().trim() },
            onSubmit = { name, url ->
                subError = null
                vm.addSubscription(name, url) { err ->
                    if (err == null) { showSub = false; toast("Subscription added") } else subError = err
                }
            },
            onDismiss = { if (!busy) showSub = false },
        )
    }

    if (showManual) {
        ManualDialog(
            onDismiss = { showManual = false },
            onPaste = { clipboard.getText()?.text.orEmpty().trim() },
            onAddLink = { link, name ->
                val err = vm.addServer(link, name)
                if (err == null) { showManual = false; toast("Server added") }
                err
            },
        )
    }

    editing?.let { r ->
        ManualDialog(
            title = "Edit server",
            confirmLabel = "Save",
            initial = r,
            onDismiss = { editing = null },
            onPaste = { clipboard.getText()?.text.orEmpty().trim() },
            onAddLink = { link, name ->
                val err = vm.updateServer(r.id, link, name)
                if (err == null) { editing = null; toast("Server saved") }
                err
            },
        )
    }

    confirm?.let { c ->
        NovaDialog(
            onDismissRequest = { confirm = null },
            title = c.title,
            text = { NovaDialogText(c.message) },
            confirmButton = {
                NovaTextButton(c.action, onClick = { c.run(); confirm = null }, tone = NovaTone.Danger)
            },
            dismissButton = {
                NovaTextButton("Cancel", onClick = { confirm = null }, tone = NovaTone.Neutral)
            },
        )
    }
}

/** Splits [list] into sections for the chosen grouping, sorting inside each section. */
private fun buildSections(
    list: List<Region>,
    mode: GroupMode,
    sort: SortMode,
    pings: Map<String, Int?>,
    subOrder: List<String>,
): List<Section> {
    fun sorted(l: List<Region>): List<Region> = when (sort) {
        SortMode.Default -> l
        SortMode.Name -> l.sortedBy { it.label.lowercase() }
        // Untested / unreachable servers go last.
        SortMode.Ping -> l.sortedBy { pings[it.id] ?: Int.MAX_VALUE }
    }

    if (list.isEmpty()) return emptyList()

    val sections: List<Section> = when (mode) {
        GroupMode.None -> listOf(Section(null, sorted(list)))

        GroupMode.Country -> list.groupBy { it.country.ifBlank { UNKNOWN_COUNTRY } }
            .entries.sortedWith(compareBy({ it.key == UNKNOWN_COUNTRY }, { it.key.lowercase() }))
            .map { Section(it.key, sorted(it.value)) }

        GroupMode.Protocol -> list.groupBy { it.protocolName }
            .entries.sortedBy { it.key.lowercase() }
            .map { Section(it.key, sorted(it.value)) }

        GroupMode.Source -> {
            fun title(r: Region) = when {
                r.subId != null -> r.group
                r.custom -> r.group.ifBlank { "My servers" }
                r.premium -> "Premium regions"
                else -> "Free regions"
            }
            fun rank(r: Region) = when {
                r.subId != null -> 1 + subOrder.indexOf(r.subId).coerceAtLeast(0)
                r.custom -> 0
                r.premium -> 100_001
                else -> 100_000
            }
            list.groupBy { title(it) }
                .entries.sortedBy { e -> rank(e.value.first()) }
                .map { Section(it.key, sorted(it.value), it.value.first().subId) }
        }
    }
    // A lone section doesn't need a heading, unless it is a subscription (its heading opens the plan details).
    return if (sections.size == 1 && sections[0].subId == null) listOf(sections[0].copy(title = null)) else sections
}

/** Everything the three-dot menu needs. */
private class MoreMenu(
    val sort: SortMode,
    val groupMode: GroupMode,
    val hasSubs: Boolean,
    val unreachable: Int,
    val duplicates: Int,
    val manual: Int,
    val subscriptions: Int,
    val custom: Int,
    val onTestAll: () -> Unit,
    val onUpdateSubs: () -> Unit,
    val onSort: (SortMode) -> Unit,
    val onGroup: (GroupMode) -> Unit,
    val onDeleteUnreachable: () -> Unit,
    val onDeleteDuplicates: () -> Unit,
    val onDeleteManual: () -> Unit,
    val onDeleteSubs: () -> Unit,
    val onDeleteAll: () -> Unit,
)

/** Title + search / add / overflow pills. The search pill expands into a text field. */
@Composable
private fun RegionsHeader(
    searching: Boolean,
    query: String,
    menu: MoreMenu,
    openAddMenuInitially: Boolean,
    onQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSubscription: () -> Unit,
    onClipboard: () -> Unit,
    onQr: () -> Unit,
    onManual: () -> Unit,
) {
    var moreOpen by remember { mutableStateOf(false) }
    // Which page of the three-dot menu is showing: "root", "sort", "group" or "delete".
    var page by remember { mutableStateOf("root") }
    var addOpen by remember { mutableStateOf(openAddMenuInitially) }

    NovaHeader {
        AnimatedContent(
            targetState = searching,
            modifier = Modifier.weight(1f),
            transitionSpec = { searchTransition(opening = targetState) },
            contentAlignment = Alignment.CenterEnd,
            label = "regionsHeader",
        ) { isSearching ->
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpace.S),
        ) {
        if (isSearching) {
            NovaSearchField(
                query = query,
                onQueryChange = onQueryChange,
                onClose = onCloseSearch,
                placeholder = "Search regions",
                modifier = Modifier.weight(1f),
            )
        } else {
            NovaScreenTitle("Regions", Modifier.weight(1f))
            NovaIconPill(onClick = onOpenSearch, label = "Search") { SearchIcon(Nova.White, it) }

            Box {
                NovaIconPill(onClick = { addOpen = true }, label = "Add server") { PlusIcon(Nova.White, it) }
                NovaDropdownMenu(
                    expanded = addOpen,
                    onDismissRequest = { addOpen = false },
                ) {
                    NovaMenuItem("Subscription URL") { addOpen = false; onSubscription() }
                    NovaMenuItem("Import from clipboard") { addOpen = false; onClipboard() }
                    NovaMenuItem("Scan QR code") { addOpen = false; onQr() }
                    NovaMenuItem("Manual input") { addOpen = false; onManual() }
                }
            }
        }
        }
        }

        Box {
            NovaIconPill(onClick = { page = "root"; moreOpen = true }, label = "More options") { MoreIcon(Nova.White, it) }
            NovaDropdownMenu(
                expanded = moreOpen,
                fixedWidth = NovaMenu.Width, // pages differ in width; keep the card steady while switching
                // The page is reset when the menu OPENS (see the pill above), never while it is fading out,
                // otherwise the menu flashes its root page during the exit animation.
                onDismissRequest = { moreOpen = false },
            ) {
                fun close(block: () -> Unit): () -> Unit = { moreOpen = false; block() }

                NovaMenuPages(page, order = { if (it == "root") 0 else 1 }) { p -> when (p) {
                    "sort" -> {
                        NovaMenuBack("Sort") { page = "root" }
                        NovaMenuItem("Default order", checked = menu.sort == SortMode.Default, onClick = close { menu.onSort(SortMode.Default) })
                        NovaMenuItem("Fastest first", checked = menu.sort == SortMode.Ping, onClick = close { menu.onSort(SortMode.Ping) })
                        NovaMenuItem("Name A–Z", checked = menu.sort == SortMode.Name, onClick = close { menu.onSort(SortMode.Name) })
                    }

                    "group" -> {
                        NovaMenuBack("Group by") { page = "root" }
                        NovaMenuItem("Source", checked = menu.groupMode == GroupMode.Source, onClick = close { menu.onGroup(GroupMode.Source) })
                        NovaMenuItem("Country", checked = menu.groupMode == GroupMode.Country, onClick = close { menu.onGroup(GroupMode.Country) })
                        NovaMenuItem("Protocol", checked = menu.groupMode == GroupMode.Protocol, onClick = close { menu.onGroup(GroupMode.Protocol) })
                        NovaMenuItem("No grouping", checked = menu.groupMode == GroupMode.None, onClick = close { menu.onGroup(GroupMode.None) })
                    }

                    "delete" -> {
                        NovaMenuBack("Delete") { page = "root" }
                        if (menu.unreachable > 0) {
                            NovaMenuItem("Unreachable (${menu.unreachable})", color = Nova.Red, onClick = close(menu.onDeleteUnreachable))
                        }
                        if (menu.duplicates > 0) {
                            NovaMenuItem("Duplicates (${menu.duplicates})", color = Nova.Red, onClick = close(menu.onDeleteDuplicates))
                        }
                        if (menu.manual > 0) {
                            NovaMenuItem("Manual servers (${menu.manual})", color = Nova.Red, onClick = close(menu.onDeleteManual))
                        }
                        if (menu.subscriptions > 0) {
                            NovaMenuItem("Subscriptions (${menu.subscriptions})", color = Nova.Red, onClick = close(menu.onDeleteSubs))
                        }
                        NovaMenuItem("All my servers", color = Nova.Red, onClick = close(menu.onDeleteAll))
                    }

                    else -> {
                        NovaMenuItem("Test all servers", onClick = close(menu.onTestAll))
                        if (menu.hasSubs) NovaMenuItem("Update subscriptions", onClick = close(menu.onUpdateSubs))
                        NovaSubMenuItem("Sort") { page = "sort" }
                        NovaSubMenuItem("Group by") { page = "group" }
                        if (menu.custom > 0) NovaSubMenuItem("Delete", color = Nova.Red) { page = "delete" }
                    }
                } }
            }
        }
    }
}
