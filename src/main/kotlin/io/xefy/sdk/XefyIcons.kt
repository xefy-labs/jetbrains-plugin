package io.xefy.sdk

import com.intellij.openapi.util.IconLoader
import java.awt.Color
import java.awt.Component
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import javax.swing.Icon

object XefyIcons {
    @JvmField
    val XEFY: Icon = IconLoader.getIcon("/icons/xefy.svg", XefyIcons::class.java)

    @JvmField
    val XF_FILE: Icon = XEFY

    fun parseHexColor(hex: String?): Color? {
        if (hex.isNullOrBlank()) return null
        val clean = hex.trim().removePrefix("#")
        return try {
            when (clean.length) {
                6 -> Color(clean.toInt(16))
                8 -> {
                    val v = clean.toLong(16)
                    val a = ((v ushr 24) and 0xFF).toInt()
                    val r = ((v ushr 16) and 0xFF).toInt()
                    val g = ((v ushr 8) and 0xFF).toInt()
                    val b = (v and 0xFF).toInt()
                    Color(r, g, b, a)
                }
                else -> null
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    fun parseArgbLiteral(literal: String): Color? {
        val clean = literal.trim()
        if (!clean.startsWith("0x", ignoreCase = true)) return null
        val hex = clean.substring(2).replace("_", "")
        if (hex.length != 8) return null
        return try {
            val v = hex.toLong(16)
            val a = ((v ushr 24) and 0xFF).toInt()
            val r = ((v ushr 16) and 0xFF).toInt()
            val g = ((v ushr 8) and 0xFF).toInt()
            val b = (v and 0xFF).toInt()
            Color(r, g, b, a)
        } catch (_: NumberFormatException) {
            null
        }
    }

    fun formatArgbLiteral(c: Color): String {
        return String.format("0x%02X%02X%02X%02X", c.alpha, c.red, c.green, c.blue)
    }

    fun swatchIcon(primary: Color, secondary: Color? = null): Icon {
        return ColorSwatchIcon(primary, secondary)
    }

    private class ColorSwatchIcon(
        private val primary: Color,
        private val secondary: Color?,
    ) : Icon {
        override fun getIconWidth(): Int = 14
        override fun getIconHeight(): Int = 14

        override fun paintIcon(c: Component?, g: Graphics, x: Int, y: Int) {
            val g2 = g.create() as Graphics2D
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            if (secondary == null) {
                g2.color = primary
                g2.fillRoundRect(x + 1, y + 1, 12, 12, 3, 3)
                g2.color = Color(0, 0, 0, 70)
                g2.drawRoundRect(x + 1, y + 1, 11, 11, 3, 3)
            } else {
                // Split swatch: light on left, dark on right.
                g2.color = primary
                g2.fillRect(x + 1, y + 1, 6, 12)
                g2.color = secondary
                g2.fillRect(x + 7, y + 1, 6, 12)
                g2.color = Color(0, 0, 0, 70)
                g2.drawRect(x + 1, y + 1, 11, 11)
            }
            g2.dispose()
        }
    }
}
