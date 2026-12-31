package nl.timvanbergen.iptimtv.ui

import android.content.pm.PackageManager
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Laat wat er wegscrolt vervagen in plaats van het af te kappen: naar de rand toe steeds waziger en doorzichtiger.
 * Alleen aan de kant waar nog meer staat; helemaal bovenaan of onderaan blijft alles scherp.
 * Hoort vóór `verticalScroll` te staan. Wazig kan vanaf Android 13; daaronder, en op de tv (te zwaar voor veel kastjes), lost de inhoud alleen op.
 */
@Composable
fun Modifier.vervaag(stand: ScrollableState, boven: Dp = 36.dp, onder: Dp = 36.dp): Modifier {
    // Alleen een echte tv houdt de gekozen rij weg van de randen; anders zou juist die vervagen.
    val context = LocalContext.current
    val kan = Mobile || remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) }
    // Staat een lijst stil met een rij precies bovenaan, dan is er niets half weg en blijft die rij scherp.
    val netjes = stand is LazyListState && !stand.isScrollInProgress && stand.firstVisibleItemScrollOffset == 0
    val b = animateFloatAsState(if (stand.canScrollBackward && !netjes) 1f else 0f, tween(200), label = "vervaag boven")
    // Op de tv staat er een rand om wat je gekozen hebt; de laatste rij blijft daarom scherp zodra hij helemaal in beeld is.
    val uit by remember(stand) { derivedStateOf { !Mobile && stand is LazyListState && stand.laatsteInBeeld } }
    val o = animateFloatAsState(if (stand.canScrollForward && !uit) 1f else 0f, tween(200), label = "vervaag onder")
    if (!kan) return this
    if (Mobile && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val waas = remember { Waas() }
        return graphicsLayer {
            renderEffect = if (b.value + o.value < .01f || size.height < 1f) null
            else waas.effect(size, minOf(boven.toPx(), size.height / 3), minOf(onder.toPx(), size.height / 3), b.value, o.value, 9.dp.toPx())
        }
    }
    return graphicsLayer { compositingStrategy = if (b.value + o.value < .01f) CompositingStrategy.Auto else CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val hb = minOf(boven.toPx(), size.height / 3)
            val ho = minOf(onder.toPx(), size.height / 3)
            if (b.value > .01f) drawRect(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 1f - b.value), Color.Black), 0f, hb), Offset.Zero, Size(size.width, hb), blendMode = BlendMode.DstIn,
            )
            if (o.value > .01f) drawRect(
                Brush.verticalGradient(listOf(Color.Black, Color.Black.copy(alpha = 1f - o.value)), size.height - ho, size.height),
                Offset(0f, size.height - ho), Size(size.width, ho), blendMode = BlendMode.DstIn,
            )
        }
}

private val LazyListState.laatsteInBeeld
    get() = layoutInfo.let { i -> i.visibleItemsInfo.lastOrNull()?.let { it.index == i.totalItemsCount - 1 && it.offset + it.size <= i.viewportEndOffset } ?: true }

/** Een blur waarvan de straal naar de rand toe groeit: eerst opzij, dan omhoog en omlaag, en daarna oplossen. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class Waas {
    private val opzij = RuntimeShader(WAAS)
    private val recht = RuntimeShader(WAAS)

    fun effect(maat: Size, boven: Float, onder: Float, sterkteBoven: Float, sterkteOnder: Float, straal: Float): androidx.compose.ui.graphics.RenderEffect {
        for (s in listOf(opzij, recht)) {
            s.setFloatUniform("maat", maat.width, maat.height)
            s.setFloatUniform("zone", maxOf(1f, boven), maxOf(1f, onder))
            s.setFloatUniform("sterkte", sterkteBoven, sterkteOnder)
            s.setFloatUniform("straal", straal)
        }
        opzij.setFloatUniform("richting", 1f, 0f)
        recht.setFloatUniform("richting", 0f, 1f)
        opzij.setFloatUniform("oplossen", 0f)
        recht.setFloatUniform("oplossen", 1f)
        return RenderEffect.createChainEffect(
            RenderEffect.createRuntimeShaderEffect(recht, "inhoud"), RenderEffect.createRuntimeShaderEffect(opzij, "inhoud"),
        ).asComposeRenderEffect()
    }
}

private const val WAAS = """
uniform shader inhoud;
uniform float2 maat;
uniform float2 zone;
uniform float2 sterkte;
uniform float2 richting;
uniform float straal;
uniform float oplossen;

half4 main(float2 p) {
    // Het effect tekent ook buiten de lijst; zonder deze regel rekt de buitenste rij daar uit tot strepen.
    if (p.x < 0.0 || p.y < 0.0 || p.x > maat.x || p.y > maat.y) return half4(0.0);
    float t = max(sterkte.x * clamp(1.0 - p.y / zone.x, 0.0, 1.0), sterkte.y * clamp(1.0 - (maat.y - p.y) / zone.y, 0.0, 1.0));
    if (t < 0.002) return inhoud.eval(p);
    float r = straal * t;
    half4 som = half4(0.0);
    float gewicht = 0.0;
    for (int i = -8; i <= 8; i++) {
        float x = float(i) / 8.0;
        float g = exp(-3.0 * x * x);
        som += inhoud.eval(clamp(p + richting * x * r * 1.6, float2(0.5), maat - 0.5)) * half(g);
        gewicht += g;
    }
    som /= half(gewicht);
    return som * half(1.0 - oplossen * smoothstep(0.25, 1.0, t));
}
"""

/** Op de telefoon loopt de vervaging tot en met de ruimte die voor de onderbalk vrij blijft. */
@Composable
private fun onderrand(ruimte: PaddingValues) = if (Mobile) ruimte.calculateBottomPadding().coerceIn(28.dp, 160.dp) else 44.dp

/** Een `LazyColumn` waarvan de inhoud aan de randen vervaagt. */
@Composable
fun VaagKolom(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyListScope.() -> Unit,
) = LazyColumn(modifier.vervaag(state, onder = onderrand(contentPadding)), state, contentPadding, verticalArrangement = verticalArrangement, content = content)

/** Een `LazyVerticalGrid` waarvan de inhoud aan de randen vervaagt. */
@Composable
fun VaagRooster(
    columns: GridCells,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyGridScope.() -> Unit,
) = LazyVerticalGrid(
    columns, modifier.vervaag(state, onder = onderrand(contentPadding)), state, contentPadding,
    horizontalArrangement = horizontalArrangement, verticalArrangement = verticalArrangement, content = content,
)
