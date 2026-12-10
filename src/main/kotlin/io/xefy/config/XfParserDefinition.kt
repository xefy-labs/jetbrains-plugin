package io.xefy.config

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.extapi.psi.PsiFileBase
import com.intellij.lang.ASTNode
import com.intellij.lang.ParserDefinition
import com.intellij.lang.PsiBuilder
import com.intellij.lang.PsiParser
import com.intellij.lexer.Lexer
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.project.Project
import com.intellij.psi.FileViewProvider
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet

class XfFile(viewProvider: FileViewProvider) : PsiFileBase(viewProvider, XfLanguage) {
    override fun getFileType(): FileType = XfFileType
    override fun toString(): String = "Xefy Config File"
}

class XfBlockElement(node: ASTNode) : ASTWrapperPsiElement(node) {
    fun headerName(): String? = node.findChildByType(XfTypes.IDENTIFIER)?.text
}

class XfSettingElement(node: ASTNode) : ASTWrapperPsiElement(node) {
    fun keyName(): String? = node.findChildByType(XfTypes.IDENTIFIER)?.text
}

class XfCallElement(node: ASTNode) : ASTWrapperPsiElement(node) {
    fun callName(): String? = node.findChildByType(XfTypes.IDENTIFIER)?.text
}

class XfArgsElement(node: ASTNode) : ASTWrapperPsiElement(node)

class XfParser : PsiParser {
    override fun parse(root: IElementType, builder: PsiBuilder): ASTNode {
        val rootMarker = builder.mark()
        while (!builder.eof()) {
            parseEntry(builder)
        }
        rootMarker.done(root)
        return builder.treeBuilt
    }

    private fun parseEntry(builder: PsiBuilder) {
        val t = builder.tokenType
        if (t == XfTypes.IDENTIFIER) {
            val mark = builder.mark()
            builder.advanceLexer()
            if (builder.tokenType == XfTypes.EQUALS) {
                builder.advanceLexer()
                parseValue(builder)
                if (builder.tokenType == XfTypes.SEMICOLON) builder.advanceLexer()
                mark.done(XfTypes.SETTING)
                return
            }
            if (builder.tokenType == XfTypes.LPAREN) {
                parseArgs(builder)
                if (builder.tokenType == XfTypes.LBRACE) {
                    parseBraceBody(builder)
                    mark.done(XfTypes.BLOCK)
                } else {
                    if (builder.tokenType == XfTypes.SEMICOLON) builder.advanceLexer()
                    mark.done(XfTypes.CALL)
                }
                return
            }
            if (builder.tokenType == XfTypes.LBRACE) {
                parseBraceBody(builder)
                mark.done(XfTypes.BLOCK)
                return
            }
            mark.drop()
            return
        }
        if (t == XfTypes.LBRACE) {
            parseBraceBody(builder)
            return
        }
        builder.advanceLexer()
    }

    private fun parseBraceBody(builder: PsiBuilder) {
        if (builder.tokenType != XfTypes.LBRACE) return
        builder.advanceLexer()
        while (!builder.eof() && builder.tokenType != XfTypes.RBRACE) {
            parseEntry(builder)
        }
        if (builder.tokenType == XfTypes.RBRACE) {
            builder.advanceLexer()
        }
    }

    private fun parseArgs(builder: PsiBuilder) {
        if (builder.tokenType != XfTypes.LPAREN) return
        val mark = builder.mark()
        builder.advanceLexer()
        while (!builder.eof() && builder.tokenType != XfTypes.RPAREN) {
            if (builder.tokenType == XfTypes.COMMA) {
                builder.advanceLexer()
            } else {
                parseValue(builder)
            }
        }
        if (builder.tokenType == XfTypes.RPAREN) {
            builder.advanceLexer()
        }
        mark.done(XfTypes.ARGS)
    }

    private fun parseValue(builder: PsiBuilder) {
        if (builder.tokenType == XfTypes.LBRACK) {
            builder.advanceLexer()
            while (!builder.eof() && builder.tokenType != XfTypes.RBRACK) {
                builder.advanceLexer()
            }
            if (builder.tokenType == XfTypes.RBRACK) builder.advanceLexer()
            return
        }
        if (!builder.eof() && builder.tokenType != XfTypes.RBRACE && builder.tokenType != XfTypes.RPAREN) {
            builder.advanceLexer()
        }
    }
}

class XfParserDefinition : ParserDefinition {
    override fun createLexer(project: Project): Lexer = XfLexer()
    override fun createParser(project: Project): PsiParser = XfParser()
    override fun getFileNodeType(): IFileElementType = XfTypes.FILE
    override fun getCommentTokens(): TokenSet = COMMENTS
    override fun getStringLiteralElements(): TokenSet = STRINGS
    override fun createFile(viewProvider: FileViewProvider): PsiFile = XfFile(viewProvider)

    override fun createElement(node: ASTNode): PsiElement {
        return when (node.elementType) {
            XfTypes.BLOCK -> XfBlockElement(node)
            XfTypes.SETTING -> XfSettingElement(node)
            XfTypes.CALL -> XfCallElement(node)
            XfTypes.ARGS -> XfArgsElement(node)
            else -> ASTWrapperPsiElement(node)
        }
    }

    companion object {
        val COMMENTS = TokenSet.create(XfTypes.COMMENT)
        val STRINGS = TokenSet.create(XfTypes.STRING)
    }
}
