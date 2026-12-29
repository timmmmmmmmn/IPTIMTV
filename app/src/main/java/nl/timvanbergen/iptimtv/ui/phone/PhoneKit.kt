package nl.timvanbergen.iptimtv.ui.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import nl.timvanbergen.iptimtv.data.Channel
import nl.timvanbergen.iptimtv.data.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import nl.timvanbergen.iptimtv.ui.C
import nl.timvanbergen.iptimtv.ui.Letters
import nl.timvanbergen.iptimtv.ui.Logovlak
import nl.timvanbergen.iptimtv.ui.Merk
import nl.timvanbergen.iptimtv.ui.randkleur
import nl.timvanbergen.iptimtv.ui.rememberDuo
import nl.timvanbergen.iptimtv.ui.tegelkleur
import nl.timvanbergen.iptimtv.ui.initials
import nl.timvanbergen.iptimtv.ui.rememberPrograms

/** De kleuren van IPTIMTV als Material 3-thema, met de vlakken van Dartscheme. */
private val scheme = darkColorScheme(
    primary = C.accent,
    onPrimary = Color(0xFF00281D),
    primaryContainer = Color(0xFF10473C),
    onPrimaryContainer = Color(0xFFC6F6E8),
    secondary = Color(0xFFB9C4CF),
    onSecondary = Color.Black,
    secondaryContainer = C.surfaceHi,
    onSecondaryContainer = C.text,
    tertiary = C.ster,
    background = C.bg,
    onBackground = C.text,
    surface = C.bg,
    onSurface = C.text,
    surfaceVariant = C.surface,
    onSurfaceVariant = C.dim,
    surfaceContainerLowest = C.bg,
    surfaceContainerLow = C.panel,
    surfaceContainer = C.panel,
    surfaceContainerHigh = C.surface,
    surfaceContainerHighest = C.surfaceHi,
    outline = Color(0xFF55555B),
    outlineVariant = Color(0xFF303034),
    error = C.live,
)

@Composable
fun PhoneTheme(content: @Composable () -> Unit) {
    val b = Typography()
    fun androidx.compose.ui.text.TextStyle.titel(w: Int) = copy(fontFamily = Letters.groot, fontWeight = FontWeight(w))
    fun androidx.compose.ui.text.TextStyle.tekst(w: FontWeight? = fontWeight) = copy(fontFamily = Letters.ui, fontWeight = w)
    MaterialTheme(
        colorScheme = scheme,
        typography = Typography(
            displayLarge = b.displayLarge.titel(800), displayMedium = b.displayMedium.titel(800), displaySmall = b.displaySmall.titel(800),
            headlineLarge = b.headlineLarge.titel(700), headlineMedium = b.headlineMedium.titel(700), headlineSmall = b.headlineSmall.titel(700),
            titleLarge = b.titleLarge.titel(700), titleMedium = b.titleMedium.tekst(FontWeight.SemiBold), titleSmall = b.titleSmall.tekst(FontWeight.SemiBold),
            bodyLarge = b.bodyLarge.tekst(), bodyMedium = b.bodyMedium.tekst(), bodySmall = b.bodySmall.tekst(),
            labelLarge = b.labelLarge.tekst(FontWeight.SemiBold), labelMedium = b.labelMedium.tekst(), labelSmall = b.labelSmall.tekst(),
        ),
    ) {
        // Ook schermen buiten het hoofdscherm (pagina's, menu's) krijgen zo lichte tekst.
        CompositionLocalProvider(LocalContentColor provides C.text, content = content)
    }
}

/** Vaste kop van een scherm: een grote titel, links eventueel terug en rechts de knoppen. */
@Composable
fun Kop(titel: String, onder: String? = null, terug: (() -> Unit)? = null, acties: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = if (terug == null) 20.dp else 4.dp, end = 12.dp, top = 10.dp, bottom = 8.dp).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (terug != null) IconButton(onClick = terug) { Icon(Icons.Filled.ArrowBack, "Terug") }
        Column(Modifier.weight(1f)) {
            Text(titel, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (onder != null) Text(onder, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        acties()
    }
}

/** Keuze in een rij: wit als hij gekozen is. */
@Composable
fun Pil(tekst: String, gekozen: Boolean, icoon: ImageVector? = null, modifier: Modifier = Modifier, klik: () -> Unit) {
    Row(
        modifier.heightIn(min = 40.dp).clip(CircleShape).background(if (gekozen) C.text else C.text.copy(alpha = .11f))
            .selectable(gekozen, role = Role.Tab, onClick = klik).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val kleur = if (gekozen) Color.Black else C.text
        if (icoon != null) { Icon(icoon, null, Modifier.size(18.dp), tint = kleur); Spacer(Modifier.width(7.dp)) }
        Text(tekst, color = kleur, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** De belangrijkste knop van een scherm, met het verloop van IPTIMTV. */
@Composable
fun Hoofdknop(tekst: String, icoon: ImageVector? = null, modifier: Modifier = Modifier, klik: () -> Unit) {
    Row(
        modifier.heightIn(min = 54.dp).clip(CircleShape).background(Merk).clickable(role = Role.Button, onClick = klik).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icoon != null) { Icon(icoon, null, tint = Color.White); Spacer(Modifier.width(8.dp)) }
        Text(tekst, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
}

/** De gewone knop ernaast. */
@Composable
fun Zijknop(tekst: String, icoon: ImageVector? = null, modifier: Modifier = Modifier, klik: () -> Unit) {
    Row(
        modifier.heightIn(min = 50.dp).clip(CircleShape).background(C.text.copy(alpha = .12f)).clickable(role = Role.Button, onClick = klik).padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icoon != null) { Icon(icoon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(tekst, style = MaterialTheme.typography.titleSmall, maxLines = 1)
    }
}

/** Een vlak met ronde hoeken en een verloop erin; de basis van bijna alles op de telefoon. */
val Rond = RoundedCornerShape(22.dp)

@Composable
fun SectionHeader(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action) }
    }
}

/** Zenderlogo in een vlak met ronde hoeken; zonder logo de beginletters. */
@Composable
fun ChannelLogo(url: String?, name: String, modifier: Modifier = Modifier) {
    val met = url != null && Settings.showLogos.on
    var geladen by remember(url) { mutableStateOf(false) }
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Logovlak), contentAlignment = Alignment.Center) {
        if (!met || !geladen) Text(initials(name), color = C.text.copy(alpha = .85f), fontWeight = FontWeight.Bold, fontFamily = Letters.groot, fontSize = 16.sp)
        if (met) AsyncImage(url, null, contentScale = ContentScale.Fit, onSuccess = { geladen = true }, modifier = Modifier.matchParentSize().padding(6.dp))
    }
}

@Composable
fun PosterImage(url: String?, name: String, modifier: Modifier = Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        Text(name, color = C.dim, style = MaterialTheme.typography.labelMedium, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp))
        if (url != null) AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
    }
}

@Composable
fun Progress(fraction: Float, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        modifier = modifier.height(4.dp).clip(CircleShape),
        color = C.text.copy(alpha = .9f),
        trackColor = Color.White.copy(alpha = 0.12f),
        drawStopIndicator = {},
        gapSize = 0.dp,
    )
}

/** Een kanaal in een lijst: logo, naam, wat er nu op is met voortgang, en wat straks. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChannelRow(ch: Channel, number: Int?, trailing: @Composable (() -> Unit)? = null, onLongClick: () -> Unit, onClick: () -> Unit) {
    val programs = if (Settings.showEpgInLists.on) rememberPrograms(ch.epgId, 2) else emptyList()
    val now = programs.firstOrNull()?.takeIf { it.isLive() }
    val next = programs.firstOrNull { it != now }
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(Rond).background(C.surface).randkleur(rememberDuo(ch.logo, ch.name))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(start = 10.dp, end = if (trailing == null) 14.dp else 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChannelLogo(ch.logo, ch.name, Modifier.size(76.dp, 54.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (number != null && Settings.showNumbers.on) {
                    Text("$number", color = C.text.copy(alpha = .6f), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(8.dp))
                }
                Text(ch.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (now != null) {
                Text(now.title, style = MaterialTheme.typography.bodyMedium, color = C.text.copy(alpha = .78f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Progress(now.progress(), Modifier.fillMaxWidth(0.8f))
            } else if (next != null) {
                Text("${nl.timvanbergen.iptimtv.ui.clock(next.start)} ${next.title}", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing?.invoke()
    }
}

/** Kanaal als kaart (voor rijen op het startscherm), in de kleuren van zijn logo. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChannelCard(ch: Channel, onLongClick: () -> Unit, onClick: () -> Unit) {
    val now = (if (Settings.showEpgInLists.on) rememberPrograms(ch.epgId, 1) else emptyList()).firstOrNull()?.takeIf { it.isLive() }
    Column(
        Modifier.width(160.dp).clip(Rond).background(C.surface).tegelkleur(rememberDuo(ch.logo, ch.name))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(8.dp),
    ) {
        ChannelLogo(ch.logo, ch.name, Modifier.fillMaxWidth().height(82.dp))
        Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 10.dp, bottom = 6.dp)) {
            Text(ch.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(now?.title ?: " ", style = MaterialTheme.typography.bodySmall, color = C.text.copy(alpha = .75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(7.dp))
            Progress(now?.progress() ?: 0f, Modifier.fillMaxWidth())
        }
    }
}

/** Een rood "LIVE"-labeltje. */
@Composable
fun LivePill(text: String = "LIVE") {
    Text(
        text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(C.live).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun EmptyState(title: String, text: String? = null, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (text != null) {
            Spacer(Modifier.height(6.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        if (action != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Hoofdknop(action, klik = onAction)
        }
    }
}
