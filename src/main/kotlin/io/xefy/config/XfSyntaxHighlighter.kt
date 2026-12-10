package io.xefy.config

import com.intellij.lexer.Lexer
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.HighlighterColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.editor.colors.TextAttributesKey.createTextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.tree.IElementType
import io.xefy.sdk.XefyIcons
import javax.swing.Icon

object XfSyntaxHighlighter : SyntaxHighlighterBase() {
    val BLOCK_KEY = createTextAttributesKey("XF_BLOCK", DefaultLanguageHighlighterColors.KEYWORD)
    val SETTING_KEY = createTextAttributesKey("XF_SETTING", DefaultLanguageHighlighterColors.INSTANCE_FIELD)
    val CALL_KEY = createTextAttributesKey("XF_CALL", DefaultLanguageHighlighterColors.FUNCTION_CALL)
    val IDENT_KEY = createTextAttributesKey("XF_IDENTIFIER", DefaultLanguageHighlighterColors.IDENTIFIER)
    val STRING_KEY = createTextAttributesKey("XF_STRING", DefaultLanguageHighlighterColors.STRING)
    val NUMBER_KEY = createTextAttributesKey("XF_NUMBER", DefaultLanguageHighlighterColors.NUMBER)
    val BOOLEAN_KEY = createTextAttributesKey("XF_BOOLEAN", DefaultLanguageHighlighterColors.KEYWORD)
    val COMMENT_KEY = createTextAttributesKey("XF_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT)
    val BRACES_KEY = createTextAttributesKey("XF_BRACES", DefaultLanguageHighlighterColors.BRACES)
    val PARENS_KEY = createTextAttributesKey("XF_PARENS", DefaultLanguageHighlighterColors.PARENTHESES)
    val EQUALS_KEY = createTextAttributesKey("XF_EQUALS", DefaultLanguageHighlighterColors.OPERATION_SIGN)
    val BAD_KEY = createTextAttributesKey("XF_BAD", HighlighterColors.BAD_CHARACTER)

    override fun getHighlightingLexer(): Lexer = XfLexer()

    override fun getTokenHighlights(tokenType: IElementType): Array<TextAttributesKey> {
        return when (tokenType) {
            XfTypes.COMMENT -> arrayOf(COMMENT_KEY)
            XfTypes.STRING -> arrayOf(STRING_KEY)
            XfTypes.NUMBER -> arrayOf(NUMBER_KEY)
            XfTypes.BOOLEAN -> arrayOf(BOOLEAN_KEY)
            XfTypes.IDENTIFIER -> arrayOf(IDENT_KEY)
            XfTypes.LBRACE, XfTypes.RBRACE -> arrayOf(BRACES_KEY)
            XfTypes.LPAREN, XfTypes.RPAREN -> arrayOf(PARENS_KEY)
            XfTypes.EQUALS -> arrayOf(EQUALS_KEY)
            XfTypes.BAD_CHARACTER -> arrayOf(BAD_KEY)
            else -> TextAttributesKey.EMPTY_ARRAY
        }
    }
}

class XfSyntaxHighlighterFactory : SyntaxHighlighterFactory() {
    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?): SyntaxHighlighter =
        XfSyntaxHighlighter
}

class XfColorSettingsPage : ColorSettingsPage {
    private val descriptors = arrayOf(
        AttributesDescriptor("Block name", XfSyntaxHighlighter.BLOCK_KEY),
        AttributesDescriptor("Setting key", XfSyntaxHighlighter.SETTING_KEY),
        AttributesDescriptor("Call name", XfSyntaxHighlighter.CALL_KEY),
        AttributesDescriptor("String", XfSyntaxHighlighter.STRING_KEY),
        AttributesDescriptor("Number", XefyOrXfNumber()),
        AttributesDescriptor("Boolean", XfSyntaxHighlighter.BOOLEAN_KEY),
        AttributesDescriptor("Comment", XfSyntaxHighlighter.COMMENT_KEY),
    )

    private fun XefyOrXfNumber() = XfSyntaxHighlighter.NUMBER_KEY

    override fun getIcon(): Icon = XefyIcons.XF_FILE
    override fun getHighlighter(): SyntaxHighlighter = XfSyntaxHighlighter
    override fun getDemoText(): String = """
        // App configuration
        app {
            name    = "notes"
            id      = "com.example.notes"
            version = "0.1.0"
            xefy    = "0.1"
        }

        window {
            width     = 960
            height    = 640
            resizable = true
        }

        assets {
            dir("assets/images")
        }
    """.trimIndent()

    override fun getAdditionalHighlightingTagToDescriptorMap(): Map<String, TextAttributesKey>? = null
    override fun getAttributeDescriptors(): Array<AttributesDescriptor> = descriptors
    override fun getColorDescriptors(): Array<ColorDescriptor> = ColorDescriptor.EMPTY_ARRAY
    override fun getDisplayName(): String = "Xefy Config"
}
