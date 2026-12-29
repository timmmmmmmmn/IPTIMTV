package nl.timvanbergen.iptimtv.ui.phone

import android.graphics.BlurMaskFilter
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import nl.timvanbergen.iptimtv.ui.C
import nl.timvanbergen.iptimtv.ui.Ic
import nl.timvanbergen.iptimtv.ui.Nav
import nl.timvanbergen.iptimtv.ui.Tab
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private class Dest(val tab: Tab, val label: String, val icon: ImageVector)

private val dests = listOf(
    Dest(Tab.HOME, "Start", Icons.Filled.Home),
    Dest(Tab.LIVE, "Live TV", Ic.Tv),
    Dest(Tab.SPORT, "Sport", Ic.Ball),
    Dest(Tab.MOVIES, "Films", Ic.Movie),
)

/** Een veer op duur (seconden) en doorveren (0 = niet). */
internal fun <T> veer(duur: Float, bounce: Float) =
    spring<T>(dampingRatio = 1f - bounce, stiffness = (2f * Math.PI.toFloat() / duur).let { it * it })

/**
 * De zwevende balk uit Dartscheme (zoals in Agenda en Notities): een doorschijnende pil met een
 * lens die naar het gekozen tabblad schuift, en zoeken in een losse ronde knop rechts.
 */
@Composable
internal fun PhoneNavBar(modifier: Modifier = Modifier) {
    val i = dests.indexOfFirst { Nav.tab == it.tab || (it.tab == Tab.MOVIES && Nav.tab == Tab.SERIES) }
    BoxWithConstraints(modifier.widthIn(max = 460.dp).fillMaxWidth().height(64.dp)) {
        val pil = maxWidth - 64.dp - 12.dp
        val vak = (pil - 8.dp) / dests.size
        Box(Modifier.width(pil).height(64.dp).glasplaat()) {
            val x by animateDpAsState(4.dp + vak * i.coerceAtLeast(0), veer(.42f, .3f), label = "lens")
            if (i >= 0) Box(
                Modifier.offset { IntOffset(x.roundToPx(), 4.dp.roundToPx()) }.size(vak, 56.dp)
                    .background(Color.White.copy(alpha = .12f), CircleShape)
            )
            dests.forEachIndexed { n, d ->
                Knop(d.icon, d.label, n == i, Modifier.offset(x = 4.dp + vak * n).size(vak, 64.dp)) { Nav.tab = d.tab }
            }
        }
        Knop(Icons.Filled.Search, "Zoeken", Nav.tab == Tab.SEARCH, Modifier.align(Alignment.CenterEnd).size(64.dp).glasplaat(), tekst = false) { Nav.tab = Tab.SEARCH }
    }
}

@Composable
private fun Knop(icoon: ImageVector, label: String, gekozen: Boolean, modifier: Modifier, tekst: Boolean = true, klik: () -> Unit) {
    val bron = remember { MutableInteractionSource() }
    val ingedrukt by bron.collectIsPressedAsState()
    val schaal by animateFloatAsState(if (ingedrukt) .85f else if (gekozen) 1.08f else 1f, veer(.42f, .45f), label = "tab")
    val view = LocalView.current
    val kleur = if (gekozen) MaterialTheme.colorScheme.primary else C.text
    Column(
        modifier.selectable(gekozen, bron, null, role = Role.Tab) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); klik() },
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icoon, if (tekst) null else label, Modifier.size(if (tekst) 24.dp else 26.dp).graphicsLayer { scaleX = schaal; scaleY = schaal }, tint = kleur)
        // De hoogte van de balk staat vast, dus de letters groeien niet mee met de systeemgrootte.
        val maat = with(LocalDensity.current) { 12.dp.toSp() }
        if (tekst) Text(label, color = kleur, fontSize = maat, lineHeight = maat * 1.3f, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Schaduw, vulling, een rand die van linksboven licht vangt en glans op de bovenrand. */
internal fun Modifier.glasplaat() = drawBehind {
    val r = size.height / 2
    drawIntoCanvas { canvas ->
        val verf = Paint().asFrameworkPaint().apply {
            isAntiAlias = true
            color = Color.Black.copy(alpha = .55f).toArgb()
            maskFilter = BlurMaskFilter(26.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
        }
        val dy = 10.dp.toPx()
        canvas.nativeCanvas.drawRoundRect(0f, dy, size.width, size.height + dy, r, r, verf)
    }
    drawRoundRect(C.surface.copy(alpha = .86f), cornerRadius = CornerRadius(r, r))
    val a = Math.toRadians(170.0)
    val richting = Offset(sin(a).toFloat(), -cos(a).toFloat())
    val lengte = (abs(size.width * richting.x) + abs(size.height * richting.y)) / 2
    val midden = Offset(size.width / 2, size.height / 2)
    val rand = 1.dp.toPx()
    drawRoundRect(
        Brush.linearGradient(
            0f to Color.White.copy(alpha = .30f), .45f to Color.White.copy(alpha = .06f), 1f to Color.White.copy(alpha = .16f),
            start = midden - richting * lengte, end = midden + richting * lengte,
        ),
        topLeft = Offset(rand / 2, rand / 2),
        size = Size(size.width - rand, size.height - rand),
        cornerRadius = CornerRadius(r - rand / 2, r - rand / 2),
        style = Stroke(rand),
    )
    val links = size.height * .4f
    drawRect(
        Brush.horizontalGradient(
            0f to Color.White.copy(alpha = 0f), .5f to Color.White.copy(alpha = .35f), 1f to Color.White.copy(alpha = 0f),
            startX = links, endX = size.width - links,
        ),
        topLeft = Offset(links, rand), size = Size(size.width - links * 2, rand),
    )
}
