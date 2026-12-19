package com.bugenzhao.mnga.ui.post

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.bugenzhao.mnga.protos.datamodel.Span
import com.bugenzhao.mnga.ui.theme.FontScale
import kotlin.math.max
import kotlin.math.min

/**
 * Parsing and adaptation helpers for NGA's extended BBCode layout/card tags
 * (`[style ...]`, `[fixsize ...]`, `[comment ...]`, `[randomblock]`, etc.).
 */

internal data class NgaStyle(
    val background: Color? = null,
    val color: Color? = null,
    val fontLevel: Int? = null,
    val align: HAlign? = null,
    val floatLeft: Boolean = false,
    val floatRight: Boolean = false,
    val borderRadiusDp: Float? = null,
    val innerHtmlVar: String? = null,
    val dybgUrl: String? = null,
    val isBlockLayout: Boolean = false,
    val hasExplicitWidth: Boolean = false,
    val widthPercent: Boolean = false,
) {
    /** Approximate Compose font size for NGA's `[style font N]` scale. */
    fun resolvedFontSize(inRatingCard: Boolean = false, fontScale: Float = 1f): TextUnit {
        val ratingScale = FontScale.ratingCardScale(fontScale)
        return when (fontLevel) {
            null, 0 -> TextUnit.Unspecified
            1 -> (12f * fontScale).sp
            2 -> (14f * fontScale).sp
            3 -> if (inRatingCard) (32f * ratingScale).sp else (19f * fontScale).sp
            4 -> if (inRatingCard) (44f * ratingScale).sp else (24f * fontScale).sp
            else -> (26f * fontScale).sp
        }
    }

    val isHeadingFont: Boolean
        get() = (fontLevel ?: 0) >= 3
}

internal fun findNgaScorePlaceholder(tagged: Span.Tagged): Span.Tagged? {
    if (tagged.tag == "style" &&
        tagged.complexAttributesList.windowed(2).any { (key, value) ->
            key.equals("innerHTML", ignoreCase = true) && value == "\$votedata_voteavgvalue"
        }
    ) {
        return tagged
    }
    return tagged.spansList.firstNotNullOfOrNull { span ->
        if (span.hasTagged()) findNgaScorePlaceholder(span.tagged) else null
    }
}

/**
 * Extra standard CSS color names beyond the upstream iOS [ContentPalette]
 * (NGA accepts W3C color names in `[color=...]`).
 */
private val ExtraNamedColors: Map<String, Color> = mapOf(
    "black" to Color(0xFF000000),
    "gray" to Color(0xFF808080),
    "grey" to Color(0xFF808080),
    "darkgray" to Color(0xFFA9A9A9),
    "darkgrey" to Color(0xFFA9A9A9),
    "lightgray" to Color(0xFFD3D3D3),
    "lightgrey" to Color(0xFFD3D3D3),
    "dimgray" to Color(0xFF696969),
    "dimgrey" to Color(0xFF696969),
    "slategray" to Color(0xFF708090),
    "slategrey" to Color(0xFF708090),
    "darkslategray" to Color(0xFF2F4F4F),
    "lightsteelblue" to Color(0xFFB0C4DE),
    "yellow" to Color(0xFFFFFF00),
    "gold" to Color(0xFFFFD700),
    "khaki" to Color(0xFFF0E68C),
    "pink" to Color(0xFFFFC0CB),
    "hotpink" to Color(0xFFFF69B4),
    "lightpink" to Color(0xFFFFB6C1),
    "palevioletred" to Color(0xFFDB7093),
    "violet" to Color(0xFFEE82EE),
    "plum" to Color(0xFFDDA0DD),
    "orchid" to Color(0xFFDA70D6),
    "magenta" to Color(0xFFFF00FF),
    "fuchsia" to Color(0xFFFF00FF),
    "lavender" to Color(0xFFE6E6FA),
    "blueviolet" to Color(0xFF8A2BE2),
    "darkviolet" to Color(0xFF9400D3),
    "mediumpurple" to Color(0xFF9370DB),
    "slateblue" to Color(0xFF6A5ACD),
    "darkslateblue" to Color(0xFF483D8B),
    "midnightblue" to Color(0xFF191970),
    "navy" to Color(0xFF000080),
    "mediumblue" to Color(0xFF0000CD),
    "dodgerblue" to Color(0xFF1E90FF),
    "deepskyblue" to Color(0xFF00BFFF),
    "lightblue" to Color(0xFFADD8E6),
    "steelblue" to Color(0xFF4682B4),
    "cornflowerblue" to Color(0xFF6495ED),
    "aqua" to Color(0xFF00FFFF),
    "cyan" to Color(0xFF00FFFF),
    "darkcyan" to Color(0xFF008B8B),
    "turquoise" to Color(0xFF40E0D0),
    "mediumseagreen" to Color(0xFF3CB371),
    "mediumspringgreen" to Color(0xFF00FA9A),
    "darkgreen" to Color(0xFF006400),
    "forestgreen" to Color(0xFF228B22),
    "lightgreen" to Color(0xFF90EE90),
    "palegreen" to Color(0xFF98FB98),
    "lime" to Color(0xFF00FF00),
    "olive" to Color(0xFF808000),
    "olivedrab" to Color(0xFF6B8E23),
    "yellowgreen" to Color(0xFF9ACD32),
    "darkorange" to Color(0xFFFF8C00),
    "goldenrod" to Color(0xFFDAA520),
    "peru" to Color(0xFFCD853F),
    "brown" to Color(0xFFA52A2A),
    "maroon" to Color(0xFF800000),
    "indianred" to Color(0xFFCD5C5C),
    "salmon" to Color(0xFFFA8072),
    "lightsalmon" to Color(0xFFFFA07A),
    "darksalmon" to Color(0xFFE9967A),
    "rosybrown" to Color(0xFFBC8F8F),
    "tan" to Color(0xFFD2B48C),
    "wheat" to Color(0xFFF5DEB3),
    "beige" to Color(0xFFF5F5DC),
    "ivory" to Color(0xFFFFFFF0),
    "whitesmoke" to Color(0xFFF5F5F5),
    "gainsboro" to Color(0xFFDCDCDC),
)

/** Parses a named NGA color or `#rgb` / `#rrggbb` / `#aarrggbb` hex color. */
internal fun parseNgaColor(raw: String): Color? {
    val token = raw.trim()
    if (token.isEmpty()) return null
    val lower = token.lowercase()
    ContentPalette[lower]?.let { return it }
    ExtraNamedColors[lower]?.let { return it }
    if (!token.startsWith('#')) return null
    val hex = token.substring(1)
    return when (hex.length) {
        3 -> {
            val r = hex[0].digitToIntOrNull(16) ?: return null
            val g = hex[1].digitToIntOrNull(16) ?: return null
            val b = hex[2].digitToIntOrNull(16) ?: return null
            Color(red = (r * 17) / 255f, green = (g * 17) / 255f, blue = (b * 17) / 255f)
        }
        6 -> {
            val rgb = hex.toLongOrNull(16) ?: return null
            Color(0xFF000000L or rgb)
        }
        8 -> {
            val argb = hex.toLongOrNull(16) ?: return null
            Color(argb)
        }
        else -> null
    }
}

/**
 * NGA web templates hardcode dark grays (`#444`, `#333`, `#000`) or `#fff`
 * assuming a light beige forum background. When rendered without an explicit
 * container background, those neutral colors become illegible in dark (or light)
 * mode — drop them so the active Material theme's `onSurface` takes over.
 */
internal fun isLowContrastNeutral(color: Color): Boolean {
    val chroma = max(color.red, max(color.green, color.blue)) -
        min(color.red, min(color.green, color.blue))
    if (chroma >= 0.08f) return false
    val lum = color.luminance()
    return lum < 0.35f || lum > 0.85f
}

/**
 * Parses NGA's space-delimited `[style ...]` / `[fixsize ...]` attribute list
 * (e.g. `float left margin 1 0 1 1 width 9 height 7 background #b22222 align center
 * border-radius 0.3 font 0 #fff`).
 */
internal fun parseNgaStyle(attrs: List<String>): NgaStyle {
    var background: Color? = null
    var color: Color? = null
    var fontLevel: Int? = null
    var align: HAlign? = null
    var floatLeft = false
    var floatRight = false
    var borderRadiusDp: Float? = null
    var innerHtmlVar: String? = null
    var dybgUrl: String? = null
    var isBlockLayout = false
    var hasExplicitWidth = false
    var widthPercent = false

    var i = 0
    while (i < attrs.size) {
        when (attrs[i].lowercase()) {
            "background", "background-color" -> {
                isBlockLayout = true
                val next = attrs.getOrNull(i + 1)
                val parsed = next?.let(::parseNgaColor)
                if (parsed != null) {
                    background = parsed
                    i += 2
                    // `[fixsize ... background #fff #fff]` sometimes passes a second theme color.
                    if (attrs.getOrNull(i)?.let(::parseNgaColor) != null) i += 1
                    continue
                }
            }
            "color" -> {
                val parsed = attrs.getOrNull(i + 1)?.let(::parseNgaColor)
                if (parsed != null) {
                    color = parsed
                    i += 2
                    continue
                }
            }
            "font" -> {
                var consumed = 1
                val first = attrs.getOrNull(i + 1)
                val level = first?.toIntOrNull()
                if (level != null) {
                    fontLevel = level
                    consumed += 1
                    val secondColor = attrs.getOrNull(i + 2)?.let(::parseNgaColor)
                    if (secondColor != null) {
                        color = secondColor
                        consumed += 1
                    }
                } else {
                    val firstColor = first?.let(::parseNgaColor)
                    if (firstColor != null) {
                        color = firstColor
                        consumed += 1
                    }
                }
                i += consumed
                continue
            }
            "align" -> {
                isBlockLayout = true
                when (attrs.getOrNull(i + 1)?.lowercase()) {
                    "center" -> {
                        align = HAlign.CENTER
                        i += 2
                        continue
                    }
                    "right" -> {
                        align = HAlign.END
                        i += 2
                        continue
                    }
                    "left", "justify", "justify-all" -> {
                        align = HAlign.START
                        i += 2
                        continue
                    }
                }
            }
            "float" -> {
                isBlockLayout = true
                when (attrs.getOrNull(i + 1)?.lowercase()) {
                    "left" -> {
                        floatLeft = true
                        i += 2
                        continue
                    }
                    "right" -> {
                        floatRight = true
                        i += 2
                        continue
                    }
                }
            }
            "border-radius" -> {
                isBlockLayout = true
                val raw = attrs.getOrNull(i + 1)?.trimEnd('p', 'x', 'e', 'm', '%')?.toFloatOrNull()
                if (raw != null && raw.isFinite() && raw > 0f) {
                    borderRadiusDp = (if (raw <= 2f) raw * 20f else raw).coerceIn(4f, 16f)
                    i += 2
                    continue
                }
            }
            "innerhtml" -> {
                val variable = attrs.getOrNull(i + 1)
                if (variable != null) {
                    innerHtmlVar = variable
                    i += 2
                    continue
                }
            }
            "dybg" -> {
                isBlockLayout = true
                val spec = attrs.getOrNull(i + 1)
                if (spec != null) {
                    val candidate = spec.split(';').lastOrNull { it.isNotBlank() }?.trim()
                    if (candidate != null && isLikelyImagePath(candidate)) {
                        dybgUrl = candidate
                    }
                    i += 2
                    continue
                }
            }
            "width" -> {
                isBlockLayout = true
                val next = attrs.getOrNull(i + 1)
                if (next != null) {
                    if (next.endsWith("%")) {
                        widthPercent = true
                    } else if (next.toFloatOrNull() != null) {
                        hasExplicitWidth = true
                    }
                }
            }
            "height", "margin", "padding", "line-height", "left", "top", "right", "bottom",
            "position", "display", "border", "overflow" -> {
                isBlockLayout = true
            }
        }
        i += 1
    }

    return NgaStyle(
        background = background,
        color = color,
        fontLevel = fontLevel,
        align = align,
        floatLeft = floatLeft,
        floatRight = floatRight,
        borderRadiusDp = borderRadiusDp,
        innerHtmlVar = innerHtmlVar,
        dybgUrl = dybgUrl,
        isBlockLayout = isBlockLayout,
        hasExplicitWidth = hasExplicitWidth,
        widthPercent = widthPercent,
    )
}

private fun isLikelyImagePath(s: String): Boolean {
    val lower = s.lowercase()
    return lower.startsWith("./") ||
        lower.startsWith("http://") ||
        lower.startsWith("https://") ||
        lower.endsWith(".png") ||
        lower.endsWith(".jpg") ||
        lower.endsWith(".jpeg") ||
        lower.endsWith(".gif") ||
        lower.endsWith(".webp")
}
