package nl.timvanbergen.iptimtv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import nl.timvanbergen.iptimtv.data.History
import nl.timvanbergen.iptimtv.data.Program
import nl.timvanbergen.iptimtv.data.RecState
import nl.timvanbergen.iptimtv.data.Recording
import nl.timvanbergen.iptimtv.data.Recordings
import nl.timvanbergen.iptimtv.data.Settings
import nl.timvanbergen.iptimtv.data.SourceType
import nl.timvanbergen.iptimtv.data.WatchItem
import nl.timvanbergen.iptimtv.data.Xtream
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.timvanbergen.iptimtv.data.Channel
import nl.timvanbergen.iptimtv.data.Library

/** Een kader midden in beeld. */
@Composable
fun DialogFrame(title: String, width: Int = 620, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().padding(if (Mobile) 12.dp else 0.dp), contentAlignment = Alignment.Center) {
        val rol = rememberScrollState()
        Column(
            Modifier
                .widthIn(max = width.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(C.panel)
                .hemel(lucht(Nav.tab), 220.dp, .32f)
                .then(if (Mobile) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier)
                .vervaag(rol).verticalScroll(rol)
                .padding(if (Mobile) 24.dp else 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            T(title, size = 26.sp, weight = FontWeight.Bold, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

/** Een regel in een menu: groot, makkelijk te raken. */
@Composable
fun MenuItem(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Focusable(onClick = onClick, modifier = modifier.fillMaxWidth().height(58.dp), scale = 1.02f, color = C.text.copy(alpha = .08f), focusedColor = Color.White, border = false) { focused ->
        Row(
            Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val fg = if (focused) Color.Black else C.text
            if (icon != null) Icon(icon, fg, 24.dp)
            T(text, color = fg, size = 18.sp, weight = FontWeight.Medium)
        }
    }
}

/**
 * Tekstveld voor de afstandsbediening: het is een gewone knop tot je op OK drukt.
 * Pas dan verschijnt het toetsenbord, zodat het niet de pijltjes vangt bij het langslopen.
 */
@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onDone: () -> Unit = {},
) {
    var editing by remember { mutableStateOf(false) }
    var hadFocus by remember { mutableStateOf(false) }
    var returnFocus by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf(TextFieldValue(value)) }
    val field = remember { FocusRequester() }
    val button = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(18.dp)

    fun finish(done: Boolean) {
        keyboard?.hide()
        returnFocus = true
        editing = false
        if (done) onDone()
    }

    Box(modifier.fillMaxWidth().height(56.dp)) {
        if (editing) {
            LaunchedEffect(Unit) {
                edit = TextFieldValue(value, TextRange(value.length)) // cursor achteraan
                runCatching { field.requestFocus() }
                keyboard?.show()
            }
            BasicTextField(
                value = edit,
                onValueChange = { edit = it; onValueChange(it.text) },
                singleLine = true,
                textStyle = TextStyle(color = C.text, fontFamily = Letters.ui, fontSize = 19.sp),
                cursorBrush = SolidColor(C.accent),
                visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (password) KeyboardType.Password else keyboardType,
                    imeAction = imeAction,
                    autoCorrectEnabled = false,
                ),
                keyboardActions = KeyboardActions(onAny = { finish(true) }),
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(field)
                    .onFocusChanged {
                        if (it.isFocused) hadFocus = true
                        else if (hadFocus) { hadFocus = false; editing = false }
                    },
                decorationBox = { inner ->
                    Box(
                        Modifier.fillMaxSize().background(C.surfaceHi, shape).border(3.dp, C.accent, shape).padding(horizontal = 18.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (value.isEmpty()) T(placeholder, color = C.dim, size = 19.sp)
                        inner()
                    }
                },
            )
        } else {
            LaunchedEffect(Unit) {
                if (returnFocus) {
                    returnFocus = false
                    runCatching { button.requestFocus() }
                }
            }
            Focusable(
                onClick = { editing = true },
                modifier = Modifier.fillMaxSize().focusRequester(button),
                shape = shape,
                scale = 1.02f,
            ) {
                Box(Modifier.fillMaxSize().padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) T(placeholder, color = C.dim, size = 19.sp)
                    else T(if (password) "•".repeat(value.length) else value, size = 19.sp)
                }
            }
        }
    }
}

@Composable
fun TextInputDialog(o: Overlay.TextInput) {
    var text by remember { mutableStateOf(o.initial) }
    val focus = rememberInitialFocus()
    val done = {
        Nav.close()
        o.onDone(text)
    }
    DialogFrame(o.title) {
        TvTextField(text, { text = it }, "Bijvoorbeeld: Ziggo Sport", Modifier.focusRequester(focus), imeAction = ImeAction.Done, onDone = done)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button("Opslaan", onClick = done, primary = true, icon = Icons.Filled.Check)
            Button("Annuleren", onClick = { Nav.close() })
        }
    }
}

/** Lang drukken op een kanaal: naar Mijn kanalen of een groep. */
@Composable
fun ChannelMenu(ch: Channel) {
    val fav = ch.id in Library.favorites
    ChoiceMenu(ch.name, choices = buildList {
        add(MenuChoice(if (fav) "Verwijderen uit Mijn kanalen" else "Toevoegen aan Mijn kanalen", Icons.Filled.Star) {
            Library.toggleFavorite(ch.id); Nav.close()
        })
        add(MenuChoice("Programmagids", Icons.Filled.DateRange) { Nav.close(); Nav.open(Overlay.Guide(ch)) })
        Library.groups.forEach { g ->
            val inGroup = ch.id in g.channelIds
            add(MenuChoice(if (inGroup) "Verwijderen uit ${g.name}" else "Toevoegen aan ${g.name}", if (inGroup) Icons.Filled.Delete else Icons.Filled.Add) {
                Library.updateGroup(g.copy(channelIds = if (inGroup) g.channelIds - ch.id else g.channelIds + ch.id))
                Nav.close()
            })
        }
        add(MenuChoice("Nieuwe groep met dit kanaal", Icons.Filled.Add) {
            Nav.close(); createGroup(withChannel = ch.id)
        })
    })
}

@Composable
fun GroupEditor(groupId: String) {
    val g = Library.groups.firstOrNull { it.id == groupId } ?: run { Nav.close(); return }
    ChoiceMenu("Groep: ${g.name}", listOf("${g.channelIds.size} kanalen"), listOf(
        MenuChoice("Kanalen kiezen", Icons.Filled.Check) {
            Nav.open(Overlay.Picker(g.name, g.channelIds) { ids ->
                Library.groups.firstOrNull { it.id == groupId }?.let { Library.updateGroup(it.copy(channelIds = ids)) }
            })
        },
        MenuChoice("Naam wijzigen", Icons.Filled.Edit) {
            Nav.open(Overlay.TextInput("Nieuwe naam", g.name) { name ->
                Library.groups.firstOrNull { it.id == groupId }?.let { Library.updateGroup(it.copy(name = name.trim().ifBlank { it.name })) }
            })
        },
        MenuChoice("Groep omhoog", Icons.Filled.KeyboardArrowUp, keepOpen = true) { Library.moveGroup(groupId, -1) },
        MenuChoice("Groep omlaag", Icons.Filled.KeyboardArrowDown, keepOpen = true) { Library.moveGroup(groupId, 1) },
        MenuChoice("Groep verwijderen", Icons.Filled.Delete) { Library.deleteGroup(groupId); Nav.close() },
    ))
}

/**
 * Kanalen in bulk kiezen: links de groepen van de provider, rechts de kanalen.
 * "Alles in deze groep" zet in één keer een hele providergroep aan.
 */
@Composable
fun ChannelPicker(o: Overlay.Picker) {
    val selected = remember { mutableStateListOf<String>().apply { addAll(o.initial) } }
    val selectedSet by remember { androidx.compose.runtime.derivedStateOf { selected.toHashSet() } }
    val categories = remember { Library.liveCategories(includeHidden = true) }
    var category by remember { mutableStateOf(categories.firstOrNull()?.id) }
    var query by remember { mutableStateOf("") }
    val focus = rememberInitialFocus()

    val channels = remember(category, query) {
        if (query.isNotBlank()) {
            Library.catalog.channels.filter { it.name.contains(query.trim(), ignoreCase = true) }.take(300)
        } else Library.catalog.channelsByCategory[category].orEmpty()
    }
    val allOn = channels.isNotEmpty() && channels.all { it.id in selectedSet }

    Column(Modifier.fillMaxSize().padding(horizontal = Pad, vertical = if (Mobile) 8.dp else 32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("Kanalen kiezen voor ${o.title}", size = if (Mobile) 20.sp else 28.sp, weight = FontWeight.Bold, maxLines = 2)
                T("${selected.size} geselecteerd · OK zet een kanaal aan of uit", color = C.dim)
            }
            Button("Opslaan", primary = true, icon = Icons.Filled.Check, onClick = {
                Nav.close(); o.onDone(selected.toList())
            })
            if (!Mobile) {
                Spacer(Modifier.width(12.dp))
                Button("Annuleren", onClick = { Nav.close() })
            }
        }
        Spacer(Modifier.height(20.dp))
        if (Mobile) {
            TvTextField(query, { query = it }, "Zoek een kanaal…", imeAction = ImeAction.Search)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
                items(categories, key = { it.id }) { c ->
                    Button(c.name, selected = query.isBlank() && c.id == category, onClick = { query = ""; category = c.id })
                }
            }
        }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            if (!Mobile) VaagKolom(
                Modifier.width(320.dp).fillMaxHeight().focusRestorer(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 6.dp, horizontal = 6.dp),
            ) {
                item {
                    TvTextField(query, { query = it }, "Zoek een kanaal…", imeAction = ImeAction.Search)
                    Spacer(Modifier.height(8.dp))
                }
                items(categories, key = { it.id }) { c ->
                    val count = Library.catalog.channelsByCategory[c.id].orEmpty().count { it.id in selectedSet }
                    CategoryItem(
                        c.name,
                        selected = query.isBlank() && c.id == category,
                        badge = if (count > 0) "$count" else null,
                        modifier = if (c.id == categories.first().id) Modifier.focusRequester(focus) else Modifier,
                        onFocus = { query = ""; category = c.id },
                    )
                }
            }
            VaagKolom(
                Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 6.dp, horizontal = 6.dp),
            ) {
                if (channels.isNotEmpty()) item(key = "all") {
                    MenuItem(if (allOn) "Alles in deze lijst uitzetten" else "Alles in deze lijst aanzetten (${channels.size})", Icons.Filled.Check) {
                        if (allOn) selected.removeAll(channels.map { it.id }.toSet())
                        else channels.forEach { if (it.id !in selectedSet) selected += it.id }
                    }
                }
                items(channels, key = { it.id }) { ch ->
                    val on = ch.id in selectedSet
                    Focusable(
                        onClick = { if (on) selected.remove(ch.id) else selected += ch.id },
                        modifier = Modifier.fillMaxWidth().height(64.dp),
                        scale = 1.02f,
                    ) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(on)
                            Spacer(Modifier.width(if (Mobile) 10.dp else 16.dp))
                            Logo(ch.logo, ch.name, Modifier.size(if (Mobile) 56.dp else 72.dp, if (Mobile) 34.dp else 44.dp))
                            Spacer(Modifier.width(16.dp))
                            T(ch.name, size = 18.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Checkbox(on: Boolean) {
    Box(
        Modifier
            .size(28.dp)
            .background(if (on) C.accent else Color.Transparent, RoundedCornerShape(7.dp))
            .border(2.dp, if (on) C.accent else C.dim, RoundedCornerShape(7.dp)),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Icons.Filled.Check, Color.White, 20.dp) }
}

/** Een groep in de linkerkolom; wordt gekozen zodra je erop staat. */
@Composable
fun CategoryItem(
    name: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    badge: String? = null,
    onFocus: () -> Unit,
    onClick: () -> Unit = onFocus,
) {
    Focusable(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(52.dp).onFocusChanged { if (it.isFocused) onFocus() },
        color = if (selected) C.text.copy(alpha = .16f) else Color.Transparent,
        shape = RoundedCornerShape(26.dp),
        focusedColor = Color.White,
        border = false,
        scale = 1.03f,
    ) { focused ->
        Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            T(name, color = if (focused) Color.Black else if (selected) C.text else C.text.copy(alpha = .72f), size = 17.sp, weight = if (selected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
            if (badge != null) T(badge, size = 14.sp, color = if (focused) Color.Black else C.text.copy(alpha = .55f), weight = FontWeight.Bold)
        }
    }
}

/** Een programma uit de gids: terugkijken (als dat kan), kijken of opnemen. */
@Composable
fun ProgramMenu(ch: Channel, p: Program) {
    val now = System.currentTimeMillis()
    val profile = Library.active
    val canCatchup = ch.archiveDays > 0 && profile?.type == SourceType.XTREAM && p.start < now &&
        p.start > now - ch.archiveDays * 86_400_000L
    val existing = Recordings.items.firstOrNull { it.url == ch.url && it.start <= p.start && it.end >= p.stop &&
        (it.state == RecState.SCHEDULED || it.state == RecState.RECORDING) }
    val info = listOfNotNull("${ch.name} · ${whenText(p.start, p.stop)} · ${clock(p.start)} – ${clock(p.stop)}", p.description)
    ChoiceMenu(p.title, info, buildList {
        if (canCatchup) add(MenuChoice("Terugkijken", Ic.Restart) {
            Nav.close()
            Nav.play = Playback(listOf(PlayItem(p.title, Xtream.catchupUrl(profile!!, ch, p.start, p.stop), ch.logo, subtitle = ch.name,
                key = "live:${ch.id}", kind = "live", image = ch.logo)), 0, live = false)
        })
        if (p.isLive()) add(MenuChoice("Nu kijken", Icons.Filled.PlayArrow) { Nav.close(); Nav.playChannels(listOf(ch), ch) })
        if (p.stop > now) {
            if (existing != null) add(MenuChoice(if (existing.state == RecState.RECORDING) "Opname stoppen" else "Opname annuleren", Icons.Filled.Delete) {
                Recordings.stop(existing); Nav.close()
            }) else add(MenuChoice(if (p.isLive()) "Opnemen (tot het einde)" else "Opnemen", Ic.Record) {
                val start = if (p.isLive()) now else p.start - Settings.recordPre.int * 60_000L
                Recordings.schedule(p.title, ch, start, p.stop + Settings.recordPost.int * 60_000L)
                Nav.close()
            })
        }
        add(MenuChoice("Sluiten", Icons.Filled.Close) { Nav.close() })
    })
}

@Composable
fun RecordingMenu(r: Recording) {
    ChoiceMenu(r.title, listOf(
        "${r.channel} · ${whenText(r.start, r.end)} · ${clock(r.start)} – ${clock(r.end)}",
        when (r.state) {
            RecState.SCHEDULED -> "Gepland"
            RecState.RECORDING -> "Wordt nu opgenomen (${r.bytes / 1_000_000} MB)"
            RecState.DONE -> "Klaar · ${r.bytes / 1_000_000} MB · Download/IPTIMTV"
            RecState.FAILED -> "Mislukt"
            RecState.CANCELLED -> "Geannuleerd"
        },
    ), buildList {
        if (r.uri != null && (r.state == RecState.DONE || r.state == RecState.RECORDING)) add(MenuChoice("Afspelen", Icons.Filled.PlayArrow) {
            Nav.close()
            Nav.play = Playback(listOf(PlayItem(r.title, r.uri, r.logo, subtitle = r.channel, key = "rec:${r.id}", kind = "recording", image = r.logo)), 0, live = false)
        })
        if (r.state == RecState.RECORDING || r.state == RecState.SCHEDULED) add(MenuChoice("Stoppen", Icons.Filled.Close) { Recordings.stop(r); Nav.close() })
        add(MenuChoice("Verwijderen", Icons.Filled.Delete) { Recordings.delete(r); Nav.close() })
    })
}

@Composable
fun WatchMenu(w: WatchItem) {
    ChoiceMenu(w.title, listOfNotNull(w.subtitle), listOf(
        MenuChoice("Verder kijken (${duration(w.position)})", Icons.Filled.PlayArrow) { Nav.close(); Nav.playWatch(w) },
        MenuChoice("Vanaf het begin", Ic.Restart) { Nav.close(); Nav.playWatch(w, fromStart = true) },
        MenuChoice("Weghalen uit Verder kijken", Icons.Filled.Delete) { History.remove(w.key); Nav.close() },
    ))
}
