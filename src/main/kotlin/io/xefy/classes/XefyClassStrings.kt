package io.xefy.classes

import com.intellij.openapi.editor.Document
import io.xefy.sdk.XefyIcons
import io.xefy.sdk.XefyThemeColor
import io.xefy.sdk.XefyUtility
import io.xefy.sdk.XefyVocabulary
import java.awt.Color

data class ParsedTintToken(
    val raw: String,
    val variants: List<String>,
    val negative: Boolean,
    val base: String,
    val opacity: String?,
)

object XefyClassStrings {

    fun parseToken(raw: String): ParsedTintToken {
        val parts = raw.split(':')
        val variants = if (parts.size > 1) parts.dropLast(1) else emptyList()
        var body = parts.last()
        val slashIdx = body.indexOf('/')
        val opacity = if (slashIdx >= 0) body.substring(slashIdx + 1) else null
        if (slashIdx >= 0) body = body.substring(0, slashIdx)
        val negative = body.startsWith("-")
        if (negative) body = body.substring(1)
        return ParsedTintToken(raw, variants, negative, body, opacity)
    }

    fun tokenAtOffset(text: String, offsetInText: Int): Pair<Int, String>? {
        if (text.isEmpty()) return null
        val clamped = offsetInText.coerceIn(0, text.length)
        var start = clamped
        while (start > 0 && !text[start - 1].isWhitespace()) start--
        var end = clamped
        while (end < text.length && !text[end].isWhitespace()) end++
        if (end <= start) return null
        return start to text.substring(start, end)
    }

    fun matchUtility(base: String, vocab: XefyVocabulary): Pair<XefyUtility, String>? {
        // Exact match (e.g. "border", "rounded", "grow", "italic", "truncate")
        vocab.utilities.firstOrNull { it.name == base }?.let { return it to "" }
        // Longest prefix match "<name>-<value>"
        var best: Pair<XefyUtility, String>? = null
        for (u in vocab.utilities) {
            val prefix = "${u.name}-"
            if (base.startsWith(prefix)) {
                if (best == null || u.name.length > best.first.name.length) {
                    best = u to base.substring(prefix.length)
                }
            }
        }
        return best
    }

    fun resolveColor(token: ParsedTintToken, vocab: XefyVocabulary): Pair<Color, Color?>? {
        val (util, value) = matchUtility(token.base, vocab) ?: return null
        if (util.kind != "color" && util.kind != "border" && util.kind != "text") return null
        if (value.startsWith("[#") && value.endsWith("]")) {
            val hex = value.substring(1, value.length - 1)
            val c = XefyIcons.parseHexColor(hex) ?: return null
            return c to null
        }
        val themeColor: XefyThemeColor = vocab.findColor(value) ?: return null
        val light = XefyIcons.parseHexColor(themeColor.light) ?: return null
        val dark = XefyIcons.parseHexColor(themeColor.dark)
        return light to dark
    }

    fun describeToken(raw: String, vocab: XefyVocabulary): String? {
        if (raw.isBlank()) return null
        val parsed = parseToken(raw)
        val (util, value) = matchUtility(parsed.base, vocab) ?: return null
        val lines = mutableListOf<String>()
        if (parsed.variants.isNotEmpty()) {
            val vDescs = parsed.variants.mapNotNull { vn ->
                vocab.findVariant(vn)?.let { "$vn: ${it.description}" } ?: vn
            }
            lines.add("Variants: ${vDescs.joinToString(" | ")}")
        }
        val detail = when {
            util.valueKind == "spacing" || (util.valueKind == "lengthOrFraction" && value != "full" && !value.contains("/")) -> {
                val px = resolveSpacingPx(value, vocab.theme.spacingUnit, parsed.negative)
                if (px != null) "${util.sets}: ${px}px" else "${util.sets}: $value"
            }
            value.startsWith("[") && value.endsWith("]") -> "${util.sets}: ${value.substring(1, value.length - 1)}"
            else -> {
                val tc = vocab.findColor(value)
                if (tc != null) {
                    "${util.sets}: ${tc.name} (light ${tc.light}, dark ${tc.dark})"
                } else if (value.isNotEmpty()) {
                    "${util.sets}: $value"
                } else {
                    util.sets
                }
            }
        }
        lines.add(detail)
        if (parsed.opacity != null) {
            lines.add("Opacity: ${parsed.opacity}%")
        }
        return lines.joinToString("\n")
    }

    private fun resolveSpacingPx(value: String, unit: Int, negative: Boolean): String? {
        if (value.isEmpty()) return null
        if (value == "px") return if (negative) "-1" else "1"
        if (value.startsWith("[") && value.endsWith("]")) {
            val inner = value.substring(1, value.length - 1)
            return if (negative) "-$inner" else inner
        }
        val num = value.toDoubleOrNull() ?: return null
        val px = num * unit * (if (negative) -1 else 1)
        return if (px == px.toLong().toDouble()) px.toLong().toString() else px.toString()
    }

    /**
     * Canonical Tint class sort order:
     * 1. Base classes before variant-prefixed classes (variants sorted alphabetically)
     * 2. Layout & sizing -> flex -> alignment -> spacing -> background/border/rounded -> effects -> typography -> transforms/motion -> interaction
     */
    fun sortClasses(raw: String, vocab: XefyVocabulary? = null): String {
        val tokens = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.distinct()
        if (tokens.size <= 1) return tokens.joinToString(" ")
        return tokens.sortedWith(
            compareBy<String>(
                { parseToken(it).variants.size },
                { parseToken(it).variants.joinToString(":") },
                { categoryOrder(parseToken(it).base, vocab) },
                { it },
            )
        ).joinToString(" ")
    }

    private fun categoryOrder(base: String, vocab: XefyVocabulary?): Int {
        val name = if (vocab != null) matchUtility(base, vocab)?.first?.name ?: base else base.substringBefore('-')
        return when {
            name in setOf("w", "h", "size", "min-w", "max-w", "min-h", "max-h") -> 10
            name in setOf("grow", "shrink", "justify", "items", "self", "place", "gap") -> 20
            name in setOf("p", "px", "py", "pt", "pr", "pb", "pl") -> 30
            name in setOf("bg", "border", "border-t", "border-r", "border-b", "border-l", "rounded") -> 40
            name in setOf("opacity", "shadow", "clip", "blur", "backdrop-blur") -> 50
            name in setOf("text", "font", "italic", "underline", "line-through", "leading", "tracking", "truncate", "line-clamp") -> 60
            name in setOf("translate-x", "translate-y", "scale", "rotate") -> 70
            name in setOf("transition", "duration", "ease") -> 80
            name in setOf("cursor", "clickable", "focusable") -> 90
            else -> 100
        }
    }

    fun lineAndCol1Based(doc: Document, offset: Int): Pair<Int, Int> {
        val safe = offset.coerceIn(0, doc.textLength)
        val line0 = doc.getLineNumber(safe)
        val col0 = safe - doc.getLineStartOffset(line0)
        return (line0 + 1) to (col0 + 1)
    }
}
