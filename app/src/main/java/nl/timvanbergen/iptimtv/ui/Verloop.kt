package nl.timvanbergen.iptimtv.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.timvanbergen.iptimtv.R
import nl.timvanbergen.iptimtv.data.Match
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/** Google Sans Flex: strak voor tekst, met ronde hoeken voor titels. */
object Letters {
    @OptIn(ExperimentalTextApi::class)
    private fun familie(rond: Float) = FontFamily(listOf(400, 500, 600, 700, 800).map {
        Font(R.font.google_sans_flex, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it), FontVariation.Setting("ROND", rond)))
    })
    val ui = familie(0f)
    val groot = familie(100f)
}

/**
 * Twee kleuren die in elkaar overlopen, zoals in Dartscheme. Daar komen ze uit de vlag;
 * hier uit het logo van de zender, de poster of de kleuren van de clubs.
 */
data class Duo(val a: Color, val b: Color)

private fun hsv(c: Color) = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }
private fun kleur(h: Float, s: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf((h + 360f) % 360f, s, v)))

/** De kleur en een buurkleur: blauw loopt naar paars, groen naar turquoise, oranje naar roze. */
fun duo(c: Color): Duo = hsv(c).let { Duo(c, kleur(it[0] + if (it[0] < 70f) -34f else 42f, it[1], it[2])) }

/** Zonder logo krijgt een zender toch een eigen, vaste kleur: altijd dezelfde bij dezelfde naam. */
private fun naamduo(naam: String): Duo {
    val tinten = floatArrayOf(168f, 208f, 232f, 262f, 292f, 330f, 8f, 28f, 142f, 190f)
    return duo(kleur(tinten[(naam.lowercase().hashCode() and 0x7fffffff) % tinten.size], .7f, .82f))
}

private val kleuren = ConcurrentHashMap<String, Duo>()

/** De twee sterkste kleuren van een plaatje. Wit, zwart en grijs tellen niet mee. */
private fun sterkste(b: Bitmap): Duo? {
    val gewicht = FloatArray(24)
    val som = Array(24) { FloatArray(3) }
    val h = FloatArray(3)
    val pixels = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
    for (p in pixels) {
        if (p ushr 24 < 128) continue
        android.graphics.Color.colorToHSV(p, h)
        if (h[1] < .3f || h[2] < .22f) continue
        val i = (h[0] / 15f).toInt().coerceIn(0, 23)
        val g = h[1] * h[2]
        gewicht[i] += g
        som[i][0] += h[0] * g; som[i][1] += h[1] * g; som[i][2] += h[2] * g
    }
    val eerste = gewicht.indices.maxBy { gewicht[it] }
    if (gewicht[eerste] < pixels.size * .012f) return null
    // Iets rustiger dan het logo zelf en nooit te donker, zodat het verloop zichtbaar blijft.
    fun van(i: Int) = kleur(som[i][0] / gewicht[i], (som[i][1] / gewicht[i]).coerceIn(.5f, .85f), (som[i][2] / gewicht[i]).coerceIn(.62f, .9f))
    val a = van(eerste)
    val tweede = gewicht.indices.filter { minOf(abs(it - eerste), 24 - abs(it - eerste)) >= 2 }.maxBy { gewicht[it] }
    return if (gewicht[tweede] > gewicht[eerste] * .18f) Duo(a, van(tweede)) else duo(a)
}

/** De kleuren van een logo of poster. Eerst die van de naam, en zodra het plaatje er is die van het plaatje. */
@Composable
fun rememberDuo(url: String?, naam: String): Duo {
    val sleutel = url ?: naam
    val context = LocalContext.current
    var duo by remember(sleutel) { mutableStateOf(kleuren[sleutel] ?: naamduo(naam)) }
    LaunchedEffect(sleutel) {
        if (url == null || kleuren.containsKey(sleutel)) return@LaunchedEffect
        try {
            val r = SingletonImageLoader.get(context).execute(
                ImageRequest.Builder(context).data(url).size(48).allowHardware(false).memoryCacheKey("kleur:$url").build(),
            )
            if (r is SuccessResult) {
                val gevonden = withContext(Dispatchers.Default) { sterkste(r.image.toBitmap()) } ?: naamduo(naam)
                if (kleuren.size > 4000) kleuren.clear()
                kleuren[sleutel] = gevonden
                duo = gevonden
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Geen leesbaar plaatje: dan blijft het de kleur van de naam.
        }
    }
    return duo
}

/** Laat een verloop rustig van kleur veranderen. */
@Composable
fun vloeiend(d: Duo): Duo {
    val a by animateColorAsState(d.a, tween(450), label = "a")
    val b by animateColorAsState(d.b, tween(450), label = "b")
    return Duo(a, b)
}

/** Een clubkleur die op zwart te zien is: is de eerste te donker of te grijs, dan de tweede. */
private fun clubkleur(hex: String?, tweede: String?, anders: Color): Color {
    fun lees(s: String?) = s?.toIntOrNull(16)?.let { Color(0xFF000000 or it.toLong()) }
    val opties = listOfNotNull(lees(hex), lees(tweede))
    val c = opties.firstOrNull { val h = hsv(it); h[1] > .3f && h[2] > .3f } ?: opties.firstOrNull { hsv(it)[2] > .6f } ?: return anders
    val h = hsv(c)
    return kleur(h[0], h[1].coerceAtMost(.88f), h[2].coerceIn(.6f, .92f))
}

fun matchduo(m: Match) = Duo(
    clubkleur(m.home.kleur, m.home.kleur2, C.accent),
    clubkleur(m.away.kleur, m.away.kleur2, Color(0xFF3B82F6)),
)

/** De kleuren boven aan elk tabblad. */
fun lucht(t: Tab): Duo = when (t) {
    Tab.HOME -> Duo(Color(0xFF12B886), Color(0xFF2F7BEA))
    Tab.LIVE -> Duo(Color(0xFF2F7BEA), Color(0xFF7C4DFF))
    Tab.SPORT -> Duo(Color(0xFF2FB344), Color(0xFF12A6A0))
    Tab.MOVIES -> Duo(Color(0xFF8B45E8), Color(0xFFE0447C))
    Tab.SERIES -> Duo(Color(0xFFE0447C), Color(0xFFF08A24))
    Tab.SEARCH -> Duo(Color(0xFF12A6A0), Color(0xFF5B6CF0))
    Tab.SETTINGS -> Duo(Color(0xFF5A6675), Color(0xFF3E5C76))
}

private fun CacheDrawScope.vlek(kleur: Color, sterkte: Float, x: Float, y: Float, straal: Float, kern: Float = .27f) = Brush.radialGradient(
    0f to kleur.copy(alpha = sterkte), .55f to kleur.copy(alpha = sterkte * kern), 1f to kleur.copy(alpha = 0f),
    center = Offset(x, y), radius = straal.coerceAtLeast(1f),
)

/** De gloed achter een grote kaart: links de ene kleur, rechts de andere (`Hero` in Dartscheme). */
fun Modifier.gloed(d: Duo, sterkte: Float = 1f) = drawWithCache {
    val w = size.width
    val h = size.height
    val lagen = listOf(
        vlek(d.a, .62f * sterkte, w * .12f, h * .1f, w * .62f),
        vlek(d.b, .56f * sterkte, w * .95f, h * .55f, w * .62f),
        vlek(lerp(d.a, d.b, .5f), .2f * sterkte, w * .45f, h * 1.1f, w * .5f),
    )
    onDrawBehind { lagen.forEach { drawRect(it) } }
}

/** Een zachte gloed boven aan een scherm, die naar beneden oplost. */
fun Modifier.hemel(d: Duo, hoog: Dp, sterkte: Float = .5f) = drawWithCache {
    val h = hoog.toPx()
    val links = vlek(d.a, sterkte, size.width * .08f, -h * .15f, h * 1.15f)
    val rechts = vlek(d.b, sterkte, size.width * .95f, -h * .05f, h * 1.15f)
    val vak = Size(size.width, minOf(size.height, h * 1.2f))
    onDrawBehind { drawRect(links, size = vak); drawRect(rechts, size = vak) }
}

/** Een rij die vanaf de zijkanten kleur vangt (`MatchCell` in Dartscheme). */
fun Modifier.randkleur(d: Duo, sterkte: Float = 1f) = drawWithCache {
    val s = .38f * sterkte
    val brush = Brush.horizontalGradient(
        0f to d.a.copy(alpha = s), .2f to d.a.copy(alpha = s * .55f), .52f to d.a.copy(alpha = 0f),
        .53f to d.b.copy(alpha = 0f), .85f to d.b.copy(alpha = s * .4f), 1f to d.b.copy(alpha = s * .75f),
    )
    onDrawBehind { drawRect(brush) }
}

/** Kleur die van boven naar beneden wegloopt, voor de tegels van zenders. */
fun Modifier.tegelkleur(d: Duo, sterkte: Float = 1f) = drawWithCache {
    val brush = Brush.linearGradient(
        0f to d.a.copy(alpha = .5f * sterkte), .55f to d.b.copy(alpha = .22f * sterkte), 1f to d.b.copy(alpha = .05f * sterkte),
        start = Offset.Zero, end = Offset(size.width * .75f, size.height),
    )
    onDrawBehind { drawRect(brush) }
}

/** Een vol verloop voor knoppen met witte letters; iets donkerder, zodat de tekst goed leesbaar blijft. */
fun vol(d: Duo): Brush = Brush.linearGradient(listOf(lerp(d.a, Color.Black, .24f), lerp(lerp(d.a, d.b, .7f), Color.Black, .2f)))

/** Het verloop van IPTIMTV zelf, voor de belangrijkste knop op een scherm. */
val Merk: Brush = vol(Duo(Color(0xFF12B886), Color(0xFF2F7BEA)))
