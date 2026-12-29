package nl.timvanbergen.iptimtv.ui.phone

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn as AOptIn
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import nl.timvanbergen.iptimtv.glass.records.GlassMenuItemRecord
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import nl.timvanbergen.iptimtv.data.Cloud
import nl.timvanbergen.iptimtv.ui.C
import nl.timvanbergen.iptimtv.ui.Merk
import nl.timvanbergen.iptimtv.ui.hemel
import nl.timvanbergen.iptimtv.ui.lucht
import nl.timvanbergen.iptimtv.ui.vloeiend
import nl.timvanbergen.iptimtv.ui.GlassMenus
import nl.timvanbergen.iptimtv.ui.GlassOn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import nl.timvanbergen.iptimtv.data.Cast
import nl.timvanbergen.iptimtv.data.CastItem
import nl.timvanbergen.iptimtv.data.Channel
import nl.timvanbergen.iptimtv.data.Library
import nl.timvanbergen.iptimtv.ui.AutoPlayLast
import nl.timvanbergen.iptimtv.ui.Ic
import nl.timvanbergen.iptimtv.ui.Nav
import nl.timvanbergen.iptimtv.ui.Overlay
import nl.timvanbergen.iptimtv.ui.Playback
import nl.timvanbergen.iptimtv.ui.Tab
import nl.timvanbergen.iptimtv.ui.TabContent

/** De telefoon-app: een eigen opzet met onderbalk, in plaats van de tv-schermen verkleind. */
@AOptIn(UnstableApi::class)
@Composable
fun PhoneMain(onExit: () -> Unit) {
    AutoPlayLast()
    BackHandler(enabled = Nav.overlays.isEmpty() && Nav.play == null) {
        if (Nav.tab != Tab.HOME) Nav.tab = Tab.HOME else onExit()
    }
    Box(Modifier.fillMaxSize()) {
        // De inhoud loopt onder de glazen balk door; de lijsten houden onderaan ruimte vrij.
        Box(Modifier.fillMaxSize().hemel(vloeiend(lucht(Nav.tab)), 300.dp)) {
            when (Nav.tab) {
                Tab.HOME -> PhoneHome()
                Tab.LIVE -> PhoneLive()
                Tab.SPORT -> PhoneSport()
                Tab.MOVIES, Tab.SERIES -> PhoneVod()
                Tab.SEARCH -> PhoneSearch()
                Tab.SETTINGS -> PhoneSettings()
            }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(
                0f to C.bg.copy(alpha = 0f), .55f to C.bg.copy(alpha = .6f), 1f to C.bg.copy(alpha = .9f),
            )),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (Cast.device != null) CastBar()
                PhoneNavBar()
            }
        }
    }
    CastSheetHost()
}

/** Ruimte onderin een lijst, zodat de laatste rij boven de glazen balk uit kan scrollen. */
@Composable
fun phoneBarSpace(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 100.dp

/** Bovenbalk van een tab, met casten en je account rechts. */
@Composable
fun PhoneTopBar(title: String, onder: String? = null, actions: @Composable RowScope.() -> Unit = {}) = Kop(title, onder) {
    actions()
    CastIconButton()
    Naamrondje()
}

/** Je beginletter; daarachter zitten je logins, je account en de instellingen. */
@Composable
fun Naamrondje() {
    val naam = Cloud.username?.takeIf { Cloud.loggedIn } ?: Library.active?.name.orEmpty()
    Box(
        Modifier.padding(start = 4.dp).size(48.dp).clip(CircleShape).clickable(onClickLabel = "Instellingen") { Nav.tab = Tab.SETTINGS }.padding(5.dp)
            .clip(CircleShape).background(Merk),
        contentAlignment = Alignment.Center,
    ) {
        val letter = naam.trim().take(1).uppercase()
        if (letter.isEmpty()) Icon(Ic.Account, "Instellingen", tint = Color.White)
        else Text(letter, color = Color.White, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun PhoneSettings() {
    Column(Modifier.fillMaxSize()) {
        Kop("Instellingen", terug = { Nav.tab = Tab.HOME })
        Box(Modifier.weight(1f)) { TabContent(Tab.SETTINGS) }
    }
}

// ---------- casten ----------

object CastUi {
    /** Wat er na het kiezen van een apparaat moet gaan spelen (null = alleen verbinden). */
    var sheetFor by mutableStateOf<List<CastItem>?>(null)
    var sheetIndex = 0
    var open by mutableStateOf(false)

    fun choose(items: List<CastItem>? = null, index: Int = 0) {
        sheetFor = items; sheetIndex = index; open = true
    }
}

/** Afspelen naar de Chromecast sturen in plaats van op de telefoon. */
fun Playback.toCast() = items.map { CastItem(it.url, it.title, it.subtitle, it.image ?: it.logo, live) }

@AOptIn(UnstableApi::class)
@Composable
fun CastIconButton() {
    if (!Cast.available) return
    IconButton(onClick = { if (Cast.device == null) CastUi.choose() else CastUi.open = true }) {
        Icon(if (Cast.device != null) Ic.CastOn else Ic.Cast, "Casten", tint = if (Cast.device != null) MaterialTheme.colorScheme.primary else LocalContentColor.current)
    }
}

@AOptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CastSheetHost() {
    if (!CastUi.open) return
    DisposableEffect(Unit) {
        Cast.startSearch()
        onDispose { Cast.stopSearch() }
    }
    if (GlassOn) {
        val names = Cast.devices.map { it.name }
        val rows = if (Cast.device != null) {
            listOfNotNull(
                GlassMenuItemRecord(heading = true, title = "Verbonden met ${Cast.device}"),
                Cast.current?.let { GlassMenuItemRecord(heading = true, title = it.title) },
                GlassMenuItemRecord(id = "stop", title = "Stoppen met casten", destructive = true),
            )
        } else {
            listOf(GlassMenuItemRecord(heading = true, title = if (names.isEmpty()) "Zoeken naar apparaten…" else "Casten naar")) +
                names.mapIndexed { i, n -> GlassMenuItemRecord(id = "d$i", title = n) }
        }
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(rows.map { it.title }) {
            if (shown) { GlassMenus.refresh(rows); return@LaunchedEffect }
            shown = true
            GlassMenus.show(rows, onClosed = { CastUi.open = false }) { id ->
                if (id == "stop") Cast.disconnect()
                else Cast.devices.getOrNull(id.drop(1).toIntOrNull() ?: -1)?.let { r ->
                    val items = CastUi.sheetFor
                    Cast.connect(r, items?.getOrNull(CastUi.sheetIndex) ?: CastItem("", "", null, null, false), items.orEmpty(), CastUi.sheetIndex)
                    if (items != null) Nav.play = null
                }
            }
        }
        return
    }
    ModalBottomSheet(onDismissRequest = { CastUi.open = false }) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text(if (Cast.device != null) "Verbonden met ${Cast.device}" else "Casten naar", style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            if (Cast.device != null) {
                Cast.current?.let { Text(it.title, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp)) }
                Spacer(Modifier.height(16.dp))
                FilledTonalButton(onClick = { Cast.disconnect(); CastUi.open = false }, modifier = Modifier.padding(horizontal = 24.dp)) {
                    Text("Stoppen met casten")
                }
            } else {
                if (Cast.devices.isEmpty()) {
                    Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(16.dp))
                        Text("Zoeken naar Chromecast en Google TV in je netwerk…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Cast.devices.forEach { r ->
                    ListItem(
                        headlineContent = { Text(r.name) },
                        supportingContent = r.description?.takeIf { it.isNotBlank() }?.let { { Text(it) } },
                        leadingContent = { Icon(Ic.Tv, null, tint = MaterialTheme.colorScheme.primary) },
                        trailingContent = if (Cast.connecting) ({ CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }) else null,
                        modifier = Modifier.clickable {
                            val items = CastUi.sheetFor
                            val first = items?.getOrNull(CastUi.sheetIndex)
                            Cast.connect(r, first ?: CastItem("", "", null, null, false), items.orEmpty(), CastUi.sheetIndex)
                            if (items != null) Nav.play = null
                            CastUi.open = false
                        },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    )
                }
                Text("Je telefoon en de Chromecast moeten op hetzelfde wifi-netwerk zitten.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
            }
        }
    }
}

/** Balkje boven de tabs zolang er gecast wordt. */
@AOptIn(UnstableApi::class)
@Composable
private fun CastBar() {
    val item = Cast.current
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(24.dp))
            .background(Merk).clickable { CastUi.open = true }
            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.CastOn, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item?.title ?: "Verbonden", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text("Op ${Cast.device}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
        }
        if (item?.live == true && Cast.queue.size > 1) {
            IconButton(onClick = { Cast.skip(-1) }) { Icon(Ic.SkipPrev, "Vorig kanaal") }
            IconButton(onClick = { Cast.skip(1) }) { Icon(Ic.SkipNext, "Volgend kanaal") }
        }
        if (item != null) IconButton(onClick = { Cast.togglePause() }) { Icon(if (Cast.playing) Ic.Pause else Icons.Filled.PlayArrow, "Pauze") }
        IconButton(onClick = { Cast.disconnect() }) { Icon(Icons.Filled.Close, "Stoppen met casten") }
    }
}

// ---------- kanaalmenu (lang indrukken) ----------

object ChannelSheet {
    var channel by mutableStateOf<Channel?>(null)
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelSheetHost() {
    val ch = ChannelSheet.channel ?: return
    val fav = ch.id in Library.favorites
    if (GlassOn) {
        LaunchedEffect(ch) {
            ChannelSheet.channel = null
            GlassMenus.show(
                listOf(
                    GlassMenuItemRecord(heading = true, title = ch.name),
                    GlassMenuItemRecord(id = "fav", title = if (fav) "Uit Mijn kanalen halen" else "Toevoegen aan Mijn kanalen", icon = "star"),
                    GlassMenuItemRecord(id = "guide", title = "Programmagids", icon = "clock"),
                    GlassMenuItemRecord(id = "more", title = "Groepen en meer", icon = "ellipsis"),
                ),
            ) { id ->
                when (id) {
                    "fav" -> Library.toggleFavorite(ch.id)
                    "guide" -> Nav.open(Overlay.Guide(ch))
                    "more" -> Nav.open(Overlay.ChannelMenu(ch))
                }
            }
        }
        return
    }
    ModalBottomSheet(onDismissRequest = { ChannelSheet.channel = null }) {
        Row(Modifier.padding(horizontal = 24.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(ch.logo, ch.name, Modifier.size(64.dp, 44.dp))
            Spacer(Modifier.width(14.dp))
            Text(ch.name, style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(8.dp))
        val itemColors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ListItem(
            headlineContent = { Text(if (fav) "Uit Mijn kanalen halen" else "Toevoegen aan Mijn kanalen") },
            leadingContent = { Icon(Icons.Filled.Star, null, tint = if (fav) MaterialTheme.colorScheme.tertiary else LocalContentColor.current) },
            modifier = Modifier.clickable { Library.toggleFavorite(ch.id); ChannelSheet.channel = null },
            colors = itemColors,
        )
        ListItem(
            headlineContent = { Text("Programmagids") },
            leadingContent = { Icon(Icons.Filled.DateRange, null) },
            modifier = Modifier.clickable { ChannelSheet.channel = null; Nav.open(Overlay.Guide(ch)) },
            colors = itemColors,
        )
        ListItem(
            headlineContent = { Text("Groepen en meer") },
            leadingContent = { Icon(Ic.More, null) },
            modifier = Modifier.clickable { ChannelSheet.channel = null; Nav.open(Overlay.ChannelMenu(ch)) },
            colors = itemColors,
        )
        Spacer(Modifier.height(24.dp))
    }
}
