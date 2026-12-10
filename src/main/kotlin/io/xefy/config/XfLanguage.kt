package io.xefy.config

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import io.xefy.sdk.XefyIcons
import javax.swing.Icon

object XfLanguage : Language("XefyConfig") {
    private fun readResolve(): Any = XfLanguage
    override fun getDisplayName(): String = "Xefy Config"
}

object XfFileType : LanguageFileType(XfLanguage) {
    override fun getName(): String = "Xefy Config"
    override fun getDescription(): String = "Xefy configuration or translation file (config.xf, *.xf)"
    override fun getDefaultExtension(): String = "xf"
    override fun getIcon(): Icon = XefyIcons.XF_FILE
}

class XfTokenType(debugName: String) : IElementType(debugName, XfLanguage) {
    override fun toString(): String = "XfTokenType.${super.toString()}"
}

class XfElementType(debugName: String) : IElementType(debugName, XfLanguage)

object XfTypes {
    @JvmField val FILE = IFileElementType(XfLanguage)

    // Tokens
    @JvmField val COMMENT = XfTokenType("COMMENT")
    @JvmField val STRING = XfTokenType("STRING")
    @JvmField val NUMBER = XfTokenType("NUMBER")
    @JvmField val BOOLEAN = XfTokenType("BOOLEAN")
    @JvmField val IDENTIFIER = XfTokenType("IDENTIFIER")
    @JvmField val LBRACE = XfTokenType("LBRACE")
    @JvmField val RBRACE = XfTokenType("RBRACE")
    @JvmField val LPAREN = XfTokenType("LPAREN")
    @JvmField val RPAREN = XfTokenType("RPAREN")
    @JvmField val LBRACK = XfTokenType("LBRACK")
    @JvmField val RBRACK = XfTokenType("RBRACK")
    @JvmField val COMMA = XfTokenType("COMMA")
    @JvmField val EQUALS = XfTokenType("EQUALS")
    @JvmField val SEMICOLON = XfTokenType("SEMICOLON")
    @JvmField val BAD_CHARACTER = XfTokenType("BAD_CHARACTER")

    // Composite PSI nodes
    @JvmField val BLOCK = XfElementType("BLOCK")
    @JvmField val SETTING = XfElementType("SETTING")
    @JvmField val CALL = XfElementType("CALL")
    @JvmField val ARGS = XfElementType("ARGS")
}
