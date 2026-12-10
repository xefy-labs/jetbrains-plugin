package io.xefy.config

import com.intellij.formatting.*
import com.intellij.ide.structureView.*
import com.intellij.ide.util.treeView.smartTree.TreeElement
import com.intellij.lang.ASTNode
import com.intellij.lang.PsiStructureViewFactory
import com.intellij.navigation.ItemPresentation
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.TokenType
import com.intellij.psi.formatter.common.AbstractBlock
import com.intellij.psi.util.PsiTreeUtil
import io.xefy.sdk.XefyIcons
import javax.swing.Icon

class XfStructureViewFactory : PsiStructureViewFactory {
    override fun getStructureViewBuilder(psiFile: PsiFile): StructureViewBuilder {
        return object : TreeBasedStructureViewBuilder() {
            override fun createStructureViewModel(editor: Editor?): StructureViewModel {
                return StructureViewModelBase(psiFile, editor, XfStructureElement(psiFile))
            }
        }
    }
}

private class XfStructureElement(private val element: PsiElement) :
    StructureViewTreeElement, com.intellij.pom.Navigatable {

    override fun getValue(): Any = element

    override fun navigate(requestFocus: Boolean) {
        (element as? com.intellij.pom.Navigatable)?.navigate(requestFocus)
    }

    override fun canNavigate(): Boolean = (element as? com.intellij.pom.Navigatable)?.canNavigate() == true
    override fun canNavigateToSource(): Boolean = (element as? com.intellij.pom.Navigatable)?.canNavigateToSource() == true

    override fun getPresentation(): ItemPresentation {
        val text = when (element) {
            is XfFile -> element.name
            is XfBlockElement -> element.headerName() ?: "block"
            is XfSettingElement -> element.keyName() ?: "setting"
            is XfCallElement -> "${element.callName() ?: "call"}()"
            else -> element.text
        }
        return object : ItemPresentation {
            override fun getPresentableText(): String = text
            override fun getIcon(unused: Boolean): Icon? = when (element) {
                is XfFile -> XefyIcons.XF_FILE
                is XfBlockElement -> com.intellij.icons.AllIcons.Nodes.Tag
                is XfSettingElement -> com.intellij.icons.AllIcons.Nodes.Property
                is XfCallElement -> com.intellij.icons.AllIcons.Nodes.Method
                else -> null
            }
        }
    }

    override fun getChildren(): Array<TreeElement> {
        val out = mutableListOf<TreeElement>()
        for (child in element.children) {
            if (child is XfBlockElement || child is XfSettingElement || child is XfCallElement) {
                out.add(XfStructureElement(child))
            }
        }
        return out.toTypedArray()
    }
}

class XfFormattingModelBuilder : FormattingModelBuilder {
    override fun createModel(formattingContext: FormattingContext): FormattingModel {
        val settings = formattingContext.codeStyleSettings
        val spacing = SpacingBuilder(settings, XfLanguage)
            .around(XfTypes.EQUALS).spaces(1)
            .before(XfTypes.LPAREN).spaces(0)
            .before(XfTypes.LBRACE).spaces(1)
            .after(XfTypes.COMMA).spaces(1)
        val root = XfFormatBlock(formattingContext.node, null, Indent.getNoneIndent(), spacing)
        return FormattingModelProvider.createFormattingModelForPsiFile(
            formattingContext.containingFile,
            root,
            settings,
        )
    }
}

private class XfFormatBlock(
    node: ASTNode,
    alignment: Alignment?,
    private val myIndent: Indent,
    private val spacing: SpacingBuilder,
) : AbstractBlock(node, null, alignment) {

    override fun buildChildren(): List<Block> {
        val blocks = mutableListOf<Block>()
        var child = myNode.firstChildNode
        var insideBraces = false
        while (child != null) {
            if (child.elementType != TokenType.WHITE_SPACE && child.textLength > 0) {
                val indent = when {
                    child.elementType == XfTypes.LBRACE -> {
                        insideBraces = true
                        Indent.getNoneIndent()
                    }
                    child.elementType == XfTypes.RBRACE -> {
                        insideBraces = false
                        Indent.getNoneIndent()
                    }
                    insideBraces -> Indent.getNormalIndent()
                    myNode.elementType == XfTypes.BLOCK -> Indent.getNormalIndent()
                    else -> Indent.getNoneIndent()
                }
                blocks.add(XfFormatBlock(child, null, indent, spacing))
            }
            child = child.treeNext
        }
        return blocks
    }

    override fun getIndent(): Indent = myIndent
    override fun getSpacing(child1: Block?, child2: Block): Spacing? = spacing.getSpacing(this, child1, child2)
    override fun isLeaf(): Boolean = myNode.firstChildNode == null
    override fun getChildAttributes(newChildIndex: Int): ChildAttributes {
        val indent = if (myNode.elementType == XfTypes.BLOCK) Indent.getNormalIndent() else Indent.getNoneIndent()
        return ChildAttributes(indent, null)
    }
}
