package nl.timvanbergen.iptimtv.ui

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.view.KeyEvent
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import nl.timvanbergen.iptimtv.data.League
import nl.timvanbergen.iptimtv.data.Match
import nl.timvanbergen.iptimtv.data.Sport
import nl.timvanbergen.iptimtv.data.AudioOnly
import nl.timvanbergen.iptimtv.data.Cast
import nl.timvanbergen.iptimtv.data.CastItem
import nl.timvanbergen.iptimtv.ui.phone.CastUi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C as MC
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import kotlinx.coroutines.delay
import nl.timvanbergen.iptimtv.data.Cloud
import nl.timvanbergen.iptimtv.data.History
import nl.timvanbergen.iptimtv.data.Library
import nl.timvanbergen.iptimtv.data.Net
import nl.timvanbergen.iptimtv.data.Recordings
import nl.timvanbergen.iptimtv.data.Settings
import nl.timvanbergen.iptimtv.data.SourceType
import nl.timvanbergen.iptimtv.data.WatchItem
import nl.timvanbergen.iptimtv.data.Xtream

/** De speler, opgebouwd uit de instellingen van Geavanceerd → Buffer en decoder / Geluid. */
@OptIn(UnstableApi::class)
private fun buildPlayer(context: Context): ExoPlayer {
    val http = OkHttpDataSource.Factory(Net.client)
    // Standaard de gewone TS-verwerking; de "compatibele" modus alleen voor rare streams zonder sleutelframes.
    val extractors = DefaultExtractorsFactory().apply {
        if (Settings.tsCompat.on) setTsExtractorFlags(
            DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS,
        )
    }
    val start = Settings.startBuffer.int
    val rebuffer = Settings.rebuffer.int
    val max = Settings.maxBuffer.int
    val min = maxOf(minOf(15_000, max), start, rebuffer)
    val load = DefaultLoadControl.Builder().setBufferDurationsMs(min, maxOf(max, min), start, rebuffer).build()

    val renderers = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink? =
            if (Settings.softwareAudio.on) {
                // Altijd zelf omzetten naar stereo PCM, geen Dolby-doorgifte naar de soundbar.
                @Suppress("DEPRECATION")
                DefaultAudioSink.Builder(context).setAudioCapabilities(AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES).build()
            } else super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)
    }.setEnableDecoderFallback(Settings.decoderFallback.on).apply {
        // Alleen in de emulator: de nagebootste hardware-decoder werkt daar niet, de software-decoder wel.
        if (android.os.Build.FINGERPRINT.contains("generic") || android.os.Build.HARDWARE.contains("ranchu")) {
            setMediaCodecSelector { mime, secure, tunneling ->
                androidx.media3.exoplayer.mediacodec.MediaCodecUtil.getDecoderInfos(mime, secure, tunneling)
                    .sortedBy { if (it.name.startsWith("c2.android")) 0 else 1 }
            }
        }
    }

    val selector = DefaultTrackSelector(context).apply {
        setParameters(
            buildUponParameters()
                .setTunnelingEnabled(Settings.tunneling.on)
                .setPreferredAudioLanguage(Settings.audioLang.value.ifBlank { null })
                .setPreferredTextLanguage(Settings.subLang.value.ifBlank { null })
                .setTrackTypeDisabled(MC.TRACK_TYPE_TEXT, Settings.subLang.value.isBlank())
                .setSelectUndeterminedTextLanguage(false),
        )
    }
    return ExoPlayer.Builder(context, renderers)
        .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http), extractors))
        .setLoadControl(load)
        .setTrackSelector(selector)
        .build()
}

private val PARSE_ERRORS = setOf(
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
)

private fun mediaItem(url: String): MediaItem {
    val b = MediaItem.Builder().setUri(url)
    if (url.contains(".m3u8", ignoreCase = true)) b.setMimeType(MimeTypes.APPLICATION_M3U8)
    return b.build()
}

private val resizeModes = listOf("fit" to "Passend", "fill" to "Uitrekken", "zoom" to "Inzoomen")

@OptIn(UnstableApi::class)
private fun resizeMode(v: String) = when (v) {
    "fill" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    "zoom" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(pb: Playback) {
    val context = LocalContext.current
    val player = remember { buildPlayer(context) }
    val items = pb.items
    var index by remember { mutableIntStateOf(pb.index) }
    val item = items[index]
    val channel = item.channelId?.let { Library.catalog.channelById[it] }

    var buffering by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var length by remember { mutableLongStateOf(0L) }
    var retries by remember { mutableIntStateOf(0) }
    var triedHls by remember { mutableStateOf(false) }
    var resize by remember { mutableStateOf(Settings.resize.value) }
    var tracksVersion by remember { mutableIntStateOf(0) }

    var overlayTick by remember { mutableIntStateOf(0) }
    var overlay by remember { mutableStateOf(true) }
    var panel by remember { mutableStateOf(false) }
    var panelIndex by remember { mutableIntStateOf(index) }
    var panelTick by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var menuPage by remember { mutableStateOf("main") }
    var menuIndex by remember { mutableIntStateOf(0) }
    var menuTick by remember { mutableIntStateOf(0) }
    var toast by remember { mutableStateOf<String?>(null) }
    var okLong by remember { mutableStateOf(false) }
    // Telefoon: bediening zichtbaar, en welke keuzelijst (geluid/ondertitels/opnemen) open is.
    var controls by remember { mutableStateOf(true) }
    var controlsTick by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(controls, controlsTick, playing, sheet) {
        if (controls && playing && sheet == null) { delay(4000); controls = false }
    }

    // Op de telefoon: liggend kijken.
    if (Mobile) DisposableEffect(Unit) {
        val activity = context as? Activity
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val bars = activity?.window?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView) }
        bars?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            bars?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    // ---------- kijkgeschiedenis en kijktijd ----------
    var watched by remember { mutableLongStateOf(0L) }
    fun flush(finished: Boolean = false) {
        val it = items.getOrNull(index) ?: return
        val key = it.key ?: return
        val dur = player.duration.takeIf { d -> d > 0 } ?: 0L
        val w = WatchItem(
            key = key, kind = it.kind, title = it.title, subtitle = it.subtitle, image = it.image ?: it.logo, parent = it.parent,
            position = if (finished) dur else if (it.kind == "live") 0 else player.currentPosition, duration = dur,
        )
        if (it.kind != "live") History.update(w)
        if (watched > 0 || it.kind != "live") Cloud.progress(w, watched)
        watched = 0
    }
    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            delay(1000)
            if (player.isPlaying) watched++
            if (++n % 30 == 0) flush()
        }
    }

    fun showOverlay() { overlayTick++ }
    fun say(text: String) { toast = text }
    fun go(to: Int) {
        if (items.isEmpty()) return
        flush()
        val next = if (Settings.zapWrap.on) ((to % items.size) + items.size) % items.size else to.coerceIn(0, items.lastIndex)
        if (next == index) return
        index = next
        items[index].channelId?.let { Library.setLastChannel(it) }
    }
    fun close() {
        flush()
        Nav.play = null
    }
    fun seekBy(ms: Long) {
        val target = (player.currentPosition + ms).coerceIn(0, player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE)
        player.seekTo(target)
        position = target
        showOverlay()
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    error = null; retries = 0
                }
                if (state == Player.STATE_ENDED) {
                    if (!pb.live) {
                        flush(finished = true)
                        if (index < items.lastIndex && Settings.autoNext.on) index++ else Nav.play = null
                    } else {
                        player.seekToDefaultPosition(); player.prepare()
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) { tracksVersion++ }

            override fun onPlayerError(e: PlaybackException) {
                if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition(); player.prepare(); return
                }
                // Sommige providers geven op een .ts-adres eigenlijk HLS terug: dan het andere formaat proberen.
                val url = items[index].url
                if (Settings.hlsFallback.on && !triedHls && url.endsWith(".ts") && e.errorCode in PARSE_ERRORS) {
                    triedHls = true
                    player.setMediaItem(mediaItem(url.removeSuffix(".ts") + ".m3u8"))
                    player.prepare()
                    return
                }
                if (retries < Settings.retries.int) {
                    retries++
                    player.prepare()
                    if (pb.live) player.seekToDefaultPosition()
                } else {
                    error = "Dit kan nu niet worden afgespeeld (${e.errorCodeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' ')})"
                    buffering = false
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(index) {
        error = null
        retries = 0
        triedHls = false
        showOverlay()
        if (player.playbackState != Player.STATE_IDLE) {
            // Oude stream eerst helemaal dicht (verbinding én decoder): veel providers staan maar één
            // verbinding tegelijk toe, en sommige tv-chips bevriezen als de decoder hergebruikt wordt.
            player.stop()
            player.clearMediaItems()
            delay(if (pb.live) 250 else 50)
        }
        player.setMediaItem(mediaItem(items[index].url))
        player.prepare()
        if (index == pb.index && pb.startAt > 0) player.seekTo(pb.startAt)
        player.playWhenReady = true
    }

    // Waakhond voor live tv: staat het beeld te lang stil, dan zelf opnieuw verbinden.
    var reconnects by remember { mutableIntStateOf(0) }
    LaunchedEffect(index, reconnects) {
        if (!pb.live) return@LaunchedEffect
        delay(8000) // eerst rustig laten opstarten
        var last = -1L
        var stuck = 0
        while (true) {
            delay(1000)
            val pos = player.currentPosition
            val waiting = player.playWhenReady && error == null &&
                (player.playbackState == Player.STATE_BUFFERING || (player.playbackState == Player.STATE_READY && pos == last))
            last = pos
            stuck = if (waiting) stuck + 1 else 0
            if (stuck >= 5) {
                say("Verbinding opnieuw opgezet")
                player.stop()
                delay(300)
                player.setMediaItem(mediaItem(items[index].url))
                player.prepare()
                player.playWhenReady = true
                reconnects++
                return@LaunchedEffect
            }
        }
    }

    LaunchedEffect(overlayTick) {
        overlay = true
        val secs = Settings.infoTime.int
        if (secs == 0 && pb.live) return@LaunchedEffect
        delay(if (secs == 0) 4000L else secs * 1000L)
        overlay = !playing && !pb.live
    }
    LaunchedEffect(panel, panelTick) {
        if (panel) {
            delay(12_000); panel = false
        }
    }
    LaunchedEffect(menu, menuTick) {
        if (menu && pb.live) {
            delay(20_000); menu = false
        }
    }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(3000); toast = null
        }
    }
    // Positie bijhouden voor de voortgangsbalk van films/series.
    LaunchedEffect(pb.live) {
        if (pb.live) return@LaunchedEffect
        while (true) {
            position = player.currentPosition
            length = player.duration.coerceAtLeast(0)
            delay(500)
        }
    }

    // ---------- geluid en ondertitels ----------
    fun trackChoices(type: Int): List<Pair<String, () -> Unit>> {
        val out = ArrayList<Pair<String, () -> Unit>>()
        player.currentTracks.groups.filter { it.type == type }.forEach { g ->
            for (i in 0 until g.length) {
                val f = g.getTrackFormat(i)
                val name = f.label ?: f.language?.takeIf { it != "und" }?.let { java.util.Locale(it).getDisplayLanguage(java.util.Locale("nl")).replaceFirstChar { c -> c.uppercase() } } ?: "Spoor ${out.size + 1}"
                out += name to {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(type, false)
                        .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
                        .build()
                }
            }
        }
        return out
    }
    fun currentTrack(type: Int): String? {
        player.currentTracks.groups.filter { it.type == type }.forEach { g ->
            for (i in 0 until g.length) if (g.isTrackSelected(i)) {
                val f = g.getTrackFormat(i)
                return f.label ?: f.language?.takeIf { it != "und" }?.let { java.util.Locale(it).getDisplayLanguage(java.util.Locale("nl")).replaceFirstChar { c -> c.uppercase() } } ?: "Spoor ${i + 1}"
            }
        }
        return null
    }
    fun cycleAudio() {
        val choices = trackChoices(MC.TRACK_TYPE_AUDIO)
        if (choices.size < 2) { say("Er is maar één geluidsspoor"); return }
        val cur = choices.indexOfFirst { it.first == currentTrack(MC.TRACK_TYPE_AUDIO) }
        val next = choices[(cur + 1) % choices.size]
        next.second(); say("Geluid: ${next.first}")
    }
    fun cycleSubs() {
        val choices = trackChoices(MC.TRACK_TYPE_TEXT)
        if (choices.isEmpty()) { say("Geen ondertitels beschikbaar"); return }
        val off = player.trackSelectionParameters.disabledTrackTypes.contains(MC.TRACK_TYPE_TEXT) || currentTrack(MC.TRACK_TYPE_TEXT) == null
        val cur = if (off) -1 else choices.indexOfFirst { it.first == currentTrack(MC.TRACK_TYPE_TEXT) }
        if (cur == choices.lastIndex) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(MC.TRACK_TYPE_TEXT, true).build()
            say("Ondertitels uit")
        } else {
            val next = choices[cur + 1]
            next.second(); say("Ondertitels: ${next.first}")
        }
    }

    // ---------- dempen en alleen geluid (telefoon) ----------
    var muted by remember { mutableStateOf(false) }
    LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }
    var audioOnly by remember { mutableStateOf(false) }
    fun setAudioOnly(on: Boolean) {
        audioOnly = on
        // Zonder beeld hoeft de speler de video ook niet te verwerken.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(MC.TRACK_TYPE_VIDEO, on).build()
        if (on) { AudioOnly.start(context, item.title); say("Alleen geluid: je kunt het scherm uitzetten") } else AudioOnly.stop(context)
    }
    LaunchedEffect(item.title) { AudioOnly.update(context, item.title) }
    DisposableEffect(Unit) {
        AudioOnly.onStop = { Nav.play = null }
        onDispose { AudioOnly.onStop = null; AudioOnly.stop(context) }
    }

    // ---------- het pauzemenu ----------
    val nowProgram = rememberPrograms(item.epgId, 1).firstOrNull()?.takeIf { it.isLive() }
    @Suppress("UNUSED_EXPRESSION") tracksVersion
    val recording = channel?.let { Recordings.activeFor(it.url) }

    // ---------- stand bij een wedstrijd (alleen als dat aanstaat) ----------
    var matchTick by remember { mutableIntStateOf(0) }
    val matchOn by produceState<Pair<League, Match?>?>(null, item.title, nowProgram?.title, Settings.matchTable.value) {
        value = null
        if (!pb.live || !Settings.matchTable.on) return@produceState
        while (true) {
            value = Sport.matchOn(item.title, nowProgram, runCatching { Sport.todayCached() }.getOrDefault(emptyList()))
            delay(120_000)
        }
    }
    // Bij openen van de stand ook de wedstrijd zelf vers ophalen (stand en minuut).
    val liveMatch by produceState<Match?>(null, matchOn, matchTick) {
        value = matchOn?.second
        val m = matchOn?.second ?: return@produceState
        if (matchTick > 0) value = runCatching { Sport.today() }.getOrNull()
            ?.firstOrNull { it.league.id == m.league.id && it.home.name == m.home.name && it.away.name == m.away.name } ?: m
    }
    val showTable = menuPage == "table" || sheet == "table"
    val table by produceState<Sport.Table?>(null, matchOn?.first?.id, showTable) {
        value = null
        val league = matchOn?.first
        if (league != null && showTable) value = Sport.standings(league)
    }
    fun matchLine(m: Match) = "${m.home.short} ${m.home.score ?: "0"} - ${m.away.score ?: "0"} ${m.away.short}"
    fun matchState(m: Match) = when (m.state) { "pre" -> "aftrap ${clock(m.start)}"; "post" -> "afgelopen"; else -> m.detail }

    val entries: List<MenuEntry> = when (menuPage) {
        "table" -> buildList {
            add(MenuEntry("Terug", Icons.Filled.Close) { menuPage = "main"; menuIndex = 0 })
            liveMatch?.let { m -> add(MenuEntry(matchLine(m), Icons.Filled.PlayArrow, matchState(m)) {}) }
            val t = table
            when {
                t == null -> add(MenuEntry("Stand laden…", null) {})
                t.groups.isEmpty() -> add(MenuEntry("Geen stand", null, "bekertoernooi") {})
                else -> t.groups.forEach { (name, rows) ->
                    if (t.groups.size > 1) add(MenuEntry(name, null) {})
                    rows.forEach { r ->
                        add(MenuEntry("${r.rank}. ${r.team}", if (Sport.isTeam(r, liveMatch)) Icons.Filled.Star else null, "${r.points} pnt · ${r.played} gs") {})
                    }
                }
            }
        }
        "record" -> buildList {
            val now = System.currentTimeMillis()
            if (nowProgram != null) add(MenuEntry("Tot einde programma", Ic.Record, "tot ${clock(nowProgram.stop)}") {
                channel?.let { Recordings.schedule(nowProgram.title, it, now, nowProgram.stop + Settings.recordPost.int * 60_000L) }
                say("Opname gestart"); menu = false
            })
            listOf(30, 60, 120).forEach { m ->
                add(MenuEntry(if (m < 60) "$m minuten" else "${m / 60} uur", Ic.Record) {
                    channel?.let { Recordings.schedule(nowProgram?.title ?: it.name, it, now, now + m * 60_000L) }
                    say("Opname gestart"); menu = false
                })
            }
            add(MenuEntry("Terug", Icons.Filled.Close) { menuPage = "main"; menuIndex = 0 })
        }
        else -> buildList {
            if (pb.live) {
                add(MenuEntry("Kanalenlijst", Icons.Filled.List) { menu = false; panelIndex = index; panel = true; panelTick++ })
                matchOn?.let { (league, m) ->
                    add(MenuEntry("Stand ${league.name}", Icons.Filled.Star, m?.let { matchLine(it) }) {
                        matchTick++; menuPage = "table"; menuIndex = 0
                    })
                }
                if (Mobile) {
                    add(MenuEntry("Volgend kanaal", Ic.SkipNext) { go(index + 1) })
                    add(MenuEntry("Vorig kanaal", Ic.SkipPrev) { go(index - 1) })
                }
                val p = Library.active
                if (channel != null && channel.archiveDays > 0 && nowProgram != null && p?.type == SourceType.XTREAM) {
                    add(MenuEntry("Vanaf begin kijken", Ic.Restart, nowProgram.title) {
                        flush()
                        Nav.play = Playback(listOf(PlayItem(nowProgram.title, Xtream.catchupUrl(p, channel, nowProgram.start, nowProgram.stop),
                            channel.logo, subtitle = channel.name, key = "live:${channel.id}", kind = "live", image = channel.logo)), 0, live = false)
                    })
                }
                if (channel != null) {
                    if (recording != null) add(MenuEntry("Opname stoppen", Ic.Record, recording.title) {
                        Recordings.stop(recording); say("Opname gestopt"); menu = false
                    }) else add(MenuEntry("Opnemen", Ic.Record) {
                        if (Settings.recordDefault.value == "program" || nowProgram == null) { menuPage = "record"; menuIndex = 0 }
                        else {
                            val now = System.currentTimeMillis()
                            Recordings.schedule(nowProgram.title, channel, now, now + Settings.recordDefault.int * 60_000L)
                            say("Opname gestart"); menu = false
                        }
                    })
                    add(MenuEntry("Programmagids", Icons.Filled.DateRange) { close(); Nav.open(Overlay.Guide(channel)) })
                }
            } else {
                add(MenuEntry(if (playing) "Pauzeren" else "Doorgaan", if (playing) Ic.Pause else Icons.Filled.PlayArrow) {
                    if (player.isPlaying) player.pause() else { player.play(); if (!Mobile) menu = false }
                })
                if (Mobile) {
                    add(MenuEntry("${Settings.seekBack.int} sec terug", Ic.Rewind) { seekBy(-Settings.seekBack.int * 1000L) })
                    add(MenuEntry("${Settings.seekForward.int} sec vooruit", Ic.Forward) { seekBy(Settings.seekForward.int * 1000L) })
                }
                if (index < items.lastIndex) add(MenuEntry("Volgende aflevering", Ic.SkipNext, items[index + 1].title) { go(index + 1); menu = false })
                add(MenuEntry("Vanaf het begin", Ic.Restart) { player.seekTo(0); player.play(); menu = false })
            }
            add(MenuEntry("Geluid", Ic.Audio, currentTrack(MC.TRACK_TYPE_AUDIO) ?: "Standaard") { cycleAudio() })
            add(MenuEntry("Ondertitels", Ic.Subtitles,
                if (player.trackSelectionParameters.disabledTrackTypes.contains(MC.TRACK_TYPE_TEXT)) "Uit" else currentTrack(MC.TRACK_TYPE_TEXT) ?: "Uit") { cycleSubs() })
            add(MenuEntry("Beeld", Ic.Aspect, resizeModes.first { it.first == resize }.second) {
                resize = resizeModes[(resizeModes.indexOfFirst { it.first == resize } + 1) % resizeModes.size].first
            })
            add(MenuEntry("Stoppen met kijken", Icons.Filled.Close) { close() })
        }
    }
    LaunchedEffect(table, menuPage) {
        if (menuPage == "table" && table != null) {
            val i = entries.indexOfFirst { it.icon == Icons.Filled.Star }
            if (i > 0) { menuIndex = i; menuTick++ }
        }
    }
    fun openMenu() {
        menuPage = "main"; menuIndex = 0; menu = true; panel = false; menuTick++
    }
    val restartEntry = entries.firstOrNull { it.icon == Ic.Restart && pb.live }

    /** Opname-keuzes (voor het telefoonmenu). */
    fun recordOptions(): List<Pair<String, () -> Unit>> {
        val ch = channel ?: return emptyList()
        val now = System.currentTimeMillis()
        return buildList {
            if (nowProgram != null) add("Tot einde programma (${clock(nowProgram.stop)})" to {
                Recordings.schedule(nowProgram.title, ch, now, nowProgram.stop + Settings.recordPost.int * 60_000L); say("Opname gestart")
            })
            listOf(30, 60, 120).forEach { m ->
                add((if (m < 60) "$m minuten" else "${m / 60} uur") to {
                    Recordings.schedule(nowProgram?.title ?: ch.name, ch, now, now + m * 60_000L); say("Opname gestart")
                })
            }
        }
    }

    // ---------- afstandsbediening ----------
    val keys = rememberUpdatedState { e: KeyEvent ->
        val down = e.action == KeyEvent.ACTION_DOWN
        val up = e.action == KeyEvent.ACTION_UP
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                if (down) {
                    val isUp = e.keyCode == KeyEvent.KEYCODE_DPAD_UP || e.keyCode == KeyEvent.KEYCODE_CHANNEL_UP
                    when {
                        menu -> { menuIndex = (menuIndex + if (isUp) -1 else 1).coerceIn(0, entries.lastIndex); menuTick++ }
                        panel -> { panelIndex = (panelIndex + if (isUp) -1 else 1).coerceIn(0, items.lastIndex); panelTick++ }
                        pb.live -> {
                            val forward = if (Settings.zapDirection.value == "next") isUp else !isUp
                            go(index + if (forward) 1 else -1)
                        }
                        else -> showOverlay()
                    }
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                // Lang indrukken opent het andere van de twee (lijst of menu); kort indrukken pas bij loslaten.
                if (down && e.repeatCount == 0) okLong = false
                if (down && e.repeatCount > 0 && !okLong) {
                    okLong = true
                    if (!menu && !panel) {
                        if (!pb.live || Settings.okLive.value == "list") openMenu() else { panelIndex = index; panel = true; panelTick++ }
                    }
                }
                if (up && !e.isCanceled && !okLong) when {
                    menu -> entries.getOrNull(menuIndex)?.action?.invoke()
                    panel -> { panel = false; if (panelIndex != index) go(panelIndex) }
                    pb.live -> if (Settings.okLive.value == "list") { panelIndex = index; panel = true; panelTick++ } else openMenu()
                    else -> {
                        if (player.isPlaying) { player.pause(); openMenu() } else { player.play(); menu = false }
                        showOverlay()
                    }
                }
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (down && e.repeatCount == 0) {
                    if (player.isPlaying) player.pause() else player.play()
                    showOverlay()
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                if (down) {
                    val back = e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || e.keyCode == KeyEvent.KEYCODE_MEDIA_REWIND
                    when {
                        menu -> if (back) menu = false else entries.getOrNull(menuIndex)?.action?.invoke()
                        panel -> if (back) panel = false
                        pb.live -> showOverlay()
                        else -> {
                            val step = when {
                                e.repeatCount > 20 -> 120_000L
                                e.repeatCount > 5 -> 60_000L
                                back -> Settings.seekBack.int * 1000L
                                else -> Settings.seekForward.int * 1000L
                            }
                            seekBy(if (back) -step else step)
                        }
                    }
                }
                true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT -> { if (down) go(index + 1); true }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { if (down) go(index - 1); true }
            KeyEvent.KEYCODE_MEDIA_RECORD -> { if (down && pb.live) { openMenu(); menuPage = "record" }; true }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_GUIDE -> { if (down) { if (menu) menu = false else openMenu() }; true }
            else -> false // volume, home e.d. gewoon doorlaten
        }
    }
    // Terug komt op nieuwe Android-versies niet als toets binnen, maar via de back-dispatcher.
    BackHandler {
        when {
            sheet != null -> sheet = null
            menu && menuPage != "main" -> { menuPage = "main"; menuIndex = 0 }
            menu -> { menu = false; if (!pb.live && !player.isPlaying) player.play() }
            panel -> panel = false
            overlay && pb.live && !Mobile -> overlay = false
            else -> close()
        }
    }
    DisposableEffect(Unit) {
        Nav.playerKeys = { keys.value(it) }
        onDispose { Nav.playerKeys = null }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    when {
                        panel -> panel = false
                        Mobile && sheet != null -> sheet = null
                        Mobile -> { controls = !controls; controlsTick++ }
                        menu -> menu = false
                        else -> { openMenu(); showOverlay() }
                    }
                })
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    useController = false
                    keepScreenOn = true
                    isFocusable = false
                    isFocusableInTouchMode = false
                    isClickable = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    subtitleView?.apply {
                        setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * Settings.subSize.float)
                        setStyle(
                            CaptionStyleCompat(
                                android.graphics.Color.WHITE,
                                if (Settings.subBackground.on) 0xAA000000.toInt() else android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT,
                                if (Settings.subBackground.on) CaptionStyleCompat.EDGE_TYPE_NONE else CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                android.graphics.Color.BLACK, null,
                            ),
                        )
                    }
                    this.player = player
                }
            },
            update = { it.resizeMode = resizeMode(resize); it.keepScreenOn = !audioOnly },
            modifier = Modifier.fillMaxSize(),
        )

        if (audioOnly) Column(
            Modifier.fillMaxSize().background(Color.Black).padding(bottom = 130.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.Headphones, C.accent, 22.dp)
                Spacer(Modifier.width(10.dp))
                T("Alleen geluid", size = 18.sp, weight = FontWeight.Bold)
            }
            T("Speelt door als je het scherm uitzet", size = 14.sp, color = C.dim)
        }
        // Bij een film staat de afspeelknop in het midden; daar draait hij omheen.
        if (buffering && error == null) Spinner(Modifier.align(Alignment.Center), if (Mobile && !pb.live) 96.dp else 64.dp)
        error?.let { Kijkfout(it, if (pb.live) "Kies een ander kanaal of druk op Terug" else "Druk op Terug", item, Modifier.align(Alignment.Center)) }
        // Op de telefoon staat dit in de balk zolang de bediening in beeld is.
        if (recording != null && !(Mobile && (controls || sheet != null))) Kijkmelding("Opname bezig", Modifier.align(Alignment.TopEnd), Ic.Record, C.live)

        if (Mobile) {
            MobileControls(
                visible = controls && !panel && sheet == null,
                item = item, number = index + 1, live = pb.live, playing = playing, position = position, length = length,
                recording = recording != null,
                onTable = if (matchOn != null) ({ matchTick++; sheet = "table" }) else null,
                muted = muted, casting = castOn(),
                onCast = if (castAvailable()) ({
                    // De lijst en waar je bent naar de Chromecast; daar verder kijken.
                    val list = pb.items.mapIndexed { i, it ->
                        CastItem(it.url, it.title, it.subtitle, it.image ?: it.logo, pb.live, if (i == index && !pb.live) player.currentPosition else 0)
                    }
                    flush()
                    CastUi.choose(list, index)
                }) else null,
                onClose = { close() },
                onChannels = { controls = false; panelIndex = index; panel = true; panelTick++ },
                onMute = { muted = !muted; say(if (muted) "Geluid uit" else "Geluid aan") },
                onMore = { sheet = "more" },
                onPrev = { if (pb.live) go(index - 1) else seekBy(-Settings.seekBack.int * 1000L) },
                onNext = { if (pb.live) go(index + 1) else seekBy(Settings.seekForward.int * 1000L) },
                onPlayPause = { if (player.isPlaying) player.pause() else player.play() },
                onSeek = { f -> if (length > 0) { player.seekTo((length * f).toLong()); position = (length * f).toLong() } },
                onTouch = { controlsTick++ },
            )
            // Bij het dichtschuiven blijft de laatste lijst nog even staan.
            var laatste by remember { mutableStateOf("more") }
            LaunchedEffect(sheet) { sheet?.let { laatste = it } }
            AnimatedVisibility(sheet != null, Modifier.align(Alignment.CenterEnd), enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut()) {
                val which = sheet ?: laatste
                val options: List<MenuEntry> = when (which) {
                    "audio" -> trackChoices(MC.TRACK_TYPE_AUDIO).map { (name, act) -> MenuEntry(name, null, gekozen = name == currentTrack(MC.TRACK_TYPE_AUDIO), action = act) }
                    "subs" -> {
                        val off = player.trackSelectionParameters.disabledTrackTypes.contains(MC.TRACK_TYPE_TEXT)
                        listOf(MenuEntry("Uit", null, gekozen = off) {
                            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(MC.TRACK_TYPE_TEXT, true).build()
                        }) + trackChoices(MC.TRACK_TYPE_TEXT).map { (name, act) -> MenuEntry(name, null, gekozen = !off && name == currentTrack(MC.TRACK_TYPE_TEXT), action = act) }
                    }
                    "more" -> buildList {
                        if (pb.live) add(MenuEntry(if (recording != null) "Opname" else "Opnemen", Ic.Record, if (recording != null) "bezig" else null) { sheet = "record" })
                        if (restartEntry != null) add(MenuEntry("Vanaf het begin", Ic.Restart, restartEntry.value) { restartEntry.action() })
                        add(MenuEntry("Geluidsspoor", Ic.Audio, currentTrack(MC.TRACK_TYPE_AUDIO) ?: "Standaard") { sheet = "audio" })
                        add(MenuEntry("Ondertitels", Ic.Subtitles,
                            if (player.trackSelectionParameters.disabledTrackTypes.contains(MC.TRACK_TYPE_TEXT)) "Uit" else currentTrack(MC.TRACK_TYPE_TEXT) ?: "Uit") { sheet = "subs" })
                        add(MenuEntry("Beeld", Ic.Aspect, resizeModes.first { it.first == resize }.second) {
                            resize = resizeModes[(resizeModes.indexOfFirst { it.first == resize } + 1) % resizeModes.size].first
                        })
                        add(MenuEntry("Alleen geluid", Ic.Headphones, if (audioOnly) null else "ook met scherm uit", gekozen = audioOnly) { setAudioOnly(!audioOnly) })
                    }
                    "table" -> buildList {
                        liveMatch?.let { m -> add(MenuEntry(matchLine(m), Ic.Ball, matchState(m)) {}) }
                        val t = table
                        if (t == null) add(MenuEntry("Stand laden…", null) {})
                        else t.groups.forEach { (name, rows) ->
                            if (t.groups.size > 1) add(MenuEntry(name, null) {})
                            rows.forEach { r -> add(MenuEntry("${r.rank}. ${r.team}", if (Sport.isTeam(r, liveMatch)) Icons.Filled.Star else null, "${r.points} pnt · ${r.played} gs") {}) }
                        }
                    }
                    else -> if (recording != null) listOf(MenuEntry("Opname stoppen", Ic.Record, recording.title) { Recordings.stop(recording); say("Opname gestopt") })
                    else recordOptions().map { (label, act) -> MenuEntry(label, Ic.Record, action = act) }
                }
                Keuzepaneel(
                    when (which) { "audio" -> "Geluid"; "subs" -> "Ondertitels"; "more" -> "Meer"; "table" -> "Stand ${matchOn?.first?.name ?: ""}"; else -> if (recording != null) "Opname" else "Opnemen" },
                    options.map { e -> MenuEntry(e.label, e.icon, e.value, e.gekozen) {
                        val before = sheet; e.action(); if (sheet == before && which != "table" && e.icon != Ic.Aspect) sheet = null
                    } },
                    item, Modifier,
                    leeg = when (which) { "audio" -> "Er is maar één geluidsspoor"; "table" -> "Geen stand (bekertoernooi)"; else -> "Niets te kiezen" },
                    sluit = { sheet = null },
                )
            }
        } else {
            AnimatedVisibility((overlay || menu) && !panel, enter = fadeIn(), exit = fadeOut()) {
                TvInfo(item, index + 1, pb.live, playing, position, length, menu)
            }
            AnimatedVisibility(
                menu,
                Modifier.align(Alignment.CenterEnd),
                enter = slideInHorizontally { it } + fadeIn(),
                exit = slideOutHorizontally { it } + fadeOut(),
            ) {
                Keuzepaneel(when {
                    menuPage == "record" -> "Opnemen"
                    menuPage == "table" -> "Stand ${matchOn?.first?.name ?: ""}"
                    pb.live -> item.title
                    else -> "Gepauzeerd"
                }, entries, item, Modifier, menuIndex)
            }
        }

        AnimatedVisibility(
            panel,
            Modifier.align(Alignment.CenterStart),
            enter = slideInHorizontally { -it } + fadeIn(),
            exit = slideOutHorizontally { -it } + fadeOut(),
        ) { ChannelPanel(items, index, panelIndex, Modifier, if (Mobile) ({ panel = false }) else null) { panel = false; if (it != index) go(it) } }

        if (Settings.techInfo.on) TechInfo(player, Modifier.align(Alignment.TopStart).padding(16.dp))

        toast?.let { Kijkmelding(it, Modifier.align(Alignment.TopCenter).padding(top = if (Mobile && controls) 64.dp else 0.dp)) }
    }
}

/** Technische info voor wie wil weten wat er gebeurt (aan te zetten in Geavanceerd). */
@OptIn(UnstableApi::class)
@Composable
private fun TechInfo(player: ExoPlayer, modifier: Modifier) {
    val text by produceState("") {
        while (true) {
            val v = player.videoFormat
            val a = player.audioFormat
            val state = when (player.playbackState) {
                Player.STATE_BUFFERING -> "laden"; Player.STATE_READY -> if (player.isPlaying) "speelt" else "klaar"
                Player.STATE_ENDED -> "einde"; else -> "stil"
            }
            val counters = player.videoDecoderCounters
            value = buildString {
                append("Status: $state · buffer ${(player.totalBufferedDuration / 100) / 10.0} s\n")
                if (v != null) append("Beeld: ${v.sampleMimeType?.substringAfter('/')} ${v.width}x${v.height} ${if (v.frameRate > 0) "%.0f fps".format(v.frameRate) else ""}\n")
                if (a != null) append("Geluid: ${a.sampleMimeType?.substringAfter('/')} ${a.channelCount} kan. ${a.sampleRate} Hz\n")
                if (counters != null) append("Frames: ${counters.renderedOutputBufferCount} getoond · ${counters.droppedBufferCount} overgeslagen")
            }
            delay(1000)
        }
    }
    T(text, modifier.background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(10.dp)).padding(12.dp), size = 13.sp, maxLines = 5)
}

@OptIn(UnstableApi::class)
private fun castAvailable() = Cast.available

@OptIn(UnstableApi::class)
private fun castOn() = Cast.device != null
