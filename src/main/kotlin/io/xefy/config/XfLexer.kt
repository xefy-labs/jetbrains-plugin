package io.xefy.config

import com.intellij.lexer.LexerBase
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType

class XfLexer : LexerBase() {
    private var buffer: CharSequence = ""
    private var bufferEnd = 0
    private var tokenStart = 0
    private var tokenEnd = 0
    private var tokenType: IElementType? = null

    override fun start(buffer: CharSequence, startOffset: Int, endOffset: Int, initialState: Int) {
        this.buffer = buffer
        this.bufferEnd = endOffset
        this.tokenStart = startOffset
        this.tokenEnd = startOffset
        advance()
    }

    override fun getState(): Int = 0
    override fun getTokenType(): IElementType? = tokenType
    override fun getTokenStart(): Int = tokenStart
    override fun getTokenEnd(): Int = tokenEnd
    override fun getBufferSequence(): CharSequence = buffer
    override fun getBufferEnd(): Int = bufferEnd

    override fun advance() {
        tokenStart = tokenEnd
        if (tokenStart >= bufferEnd) {
            tokenType = null
            return
        }
        tokenType = scan()
    }

    private fun scan(): IElementType {
        val c = buffer[tokenStart]
        if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
            tokenEnd = tokenStart
            while (tokenEnd < bufferEnd) {
                val ch = buffer[tokenEnd]
                if (ch != ' ' && ch != '\t' && ch != '\n' && ch != '\r') break
                tokenEnd++
            }
            return TokenType.WHITE_SPACE
        }
        if (c == '#' || (c == '/' && tokenStart + 1 < bufferEnd && buffer[tokenStart + 1] == '/')) {
            tokenEnd = tokenStart
            while (tokenEnd < bufferEnd && buffer[tokenEnd] != '\n' && buffer[tokenEnd] != '\r') {
                tokenEnd++
            }
            return XfTypes.COMMENT
        }
        if (c == '"') {
            tokenEnd = tokenStart + 1
            var escaped = false
            while (tokenEnd < bufferEnd) {
                val ch = buffer[tokenEnd]
                tokenEnd++
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    break
                } else if (ch == '\n' || ch == '\r') {
                    break
                }
            }
            return XfTypes.STRING
        }
        if (c in '0'..'9') {
            tokenEnd = tokenStart
            while (tokenEnd < bufferEnd && buffer[tokenEnd] in '0'..'9') tokenEnd++
            if (tokenEnd + 1 < bufferEnd && buffer[tokenEnd] == '.' && buffer[tokenEnd + 1] in '0'..'9') {
                tokenEnd++
                while (tokenEnd < bufferEnd && buffer[tokenEnd] in '0'..'9') tokenEnd++
            }
            return XfTypes.NUMBER
        }
        if (isIdentStart(c)) {
            tokenEnd = tokenStart
            while (tokenEnd < bufferEnd && isIdentPart(buffer[tokenEnd])) tokenEnd++
            val text = buffer.subSequence(tokenStart, tokenEnd).toString()
            return if (text == "true" || text == "false") XfTypes.BOOLEAN else XfTypes.IDENTIFIER
        }
        tokenEnd = tokenStart + 1
        return when (c) {
            '{' -> XfTypes.LBRACE
            '}' -> XfTypes.RBRACE
            '(' -> XfTypes.LPAREN
            ')' -> XfTypes.RPAREN
            '[' -> XfTypes.LBRACK
            ']' -> XfTypes.RBRACK
            ',' -> XfTypes.COMMA
            '=' -> XfTypes.EQUALS
            ';' -> XfTypes.SEMICOLON
            else -> XfTypes.BAD_CHARACTER
        }
    }

    private fun isIdentStart(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z' || c == '_'
    private fun isIdentPart(c: Char): Boolean = isIdentStart(c) || c in '0'..'9' || c == '-'
}
