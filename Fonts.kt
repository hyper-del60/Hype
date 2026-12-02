package com.mist.launcher

import android.content.Context
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Ek font option. Font files APK ke assets/fonts/ mein hoti hain
 * (build.yml unhe build ke time download karta hai), naam: <assetPrefix>-<Weight>.ttf
 * `datePattern` / `dateUpper` clock ki date ko us font ke preview jaisa dikhate hain.
 */
class MistFont(
    val name: String,
    val assetPrefix: String,
    val tracking: TextUnit,
    val datePattern: String,
    val dateUpper: Boolean
)

val MistFonts: List<MistFont> = listOf(
    MistFont("Inter", "Inter", TextUnit.Unspecified, "EEEE, MMM d", false),
    MistFont("Space Grotesk", "SpaceGrotesk", TextUnit.Unspecified, "EEEE, MMM d", true),
    // Asli SF Pro Apple ka licensed font hai, isliye uska sabse kareeb free font (Inter Display) + tight tracking.
    MistFont("SF Pro", "InterDisplay", (-0.3f).sp, "EEEE, MMMM d", false),
    MistFont("JetBrains Mono", "JetBrainsMono", TextUnit.Unspecified, "EEE dd.MM", true),
    MistFont("Plus Jakarta Sans", "PlusJakartaSans", TextUnit.Unspecified, "EEEE, MMM d", false),
    // Instrument Serif: condensed display serif (sirf Regular weight hai).
    MistFont("Instrument Serif", "InstrumentSerif", 0.3f.sp, "EEEE, MMM d", false),
    // Fraunces: warm, vintage serif.
    MistFont("Fraunces", "Fraunces", TextUnit.Unspecified, "EEEE, MMM d", false)
)

class ResolvedFont(val font: MistFont, val family: FontFamily)

val LocalMistFont = compositionLocalOf { ResolvedFont(MistFonts[0], FontFamily.Default) }

private val FONT_WEIGHTS = listOf(
    "Light" to FontWeight.Light,
    "Regular" to FontWeight.Normal,
    "Medium" to FontWeight.Medium,
    "Bold" to FontWeight.Bold
)

// assets/fonts ki file list ek baar padhte hain (har font ke liye dobara nahi).
private var fontFilesCache: Set<String>? = null

/** Assets mein jo weights mile unse FontFamily banata hai; kuch na mile to system font. */
fun loadFontFamily(context: Context, font: MistFont): FontFamily {
    val assets = context.assets
    val present = fontFilesCache
        ?: runCatching { assets.list("fonts")?.toSet() }.getOrNull().orEmpty().also { fontFilesCache = it }
    val fonts = FONT_WEIGHTS.mapNotNull { (suffix, weight) ->
        val file = "${font.assetPrefix}-$suffix.ttf"
        if (file in present) {
            Font(assetManager = assets, path = "fonts/$file", weight = weight)
        } else {
            null
        }
    }
    return if (fonts.isEmpty()) FontFamily.Default else FontFamily(fonts)
}

/** Chuna hua font aur tracking style mein lagata hai (jahan style ne khud set na kiya ho). */
@Composable
fun TextStyle.withFont(): TextStyle {
    val resolved = LocalMistFont.current
    return copy(
        fontFamily = this.fontFamily ?: resolved.family,
        letterSpacing = if (this.letterSpacing == TextUnit.Unspecified) resolved.font.tracking else this.letterSpacing
    )
}

/** BasicText ki jagah poore launcher mein yahi use hota hai, taaki chuna hua font har jagah dikhe. */
@Composable
fun MistText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle.Default,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.withFont(),
        overflow = overflow,
        maxLines = maxLines
    )
}
