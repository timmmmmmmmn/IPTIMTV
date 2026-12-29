package nl.timvanbergen.iptimtv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import nl.timvanbergen.iptimtv.data.Channel
import nl.timvanbergen.iptimtv.data.Cloud
import nl.timvanbergen.iptimtv.data.History
import nl.timvanbergen.iptimtv.data.Library
import nl.timvanbergen.iptimtv.data.Program
import nl.timvanbergen.iptimtv.data.RecState
import nl.timvanbergen.iptimtv.data.Recording
import nl.timvanbergen.iptimtv.data.Recordings
import nl.timvanbergen.iptimtv.data.Settings
import nl.timvanbergen.iptimtv.data.WatchItem
import nl.timvanbergen.iptimtv.data.formatWatchTime

private val TileWidth = if (Mobile) 156.dp else 230.dp

/** Waar je op het startscherm van de tv op staat; dat komt groot bovenin te staan. */
object Uitgelicht {
    class Item(val titel: String, val regel: String?, val channel: Channel? = null)
    var item by mutableStateOf<Item?>(null)
    var duo by mutableStateOf<Duo?>(null)

    fun toon(i: Item, d: Duo) { item = i; duo = d }
}

/** Groot bovenin: de zender, wat er nu op is en wat er straks komt. Zonder vlak, de kleur zit in de achtergrond. */
@Composable
private fun Uitgelicht() {
    val item = Uitgelicht.item
    Column(Modifier.fillMaxWidth().height(166.dp).padding(start = Pad, end = Pad, top = 8.dp), verticalArrangement = Arrangement.Center) {
        if (item == null) return@Column
        val programs = rememberPrograms(item.channel?.epgId, 2)
        val now = programs.firstOrNull()?.takeIf { it.isLive() }
        val next = programs.getOrNull(if (now != null) 1 else 0)
        T(item.titel, size = 44.sp, weight = FontWeight.ExtraBold)
        Spacer(Modifier.height(4.dp))
        if (now != null) {
            T(now.title, size = 22.sp, weight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(clock(now.start), size = 15.sp, color = C.text.copy(alpha = .75f))
                Spacer(Modifier.width(12.dp))
                ProgressBar(now.progress(), Modifier.width(300.dp), color = C.text)
                Spacer(Modifier.width(12.dp))
                T(clock(now.stop), size = 15.sp, color = C.text.copy(alpha = .75f))
                if (next != null) {
                    Spacer(Modifier.width(28.dp))
                    T("Straks: ${next.title}", size = 15.sp, color = C.text.copy(alpha = .75f))
                }
            }
        } else T(item.regel ?: next?.let { "Straks om ${clock(it.start)}: ${it.title}" } ?: "Druk op OK om te kijken", size = 20.sp, color = C.text.copy(alpha = .8f))
    }
}

@Composable
fun HomeScreen() {
    val favorites = Library.channels(Library.favorites)
    val firstTile = remember { FocusRequester() }
    val continueItems = if (Settings.showContinue.on) History.continueWatching.take(20) else emptyList()
    val recordings = if (Settings.showRecordings.on) Recordings.finished else emptyList()

    // Bij het openen van de app staat de focus meteen op het eerste kanaal: één keer OK en je kijkt.
    val vrij = Nav.overlays.isEmpty() && Nav.play == null
    LaunchedEffect(favorites.isNotEmpty(), Nav.resets, vrij) {
        if (vrij && favorites.isNotEmpty() && Nav.focusHome && !Mobile) {
            delay(120)
            if (runCatching { firstTile.requestFocus() }.getOrDefault(false)) Nav.focusHome = false
        }
    }

    Column(Modifier.fillMaxSize()) {
    if (favorites.isNotEmpty() || continueItems.isNotEmpty()) {
        // Nog nergens op gestaan? Dan alvast je eerste kanaal.
        val eerste = favorites.firstOrNull()
        val kleur = rememberDuo(eerste?.logo, eerste?.name.orEmpty())
        LaunchedEffect(eerste?.id, kleur) {
            if (eerste != null && (Uitgelicht.item == null || Uitgelicht.item?.channel?.id == eerste.id)) Uitgelicht.toon(Uitgelicht.Item(eerste.name, null, eerste), kleur)
        }
        Uitgelicht()
    }
    val lijst = androidx.compose.foundation.lazy.rememberLazyListState()
    var bovenaan by remember { mutableStateOf(false) }
    // Op de eerste rij? Dan ook de titel erboven laten zien.
    LaunchedEffect(bovenaan) { if (bovenaan) { delay(60); lijst.animateScrollToItem(0) } }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = lijst,
        contentPadding = PaddingValues(bottom = if (Mobile) 110.dp else 48.dp),
        verticalArrangement = Arrangement.spacedBy(if (Mobile) 4.dp else 8.dp),
    ) {
        if (Library.catalog.channels.isEmpty() && (Library.loading != null || Library.error != null)) {
            item { EmptyState("kanalen") }
        }
        item(key = "fav") {
            Box(Modifier.onFocusChanged { bovenaan = it.hasFocus }) { ChannelRow(
                title = "Mijn kanalen",
                channels = favorites,
                firstRequester = firstTile,
                trailing = {
                    ActionTile(if (favorites.isEmpty()) "Kanalen toevoegen" else "Kanalen kiezen", Icons.Filled.Add) {
                        Nav.open(Overlay.Picker("Mijn kanalen", Library.favorites.toList()) { Library.setFavorites(it) })
                    }
                },
            ) }
        }
        if (continueItems.isNotEmpty()) item(key = "continue") {
            Column {
                RowTitle("Verder kijken", stats())
                LazyRow(contentPadding = PaddingValues(horizontal = Pad, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    items(continueItems, key = { it.key }) { w -> WatchTile(w) }
                }
            }
        }
        items(Library.groups, key = { it.id }) { g ->
            ChannelRow(
                title = g.name,
                channels = Library.channels(g.channelIds),
                trailing = {
                    ActionTile("Groep bewerken", Icons.Filled.Edit) { Nav.open(Overlay.GroupEdit(g.id)) }
                },
            )
        }
        if (recordings.isNotEmpty()) item(key = "rec") {
            Column {
                RowTitle("Opnames", "Bewaard in Download/IPTIMTV")
                LazyRow(contentPadding = PaddingValues(horizontal = Pad, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    items(recordings, key = { it.id }) { r -> RecordingTile(r) }
                }
            }
        }
        item(key = "new") {
            Row(Modifier.padding(horizontal = Pad, vertical = 16.dp)) {
                Button("Nieuwe groep maken", icon = Icons.Filled.Add, onClick = { createGroup() })
            }
        }
    }
    }
}

private fun stats(): String? {
    if (!Settings.showStats.on) return null
    val s = Cloud.stats ?: return null
    return "Deze week ${formatWatchTime(s.week)} gekeken · vandaag ${formatWatchTime(s.today)}"
}

@Composable
private fun RowTitle(title: String, subtitle: String? = null) {
    Row(Modifier.padding(start = Pad, end = Pad, top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
        T(title, size = 24.sp, weight = FontWeight.Bold)
        if (subtitle != null) {
            Spacer(Modifier.width(14.dp))
            T(subtitle, size = 14.sp, color = C.dim, modifier = Modifier.weight(1f, fill = false))
        }
    }
}

/** Vraagt een naam, maakt de groep en opent meteen de kanaalkiezer. */
fun createGroup(withChannel: String? = null) {
    Nav.open(Overlay.TextInput("Naam van de nieuwe groep", "") { name ->
        val g = Library.addGroup(name)
        if (withChannel != null) {
            Library.updateGroup(g.copy(channelIds = listOf(withChannel)))
        } else {
            Nav.open(Overlay.Picker(g.name, emptyList()) { ids ->
                Library.groups.firstOrNull { it.id == g.id }?.let { Library.updateGroup(it.copy(channelIds = ids)) }
            })
        }
    })
}

@Composable
private fun ChannelRow(
    title: String,
    channels: List<Channel>,
    firstRequester: FocusRequester? = null,
    trailing: @Composable () -> Unit,
) {
    Column {
        RowTitle(title)
        // Nieuwe lijst als de rij van leeg naar gevuld gaat, anders blijft hij op de laatste tegel staan.
        val state = remember(channels.isEmpty()) { androidx.compose.foundation.lazy.LazyListState() }
        LazyRow(
            state = state,
            contentPadding = PaddingValues(horizontal = Pad, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(if (Mobile) 12.dp else 18.dp),
        ) {
            items(channels.size, key = { channels[it].id }) { i ->
                val ch = channels[i]
                ChannelTile(
                    ch,
                    modifier = if (i == 0 && firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier,
                ) { Nav.playChannels(channels, ch) }
            }
            item(key = "trailing") { trailing() }
        }
    }
}

@Composable
fun ChannelTile(ch: Channel, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val now = if (Settings.showEpgInLists.on) rememberPrograms(ch.epgId, 1).firstOrNull()?.takeIf { it.isLive() } else null
    val duo = rememberDuo(ch.logo, ch.name)
    Tegel(
        Uitgelicht.Item(ch.name, null, ch), duo,
        onClick = onClick,
        onLongClick = { Nav.open(Overlay.ChannelMenu(ch)) },
        modifier = modifier.width(TileWidth),
    ) {
        Column {
            Logo(ch.logo, ch.name, Modifier.fillMaxWidth().height(if (Mobile) 84.dp else 116.dp).padding(if (Mobile) 6.dp else 8.dp))
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                T(ch.name, weight = FontWeight.Bold, size = if (Mobile) 14.sp else 16.sp)
                Spacer(Modifier.height(2.dp))
                T(now?.title ?: " ", size = if (Mobile) 12.sp else 14.sp, color = C.text.copy(alpha = .78f))
                Spacer(Modifier.height(8.dp))
                ProgressBar(now?.progress() ?: 0f, Modifier.fillMaxWidth(), color = C.text.copy(alpha = .9f))
            }
        }
    }
}

/** Een tegel op Start in zijn eigen kleuren; sta je erop, dan komt hij groot bovenin. */
@Composable
private fun Tegel(
    item: Uitgelicht.Item, duo: Duo, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier, content: @Composable () -> Unit,
) {
    var hier by remember { mutableStateOf(false) }
    LaunchedEffect(hier, duo) { if (hier) Uitgelicht.toon(item, duo) }
    Focusable(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.onFocusChanged { hier = it.isFocused },
        shape = RoundedCornerShape(24.dp),
        kleur = Modifier.tegelkleur(duo, if (hier) 1.7f else 1f),
    ) { content() }
}

/** Een film of aflevering die je nog niet af hebt. */
@Composable
private fun WatchTile(w: WatchItem) {
    Tegel(
        Uitgelicht.Item(w.title, listOfNotNull(w.subtitle, "nog ${duration((w.duration - w.position).coerceAtLeast(0))}").joinToString(" · ")),
        rememberDuo(w.image, w.title),
        onClick = { Nav.playWatch(w) },
        onLongClick = { Nav.open(Overlay.WatchMenu(w)) },
        modifier = Modifier.width(if (Mobile) 220.dp else 320.dp),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                Poster(w.image, "", Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))))
                Box(
                    Modifier.align(Alignment.Center).size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.PlayArrow, Color.White, 30.dp) }
                T("nog ${duration((w.duration - w.position).coerceAtLeast(0))}", Modifier.align(Alignment.BottomEnd).padding(10.dp), size = 13.sp, weight = FontWeight.Bold)
            }
            ProgressBar(w.progress, Modifier.fillMaxWidth())
            Column(Modifier.padding(12.dp)) {
                T(w.title, weight = FontWeight.Bold, size = 16.sp)
                T(w.subtitle ?: if (w.kind == "movie") "Film" else "Aflevering", size = 13.sp, color = C.dim)
            }
        }
    }
}

@Composable
private fun RecordingTile(r: Recording) {
    Tegel(
        Uitgelicht.Item(r.title, "Opname van ${r.channel} · ${whenText(r.start, r.end)}"),
        rememberDuo(r.logo, r.channel),
        onClick = {
            if (r.uri != null && r.state == RecState.DONE) {
                Nav.play = Playback(listOf(PlayItem(r.title, r.uri, r.logo, subtitle = r.channel, key = "rec:${r.id}", kind = "recording", image = r.logo)), 0, live = false)
            } else Nav.open(Overlay.RecordingMenu(r))
        },
        onLongClick = { Nav.open(Overlay.RecordingMenu(r)) },
        modifier = Modifier.width(TileWidth),
    ) {
        Column {
            Box {
                Logo(r.logo, r.channel, Modifier.fillMaxWidth().height(if (Mobile) 84.dp else 116.dp).padding(8.dp))
                if (r.state == RecState.RECORDING) Row(
                    Modifier.align(Alignment.TopEnd).padding(12.dp).background(C.live, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
                ) { T("OPNAME", size = 11.sp, weight = FontWeight.Black) }
            }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                T(r.title, weight = FontWeight.Bold, size = 15.sp)
                T("${r.channel} · ${whenText(r.start, r.end)}", size = 13.sp, color = C.dim)
            }
        }
    }
}

@Composable
private fun ActionTile(label: String, icon: ImageVector, onClick: () -> Unit) {
    Focusable(onClick = onClick, modifier = Modifier.width(if (Mobile) 120.dp else 170.dp).height(if (Mobile) 146.dp else 179.dp), color = C.text.copy(alpha = .06f), shape = RoundedCornerShape(24.dp)) { focused ->
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(if (focused) C.accent else C.surfaceHi),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, size = 26.dp) }
            Spacer(Modifier.height(12.dp))
            T(label, size = 15.sp, color = if (focused) C.text else C.dim, maxLines = 2, align = TextAlign.Center)
        }
    }
}

/** Nu en straks op een kanaal; ververst zichzelf elke minuut. */
@Composable
fun rememberPrograms(epgId: String?, count: Int = 2): List<Program> {
    val epg = Library.epg
    val version = Library.epgVersion
    var list by remember(epgId, epg, version) { mutableStateOf(emptyList<Program>()) }
    LaunchedEffect(epgId, epg, version) {
        if (epg == null || epgId == null) return@LaunchedEffect
        while (true) {
            list = withContext(Dispatchers.IO) { runCatching { epg.upcoming(epgId, count) }.getOrDefault(emptyList()) }
            delay(60_000)
        }
    }
    return list
}
