package nl.timvanbergen.iptimtv.ui.phone

import nl.timvanbergen.iptimtv.ui.VaagKolom
import nl.timvanbergen.iptimtv.ui.VaagRooster
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.Role
import nl.timvanbergen.iptimtv.ui.C
import nl.timvanbergen.iptimtv.ui.Merk
import nl.timvanbergen.iptimtv.ui.hemel
import nl.timvanbergen.iptimtv.ui.rememberDuo
import nl.timvanbergen.iptimtv.ui.vloeiend
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.timvanbergen.iptimtv.data.*
import nl.timvanbergen.iptimtv.ui.Nav
import nl.timvanbergen.iptimtv.ui.Overlay
import nl.timvanbergen.iptimtv.ui.PlayItem
import nl.timvanbergen.iptimtv.ui.Playback
import nl.timvanbergen.iptimtv.ui.Tab
import nl.timvanbergen.iptimtv.ui.duration
import nl.timvanbergen.iptimtv.ui.watchKey

@Composable
fun PhoneVod() {
    val movies = Nav.tab != Tab.SERIES
    val cat = Library.catalog
    val cats = if (movies) cat.movieCategoriesWithNew else cat.showCategoriesWithNew
    var selected by rememberSaveable(movies) { mutableStateOf<String?>(null) }
    val current = selected?.takeIf { s -> cats.any { it.id == s } } ?: cats.firstOrNull()?.id
    val grid = rememberLazyGridState()
    LaunchedEffect(current, movies) { grid.scrollToItem(0) }

    Column(Modifier.fillMaxSize()) {
        PhoneTopBar("Films & series")
        // Films en series naast elkaar, daaronder de soorten.
        Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(CircleShape).background(C.text.copy(alpha = .11f)).padding(4.dp)) {
            listOf(Triple(Tab.MOVIES, "Films", cat.movies.size), Triple(Tab.SERIES, "Series", cat.shows.size)).forEach { (tab, naam, aantal) ->
                val aan = Nav.tab == tab
                Row(
                    Modifier.weight(1f).height(42.dp).clip(CircleShape).then(if (aan) Modifier.background(Merk) else Modifier)
                        .selectable(aan, role = Role.Tab) { Nav.tab = tab },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                ) {
                    Text(naam, style = MaterialTheme.typography.titleSmall)
                    if (aantal > 0) Text("  $aantal", style = MaterialTheme.typography.labelMedium, color = C.text.copy(alpha = .7f))
                }
            }
        }
        if (cats.isEmpty()) {
            EmptyState(if (Library.loading != null) "Laden…" else if (movies) "Geen films" else "Geen series")
            return
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cats, key = { it.id }) { c ->
                Pil(c.name, current == c.id) { selected = c.id }
            }
        }
        VaagRooster(
            GridCells.Adaptive(104.dp), state = grid, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = phoneBarSpace()),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (movies) items(cat.moviesByCategory[current].orEmpty(), key = { it.id }) { m ->
                PosterCard(m.poster, m.name, m.rating) { Nav.open(Overlay.MovieInfo(m)) }
            } else items(cat.showsByCategory[current].orEmpty(), key = { it.id }) { s ->
                PosterCard(s.poster, s.name, s.rating) { Nav.open(Overlay.ShowInfo(s)) }
            }
        }
    }
}

@Composable
fun PosterCard(poster: String?, name: String, rating: String?, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(16.dp, 16.dp, 8.dp, 8.dp)).clickable(onClick = onClick)) {
        Box {
            PosterImage(poster, name, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)))
            val r = rating?.toFloatOrNull()
            if (r != null && r > 0 && Settings.showRatings.on) Row(
                Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Star, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.width(3.dp))
                Text(if (r >= 10) "${r.toInt()}" else "%.1f".format(r), style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
        Text(name, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp, bottom = 4.dp))
    }
}

/** Kop van een film of serie: de poster met de titel ernaast. */
@Composable
private fun DetailHeader(poster: String?, title: String, rating: String?, extra: String?) {
    // De gloed achter de kop komt uit de poster en loopt door achter de rest van de pagina.
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 62.dp)) {
        Row(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp), verticalAlignment = Alignment.Bottom) {
            PosterImage(poster, title, Modifier.width(128.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f).padding(bottom = 6.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                val r = rating?.toFloatOrNull()
                if (r != null && r > 0) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Star, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.tertiary)
                    Spacer(Modifier.width(4.dp))
                    Text(if (r >= 10) "${r.toInt()}" else "%.1f".format(r), style = MaterialTheme.typography.titleSmall)
                }
                if (extra != null) Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun Terugknop() = Box(Modifier.statusBarsPadding().padding(8.dp).size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = .35f)).clickable { Nav.close() },
    contentAlignment = Alignment.Center) { Icon(Icons.Filled.ArrowBack, "Terug") }

@Composable
fun PhoneMovie(m: Movie) {
    val key = watchKey("movie", m.url)
    val resume = remember(Nav.play) { History.get(key)?.takeIf { it.unfinished }?.position ?: 0L }
    val plot by produceState<String?>(null, m.id) {
        val p = Library.active
        if (p?.type == SourceType.XTREAM) value = withContext(Dispatchers.IO) { runCatching { Xtream.moviePlot(p, m.id) }.getOrNull() }
    }
    val item = PlayItem(m.name, m.url, m.poster, key = key, kind = "movie", image = m.poster)
    Box(Modifier.fillMaxSize().hemel(vloeiend(rememberDuo(m.poster, m.name)), 480.dp, .7f)) {
    VaagKolom(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item { DetailHeader(m.poster, m.name, m.rating, null) }
        item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                Hoofdknop(if (resume > 0) "Verder kijken (${duration(resume)})" else "Afspelen", Icons.Filled.PlayArrow, Modifier.fillMaxWidth()) {
                    Nav.play = Playback(listOf(item), 0, live = false, startAt = if (Settings.resumeMode.value == "start") 0 else resume)
                }
                if (resume > 0) Zijknop("Vanaf het begin", Icons.Filled.Refresh, Modifier.padding(top = 8.dp).fillMaxWidth()) {
                    Nav.play = Playback(listOf(item), 0, live = false)
                }
                Spacer(Modifier.height(20.dp))
                when (val p = plot) {
                    null -> if (Library.active?.type == SourceType.XTREAM) LinearProgressIndicator(Modifier.fillMaxWidth(0.4f))
                    else -> Text(p, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f))
                }
            }
        }
    }
    Terugknop()
    }
}

@Composable
fun PhoneShow(s: Show) {
    var season by remember { mutableStateOf<Int?>(null) }
    val episodes by produceState<List<Episode>?>(null, s.id) {
        val p = Library.active ?: return@produceState
        value = withContext(Dispatchers.IO) { runCatching { Xtream.episodes(p, s.id) }.getOrDefault(emptyList()) }
        CatalogShare.uploadSeries(p, s.id, value.orEmpty())
    }
    val seasons = episodes.orEmpty().map { it.season }.distinct()
    val currentSeason = season ?: seasons.firstOrNull()
    val shown = episodes.orEmpty().filter { it.season == currentSeason }

    Box(Modifier.fillMaxSize().hemel(vloeiend(rememberDuo(s.poster, s.name)), 480.dp, .7f)) {
    VaagKolom(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item { DetailHeader(s.poster, s.name, s.rating, episodes?.let { "${seasons.size} seizoen${if (seasons.size == 1) "" else "en"} · ${it.size} afleveringen" }) }
        if (s.plot != null) item {
            Text(s.plot, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp), maxLines = 6, overflow = TextOverflow.Ellipsis)
        }
        when {
            episodes == null -> item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            episodes!!.isEmpty() -> item { EmptyState("Geen afleveringen gevonden") }
            else -> {
                if (seasons.size > 1) item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(seasons) { n ->
                            Pil(if (n > 0) "Seizoen $n" else "Afleveringen", n == currentSeason) { season = n }
                        }
                    }
                }
                items(shown, key = { it.id }) { e -> EpisodeRow(s, e, shown) }
            }
        }
    }
    Terugknop()
    }
}

@Composable
private fun EpisodeRow(s: Show, e: Episode, list: List<Episode>) {
    val w = remember(e.url, Nav.play) { History.get(watchKey("episode", e.url)) }
    val resume = w?.takeIf { it.unfinished }?.position ?: 0L
    Row(
        Modifier.fillMaxWidth().clickable {
            val items = list.map {
                PlayItem(it.title.ifBlank { "Aflevering ${it.number}" }, it.url, s.poster,
                    subtitle = s.name + if (it.season > 0) " · S${it.season} A${it.number}" else "",
                    key = watchKey("episode", it.url), kind = "episode", parent = s.id, image = it.image ?: s.poster)
            }
            Nav.play = Playback(items, list.indexOf(e), live = false, startAt = if (Settings.resumeMode.value == "start") 0 else resume)
        }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(128.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))) {
            PosterImage(e.image ?: s.poster, "${e.number}", Modifier.fillMaxSize())
            if (w != null && w.duration > 0) Progress(w.progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth())
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("${e.number}. ${e.title.ifBlank { "Aflevering ${e.number}" }}", style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(e.duration, if (resume > 0) "verder vanaf ${duration(resume)}" else null).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = if (resume > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            if (e.plot != null) Text(e.plot, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
