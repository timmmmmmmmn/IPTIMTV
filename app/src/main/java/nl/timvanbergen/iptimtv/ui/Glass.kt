package nl.timvanbergen.iptimtv.ui

import android.content.res.Resources
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderNode
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.timvanbergen.iptimtv.data.Settings
import nl.timvanbergen.iptimtv.glass.GlassMenu
import nl.timvanbergen.iptimtv.glass.motion.GlassJelly
import nl.timvanbergen.iptimtv.glass.records.GlassMenuItemRecord
import nl.timvanbergen.iptimtv.glass.records.GlassMenuConfigRecord
import nl.timvanbergen.iptimtv.glass.records.GlassTriggerConfigRecord
import nl.timvanbergen.iptimtv.glass.render.GlassRenderer
import nl.timvanbergen.iptimtv.glass.render.GlassSurfaceState
import kotlin.math.hypot

/** Echt glas kan vanaf Android 13; daaronder en met de instelling uit blijft alles gewoon. */
val GlassOn: Boolean
    @Composable get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && Settings.glass.on

/** Wat er achter het glas ligt: de opname van een stuk scherm. */
class GlassBackdrop {
    internal var node: Any? = null
    internal var width = 0
    internal var height = 0
    internal var origin = Offset.Zero
}

/** Het scherm achter de navigatiebalk. */
val LocalGlass = compositionLocalOf<GlassBackdrop?> { null }

@Composable
fun rememberGlassBackdrop(): GlassBackdrop? {
    val on = GlassOn
    return remember(on) { if (on) GlassBackdrop() else null }
}

/** Neemt deze inhoud op, zodat de balk die er als broertje overheen ligt er doorheen kan kijken. */
fun Modifier.glassSource(backdrop: GlassBackdrop?): Modifier {
    if (backdrop == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    return onGloballyPositioned { backdrop.origin = it.positionInRoot() }.drawWithContent {
        val target = drawContext.canvas.nativeCanvas
        if (!target.isHardwareAccelerated || size.minDimension <= 0f) {
            drawContent()
            return@drawWithContent
        }
        val node = backdrop.node as? RenderNode ?: RenderNode("IPTIMTV.backdrop").also { backdrop.node = it }
        val w = size.width.toInt()
        val h = size.height.toInt()
        node.setPosition(0, 0, w, h)
        backdrop.width = w
        backdrop.height = h
        val recording = node.beginRecording(w, h)
        draw(this, layoutDirection, Canvas(recording), size) { this@drawWithContent.drawContent() }
        node.endRecording()
        target.drawRenderNode(node)
    }
}

private var pipelinesWarmed = false

/**
 * Een stuk glas met inhoud erop. [panel] is voor dialogen (meer waas en tint, goed leesbaar),
 * anders een lichte bedieningslaag. [interactive] laat hem meebewegen en oplichten onder je vinger.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    radius: Dp = 22.dp,
    panel: Boolean = true,
    tint: Color? = null,
    tintOpacity: Float? = null,
    blur: Float? = null,
    interactive: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val backdrop = LocalGlass
    val current = backdrop.current
    val shape = RoundedCornerShape(radius)
    if (current == null || !GlassOn || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Box(modifier.background((tint ?: C.panel).copy(alpha = 0.97f), shape).glassRim(shape), content = content)
        return
    }
    RealGlass(modifier, current, radius, panel, tint, tintOpacity, blur, interactive, content)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun RealGlass(
    modifier: Modifier,
    backdrop: GlassBackdrop,
    radius: Dp,
    panel: Boolean,
    tint: Color?,
    tintOpacity: Float?,
    blur: Float?,
    interactive: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current.density
    val renderer = remember(density) { GlassRenderer(density, density * 4f) }
    DisposableEffect(renderer) { onDispose { renderer.release() } }
    val state = remember { GlassSurfaceState() }
    val jelly = remember { GlassJelly() }
    val limits = remember { Rect() }
    val rect = remember { RectF() }
    var position by remember { mutableStateOf(Offset.Zero) }
    var frame by remember { mutableIntStateOf(0) }
    var pressTick by remember { mutableIntStateOf(0) }
    val cornerPx = radius.value * density
    val toColor = { c: Color -> android.graphics.Color.valueOf(c.toArgb()) }
    remember(tint, tintOpacity, blur, panel) {
        val color = tint?.let(toColor)
        state.config = GlassMenuConfigRecord(blur = blur ?: 16f, tintColor = color, tintOpacity = tintOpacity)
        state.trigger = GlassTriggerConfigRecord(blur = blur ?: 1f, tintColor = color, tintOpacity = tintOpacity)
    }
    LaunchedEffect(pressTick) {
        if (pressTick == 0) return@LaunchedEffect
        var last = 0L
        while (true) {
            val now = withFrameNanos { it }
            if (last != 0L) jelly.advance((now - last) / 1_000_000_000f)
            last = now
            frame++
            if (jelly.isSettled) break
        }
    }
    Box(
        modifier
            .onGloballyPositioned { position = it.positionInRoot() }
            .then(
                if (interactive) Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        jelly.down(down.position.x, down.position.y)
                        pressTick++
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            jelly.move(change.position.x, change.position.y)
                        }
                        jelly.release()
                        pressTick++
                    }
                } else Modifier
            )
            .drawBehind {
                frame // opnieuw tekenen zolang hij beweegt
                val node = backdrop.node as? RenderNode
                val canvas = drawContext.canvas.nativeCanvas
                if (node == null || !canvas.isHardwareAccelerated || backdrop.width == 0) return@drawBehind
                val x = position.x - backdrop.origin.x
                val y = position.y - backdrop.origin.y
                rect.set(x, y, x + size.width, y + size.height)
                state.incoming.set(rect)
                state.captureBounds.set(rect)
                state.captureBounds.inset(-16f * density, -16f * density)
                state.lockedFieldStep = 0f
                if (interactive) jelly.deformControl(state.incoming, density, 1f)
                state.radiusX = minOf(cornerPx, state.incoming.width() / 2f, state.incoming.height() / 2f)
                state.radiusY = state.radiusX
                state.hasSource = false
                state.smoothing = 0f
                state.lensHeight = 0f
                state.lensAmount = 0f
                state.materialProgress = if (panel) 1f else 0f
                state.surfaceOpacity = 1f
                state.dark = true
                val glow = jelly.glowValue
                state.pressX = rect.left + jelly.lightPositionX
                state.pressY = rect.top + jelly.lightPositionY
                state.pressRadius = 60f * density
                state.poolGain = .07f * glow
                state.pressLift = .055f * glow
                state.rimLift = .3f * glow
                limits.set(0, 0, backdrop.width, backdrop.height)
                val save = canvas.save()
                canvas.translate(-x, -y)
                renderer.prepare(state)
                renderer.drawGlass(canvas, node, state, limits)
                if (!pipelinesWarmed) {
                    pipelinesWarmed = true
                    renderer.warmPipelines(canvas)
                }
                canvas.restoreToCount(save)
            },
        content = content,
    )
}

/** Het lichtrandje van de navigatiebalk. */
fun Modifier.glassRim(shape: Shape): Modifier =
    border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.3f), Color.White.copy(alpha = 0.05f))), shape)

/** Waar een menu vandaan groeit op de tv: het element dat nu is aangewezen. */
internal var focusedCoordinates: androidx.compose.ui.layout.LayoutCoordinates? = null

/** Het echte glazen menu (Android 13+): groeit uit de plek waar je drukte, of uit wat je aanwijst. */
object GlassMenus {
    private var menu: Any? = null
    private var x = 0f
    private var y = 0f

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun attach(root: ViewGroup) {
        val metrics = root.resources.displayMetrics
        // Tv: zelfde verhouding als de rest van de app, en iets groter om van de bank te lezen.
        menu = if (Mobile) GlassMenu(root) else GlassMenu(root, metrics.widthPixels / 1440f * 1.3f)
    }

    fun press(rawX: Float, rawY: Float) {
        x = rawX
        y = rawY
    }

    fun show(items: List<GlassMenuItemRecord>, onClosed: () -> Unit = {}, onSelect: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val glass = menu as? GlassMenu ?: return
        val metrics = Resources.getSystem().displayMetrics
        val half = 22f * metrics.density
        val focused = focusedCoordinates?.takeIf { !Mobile && it.isAttached }?.boundsInWindow()
        // Op de tv zonder aangewezen element (terug uit een ander scherm): vanuit het midden.
        val centerX = if (Mobile) x else metrics.widthPixels / 2f
        val centerY = if (Mobile) y else metrics.heightPixels / 2f
        val from = if (focused != null) RectF(focused.left, focused.top, focused.right, focused.bottom)
        else RectF(centerX - half, centerY - half, centerX + half, centerY + half)
        glass.show(from, items, keys = !Mobile, onClosed = onClosed, onSelect = onSelect)
    }

    fun refresh(items: List<GlassMenuItemRecord>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) (menu as? GlassMenu)?.refresh(items)
    }

    fun dismiss() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) (menu as? GlassMenu)?.dismiss()
    }
}

/** Een regel in een keuzemenu. */
class MenuChoice(val text: String, val icon: ImageVector? = null, val keepOpen: Boolean = false, val run: () -> Unit)

/** De vorm van een icoon, zodat het glazen menu dezelfde iconen tekent als de rest van de app. */
private fun ImageVector.toAndroidPath(): android.graphics.Path {
    val out = androidx.compose.ui.graphics.Path()
    fun visit(group: VectorGroup) {
        for (node in group) {
            when (node) {
                is VectorPath -> out.addPath(node.pathData.toPath())
                is VectorGroup -> visit(node)
            }
        }
    }
    visit(root)
    return out.asAndroidPath()
}

/** Tekst over een paar regels verdelen; een menukop blijft anders op één regel staan. */
private fun wrapLines(text: String, width: Int = 46, lines: Int = 3): List<String> {
    val out = mutableListOf<String>()
    var line = ""
    for (word in text.split(' ')) {
        if (line.isNotEmpty() && line.length + word.length + 1 > width) {
            out += line
            line = word
            if (out.size == lines) return out.apply { this[lastIndex] = "${this[lastIndex]}…" }
        } else line = if (line.isEmpty()) word else "$line $word"
    }
    if (line.isNotEmpty()) out += line
    return out
}

/** Een menu met keuzes: van glas waar dat kan, anders het gewone kader midden in beeld. */
@Composable
fun ChoiceMenu(title: String, info: List<String> = emptyList(), choices: List<MenuChoice>) {
    if (!GlassOn) {
        val focus = rememberInitialFocus()
        DialogFrame(title) {
            info.forEach { T(it, color = C.dim, maxLines = 6) }
            choices.forEachIndexed { i, c ->
                MenuItem(c.text, c.icon, if (i == 0) Modifier.focusRequester(focus) else Modifier, c.run)
            }
        }
        return
    }
    val current by rememberUpdatedState(choices)
    val rows = (listOf(title) + info).flatMap { wrapLines(it) }.map { GlassMenuItemRecord(heading = true, title = it) } +
        choices.mapIndexed { i, c -> GlassMenuItemRecord(id = "$i", title = c.text, iconShape = c.icon?.toAndroidPath(), keepOpen = c.keepOpen) }
    var finished by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(rows.map { it.title }) {
        if (shown) {
            GlassMenus.refresh(rows)
            return@LaunchedEffect
        }
        shown = true
        GlassMenus.show(rows, onClosed = {
            if (!finished) {
                finished = true
                Nav.close()
            }
        }) { id ->
            val choice = current.getOrNull(id.toIntOrNull() ?: -1) ?: return@show
            if (!choice.keepOpen) finished = true
            choice.run()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (!finished) {
                finished = true
                GlassMenus.dismiss()
            }
        }
    }
}

/** Bij een tik op alles wat reageert een korte trilling; scrollen en vegen tellen niet mee. */
fun Modifier.tapHaptics(): Modifier = composed {
    val view = LocalView.current
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            val slop = viewConfiguration.touchSlop
            var moved = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (hypot(change.position.x - down.position.x, change.position.y - down.position.y) > slop) moved = true
                if (!change.pressed) {
                    if (!moved && change.isConsumed) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    break
                }
            }
        }
    }
}
