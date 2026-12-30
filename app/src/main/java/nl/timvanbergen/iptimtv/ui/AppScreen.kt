package nl.timvanbergen.iptimtv.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import nl.timvanbergen.iptimtv.ui.phone.glasplaat
import nl.timvanbergen.iptimtv.ui.phone.veer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.timvanbergen.iptimtv.R
import nl.timvanbergen.iptimtv.data.Channel
import nl.timvanbergen.iptimtv.data.Cloud
import nl.timvanbergen.iptimtv.data.Library
import nl.timvanbergen.iptimtv.data.Match
import nl.timvanbergen.iptimtv.data.Movie
import nl.timvanbergen.iptimtv.data.Profile
import nl.timvanbergen.iptimtv.data.Program
import nl.timvanbergen.iptimtv.data.Recording
import nl.timvanbergen.iptimtv.data.Reminder
import nl.timvanbergen.iptimtv.data.Reminders
import nl.timvanbergen.iptimtv.data.Sport
import nl.timvanbergen.iptimtv.data.Settings
import nl.timvanbergen.iptimtv.data.Show
import nl.timvanbergen.iptimtv.data.SourceType
import nl.timvanbergen.iptimtv.data.Updater
import nl.timvanbergen.iptimtv.data.WatchItem

enum class Tab(val label: String, val icon: ImageVector? = null) {
    HOME("Start", Icons.Filled.Home), LIVE("Live TV", Ic.Tv), SPORT("Sport", Ic.Ball),
    MOVIES("Films", Ic.Movie), SERIES("Series", Ic.Series),
    SEARCH("Zoeken", Icons.Filled.Search), SETTINGS("Instellingen", Icons.Filled.Settings),
}

/** Schermen die over het hoofdscherm heen komen. */
sealed interface Overlay {
    class Picker(val title: String, val initial: List<String>, val onDone: (List<String>) -> Unit) : Overlay
    class GroupEdit(val groupId: String) : Overlay
    class ChannelMenu(val channel: Channel) : Overlay
    class Guide(val channel: Channel) : Overlay
    class ProgramMenu(val channel: Channel, val program: Program) : Overlay
    class TextInput(val title: String, val initial: String, val onDone: (String) -> Unit) : Overlay
    class MovieInfo(val movie: Movie) : Overlay
    class ShowInfo(val show: Show) : Overlay
    class ProfileForm(val profile: Profile?) : Overlay
    class ProfileMenu(val profile: Profile) : Overlay
    class Account(val create: Boolean) : Overlay
    class MatchInfo(val match: Match) : Overlay
    class RecordingMenu(val recording: Recording) : Overlay
    class WatchMenu(val item: WatchItem) : Overlay
    object CategoryOrder : Overlay
    object Advanced : Overlay
    object Update : Overlay
}

data class PlayItem(
    val title: String,
    val url: String,
    val logo: String? = null,
    val epgId: String? = null,
    val subtitle: String? = null,
    val channelId: String? = null,
    /** Voor kijkgeschiedenis: sleutel, soort en (bij afleveringen) de serie. */
    val key: String? = null,
    val kind: String = "live",
    val parent: String? = null,
    val image: String? = null,
)

class Playback(val items: List<PlayItem>, val index: Int, val live: Boolean, val startAt: Long = 0)

/** Sleutel voor de kijkgeschiedenis; nooit het stream-adres zelf (daar zit je wachtwoord in). */
fun watchKey(kind: String, url: String): String =
    if (Library.active?.type == SourceType.XTREAM && "/$kind/".replace("episode", "series") in url) "$kind:" + url.substringAfterLast('/')
    else "m3u:" + Integer.toHexString(url.hashCode())

object Nav {
    var tab by mutableStateOf(Tab.HOME)
    /**
     * Waar bij het sluiten van een scherm geeft Compose de focus eerst kort aan de Start-tab.
     * Zolang we de focus zelf terugzetten, mag dat de tab niet laten wisselen.
     */
    var restoring = false
    val overlays = mutableStateListOf<Overlay>()
    var play by mutableStateOf<Playback?>(null)
    var playerKeys: ((KeyEvent) -> Boolean)? = null
    /** Telt op bij elke reset, zodat het startscherm weer de focus pakt. */
    var resets by mutableStateOf(0)
    /** Alleen bij het openen van de app springt de focus naar het eerste kanaal. */
    var focusHome = true
    var autoPlayed = false

    /** Het element dat als laatste focus had; zo komt de focus na het sluiten van een scherm terug. */
    var lastFocused: FocusRequester? = null
    private val focusStack = mutableListOf<FocusRequester?>()
    var pendingFocus: FocusRequester? = null

    fun open(o: Overlay) {
        // Werd er net een scherm gesloten (bijv. naam invullen → kanalen kiezen), dan geldt diens terugkeerplek.
        focusStack += pendingFocus ?: lastFocused
        pendingFocus = null
        overlays += o
    }

    fun close() {
        if (overlays.isEmpty()) return
        overlays.removeAt(overlays.lastIndex)
        pendingFocus = focusStack.removeLastOrNull()
        restoring = true
    }

    fun playChannels(list: List<Channel>, channel: Channel) {
        val i = list.indexOfFirst { it.id == channel.id }.coerceAtLeast(0)
        Library.setLastChannel(channel.id)
        play = Playback(list.map { it.toPlayItem() }, i, live = true)
    }

    /** Een item uit "Verder kijken" afspelen (ook als het van een ander apparaat komt). */
    fun playWatch(w: WatchItem, fromStart: Boolean = false) {
        val p = Library.active ?: return
        val seg = w.key.substringAfter(':')
        val url = when {
            w.key.startsWith("movie:") && p.type == SourceType.XTREAM -> "${p.server}/movie/${p.username}/${p.password}/$seg"
            w.key.startsWith("episode:") && p.type == SourceType.XTREAM -> "${p.server}/series/${p.username}/${p.password}/$seg"
            else -> Library.catalog.movies.firstOrNull { watchKey("movie", it.url) == w.key }?.url
        } ?: return
        play = Playback(
            listOf(PlayItem(w.title, url, w.image, subtitle = w.subtitle, key = w.key, kind = w.kind, parent = w.parent, image = w.image)),
            0, live = false, startAt = if (fromStart) 0 else w.position,
        )
    }

    fun reset() {
        play = null
        overlays.clear()
        focusStack.clear()
        pendingFocus = null
        tab = Tab.HOME
        focusHome = true
        resets++
    }
}

fun Channel.toPlayItem() = PlayItem(name, url, logo, epgId, channelId = id, key = "live:$id", kind = "live", image = logo)

/** Alles is ontworpen voor een tv van 1440 breed; zo ziet het er op elke tv hetzelfde uit. */
private const val DESIGN_WIDTH = 1440f

@Composable
fun IptimApp(onExit: () -> Unit) {
    val density = LocalDensity.current
    val scale = Settings.uiScale.float
    val d = if (Mobile) {
        Density(density.density * scale, density.fontScale)
    } else {
        val widthPx = LocalConfiguration.current.screenWidthDp * density.density
        Density(widthPx / (DESIGN_WIDTH / scale), 1f)
    }
    CompositionLocalProvider(LocalDensity provides d) {
        if (Mobile) nl.timvanbergen.iptimtv.ui.phone.PhoneTheme { AppContent(onExit) } else AppContent(onExit)
    }
}

@Composable
private fun AppContent(onExit: () -> Unit) {
    val context = LocalContext.current
    // Op de achtergrond: account bijwerken en naar updates luisteren.
    LaunchedEffect(Nav.resets) { Cloud.refresh() }
    LaunchedEffect(Unit) {
        while (true) {
            if (Settings.autoUpdate.on) {
                val r = Updater.check()
                val prefs = context.getSharedPreferences("iptimtv", 0)
                // Niet midden in het eerste inloggen of tijdens het kijken.
                while (Library.profiles.isEmpty() || Nav.play != null || Nav.overlays.isNotEmpty()) delay(5000)
                if (r != null && prefs.getInt("update_dismissed", 0) != r.version) {
                    Nav.open(Overlay.Update)
                }
            }
            delay(6 * 3600_000L)
        }
    }
    Box(Modifier.fillMaxSize().background(C.bg).then(if (Mobile) Modifier.tapHaptics() else Modifier)) {
        when {
            Library.profiles.isEmpty() -> Box(if (Mobile) Modifier.systemBarsPadding() else Modifier) { WelcomeScreen() }
            Mobile -> nl.timvanbergen.iptimtv.ui.phone.PhoneMain(onExit)
            else -> MainScreen(onExit)
        }
        Nav.overlays.lastOrNull()?.let { o -> key(o) { OverlayHost(o) } }
        Nav.play?.let { p ->
            // Verbonden met een Chromecast? Dan gaat het daarheen in plaats van op de telefoon.
            if (Mobile && castConnected()) LaunchedEffect(p) { castPlayback(p); Nav.play = null }
            else key(p) { PlayerScreen(p) }
        }
        Reminders.banner?.let { r -> key(r) { ReminderBanner(r, Modifier.align(Alignment.TopCenter)) } }
    }
}

@Composable
private fun OverlayHost(o: Overlay) {
    BackHandler { Nav.close() }
    val focus = remember { FocusRequester() }
    var inside by remember { mutableStateOf(false) }
    // Een glazen menu tekent en bedient zichzelf boven het scherm.
    val glassMenu = o.isMenu && GlassOn
    LaunchedEffect(Unit) {
        if (glassMenu) {
            Nav.restoring = false
            return@LaunchedEffect
        }
        delay(20)
        val back = Nav.pendingFocus
        Nav.pendingFocus = null
        // Terug in dit scherm na het sluiten van een scherm erboven? Dan daar verder.
        if (back == null || !runCatching { back.requestFocus() }.getOrDefault(false)) {
            runCatching { focus.requestFocus() }
        }
        Nav.restoring = false
        // Zat er nog een tekstveld of iets anders vast aan de focus? Dan nog even doorproberen.
        // Ook later: komt het startscherm eronder pas klaar als dit venster al open is, dan mag dat de focus niet houden.
        while (!Mobile) {
            delay(150)
            if (!inside && Nav.play == null) runCatching { focus.requestFocus() }
        }
    }
    // Focus blijft binnen het bovenste scherm; het hoofdscherm eronder is onbereikbaar.
    Box(
        Modifier
            .fillMaxSize()
            .background(if (glassMenu) Color.Transparent else C.bg.copy(alpha = if (o.isDialog) 0.88f else 1f))
            // Tikken naast een venster sluit het, en komt nooit bij het scherm erachter terecht.
            .then(if (Mobile && !glassMenu) Modifier.pointerInput(o) { detectTapGestures { if (o.isDialog) Nav.close() } } else Modifier)
            .then(if (Mobile && !o.fullBleed) Modifier.systemBarsPadding() else if (Mobile) Modifier.navigationBarsPadding() else Modifier)
            .onFocusChanged { inside = it.hasFocus }
            .focusRequester(focus)
            .focusProperties { onExit = { cancelFocusChange() } }
            .focusGroup(),
    ) {
        when (o) {
            is Overlay.Picker -> ChannelPicker(o)
            is Overlay.GroupEdit -> GroupEditor(o.groupId)
            is Overlay.ChannelMenu -> ChannelMenu(o.channel)
            is Overlay.Guide -> ChannelGuide(o.channel)
            is Overlay.ProgramMenu -> ProgramMenu(o.channel, o.program)
            is Overlay.TextInput -> TextInputDialog(o)
            is Overlay.MovieInfo -> if (Mobile) nl.timvanbergen.iptimtv.ui.phone.PhoneMovie(o.movie) else MovieInfo(o.movie)
            is Overlay.ShowInfo -> if (Mobile) nl.timvanbergen.iptimtv.ui.phone.PhoneShow(o.show) else ShowInfo(o.show)
            is Overlay.ProfileForm -> ProfileForm(o.profile)
            is Overlay.ProfileMenu -> ProfileMenu(o.profile)
            is Overlay.Account -> AccountForm(o.create)
            is Overlay.MatchInfo -> if (Mobile) nl.timvanbergen.iptimtv.ui.phone.PhoneMatch(o.match) else MatchInfo(o.match)
            is Overlay.RecordingMenu -> RecordingMenu(o.recording)
            is Overlay.WatchMenu -> WatchMenu(o.item)
            Overlay.CategoryOrder -> CategoryOrderScreen()
            Overlay.Advanced -> AdvancedScreen()
            Overlay.Update -> UpdateDialog()
        }
    }
}

/** Telefoonpagina's die zelf met de statusbalk omgaan (afbeelding tot bovenin, of een eigen bovenbalk). */
private val Overlay.fullBleed get() = this is Overlay.MovieInfo || this is Overlay.ShowInfo || this is Overlay.MatchInfo

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun castConnected() = nl.timvanbergen.iptimtv.data.Cast.device != null

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun castPlayback(p: Playback) {
    nl.timvanbergen.iptimtv.data.Cast.play(p.items.map {
        nl.timvanbergen.iptimtv.data.CastItem(it.url, it.title, it.subtitle, it.image ?: it.logo, p.live, if (p.live) 0 else p.startAt)
    }, p.index)
}

private val Overlay.isMenu get() =
    this is Overlay.ChannelMenu || this is Overlay.GroupEdit || this is Overlay.ProfileMenu ||
        this is Overlay.ProgramMenu || this is Overlay.RecordingMenu || this is Overlay.WatchMenu

private val Overlay.isDialog get() =
    this is Overlay.ChannelMenu || this is Overlay.TextInput || this is Overlay.GroupEdit || this is Overlay.ProfileMenu ||
        this is Overlay.ProgramMenu || this is Overlay.RecordingMenu || this is Overlay.WatchMenu || this is Overlay.Update ||
        this is Overlay.Account

/** Banner van een halve minuut: de wedstrijd begint zo, met de zender waarop hij te zien is. */
@Composable
private fun ReminderBanner(r: Reminder, modifier: Modifier) {
    val channel by produceState<String?>(null, r) {
        val m = SportState.matches?.firstOrNull { Reminders.idFor(it) == r.id }
        value = m?.let { Sport.channelsFor(it, Library.catalog, Library.epg).firstOrNull()?.channel?.name }
    }
    LaunchedEffect(r) {
        delay(30_000)
        if (Reminders.banner == r) Reminders.banner = null
    }
    Row(
        modifier.then(if (Mobile) Modifier.systemBarsPadding() else Modifier).padding(top = 20.dp, start = 16.dp, end = 16.dp)
            .background(Merk, RoundedCornerShape(26.dp))
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.Ball, C.text, 28.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            T("${r.title} begint over 5 minuten", size = 19.sp, weight = FontWeight.Bold, maxLines = 2)
            T(r.league + (channel?.let { " · te zien op $it" } ?: ""), size = 14.sp, color = C.text.copy(alpha = 0.85f), maxLines = 2)
        }
    }
}

/** Optie "laatste kanaal afspelen bij openen". */
@Composable
fun AutoPlayLast() {
    val catalog = Library.catalog
    LaunchedEffect(catalog) {
        if (Nav.autoPlayed || catalog.channels.isEmpty()) return@LaunchedEffect
        Nav.autoPlayed = true
        if (Settings.startup.value != "last") return@LaunchedEffect
        val id = Library.lastChannel() ?: return@LaunchedEffect
        val ch = catalog.channelById[id] ?: return@LaunchedEffect
        val list = Library.channels(Library.favorites).takeIf { l -> l.any { it.id == id } } ?: catalog.channelsByCategory[ch.categoryId].orEmpty()
        Nav.playChannels(list, ch)
    }
}

@Composable
fun TabContent(tab: Tab) {
    when (tab) {
        Tab.HOME -> HomeScreen()
        Tab.LIVE -> LiveScreen()
        Tab.SPORT -> SportScreen()
        Tab.MOVIES -> MoviesScreen()
        Tab.SERIES -> SeriesScreen()
        Tab.SEARCH -> SearchScreen()
        Tab.SETTINGS -> SettingsScreen()
    }
}

@Composable
private fun MainScreen(onExit: () -> Unit) {
    val tabFocus = remember { Tab.entries.associateWith { FocusRequester() } }
    val content = remember { FocusRequester() }
    var tabsFocused by remember { mutableStateOf(false) }
    val overlayOpen = Nav.overlays.isNotEmpty() || Nav.play != null
    AutoPlayLast()

    BackHandler(enabled = !overlayOpen) {
        when {
            !tabsFocused -> tabFocus.getValue(Nav.tab).requestFocus()
            Nav.tab != Tab.HOME -> tabFocus.getValue(Tab.HOME).requestFocus()
            else -> onExit()
        }
    }

    // Na het sluiten van een scherm erboven: terug naar waar je was.
    LaunchedEffect(overlayOpen) {
        if (!overlayOpen) {
            delay(30)
            val back = Nav.pendingFocus
            Nav.pendingFocus = null
            val ok = back != null && runCatching { back.requestFocus() }.getOrDefault(false)
            if (!ok && !runCatching { content.requestFocus() }.getOrDefault(false)) {
                runCatching { tabFocus.getValue(Nav.tab).requestFocus() }
            }
            delay(30)
            // Het vlak onthoudt zelf ook een plek en kan daar uitkomen; dan nog één keer naar waar je echt was.
            if (ok && Nav.lastFocused !== back) {
                runCatching { back?.requestFocus() }
                delay(30)
            }
            Nav.restoring = false
        }
    }
    LaunchedEffect(Nav.resets) {
        delay(30)
        runCatching { tabFocus.getValue(Tab.HOME).requestFocus() }
    }

    // Op Start komt de kleur boven in beeld van de zender waar je op staat, anders van het tabblad.
    val sfeer = if (Nav.tab == Tab.HOME) Uitgelicht.duo ?: lucht(Tab.HOME) else lucht(Nav.tab)
    Column(Modifier.fillMaxSize().hemel(vloeiend(sfeer), 430.dp, .55f)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 44.dp, end = 48.dp, top = 24.dp, bottom = 12.dp)
                .onFocusChanged { tabsFocused = it.hasFocus }
                .focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Brand()
            Spacer(Modifier.width(28.dp))
            Box(Modifier.weight(1f)) { TvBalk(tabFocus) }
            StatusArea()
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .focusRequester(content)
                .focusRestorer()
                .focusGroup(),
        ) {
            TabContent(Nav.tab)
        }
    }
}

/** Het logo linksboven. */
@Composable
fun Brand(height: Int = 48) {
    Image(
        painterResource(R.drawable.logo_inapp),
        contentDescription = "IPTIMTV",
        contentScale = ContentScale.Fit,
        modifier = Modifier.height(height.dp),
    )
}

/**
 * De glazen balk van de telefoon, voor de tv: een doorschijnende pil met een lens die meeschuift.
 * Sta je met de afstandsbediening in de balk, dan is de lens wit; anders is hij van glas.
 */
@Composable
private fun TvBalk(focus: Map<Tab, FocusRequester>) {
    val plek = remember { androidx.compose.runtime.mutableStateMapOf<Tab, Pair<Float, Float>>() }
    var aangewezen by remember { mutableStateOf<Tab?>(null) }
    val doel = plek[aangewezen ?: Nav.tab]
    Box(Modifier.glasplaat().padding(5.dp)) {
        if (doel != null) {
            val rustig = !Settings.animations.on
            fun <T> beweging(bounce: Float) = if (rustig) androidx.compose.animation.core.snap<T>() else veer<T>(.42f, bounce)
            val x by androidx.compose.animation.core.animateFloatAsState(doel.first, beweging(.25f), label = "lens")
            val w by androidx.compose.animation.core.animateFloatAsState(doel.second, beweging(.1f), label = "breedte")
            val kleur by androidx.compose.animation.animateColorAsState(if (aangewezen != null) Color.White else Color.White.copy(alpha = .17f), label = "lenskleur")
            Box(Modifier.matchParentSize().drawBehind {
                drawRoundRect(kleur, topLeft = androidx.compose.ui.geometry.Offset(x, 0f), size = androidx.compose.ui.geometry.Size(w, size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
            })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Tab.entries.forEach { t ->
                Box(Modifier.onPlaced { plek[t] = it.positionInParent().x to it.size.width.toFloat() }) {
                    TabButton(t, focus.getValue(t)) { heeft -> if (heeft) aangewezen = t else if (aangewezen == t) aangewezen = null }
                }
            }
        }
    }
}

@Composable
private fun TabButton(t: Tab, requester: FocusRequester, wijs: (Boolean) -> Unit) {
    val selected = Nav.tab == t
    var hasFocus by remember { mutableStateOf(false) }
    // Pas wisselen als de focus even blijft staan: als een veld of scherm verdwijnt, geeft
    // Compose de focus soms heel kort aan de eerste tab voordat wij hem terugzetten.
    LaunchedEffect(hasFocus) {
        if (hasFocus && Settings.tabOnFocus.value == "focus") {
            delay(90)
            if (hasFocus && !Nav.restoring) Nav.tab = t
        }
    }
    Focusable(
        onClick = { Nav.tab = t },
        modifier = Modifier
            .focusRequester(requester)
            .onFocusChanged { hasFocus = it.isFocused; wijs(it.isFocused) },
        shape = RoundedCornerShape(23.dp),
        color = Color.Transparent,
        focusedColor = Color.Transparent,
        border = false,
        scale = 1.04f,
    ) { focused ->
        val fg = when {
            focused -> Color.Black
            selected -> C.text
            else -> C.text.copy(alpha = .72f)
        }
        val iconOnly = t == Tab.SETTINGS
        Row(
            Modifier.height(46.dp).padding(horizontal = if (iconOnly) 14.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (t == Tab.SEARCH || t == Tab.SETTINGS || t == Tab.SPORT) Icon(t.icon!!, fg, 22.dp)
            if (!iconOnly) T(t.label, color = fg, size = 18.sp, weight = if (selected) FontWeight.Bold else FontWeight.SemiBold)
        }
    }
}

@Composable
private fun StatusArea() {
    val now by produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); delay(10_000) }
    }
    Column(horizontalAlignment = Alignment.End) {
        if (Settings.showClock.on) T(clock(now), size = 40.sp, weight = FontWeight.Bold)
        val status = Library.loading ?: if (Library.epgLoading) "Gids bijwerken…" else Library.active?.name
        if (status != null) T(status, size = 14.sp, color = C.text.copy(alpha = .7f))
    }
}

/** Geeft een element focus zodra het scherm verschijnt. */
@Composable
fun rememberInitialFocus(): FocusRequester {
    val r = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        if (!Mobile) runCatching { r.requestFocus() }
    }
    return r
}

@Composable
fun Message(title: String, text: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(if (Mobile) 24.dp else 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        T(title, size = 24.sp, weight = FontWeight.Bold, maxLines = 2)
        if (text != null) {
            Spacer(Modifier.height(8.dp))
            T(text, size = 17.sp, color = C.dim, maxLines = 4)
        }
    }
}

/** Toont laad- of foutstatus wanneer er (nog) niets is. */
@Composable
fun EmptyState(what: String) {
    when {
        Library.loading != null -> Message(Library.loading!!, "Even geduld, dit kan bij de eerste keer even duren.")
        Library.error != null -> Message("Er ging iets mis", Library.error)
        else -> Message("Geen $what gevonden", "Deze login heeft geen $what.")
    }
}
