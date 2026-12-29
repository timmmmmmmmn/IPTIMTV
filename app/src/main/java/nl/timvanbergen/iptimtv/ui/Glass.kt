package nl.timvanbergen.iptimtv.ui

import android.content.res.Resources
import android.graphics.RectF
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import androidx.annotation.RequiresApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import nl.timvanbergen.iptimtv.data.Settings
import nl.timvanbergen.iptimtv.glass.GlassMenu
import nl.timvanbergen.iptimtv.glass.records.GlassMenuItemRecord
import kotlin.math.hypot

/** Echt glas kan vanaf Android 13; daaronder en met de instelling uit blijft alles gewoon. */
val GlassOn: Boolean
    @Composable get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && Settings.glass.on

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
