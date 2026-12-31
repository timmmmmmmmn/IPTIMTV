package nl.timvanbergen.iptimtv.ui.phone

import nl.timvanbergen.iptimtv.ui.VaagKolom
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import nl.timvanbergen.iptimtv.data.*
import nl.timvanbergen.iptimtv.ui.C
import nl.timvanbergen.iptimtv.ui.Nav
import nl.timvanbergen.iptimtv.ui.gloed
import nl.timvanbergen.iptimtv.ui.matchduo
import nl.timvanbergen.iptimtv.ui.randkleur
import nl.timvanbergen.iptimtv.ui.rememberDuo
import nl.timvanbergen.iptimtv.ui.SportState
import nl.timvanbergen.iptimtv.ui.clock
import nl.timvanbergen.iptimtv.ui.countryName
import nl.timvanbergen.iptimtv.ui.Overlay

@Composable
fun PhoneSport() {
    LoadMatches()
    val all = SportState.matches
    val leagues = all.orEmpty().map { it.league }.distinct()
    val shown = all.orEmpty().filter { SportState.league == null || it.league.id == SportState.league }

    Column(Modifier.fillMaxSize()) {
        PhoneTopBar("Sport")
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(-1 to "Gisteren", 0 to "Vandaag", 1 to "Morgen")) { (d, label) ->
                Pil(label, SportState.day == d) {
                    if (SportState.day != d) { SportState.day = d; SportState.matches = null; SportState.league = null }
                }
            }
        }
        if (leagues.size > 1) LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Pil("Alles", SportState.league == null) { SportState.league = null } }
            items(leagues, key = { it.id }) { l ->
                Pil(l.name, SportState.league == l.id) { SportState.league = l.id }
            }
        }
        when {
            all == null -> Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            all.isEmpty() -> EmptyState("Geen wedstrijden", "Er zijn op deze dag geen wedstrijden in de grote competities.", "Opnieuw laden") {
                SportState.matches = null; SportState.loadedAt = 0
            }
            else -> VaagKolom(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = phoneBarSpace())) {
                shown.groupBy { it.league }.forEach { (league, matches) ->
                    item(key = "h" + league.id) {
                        Text(league.name, style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp))
                    }
                    item(key = "c" + league.id) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { matches.forEach { m -> MatchRow(m) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchRow(m: Match) {
    Row(
        Modifier.fillMaxWidth().clip(Rond).background(C.surface).randkleur(matchduo(m)).clickable { Nav.open(Overlay.MatchInfo(m)) }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(58.dp)) {
            when (m.state) {
                "in" -> { LivePill(); Text(m.detail, style = MaterialTheme.typography.labelSmall, color = C.text.copy(alpha = .8f), maxLines = 1) }
                "post" -> Text("Einde", style = MaterialTheme.typography.labelLarge, color = C.text.copy(alpha = .75f))
                else -> Text(clock(m.start), style = MaterialTheme.typography.titleMedium)
            }
        }
        Column(Modifier.weight(1f)) {
            listOf(m.home, m.away).forEach { t ->
                Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp)) { if (t.logo != null) AsyncImage(t.logo, null, Modifier.fillMaxSize()) }
                    Spacer(Modifier.width(10.dp))
                    Text(t.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (m.state != "pre") Text(t.score ?: "0", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (Reminders.has(m)) Icon(Icons.Filled.Notifications, "Herinnering", Modifier.padding(start = 10.dp).size(18.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

/** Een wedstrijd: groot de stand, een herinnering, en de zenders waarop hij is. */
@Composable
fun PhoneMatch(m: Match) {
    val context = LocalContext.current
    val hits by produceState<List<SportHit>?>(null, m) { value = Sport.channelsFor(m, Library.catalog, Library.epg) }
    Column(Modifier.fillMaxSize()) {
        Kop(m.league.name, terug = { Nav.close() })
        VaagKolom(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(Rond).background(C.surface).gloed(matchduo(m)).padding(horizontal = 12.dp, vertical = 26.dp), verticalAlignment = Alignment.CenterVertically) {
                    BigTeam(m.home, Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (m.state == "pre") clock(m.start) else "${m.home.score ?: 0} - ${m.away.score ?: 0}",
                            style = MaterialTheme.typography.headlineLarge)
                        when (m.state) {
                            "in" -> { Spacer(Modifier.height(4.dp)); LivePill(m.detail) }
                            "post" -> Text("Afgelopen", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    BigTeam(m.away, Modifier.weight(1f))
                }
                if (m.state == "pre" && m.start > System.currentTimeMillis()) {
                    val on = Reminders.has(m)
                    Zijknop(if (on) "Herinnering staat aan" else "Herinner me 5 min van tevoren", Icons.Filled.Notifications, Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()) {
                            if (!on && Build.VERSION.SDK_INT >= 33) (context as? android.app.Activity)?.requestPermissions(
                                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7,
                            )
                            Reminders.toggle(m)
                    }
                }
                Text("Hier is hij te zien", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 6.dp))
            }
            val list = hits
            when {
                list == null -> item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                list.isEmpty() -> item { EmptyState("Geen zender gevonden", "Geen kanaal gevonden dat deze wedstrijd uitzendt.") }
                else -> items(list, key = { it.channel.id }) { h ->
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(Rond).background(C.surface)
                            .randkleur(rememberDuo(h.channel.logo, h.channel.name))
                            .clickable { Nav.close(); Nav.playChannels(list.map { it.channel }, h.channel) }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChannelLogo(h.channel.logo, h.channel.name, Modifier.size(76.dp, 54.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(h.channel.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(h.reason, style = MaterialTheme.typography.bodyMedium, color = C.text.copy(alpha = .75f), maxLines = 2)
                        }
                        h.country?.let { Text(countryName(it), style = MaterialTheme.typography.labelMedium, color = C.text.copy(alpha = .75f), modifier = Modifier.padding(end = 6.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BigTeam(t: Team, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp)) { if (t.logo != null) AsyncImage(t.logo, null, Modifier.fillMaxSize()) }
        Spacer(Modifier.height(8.dp))
        Text(t.name, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 2, fontSize = 15.sp)
    }
}
