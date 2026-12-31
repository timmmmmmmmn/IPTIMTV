package nl.timvanbergen.iptimtv.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.timvanbergen.iptimtv.data.Settings
import nl.timvanbergen.iptimtv.ui.phone.glasplaat
import nl.timvanbergen.iptimtv.ui.phone.veer

/*
 * Alles wat over het beeld heen ligt tijdens het kijken. Telefoon en tv delen dezelfde onderdelen:
 * zwevende platen met ronde hoeken, in de kleuren van de zender of de poster.
 */

/** Een regel in een keuzelijst van de speler. */
internal class MenuEntry(val label: String, val icon: ImageVector?, val value: String? = null, val gekozen: Boolean = false, val action: () -> Unit)

/** Hoe ver de platen van de rand van het scherm blijven. */
private val Marge = if (Mobile) 16.dp else 40.dp

/** Een zwevende plaat over het beeld: bijna dicht, met de kleuren erin en een rand die bovenaan licht vangt. */
private fun Modifier.plaat(d: Duo, rond: Dp, sterkte: Float = .8f): Modifier {
    val vorm = RoundedCornerShape(rond)
    return clip(vorm).background(C.panel.copy(alpha = .92f)).gloed(d, sterkte)
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .22f), Color.White.copy(alpha = .06f))), vorm)
}

/** Houdt afstand van de rand, en op de telefoon ook van de camera in het scherm. */
@Composable
private fun Modifier.binnenBeeld() = windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets(Marge, Marge, Marge, Marge)))

/** Donker aan boven- en onderkant, zodat de bediening leesbaar is en het beeld zelf helder blijft. */
@Composable
private fun BoxScope.Schemer(boven: Boolean) {
    if (boven) Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(130.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .75f), Color.Transparent))))
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(if (Mobile) 170.dp else 300.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .75f)))))
}

// ---------- Knoppen (telefoon) ----------

/** Veert even in als je hem indrukt, net als de balk onderin de app. */
@Composable
private fun Modifier.drukknop(label: String, klik: () -> Unit): Modifier {
    val bron = remember { MutableInteractionSource() }
    val ingedrukt by bron.collectIsPressedAsState()
    val schaal by animateFloatAsState(if (ingedrukt) .86f else 1f, veer(.42f, .45f), label = "druk")
    return graphicsLayer { scaleX = schaal; scaleY = schaal }
        .clickable(bron, null, role = Role.Button, onClick = klik).semantics { contentDescription = label }
}

@Composable
private fun RondeKnop(icoon: ImageVector, label: String, maat: Dp, hoofd: Boolean = false, klik: () -> Unit) {
    Box(
        Modifier.drukknop(label, klik).size(maat).then(if (hoofd) Modifier.background(Merk, CircleShape) else Modifier.glasplaat()),
        contentAlignment = Alignment.Center,
    ) { Icon(icoon, C.text, maat * .46f) }
}

@Composable
private fun Balkknop(icoon: ImageVector, label: String, kleur: Color = C.text, klik: () -> Unit) {
    Column(
        Modifier.drukknop(label, klik).width(64.dp).fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(icoon, kleur, 22.dp)
        T(label, size = 11.sp, color = kleur, weight = FontWeight.SemiBold)
    }
}

/**
 * Bediening op de telefoon: bovenin terug, de naam en een glazen balk; in het midden de grote knoppen;
 * onderin de kaart met het programma (live) of de tijdbalk (films).
 */
@Composable
internal fun MobileControls(
    visible: Boolean, item: PlayItem, number: Int, live: Boolean, playing: Boolean, position: Long, length: Long,
    recording: Boolean, onTable: (() -> Unit)?, muted: Boolean, casting: Boolean, onCast: (() -> Unit)?,
    onClose: () -> Unit, onChannels: () -> Unit, onMute: () -> Unit, onMore: () -> Unit,
    onPrev: () -> Unit, onNext: () -> Unit, onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit, onTouch: () -> Unit,
) {
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .22f))) {
            Schemer(boven = true)
            // Links en rechts even ver van de rand, ook met de camera aan één kant.
            val camera = WindowInsets.displayCutout.asPaddingValues()
            val opzij = maxOf(Marge, camera.calculateLeftPadding(LayoutDirection.Ltr), camera.calculateRightPadding(LayoutDirection.Ltr))
            Box(Modifier.fillMaxSize().padding(horizontal = opzij, vertical = Marge)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RondeKnop(Icons.Filled.ArrowBack, "Terug", 52.dp, klik = onClose)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        T(item.title, size = 20.sp, weight = FontWeight.Bold)
                        (if (live) "Kanaal $number".takeIf { Settings.showNumbers.on } else item.subtitle)?.let { T(it, size = 13.sp, color = C.text.copy(alpha = .7f)) }
                    }
                    Spacer(Modifier.width(14.dp))
                    Row(Modifier.height(56.dp).glasplaat().padding(horizontal = 6.dp)) {
                        if (live) {
                            Balkknop(Icons.Filled.List, "Kanalen") { onTouch(); onChannels() }
                            if (onTable != null) Balkknop(Icons.Filled.Star, "Stand") { onTouch(); onTable() }
                            if (recording) Balkknop(Ic.Record, "Opname", C.live) { onTouch(); onMore() }
                        }
                        if (onCast != null) Balkknop(if (casting) Ic.CastOn else Ic.Cast, "Casten", if (casting) C.accent else C.text) { onTouch(); onCast() }
                        Balkknop(if (muted) Ic.Mute else Ic.Audio, if (muted) "Gedempt" else "Geluid", if (muted) C.accent else C.text) { onTouch(); onMute() }
                        Balkknop(Ic.More, "Meer") { onTouch(); onMore() }
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter)) { Kijkkaart(item, number, live, playing, position, length, onSeek, onTouch) }
            }
            Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(36.dp), verticalAlignment = Alignment.CenterVertically) {
                RondeKnop(if (live) Ic.SkipPrev else Ic.Rewind, if (live) "Vorig kanaal" else "Terugspoelen", 62.dp) { onTouch(); onPrev() }
                if (!live) RondeKnop(if (playing) Ic.Pause else Icons.Filled.PlayArrow, if (playing) "Pauzeren" else "Afspelen", 80.dp, hoofd = true) { onTouch(); onPlayPause() }
                RondeKnop(if (live) Ic.SkipNext else Ic.Forward, if (live) "Volgend kanaal" else "Vooruitspoelen", 62.dp) { onTouch(); onNext() }
            }
        }
    }
}

/** Tijdbalk waar je op kunt tikken of langs kunt slepen. Zonder [onSeek] (tv) laat hij alleen zien waar je bent. */
@Composable
private fun SeekBar(progress: Float, onSeek: ((Float) -> Unit)?, onTouch: () -> Unit, onDrag: (Float?) -> Unit) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val shown = (drag ?: progress).coerceIn(0f, 1f)
    val dik by animateDpAsState(if (drag != null) 10.dp else 6.dp, veer(.3f, 0f), label = "dik")
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(if (onSeek != null) 28.dp else 16.dp).then(
            if (onSeek == null) Modifier else Modifier
                .pointerInput(Unit) { detectTapGestures { o -> onTouch(); onSeek((o.x / size.width).coerceIn(0f, 1f)) } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> drag = (o.x / size.width).coerceIn(0f, 1f); onDrag(drag) },
                        onDragEnd = { drag?.let(onSeek); drag = null; onDrag(null) },
                        onDragCancel = { drag = null; onDrag(null) },
                    ) { change, _ -> onTouch(); drag = (change.position.x / size.width).coerceIn(0f, 1f); onDrag(drag) }
                },
        ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(dik).clip(CircleShape).background(Color.White.copy(alpha = .2f))) {
            Box(Modifier.fillMaxWidth(shown).fillMaxHeight().background(Color.White.copy(alpha = .92f)))
        }
        Box(Modifier.padding(start = (maxWidth - 16.dp) * shown).size(16.dp).background(Color.White, CircleShape))
    }
}

// ---------- De kaart onderin ----------

/** Wat je kijkt: logo of poster, het programma van nu met voortgang en wat er straks komt, of de tijdbalk van een film. */
@Composable
private fun Kijkkaart(
    item: PlayItem, number: Int, live: Boolean, playing: Boolean, position: Long, length: Long,
    onSeek: ((Float) -> Unit)? = null, onTouch: () -> Unit = {}, klok: Boolean = false,
) {
    val plaatje = if (live) item.logo else item.image ?: item.logo
    val kleur = vloeiend(rememberDuo(plaatje, item.title))
    Row(
        Modifier.fillMaxWidth().plaat(kleur, if (Mobile) 26.dp else 32.dp).padding(if (Mobile) 12.dp else 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (live) {
            Logo(item.logo, item.title, if (Mobile) Modifier.size(84.dp, 58.dp) else Modifier.size(170.dp, 108.dp))
            Spacer(Modifier.width(if (Mobile) 14.dp else 26.dp))
            Programma(item, number)
        } else {
            if (!Mobile && plaatje != null) {
                Poster(plaatje, item.title, Modifier.size(92.dp, 138.dp).clip(RoundedCornerShape(16.dp)))
                Spacer(Modifier.width(26.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = if (Mobile) 8.dp else 0.dp)) {
                // Op de telefoon staat de titel al bovenin.
                if (!Mobile) {
                    if (item.subtitle != null) T(item.subtitle, size = 16.sp, color = C.text.copy(alpha = .7f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!playing) { Icon(Ic.Pause, C.text, 28.dp); Spacer(Modifier.width(8.dp)) }
                        T(item.title, size = 30.sp, weight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                }
                var sleep by remember { mutableStateOf<Float?>(null) }
                SeekBar(if (length > 0) position.toFloat() / length else 0f, onSeek, onTouch) { sleep = it }
                Spacer(Modifier.height(if (Mobile) 0.dp else 6.dp))
                val waar = sleep?.let { (it * length).toLong() } ?: position
                Row {
                    T(duration(waar), size = if (Mobile) 14.sp else 17.sp, weight = FontWeight.SemiBold, color = C.text.copy(alpha = if (sleep != null) 1f else .75f))
                    T(if (Mobile || !playing) "" else "OK is pauze · links en rechts is spoelen", Modifier.weight(1f), size = 14.sp, color = C.text.copy(alpha = .5f), align = androidx.compose.ui.text.style.TextAlign.Center)
                    if (length > 0) T("-" + duration((length - waar).coerceAtLeast(0)), size = if (Mobile) 14.sp else 17.sp, weight = FontWeight.SemiBold, color = C.text.copy(alpha = .75f))
                }
            }
        }
        if (klok) {
            val tijd by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); delay(10_000) } }
            T(clock(tijd), Modifier.padding(start = 28.dp, end = 8.dp), size = 36.sp, weight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RowScope.Programma(item: PlayItem, number: Int) {
    val programs = rememberPrograms(item.epgId, 2)
    val now = programs.firstOrNull()?.takeIf { it.isLive() }
    val next = programs.getOrNull(if (now != null) 1 else 0)
    val zacht = C.text.copy(alpha = .72f)
    Column(Modifier.weight(1f)) {
        // Op de telefoon staat de naam van de zender al bovenin.
        if (!Mobile) T((if (Settings.showNumbers.on) "$number   " else "") + item.title, size = 17.sp, weight = FontWeight.SemiBold, color = zacht)
        T(now?.title ?: if (Mobile) "Geen gidsinformatie" else item.title, size = if (Mobile) 18.sp else 30.sp, weight = FontWeight.Bold)
        if (now != null) {
            Spacer(Modifier.height(if (Mobile) 7.dp else 12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(clock(now.start), size = if (Mobile) 13.sp else 16.sp, color = zacht)
                ProgressBar(now.progress(), Modifier.weight(1f).padding(horizontal = 12.dp), C.text.copy(alpha = .92f))
                T(clock(now.stop), size = if (Mobile) 13.sp else 16.sp, color = zacht)
            }
        } else if (!Mobile) T("Geen gidsinformatie", color = zacht)
        if (next != null) {
            Spacer(Modifier.height(if (Mobile) 5.dp else 10.dp))
            T("Straks ${clock(next.start)}  ${next.title}", size = if (Mobile) 13.sp else 16.sp, color = zacht)
        }
    }
}

/** De kaart op de tv. Staat het menu open, dan schuift hij ervoor opzij. */
@Composable
internal fun TvInfo(item: PlayItem, number: Int, live: Boolean, playing: Boolean, position: Long, length: Long, menu: Boolean) {
    val rechts by animateDpAsState(if (menu) PaneelBreed + Marge + 20.dp else Marge, tween(260), label = "opzij")
    Box(Modifier.fillMaxSize()) {
        Schemer(boven = false)
        Box(Modifier.align(Alignment.BottomCenter).padding(start = Marge, end = rechts, bottom = Marge)) {
            Kijkkaart(item, number, live, playing, position, length, klok = Settings.playerClock.on && !menu)
        }
    }
}

// ---------- Panelen opzij ----------

private val PaneelBreed = if (Mobile) 360.dp else 480.dp

/** Een zwevend paneel aan de zijkant, voor de kanalen en alle keuzes. */
@Composable
private fun Zijpaneel(titel: String, kleur: Duo, breed: Dp, modifier: Modifier, uitleg: String? = null, sluit: (() -> Unit)? = null, inhoud: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.binnenBeeld().width(breed).fillMaxHeight().plaat(vloeiend(kleur), if (Mobile) 28.dp else 32.dp, .6f)
            // Een tik op het paneel zelf mag het niet sluiten.
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = 14.dp, end = 14.dp, top = if (Mobile) 12.dp else 24.dp),
    ) {
        Row(Modifier.heightIn(min = 44.dp).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(titel, size = if (Mobile) 21.sp else 26.sp, weight = FontWeight.Bold)
                if (uitleg != null && !Mobile) T(uitleg, size = 14.sp, color = C.text.copy(alpha = .6f))
            }
            if (sluit != null) Box(
                Modifier.drukknop("Sluiten", sluit).size(44.dp).background(C.text.copy(alpha = .12f), CircleShape), contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, C.text, 20.dp) }
        }
        Spacer(Modifier.height(if (Mobile) 8.dp else 14.dp))
        inhoud()
    }
}

/** De keuzes tijdens het kijken: op de telefoon om aan te tikken, op de tv met [aangewezen] als witte regel. */
@Composable
internal fun Keuzepaneel(titel: String, entries: List<MenuEntry>, item: PlayItem, modifier: Modifier, aangewezen: Int = -1, leeg: String = "Niets te kiezen", sluit: (() -> Unit)? = null) {
    Zijpaneel(titel, rememberDuo(item.logo ?: item.image, item.title), PaneelBreed, modifier, "Omhoog en omlaag kiezen · OK doen", sluit) {
        if (entries.isEmpty()) T(leeg, color = C.text.copy(alpha = .7f), modifier = Modifier.padding(8.dp))
        val state = rememberLazyListState()
        LaunchedEffect(aangewezen) { if (aangewezen >= 0) state.animateScrollToItem((aangewezen - 4).coerceAtLeast(0)) }
        VaagKolom(state = state, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = if (Mobile) 14.dp else 24.dp)) {
            items(entries.size) { i ->
                val e = entries[i]
                val wit = i == aangewezen
                val inkt = if (wit) Color.Black else C.text
                Row(
                    Modifier.fillMaxWidth().heightIn(min = if (Mobile) 52.dp else 60.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (wit) Color.White else C.text.copy(alpha = if (e.gekozen) .2f else .08f)).clickable { e.action() }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (e.icon != null) { Icon(e.icon, inkt, if (Mobile) 21.dp else 24.dp); Spacer(Modifier.width(14.dp)) }
                    T(e.label, size = if (Mobile) 16.sp else 18.sp, weight = FontWeight.SemiBold, color = inkt, modifier = Modifier.weight(1f))
                    if (e.value != null) T(e.value, Modifier.padding(start = 10.dp), size = if (Mobile) 14.sp else 15.sp, color = inkt.copy(alpha = .65f))
                    if (e.gekozen) Icon(Icons.Filled.Check, inkt, 20.dp, Modifier.padding(start = 10.dp))
                }
            }
        }
    }
}

/** De kanalenlijst over het beeld, met dezelfde rijen in zenderkleuren als op Live TV. */
@Composable
internal fun ChannelPanel(items: List<PlayItem>, current: Int, highlighted: Int, modifier: Modifier, sluit: (() -> Unit)?, onPick: (Int) -> Unit) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (highlighted - if (Mobile) 1 else 4).coerceAtLeast(0))
    LaunchedEffect(highlighted) {
        val visible = state.layoutInfo.visibleItemsInfo
        val first = visible.firstOrNull()?.index ?: 0
        val last = visible.lastOrNull()?.index ?: 0
        if (highlighted <= first || highlighted >= last) state.animateScrollToItem((highlighted - if (Mobile) 1 else 4).coerceAtLeast(0))
    }
    val nu = items[current]
    Zijpaneel("Kanalen", rememberDuo(nu.logo, nu.title), if (Mobile) 380.dp else 580.dp, modifier, "Omhoog en omlaag kiezen · OK kijken", sluit) {
        VaagKolom(state = state, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = if (Mobile) 14.dp else 24.dp)) {
            items(items.size) { i ->
                val it = items[i]
                val now = rememberPrograms(it.epgId, 1).firstOrNull()?.takeIf { p -> p.isLive() }
                val wit = i == highlighted && !Mobile
                val inkt = if (wit) Color.Black else C.text
                Row(
                    Modifier.fillMaxWidth().height(if (Mobile) 66.dp else 76.dp).clip(RoundedCornerShape(20.dp)).background(if (wit) Color.White else C.surface)
                        .then(if (wit) Modifier else Modifier.randkleur(rememberDuo(it.logo, it.title), if (i == current) 1.5f else 1f))
                        .clickable { onPick(i) }.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (Settings.showNumbers.on) T("${i + 1}", Modifier.width(if (Mobile) 28.dp else 40.dp), color = inkt.copy(alpha = .6f), size = if (Mobile) 13.sp else 16.sp, weight = FontWeight.SemiBold)
                    Logo(it.logo, it.title, Modifier.size(if (Mobile) 68.dp else 88.dp, if (Mobile) 46.dp else 54.dp), if (wit) Color(0xCC1C1C1E) else Logovlak)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        T(it.title, size = if (Mobile) 16.sp else 18.sp, weight = FontWeight.SemiBold, color = inkt)
                        if (now != null) T(now.title, size = if (Mobile) 13.sp else 15.sp, color = inkt.copy(alpha = .72f))
                    }
                    if (i == current) Icon(Icons.Filled.PlayArrow, inkt, 22.dp, Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

// ---------- Meldingen ----------

/** Een korte melding als pil boven in beeld. */
@Composable
internal fun Kijkmelding(tekst: String, modifier: Modifier, icoon: ImageVector? = null, tint: Color = C.text) {
    Row(
        modifier.padding(Marge).heightIn(min = if (Mobile) 40.dp else 48.dp).glasplaat().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icoon != null) { Icon(icoon, tint, 16.dp); Spacer(Modifier.width(9.dp)) }
        T(tekst, size = if (Mobile) 15.sp else 17.sp, weight = FontWeight.SemiBold)
    }
}

/** De zender of film doet het niet. */
@Composable
internal fun Kijkfout(tekst: String, uitleg: String, item: PlayItem, modifier: Modifier) {
    Column(
        modifier.padding(horizontal = 24.dp).plaat(rememberDuo(item.logo ?: item.image, item.title), 28.dp).padding(horizontal = 32.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        T(tekst, size = 20.sp, weight = FontWeight.Bold, maxLines = 3, align = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        T(uitleg, color = C.text.copy(alpha = .7f))
    }
}

@Composable
internal fun Spinner(modifier: Modifier = Modifier, maat: Dp = 64.dp) {
    val t = rememberInfiniteTransition(label = "spin")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "angle")
    Canvas(modifier.size(maat)) {
        drawArc(Color.White.copy(alpha = .15f), 0f, 360f, false, style = Stroke(5.dp.toPx()))
        drawArc(Color.White, angle, 90f, false, topLeft = Offset.Zero, size = size, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
    }
}
