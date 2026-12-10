package io.xefy.config

import com.intellij.lang.BracePair
import com.intellij.lang.Commenter
import com.intellij.lang.PairedBraceMatcher
import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.lang.folding.FoldingBuilderEx
import com.intellij.lang.folding.FoldingDescriptor
import com.intellij.codeInsight.editorActions.SimpleTokenSetQuoteHandler
import com.intellij.openapi.editor.Document
import com.intellij.openapi.project.DumbAware
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType
import com.intellij.psi.util.PsiTreeUtil

class XfCommenter : Commenter {
    override fun getLineCommentPrefix(): String = "// "
    override fun getBlockCommentPrefix(): String? = null
    override fun getBlockCommentSuffix(): String? = null
    override fun getCommentedBlockCommentPrefix(): String? = null
    override fun getCommentedBlockCommentSuffix(): String? = null
}

class XfBraceMatcher : PairedBraceMatcher {
    private val pairs = arrayOf(
        BracePair(XfTypes.LBRACE, XfTypes.RBRACE, true),
        BracePair(XfTypes.LPAREN, XfTypes.RPAREN, false),
        BracePair(XfTypes.LBRACK, XfTypes.RBRACK, false),
    )

    override fun getPairs(): Array<BracePair> = pairs
    override fun isPairedBracesAllowedBeforeType(lbraceType: IElementType, contextType: IElementType?): Boolean = true
    override fun getCodeConstructStart(file: PsiFile, openingBraceOffset: Int): Int = openingBraceOffset
}

class XfQuoteHandler : SimpleTokenSetQuoteHandler(XfTypes.STRING)

class XfFoldingBuilder : FoldingBuilderEx(), DumbAware {
    override fun buildFoldRegions(root: PsiElement, document: Document, quick: Boolean): Array<FoldingDescriptor> {
        val descriptors = mutableListOf<FoldingDescriptor>()
        for (block in PsiTreeUtil.findChildrenOfType(root, XfBlockElement::class.java)) {
            val lbrace = block.node.findChildByType(XfTypes.LBRACE) ?: continue
            val rbrace = block.node.findChildByType(XfTypes.RBRACE) ?: continue
            if (rbrace.startOffset > lbrace.startOffset + 1) {
                val range = com.intellij.openapi.util.TextRange(lbrace.startOffset, rbrace.startOffset + 1)
                descriptors.add(FoldingDescriptor(block.node, range))
            }
        }
        return descriptors.toTypedArray()
    }

    override fun getPlaceholderText(node: com.intellij.lang.ASTNode): String = "{...}"
    override fun isCollapsedByDefault(node: com.intellij.lang.ASTNode): Boolean = false
}

class XfSemanticAnnotator : Annotator, DumbAware {
    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        when (element) {
            is XfBlockElement -> {
                val id = element.node.findChildByType(XfTypes.IDENTIFIER) ?: return
                holder.newSilentAnnotation(HighlightSeverity.INFORMATION)
                    .range(id)
                    .textAttributes(XfSyntaxHighlighter.BLOCK_KEY)
                    .create()
            }
            is XfSettingElement -> {
                val id = element.node.findChildByType(XfTypes.IDENTIFIER) ?: return
                holder.newSilentAnnotation(HighlightSeverity.INFORMATION)
                    .range(id)
                    .textAttributes(XfSyntaxHighlighter.SETTING_KEY)
                    .create()
            }
            is XfCallElement -> {
                val id = element.node.findChildByType(XfTypes.IDENTIFIER) ?: return
                holder.newSilentAnnotation(HighlightSeverity.INFORMATION)
                    .range(id)
                    .textAttributes(XfSyntaxHighlighter.CALL_KEY)
                    .create()
            }
        }
    }
}
